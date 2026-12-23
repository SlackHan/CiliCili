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
 * (with automatic LAN/Tailscale direct bypass), and optional DoH resolution.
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
        val lower = hostname.trim().lowercase()
        if (lower.isEmpty()) return true
        if (lower == "localhost" || lower == "::1" || lower == "[::1]") return true
        if (PRIVATE_HOST_SUFFIXES.any { lower.endsWith(it) }) return true
        if (IPV4_LITERAL_REGEX.matches(lower)) {
            val parts = lower.split('.').mapNotNull { it.toIntOrNull() }
            if (parts.size == 4) {
                val (a, b) = parts[0] to parts[1]
                return a == 127 ||
                    a == 10 ||
                    (a == 172 && b in 16..31) ||
                    (a == 192 && b == 168) ||
                    (a == 100 && b in 64..127) // Tailscale / CGNAT
            }
        }
        return false
    }

    private fun isPrivateOrLiteralHost(hostname: String): Boolean {
        val lower = hostname.trim().lowercase()
        return lower == "localhost" ||
            IPV4_LITERAL_REGEX.matches(lower) ||
            lower.contains(':') ||
            PRIVATE_HOST_SUFFIXES.any { lower.endsWith(it) }
    }
}
