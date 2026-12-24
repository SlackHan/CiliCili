package com.lanhan.cilicili.domain.rules

import com.lanhan.cilicili.domain.model.SiteRule
import com.lanhan.cilicili.domain.model.SiteSourceType
import java.net.URI

/**
 * Builds normalized [SiteRule] definitions for self-hosted API sources (Prowlarr / Torznab).
 * Uses pure JDK [URI] parsing to keep `domain/` independent of HTTP client libraries.
 */
object ApiSourceRuleFactory {

    fun build(
        id: Long,
        sortOrder: Int,
        name: String,
        sourceType: SiteSourceType,
        serverUrl: String,
        apiKey: String,
        indexerId: String = "1",
    ): SiteRule {
        val rawUrl = serverUrl.trim().let {
            if (it.startsWith("http://", ignoreCase = true) || it.startsWith("https://", ignoreCase = true)) {
                it
            } else {
                "https://$it"
            }
        }
        val origin = extractOrigin(rawUrl)

        val cleanKey = apiKey.trim()
        val cleanIndexer = indexerId.trim()
        val searchUrl = if (rawUrl.contains("[keyword]")) {
            rawUrl
        } else {
            val base = rawUrl.trimEnd('/')
            when (sourceType) {
                SiteSourceType.PROWLARR -> {
                    if (base.endsWith("/api/v1/search")) {
                        "$base?query=[keyword]&type=search&limit=50&offset=[offset]"
                    } else {
                        "$base/api/v1/search?query=[keyword]&type=search&limit=50&offset=[offset]"
                    }
                }
                SiteSourceType.TORZNAB -> {
                    val endpoint = when {
                        base.endsWith("/api") -> base
                        cleanIndexer.isNotBlank() -> "$base/$cleanIndexer/api"
                        else -> "$base/api"
                    }
                    val keyParam = if (cleanKey.isNotBlank()) "&apikey=$cleanKey" else ""
                    "$endpoint?t=search&q=[keyword]&limit=50&offset=[offset]$keyParam"
                }
                SiteSourceType.HTML,
                SiteSourceType.JSON_API,
                SiteSourceType.RSS,
                -> rawUrl
            }
        }

        val headers = buildMap {
            if (cleanKey.isNotBlank()) {
                put("X-Api-Key", cleanKey)
            }
        }
        val displayName = name.trim().ifEmpty {
            when (sourceType) {
                SiteSourceType.PROWLARR -> "Prowlarr 聚合"
                SiteSourceType.TORZNAB -> "Torznab 聚合"
                SiteSourceType.JSON_API -> "JSON 公开源"
                SiteSourceType.RSS -> "RSS 订阅源"
                SiteSourceType.HTML -> "自定义站点"
            }
        }

        return SiteRule(
            id = id,
            name = displayName,
            info = "自建 ${sourceType.label} 后端源",
            enabled = true,
            sortOrder = sortOrder,
            time = "",
            updateTime = "",
            sourceType = sourceType,
            method = "GET",
            mainUrl = origin,
            searchUrl = searchUrl,
            headers = headers,
            groupExpr = "",
            titleExpr = "",
            dateExpr = "",
            sizeExpr = "",
            urlExpr = "",
            magnetExpr = "",
        )
    }

    private fun extractOrigin(rawUrl: String): String {
        val uri = runCatching { URI(rawUrl) }.getOrNull()
        val scheme = uri?.scheme?.lowercase()
        val host = uri?.host
        if (!scheme.isNullOrBlank() && !host.isNullOrBlank() && (scheme == "http" || scheme == "https")) {
            val port = uri.port
            val isDefaultPort = port == -1 || (scheme == "http" && port == 80) || (scheme == "https" && port == 443)
            return if (isDefaultPort) "$scheme://$host" else "$scheme://$host:$port"
        }
        return rawUrl.trimEnd('/')
    }
}
