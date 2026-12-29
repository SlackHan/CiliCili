package com.lanhan.cilicili.data.network

import com.lanhan.cilicili.domain.model.AppSettings
import com.lanhan.cilicili.domain.model.DohProvider
import com.lanhan.cilicili.domain.model.ProxyConfig
import com.lanhan.cilicili.domain.model.ProxyMode
import com.lanhan.cilicili.domain.model.ProxyUri
import com.lanhan.cilicili.domain.model.socketHost
import com.lanhan.cilicili.domain.model.toProxyUri
import okhttp3.Authenticator
import okhttp3.Credentials
import okhttp3.Dns
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient
import okhttp3.dnsoverhttps.DnsOverHttps
import java.io.IOException
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.Proxy
import java.net.ProxySelector
import java.net.SocketAddress
import java.net.URI
import java.util.concurrent.TimeUnit

data class NetworkClientConfig(
    val dohProvider: DohProvider = DohProvider.SYSTEM,
    val customDohUrl: String = "",
    val dohIncludeIpv6: Boolean = false,
    val dohFallbackToSystem: Boolean = true,
    val timeoutSeconds: Int = AppSettings.DEFAULT_TIMEOUT_SECONDS,
    val proxyConfig: ProxyConfig = ProxyConfig(),
    val bypassPrivateNetworks: Boolean = true,
    val proxyBypassList: String = "",
)

/**
 * Builds [OkHttpClient] instances with configurable timeout, optional HTTP/SOCKS5 proxy
 * (HTTP auth + LAN/Tailscale/IPv6/single-label/custom bypass), and optional DoH resolution.
 */
object HttpClientFactory {

    private val PRIVATE_HOST_SUFFIXES = listOf(".ts.net", ".local", ".lan", ".internal", ".arpa")
    private val IPV4_LITERAL_REGEX = Regex("^\\d{1,3}(\\.\\d{1,3}){3}$")

    fun create(config: NetworkClientConfig): OkHttpClient = create(
        dohProvider = config.dohProvider,
        customDohUrl = config.customDohUrl,
        dohIncludeIpv6 = config.dohIncludeIpv6,
        dohFallbackToSystem = config.dohFallbackToSystem,
        timeoutSeconds = config.timeoutSeconds,
        proxyConfig = config.proxyConfig,
        bypassPrivateNetworks = config.bypassPrivateNetworks,
        customBypassList = config.proxyBypassList,
    )

    fun create(
        dohProvider: DohProvider = DohProvider.SYSTEM,
        timeoutSeconds: Int = AppSettings.DEFAULT_TIMEOUT_SECONDS,
        proxyConfig: ProxyConfig = ProxyConfig(),
        customDohUrl: String = "",
        dohIncludeIpv6: Boolean = false,
        dohFallbackToSystem: Boolean = true,
        bypassPrivateNetworks: Boolean = true,
        customBypassList: String = "",
    ): OkHttpClient {
        val timeout = timeoutSeconds.coerceIn(5, 60).toLong()
        val builder = OkHttpClient.Builder()
            .connectTimeout(timeout, TimeUnit.SECONDS)
            .readTimeout(timeout, TimeUnit.SECONDS)
            .writeTimeout(timeout, TimeUnit.SECONDS)
            .followRedirects(true)
            .followSslRedirects(true)

        if (proxyConfig.isActive) {
            builder.proxySelector(
                buildBypassProxySelector(
                    proxyConfig = proxyConfig,
                    bypassPrivateNetworks = bypassPrivateNetworks,
                    customBypassList = customBypassList,
                ),
            )
            if (proxyConfig.hasAuth) {
                builder.proxyAuthenticator(buildHttpProxyAuthenticator(proxyConfig.username, proxyConfig.password))
            }
        }

        val bootstrapClient = builder.build()
        val resolvedDohUrl = when (dohProvider) {
            DohProvider.SYSTEM -> ""
            DohProvider.CUSTOM -> customDohUrl.trim().takeIf { DohProvider.isValidCustomUrl(it) }.orEmpty()
            else -> dohProvider.url
        }
        val parsedDohHttpUrl = resolvedDohUrl.takeIf { it.isNotBlank() }?.toHttpUrlOrNull()
            ?: return bootstrapClient

        val dohBuilder = DnsOverHttps.Builder()
            .client(bootstrapClient)
            .url(parsedDohHttpUrl)
            .includeIPv6(dohIncludeIpv6)
        val bootstrapHosts = dohProvider.bootstrapIps.mapNotNull { ip ->
            runCatching { InetAddress.getByName(ip) }.getOrNull()
        }
        if (bootstrapHosts.isNotEmpty()) {
            dohBuilder.bootstrapDnsHosts(bootstrapHosts)
        }
        val dohDns = dohBuilder.build()

        val hybridDns = object : Dns {
            override fun lookup(hostname: String): List<InetAddress> {
                return if (isPrivateOrLiteralHost(hostname)) {
                    Dns.SYSTEM.lookup(hostname)
                } else {
                    try {
                        dohDns.lookup(hostname)
                    } catch (e: kotlinx.coroutines.CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        if (dohFallbackToSystem) {
                            Dns.SYSTEM.lookup(hostname)
                        } else {
                            throw e
                        }
                    }
                }
            }
        }

        return bootstrapClient.newBuilder()
            .dns(hybridDns)
            .build()
    }

