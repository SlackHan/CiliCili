package com.lanhan.cilicili.domain.parser

import java.net.URI

/**
 * Resolves relative links against the effective request URL or site origin without
 * depending on any HTTP client library.
 */
object UrlResolver {
    fun resolveUrl(mainUrl: String, requestUrl: String, raw: String): String {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return ""
        if (trimmed.startsWith("http://", ignoreCase = true) ||
            trimmed.startsWith("https://", ignoreCase = true) ||
            trimmed.startsWith("magnet:", ignoreCase = true)
        ) {
            return trimmed
        }
        val base = parseHttpUri(requestUrl) ?: parseHttpUri(mainUrl) ?: return trimmed
        return runCatching { base.resolve(trimmed).toString() }.getOrDefault(trimmed)
    }

    private fun parseHttpUri(raw: String): URI? {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return null
        val uri = runCatching { URI(trimmed) }.getOrNull() ?: return null
        val scheme = uri.scheme?.lowercase()
        if ((scheme != "http" && scheme != "https") || uri.host.isNullOrBlank()) {
            return null
        }
        return uri
    }
}
