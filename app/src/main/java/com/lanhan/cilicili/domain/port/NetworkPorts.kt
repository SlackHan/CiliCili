package com.lanhan.cilicili.domain.port

import com.lanhan.cilicili.domain.model.SiteRule
import kotlinx.coroutines.flow.StateFlow
import kotlinx.serialization.Serializable

/**
 * Outcome of an HTTP fetch executed for a [SiteRule] or remote endpoint.
 */
sealed interface FetchResult {
    data class Success(
        val html: String,
        val finalUrl: String,
        val latencyMs: Long,
    ) : FetchResult

    data class RedirectToMagnet(
        val magnetUri: String,
        val latencyMs: Long,
    ) : FetchResult

    data class ChallengeRequired(
        val url: String,
        val statusCode: Int,
        val latencyMs: Long,
    ) : FetchResult

    data class HttpFailure(
        val statusCode: Int,
        val message: String,
        val latencyMs: Long,
    ) : FetchResult

    data class NetworkFailure(
        val message: String,
        val latencyMs: Long,
    ) : FetchResult
}

/**
 * Per-host Cloudflare clearance cookie paired with the exact WebView User-Agent
 * that solved the challenge (CF binds `cf_clearance` to IP + User-Agent).
 */
@Serializable
data class HostSessionCredential(
    val host: String,
    val cookieHeader: String,
    val userAgent: String,
    val updatedAt: Long,
)

/**
 * Executes HTTP requests configured by a [SiteRule] (headers, session cookies, API timeouts).
 */
interface SiteFetcher {
    suspend fun fetch(rule: SiteRule, targetUrl: String): FetchResult
}

data class RemoteTextResponse(
    val body: String,
    val finalUrl: String,
)

/**
 * Executes generic remote text fetches (rule subscriptions, GitHub Release API/Atom/redirect)
 * without requiring fake placeholder [SiteRule] objects.
 */
interface RemoteTextFetcher {
    suspend fun fetchText(
        url: String,
        headers: Map<String, String> = emptyMap(),
    ): Result<String>

    suspend fun fetchPage(
        url: String,
        headers: Map<String, String> = emptyMap(),
    ): Result<RemoteTextResponse> = fetchText(url, headers).map { RemoteTextResponse(it, url) }

    suspend fun fetchTextWithFallback(
        urls: List<String>,
        headers: Map<String, String> = emptyMap(),
    ): Result<String>
}

/**
 * Stores verified per-host browser session credentials (e.g., Cloudflare clearance).
 */
interface SessionStore {
    val verifiedHostsFlow: StateFlow<Set<String>>
    fun get(host: String): HostSessionCredential?
    fun save(host: String, cookieHeader: String, userAgent: String)
    fun clear(host: String)
    fun clearAll()
}
