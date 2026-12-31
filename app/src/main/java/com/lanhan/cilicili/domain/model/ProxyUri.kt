package com.lanhan.cilicili.domain.model

import java.net.InetAddress

/**
 * Single source of truth for proxy URI formatting, IPv6 host bracketing, and bypass-host
 * normalization shared by OkHttp and WebView.
 */
object ProxyUri {
    private val PRIVATE_HOST_SUFFIXES = listOf(".ts.net", ".local", ".lan", ".internal", ".arpa")
    private val IPV4_LITERAL_REGEX = Regex("^\\d{1,3}(\\.\\d{1,3}){3}$")
    private val BYPASS_SPLIT_REGEX = Regex("[\\r\\n,;\\s]+")

    fun scheme(mode: ProxyMode): String? = when (mode) {
        ProxyMode.HTTP -> "http"
        ProxyMode.SOCKS5 -> "socks5"
        ProxyMode.DIRECT -> null
    }

    fun bracketIpv6Host(host: String): String {
        val trimmed = host.trim()
        if (trimmed.isEmpty() || trimmed.startsWith("[")) return trimmed
        return if (trimmed.contains(':')) "[$trimmed]" else trimmed
    }

    fun unbracketHost(host: String): String =
        host.trim().removePrefix("[").removeSuffix("]")

    fun normalizeBypassHost(hostname: String): String =
        hostname.trim()
            .removePrefix("[")
            .removeSuffix("]")
            .substringBefore('%')
            .lowercase()

    fun parseBypassPatterns(raw: String): List<String> {
        if (raw.isBlank()) return emptyList()
        return raw.split(BYPASS_SPLIT_REGEX)
            .map { normalizeBypassHost(it) }
            .filter { it.isNotEmpty() }
            .distinct()
    }

    fun shouldBypassProxy(
        hostname: String,
        bypassPrivateNetworks: Boolean = true,
        customBypassPatterns: List<String> = emptyList(),
    ): Boolean {
        val cleaned = normalizeBypassHost(hostname)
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

    fun webViewBypassRules(
        bypassPrivateNetworks: Boolean = true,
        customBypassList: String = "",
    ): List<String> {
        val rules = LinkedHashSet<String>()
        rules += "localhost"
        rules += "127.0.0.1"
        parseBypassPatterns(customBypassList).forEach { rules += it }
        if (bypassPrivateNetworks) {
            rules += "*.local"
            rules += "*.lan"
            rules += "*.internal"
            rules += "*.ts.net"
        }
        return rules.toList()
    }

    private fun matchesBypassPattern(host: String, rawPattern: String): Boolean {
        val pattern = normalizeBypassHost(rawPattern)
        if (pattern.isEmpty()) return false
        return when {
            pattern.startsWith("*.") -> {
                val suffix = pattern.removePrefix("*")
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
}

fun ProxyConfig.toProxyUri(): String? {
    if (!isActive) return null
    val scheme = ProxyUri.scheme(mode) ?: return null
    val host = ProxyUri.bracketIpv6Host(host)
    return "$scheme://$host:$port"
}

fun ProxyConfig.socketHost(): String = ProxyUri.unbracketHost(host)