    internal fun buildHttpProxyAuthenticator(username: String, password: String): Authenticator {
        val credential = Credentials.basic(username, password)
        return Authenticator { _, response ->
            if (response.request.header("Proxy-Authorization") != null) {
                null
            } else {
                response.request.newBuilder()
                    .header("Proxy-Authorization", credential)
                    .build()
            }
        }
    }

    internal fun parseBypassPatterns(raw: String): List<String> = ProxyUri.parseBypassPatterns(raw)

    internal fun buildBypassProxySelector(
        proxyConfig: ProxyConfig,
        bypassPrivateNetworks: Boolean = true,
        customBypassList: String = "",
    ): ProxySelector {
        val proxyUri = proxyConfig.toProxyUri()
        val proxyType = when (proxyConfig.mode) {
            ProxyMode.HTTP -> Proxy.Type.HTTP
            ProxyMode.SOCKS5 -> Proxy.Type.SOCKS
            ProxyMode.DIRECT -> Proxy.Type.DIRECT
        }
        val parsed = proxyUri?.let { runCatching { URI(it) }.getOrNull() }
        val configuredProxy = Proxy(
            proxyType,
            InetSocketAddress.createUnresolved(
                parsed?.host?.let(ProxyUri::unbracketHost) ?: proxyConfig.socketHost(),
                parsed?.port?.takeIf { it > 0 } ?: proxyConfig.port,
            ),
        )
        val bypassPatterns = parseBypassPatterns(customBypassList)
        return object : ProxySelector() {
            override fun select(uri: URI?): List<Proxy> {
                val host = uri?.host.orEmpty()
                return if (shouldBypassProxy(host, bypassPrivateNetworks, bypassPatterns)) {
                    listOf(Proxy.NO_PROXY)
                } else {
                    listOf(configuredProxy)
                }
            }

            override fun connectFailed(uri: URI?, sa: SocketAddress?, ioe: IOException?) = Unit
        }
    }

    internal fun shouldBypassProxy(
        hostname: String,
        bypassPrivateNetworks: Boolean = true,
        customBypassPatterns: List<String> = emptyList(),
    ): Boolean = ProxyUri.shouldBypassProxy(hostname, bypassPrivateNetworks, customBypassPatterns)

    private fun isPrivateOrLiteralHost(hostname: String): Boolean {
        val lower = hostname.trim().removePrefix("[").removeSuffix("]").lowercase()
        return lower == "localhost" ||
            IPV4_LITERAL_REGEX.matches(lower) ||
            lower.contains(':') ||
            !lower.contains('.') ||
            PRIVATE_HOST_SUFFIXES.any { lower.endsWith(it) }
    }
}
