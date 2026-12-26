package com.lanhan.cilicili.data.network

import com.lanhan.cilicili.domain.diagnostics.DiagnosticsLog
import com.lanhan.cilicili.domain.model.AppSettings
import com.lanhan.cilicili.domain.model.SiteRule
import com.lanhan.cilicili.domain.model.SiteSourceType
import com.lanhan.cilicili.domain.model.UserAgentPreset
import com.lanhan.cilicili.domain.port.FetchResult
import com.lanhan.cilicili.domain.port.RemoteTextFetcher
import com.lanhan.cilicili.domain.port.RemoteTextResponse
import com.lanhan.cilicili.domain.port.SessionStore
import com.lanhan.cilicili.domain.port.SiteFetcher
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import okhttp3.Call
import okhttp3.Callback
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.nio.charset.Charset
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

data class NetworkRequestConfig(
    val customUserAgent: String = "",
    val acceptLanguage: String = AppSettings.DEFAULT_ACCEPT_LANGUAGE,
    val maxResponseBytes: Int = SiteHttpFetcher.DEFAULT_MAX_RESPONSE_BYTES,
    val retryCount: Int = 0,
    val apiReadTimeoutMs: Long = SiteHttpFetcher.DEFAULT_API_READ_TIMEOUT_MS,
)

/**
 * Executes HTTP requests for [SiteRule] search/detail pages and generic remote text endpoints
 * using [OkHttpClient], injecting rule headers, user request preferences, optional retries,
 * and verified Cloudflare session credentials.
 */
