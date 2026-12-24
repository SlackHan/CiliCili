package com.lanhan.cilicili.data.network

import com.lanhan.cilicili.domain.model.DohProvider
import com.lanhan.cilicili.domain.model.ProxyConfig
import com.lanhan.cilicili.domain.model.ProxyMode
import okhttp3.Dns
import okhttp3.HttpUrl.Companion.toHttpUrl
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

/**
 * Builds [OkHttpClient] instances with configurable timeout, optional HTTP/SOCKS5 proxy
 * (with automatic LAN/Tailscale/IPv6/single-label direct bypass), and optional DoH resolution.
 */
object HttpClientFactory {

    private val PRIVATE_HOST_SUFFIXES = listOf(".ts.net", ".local", ".lan", ".internal", ".arpa")
    private val IPV4_LITERAL_REGEX = Regex("^\\d{1,3}(\\.\\d{1,3}){3}$")

    fun create(
        dohProvider: DohProvider = DohProvider.SYSTEM,
        timeoutSeconds: Int = 12,
        proxyConfig: ProxyConfig = ProxyConfig(),
    ): OkHttpClient {
        val timeout = timeoutSeconds.coerceIn(5, 60).toLong()
        val builder = OkHttpClient.Builder()
            .connectTimeout(timeout, TimeUnit.SECONDS)
            .readTimeout(timeout, TimeUnit.SECONDS)
            .writeTimeout(timeout, TimeUnit.SECONDS)
            .followRedirects(true)
            .followSslRedirects(true)

        if (proxyConfig.isActive) {
            builder.proxySelector(buildBypassProxySelector(proxyConfig))
        }

        val bootstrapClient = builder.build()

        if (dohProvider == DohProvider.SYSTEM || dohProvider.url.isBlank()) {
            return bootstrapClient
        }

        val bootstrapHosts = dohProvider.bootstrapIps.mapNotNull { ip ->
            runCatching { InetAddress.getByName(ip) }.getOrNull()
        }

        val dohDns = DnsOverHttps.Builder()
            .client(bootstrapClient)
            .url(dohProvider.url.toHttpUrl())
            .bootstrapDnsHosts(bootstrapHosts)
            .includeIPv6(false)
            .build()

        val hybridDns = object : Dns {
            override fun lookup(hostname: String): List<InetAddress> {
                return if (isPrivateOrLiteralHost(hostname)) {
                    Dns.SYSTEM.lookup(hostname)
                } else {
                    try {
                        dohDns.lookup(hostname)
                    } catch (e: kotlinx.coroutines.CancellationException) {
                        throw e
                    } catch (_: Exception) {
                        Dns.SYSTEM.lookup(hostname)
                    }
                }
            }
        }

        return bootstrapClient.newBuilder()
            .dns(hybridDns)
            .build()
    }

    internal fun buildBypassProxySelector(proxyConfig: ProxyConfig): ProxySelector {
        val proxyType = when (proxyConfig.mode) {
            ProxyMode.HTTP -> Proxy.Type.HTTP
            ProxyMode.SOCKS5 -> Proxy.Type.SOCKS
            ProxyMode.DIRECT -> Proxy.Type.DIRECT
        }
        val configuredProxy = Proxy(
            proxyType,
            InetSocketAddress.createUnresolved(proxyConfig.host.trim(), proxyConfig.port),
        )
        return object : ProxySelector() {
            override fun select(uri: URI?): List<Proxy> {
                val host = uri?.host.orEmpty()
                return if (shouldBypassProxy(host)) {
                    listOf(Proxy.NO_PROXY)
                } else {
                    listOf(configuredProxy)
                }
            }

            override fun connectFailed(uri: URI?, sa: SocketAddress?, ioe: IOException?) = Unit
        }
    }

    internal fun shouldBypassProxy(hostname: String): Boolean {
        val cleaned = hostname.trim()
            .removePrefix("[")
            .removeSuffix("]")
            .substringBefore('%')
            .lowercase()
        if (cleaned.isEmpty()) return true
        if (cleaned == "localhost") return true
        if (PRIVATE_HOST_SUFFIXES.any { cleaned.endsWith(it) }) return true

        // Single-label intranet hostnames (e.g. "prowlarr", "nas", "jackett")
        if (!cleaned.contains('.') && !cleaned.contains(':')) return true

        if (IPV4_LITERAL_REGEX.matches(cleaned)) {
            return isPrivateIpv4(cleaned)
        }

        if (cleaned.contains(':')) {
            return isPrivateIpv6(cleaned)
        }

        return false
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
            (a == 169 && b == 254) || // IPv4 link-local (RFC 3927)
            (a == 100 && b in 64..127) // Tailscale / CGNAT (RFC 6598)

    private fun isPrivateIpv6(ipv6Literal: String): Boolean {
        if (ipv6Literal == "::1" || ipv6Literal == "::") return true
        // Parse IPv6 literal bytes directly without triggering any DNS lookup
        val addr = runCatching { InetAddress.getByName("[$ipv6Literal]") }.getOrNull() ?: return false
        if (addr.isLoopbackAddress || addr.isLinkLocalAddress || addr.isAnyLocalAddress || addr.isSiteLocalAddress) {
            return true
        }
        val bytes = addr.address
        // Java converts IPv4-mapped IPv6 (e.g. ::ffff:192.168.1.5) to a 4-byte Inet4Address
        if (bytes.size == 4) {
            val a = bytes[0].toInt() and 0xFF
            val b = bytes[1].toInt() and 0xFF
            return isPrivateIpv4Octets(a, b)
        }
        if (bytes.size == 16) {
            val b0 = bytes[0].toInt() and 0xFF
            val b1 = bytes[1].toInt() and 0xFF
            // ULA fc00::/7
            if ((b0 and 0xFE) == 0xFC) return true
            // Link-local fe80::/10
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
