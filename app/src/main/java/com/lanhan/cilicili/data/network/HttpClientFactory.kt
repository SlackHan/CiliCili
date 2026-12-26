package com.lanhan.cilicili.data.network

import com.lanhan.cilicili.domain.model.AppSettings
import com.lanhan.cilicili.domain.model.DohProvider
import com.lanhan.cilicili.domain.model.ProxyConfig
import com.lanhan.cilicili.domain.model.ProxyMode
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
    private val BYPASS_SPLIT_REGEX = Regex("[\\r\\n,;\\s]+")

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

    internal fun parseBypassPatterns(raw: String): List<String> {
        if (raw.isBlank()) return emptyList()
        return raw.split(BYPASS_SPLIT_REGEX)
            .map { it.trim().lowercase() }
            .filter { it.isNotEmpty() }
            .distinct()
    }

    internal fun buildBypassProxySelector(
        proxyConfig: ProxyConfig,
        bypassPrivateNetworks: Boolean = true,
        customBypassList: String = "",
    ): ProxySelector {
        val proxyType = when (proxyConfig.mode) {
            ProxyMode.HTTP -> Proxy.Type.HTTP
            ProxyMode.SOCKS5 -> Proxy.Type.SOCKS
            ProxyMode.DIRECT -> Proxy.Type.DIRECT
        }
        val configuredProxy = Proxy(
            proxyType,
            InetSocketAddress.createUnresolved(proxyConfig.host.trim(), proxyConfig.port),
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
    ): Boolean {
        val cleaned = hostname.trim()
            .removePrefix("[")
            .removeSuffix("]")
            .substringBefore('%')
            .lowercase()
        if (cleaned.isEmpty()) return true
        if (customBypassPatterns.any { matchesBypassPattern(cleaned, it) }) return true
        if (!bypassPrivateNetworks) return false
        if (cleaned == "localhost") return true
        if (PRIVATE_HOST_SUFFIXES.any { cleaned.endsWith(it) }) return true
        if (!cleaned.contains('.') && !cleaned.contains(':')) return true
        if (IPV4_LITERAL_REGEX.matches(cleaned)) return isPrivateIpv4(cleaned)
        if (cleaned.contains(':')) return isPrivateIpv6(cleaned)
        return false
    }

    private fun matchesBypassPattern(host: String, rawPattern: String): Boolean {
        val pattern = rawPattern.trim().removePrefix("[").removeSuffix("]").lowercase()
        if (pattern.isEmpty()) return false
        return when {
            pattern.startsWith("*.") -> {
                val suffix = pattern.removePrefix("*") // ".example.com"
                val bare = suffix.removePrefix(".")
                host == bare || host.endsWith(suffix)
            }
            pattern.startsWith(".") -> host == pattern.removePrefix(".") || host.endsWith(pattern)
            else -> host == pattern
        }
    }

    private fun isPrivateIpv4(ipv4: String): Boolean {
        val parts = ipv4.split('.').mapNotNull { it.toIntOrNull() }
        if (parts.size != 4 || parts.any { it !in 0..255 }) return false
        return isPrivateIpv4Octets(parts[0], parts[1])
    }

    private fun isPrivateIpv4Octets(a: Int, b: Int): Boolean =
        a == 0 ||
            a == 127 ||
            a == 10 ||
            (a == 172 && b in 16..31) ||
            (a == 192 && b == 168) ||
            (a == 169 && b == 254) ||
            (a == 100 && b in 64..127)

    private fun isPrivateIpv6(ipv6Literal: String): Boolean {
        if (ipv6Literal == "::1" || ipv6Literal == "::") return true
        val addr = runCatching { InetAddress.getByName("[$ipv6Literal]") }.getOrNull() ?: return false
        if (addr.isLoopbackAddress || addr.isLinkLocalAddress || addr.isAnyLocalAddress || addr.isSiteLocalAddress) {
            return true
        }
        val bytes = addr.address
        if (bytes.size == 4) {
            return isPrivateIpv4Octets(bytes[0].toInt() and 0xFF, bytes[1].toInt() and 0xFF)
        }
        if (bytes.size == 16) {
            val b0 = bytes[0].toInt() and 0xFF
            val b1 = bytes[1].toInt() and 0xFF
            if ((b0 and 0xFE) == 0xFC) return true
            if (b0 == 0xFE && (b1 and 0xC0) == 0x80) return true
        }
        return false
    }

    private fun isPrivateOrLiteralHost(hostname: String): Boolean {
        val lower = hostname.trim().removePrefix("[").removeSuffix("]").lowercase()
        return lower == "localhost" ||
            IPV4_LITERAL_REGEX.matches(lower) ||
            lower.contains(':') ||
            !lower.contains('.') ||
            PRIVATE_HOST_SUFFIXES.any { lower.endsWith(it) }
    }
}