class SiteHttpFetcher(
    private val clientProvider: suspend () -> OkHttpClient,
    private val sessionStore: SessionStore,
    private val maxResponseBytes: Int = DEFAULT_MAX_RESPONSE_BYTES,
    private val requestConfigProvider: () -> NetworkRequestConfig = { NetworkRequestConfig() },
    private val diagnosticsLog: DiagnosticsLog? = null,
) : SiteFetcher, RemoteTextFetcher {

    private class ResponseTooLargeException(limitBytes: Int) :
        IOException("响应体超过上限 (${formatLimit(limitBytes)})")

    @Volatile
    private var cachedApiClientTriple: Triple<OkHttpClient, Long, OkHttpClient>? = null

    override suspend fun fetch(rule: SiteRule, targetUrl: String): FetchResult =
        executeWithRetry(
            targetUrl = targetUrl,
            headers = rule.headers,
            sourceType = rule.sourceType,
            applySessionStore = true,
            isSelfHostedApi = rule.sourceType.isSelfHostedApi,
        )

    override suspend fun fetchText(
        url: String,
        headers: Map<String, String>,
    ): Result<String> = fetchPage(url, headers).map { it.body }

    override suspend fun fetchPage(
        url: String,
        headers: Map<String, String>,
    ): Result<RemoteTextResponse> {
        return when (
            val res = executeWithRetry(
                targetUrl = url,
                headers = headers,
                sourceType = SiteSourceType.JSON_API,
                applySessionStore = true,
                isSelfHostedApi = false,
            )
        ) {
            is FetchResult.Success -> Result.success(RemoteTextResponse(res.html, res.finalUrl))
            is FetchResult.RedirectToMagnet -> Result.failure(IllegalStateException("链接返回非预期磁力重定向"))
            is FetchResult.ChallengeRequired -> Result.failure(IllegalStateException("访问触发反爬验证 (HTTP ${res.statusCode})"))
            is FetchResult.HttpFailure -> Result.failure(IllegalStateException(res.message))
            is FetchResult.NetworkFailure -> Result.failure(IllegalStateException(res.message))
        }
    }

    override suspend fun fetchTextWithFallback(
        urls: List<String>,
        headers: Map<String, String>,
    ): Result<String> {
        val candidates = urls.map { it.trim() }.filter { it.isNotEmpty() }.distinct()
        if (candidates.isEmpty()) {
            return Result.failure(IllegalArgumentException("订阅链接为空"))
        }
        var lastError: Throwable? = null
        for (candidate in candidates) {
            val res = fetchText(candidate, headers)
            if (res.isSuccess) return res
            lastError = res.exceptionOrNull()
        }
        return Result.failure(lastError ?: IllegalStateException("所有候选链接均拉取失败"))
    }

    private suspend fun executeWithRetry(
        targetUrl: String,
        headers: Map<String, String>,
        sourceType: SiteSourceType,
        applySessionStore: Boolean,
        isSelfHostedApi: Boolean,
    ): FetchResult {
        val reqConfig = requestConfigProvider()
        val maxRetries = reqConfig.retryCount.coerceIn(0, AppSettings.MAX_RETRY_COUNT)
        var attempt = 0
        while (true) {
            val result = executeOnce(
                targetUrl = targetUrl,
                headers = headers,
                sourceType = sourceType,
                applySessionStore = applySessionStore,
                isSelfHostedApi = isSelfHostedApi,
                reqConfig = reqConfig,
            )
            val retryable = when (result) {
                is FetchResult.NetworkFailure -> !result.message.contains("上限") && !result.message.contains("无效 URL")
                is FetchResult.HttpFailure -> result.statusCode in RETRYABLE_HTTP_CODES
                else -> false
            }
            if (!retryable || attempt >= maxRetries) {
                return result
            }
            attempt += 1
            diagnosticsLog?.warn("http", "重试 #$attempt: $targetUrl")
            delay(350L * attempt)
        }
    }

    private suspend fun executeOnce(
        targetUrl: String,
        headers: Map<String, String>,
        sourceType: SiteSourceType,
        applySessionStore: Boolean,
        isSelfHostedApi: Boolean,
        reqConfig: NetworkRequestConfig,
    ): FetchResult = withContext(Dispatchers.IO) {
        val startNanos = System.nanoTime()
        val parsedUrl = targetUrl.toHttpUrlOrNull()
            ?: return@withContext FetchResult.NetworkFailure("无效 URL: $targetUrl", 0L)

        val requestBuilder = Request.Builder().url(parsedUrl)
        var hasUserAgent = false
        var hasAccept = false
        var hasAcceptLanguage = false
        val cfSession = if (applySessionStore) sessionStore.get(parsedUrl.host) else null

        for ((rawKey, rawVal) in headers) {
            val key = rawKey.trim()
            if (key.isEmpty() || key.equals("Host", ignoreCase = true)) continue
            if (key.equals("Cookie", ignoreCase = true) && cfSession != null) continue
            if (key.equals("User-Agent", ignoreCase = true)) hasUserAgent = true
            if (key.equals("Accept", ignoreCase = true)) hasAccept = true
            if (key.equals("Accept-Language", ignoreCase = true)) hasAcceptLanguage = true
            runCatching { requestBuilder.header(key, rawVal) }
        }

        if (cfSession != null) {
            requestBuilder.header("Cookie", cfSession.cookieHeader)
            if (cfSession.userAgent.isNotBlank()) {
                requestBuilder.header("User-Agent", cfSession.userAgent)
                hasUserAgent = true
            }
        }
        if (!hasUserAgent) {
            val ua = reqConfig.customUserAgent.trim().ifEmpty { UserAgentPreset.DEFAULT_CHROME_UA }
            requestBuilder.header("User-Agent", ua)
        }
        if (!hasAccept) {
            val defaultAccept = when (sourceType) {
                SiteSourceType.PROWLARR, SiteSourceType.JSON_API -> "application/json, */*;q=0.8"
                SiteSourceType.TORZNAB, SiteSourceType.RSS -> "application/xml, application/rss+xml, text/xml;q=0.9, */*;q=0.8"
                SiteSourceType.HTML -> "text/html,application/xhtml+xml,application/xml;q=0.9,*/*;q=0.8"
            }
            requestBuilder.header("Accept", defaultAccept)
        }
        if (!hasAcceptLanguage) {
            val lang = reqConfig.acceptLanguage.trim().ifEmpty { AppSettings.DEFAULT_ACCEPT_LANGUAGE }
            requestBuilder.header("Accept-Language", lang)
        }

        val effectiveMaxBytes = if (maxResponseBytes != DEFAULT_MAX_RESPONSE_BYTES) {
            maxResponseBytes
        } else {
            reqConfig.maxResponseBytes.coerceAtLeast(1024)
        }

        val call = try {
            val baseClient = clientProvider()
            val effectiveClient = if (isSelfHostedApi) {
                resolveApiClient(baseClient, reqConfig.apiReadTimeoutMs)
            } else {
                baseClient
            }
            effectiveClient.newCall(requestBuilder.build())
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            val latencyMs = (System.nanoTime() - startNanos) / 1_000_000L
            diagnosticsLog?.error("http", "${parsedUrl.host} 异常: ${e.message ?: "请求异常"}")
            return@withContext FetchResult.NetworkFailure(e.message ?: "请求异常", latencyMs)
        }

        try {
            coroutineScope {
                val completed = AtomicBoolean(false)
                val watcher = launch(Dispatchers.Unconfined, start = CoroutineStart.UNDISPATCHED) {
                    try {
                        awaitCancellation()
                    } finally {
                        if (!completed.get()) runCatching { call.cancel() }
                    }
                }
                try {
                    call.awaitResponse().use { response ->
                        val latencyMs = (System.nanoTime() - startNanos) / 1_000_000L
                        val location = response.header("Location")?.trim()
                        if (response.code in 300..399 && location?.startsWith("magnet:", ignoreCase = true) == true) {
                            return@coroutineScope FetchResult.RedirectToMagnet(location, latencyMs)
                        }
                        val body = decodeBody(response, effectiveMaxBytes)
                        if (isCloudflareChallenge(response, body)) {
                            if (cfSession != null) sessionStore.clear(parsedUrl.host)
                            diagnosticsLog?.warn("cf", "${parsedUrl.host} HTTP ${response.code} 触发反爬 (${latencyMs}ms)")
                            return@coroutineScope FetchResult.ChallengeRequired(
                                url = response.request.url.toString(),
                                statusCode = response.code,
                                latencyMs = latencyMs,
                            )
                        }
                        if (!response.isSuccessful) {
                            val detail = when (response.code) {
                                401, 403 -> if (isSelfHostedApi) "鉴权失败 (HTTP ${response.code})" else "HTTP ${response.code}"
                                else -> "HTTP ${response.code}"
                            }
                            diagnosticsLog?.warn("http", "${parsedUrl.host} $detail (${latencyMs}ms)")
                            return@coroutineScope FetchResult.HttpFailure(response.code, detail, latencyMs)
                        }
                        diagnosticsLog?.info("http", "${parsedUrl.host} ${response.code} (${latencyMs}ms)")
                        FetchResult.Success(body, response.request.url.toString(), latencyMs)
                    }
                } finally {
                    completed.set(true)
                    watcher.cancel()
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: IOException) {
            if (!coroutineContext.isActive) throw CancellationException("Canceled", e)
            val latencyMs = (System.nanoTime() - startNanos) / 1_000_000L
            val msg = simplifyNetworkError(e)
            diagnosticsLog?.error("http", "${parsedUrl.host} $msg (${latencyMs}ms)")
            FetchResult.NetworkFailure(msg, latencyMs)
        } catch (e: Exception) {
            val latencyMs = (System.nanoTime() - startNanos) / 1_000_000L
            val msg = e.message ?: "请求异常"
            diagnosticsLog?.error("http", "${parsedUrl.host} $msg (${latencyMs}ms)")
            FetchResult.NetworkFailure(msg, latencyMs)
        }
    }

    private suspend fun Call.awaitResponse(): Response =
        suspendCancellableCoroutine { cont ->
            cont.invokeOnCancellation { runCatching { cancel() } }
            enqueue(
                object : Callback {
                    override fun onFailure(call: Call, e: IOException) {
                        if (cont.isActive) cont.resumeWithException(e)
                    }

                    override fun onResponse(call: Call, response: Response) {
                        if (cont.isActive) {
                            cont.resume(response) { _, res, _ -> runCatching { res.close() } }
                        } else {
                            runCatching { response.close() }
                        }
                    }
                },
            )
        }

    private fun resolveApiClient(baseClient: OkHttpClient, requestedTimeoutMs: Long): OkHttpClient {
        val targetMs = maxOf(baseClient.readTimeoutMillis.toLong(), requestedTimeoutMs.coerceAtLeast(15_000L))
        if (baseClient.readTimeoutMillis.toLong() == targetMs) return baseClient
        val cached = cachedApiClientTriple
        if (cached != null && cached.first === baseClient && cached.second == targetMs) {
            return cached.third
        }
        val derived = baseClient.newBuilder()
            .readTimeout(targetMs, TimeUnit.MILLISECONDS)
            .build()
        cachedApiClientTriple = Triple(baseClient, targetMs, derived)
        return derived
    }

    private fun decodeBody(response: Response, limitBytes: Int): String {
        val rawBody = response.body ?: return ""
        if (rawBody.contentLength() > limitBytes) {
            throw ResponseTooLargeException(limitBytes)
        }
        val bytes = readBoundedBytes(rawBody.source(), limitBytes)
        if (bytes.isEmpty()) return ""
        val headerCharset = rawBody.contentType()?.charset()
        if (headerCharset != null) return String(bytes, headerCharset)
        val preview = String(bytes, 0, minOf(bytes.size, 2048), Charsets.ISO_8859_1)
        val metaCharset = META_CHARSET_REGEX.find(preview)?.groupValues?.getOrNull(1)
            ?.let { name -> runCatching { Charset.forName(name) }.getOrNull() }
        return String(bytes, metaCharset ?: Charsets.UTF_8)
    }

    private fun readBoundedBytes(source: okio.BufferedSource, maxBytes: Int): ByteArray {
        val out = ByteArrayOutputStream()
        val buf = ByteArray(8192)
        var total = 0
        while (true) {
            val read = source.read(buf, 0, buf.size)
            if (read == -1) break
            total += read
            if (total > maxBytes) throw ResponseTooLargeException(maxBytes)
            out.write(buf, 0, read)
        }
        return out.toByteArray()
    }

    internal fun isCloudflareChallenge(response: Response, body: String): Boolean {
        val code = response.code
        if (code != 403 && code != 503 && code != 429) return false
        if (response.header("cf-mitigated").equals("challenge", ignoreCase = true)) return true
        return body.contains("Just a moment...", ignoreCase = true) ||
            body.contains("challenge-platform", ignoreCase = true) ||
            body.contains("__cf_chl_", ignoreCase = true) ||
            body.contains("Enable JavaScript and cookies to continue", ignoreCase = true)
    }

    private fun simplifyNetworkError(e: IOException): String {
        if (e is ResponseTooLargeException) return e.message ?: "响应体过大"
        val msg = e.message.orEmpty()
        return when {
            e is java.net.SocketTimeoutException || msg.contains("timeout", ignoreCase = true) -> "连接超时"
            e is java.net.UnknownHostException -> "域名无法解析"
            e is javax.net.ssl.SSLException -> "SSL 握手失败"
            e is java.net.ConnectException -> "拒绝连接/端口不可达"
            else -> msg.ifBlank { e.javaClass.simpleName }
        }
    }

    companion object {
        const val DEFAULT_API_READ_TIMEOUT_MS = 45_000L
        const val DEFAULT_MAX_RESPONSE_BYTES = 8 * 1024 * 1024
        private val RETRYABLE_HTTP_CODES = setOf(502, 503, 504)
        private val META_CHARSET_REGEX = Regex("(?i)charset=[\"']?([a-zA-Z0-9\\-_]+)")

        private fun formatLimit(limitBytes: Int): String =
            if (limitBytes >= 1024 * 1024) "${limitBytes / (1024 * 1024)} MB" else "$limitBytes B"
    }
}
