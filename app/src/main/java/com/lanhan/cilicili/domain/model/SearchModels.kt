package com.lanhan.cilicili.domain.model

/**
 * Single parsed search result produced by one site before cross-site InfoHash deduplication.
 */
data class RawSiteResult(
    val siteId: Long,
    val siteName: String,
    val title: String,
    val sizeText: String,
    val sizeBytes: Long,
    val dateText: String,
    val detailUrl: String,
    val magnetUri: String?,
    val infoHash: String?,
    val seeders: Int? = null,
) {
    /**
     * Stable key for cross-site deduplication: lowercase 40-char hex infoHash when known,
     * otherwise scoped by siteId + detailUrl/title so unresolved detail items don't collide prematurely.
     */
    val dedupKey: String
        get() = infoHash?.takeIf { it.isNotBlank() }
            ?: "unresolved:${siteId}:${detailUrl.ifBlank { title }}"
}

/**
 * Reference back to one contributing site for an aggregated torrent result.
 */
data class SiteSourceRef(
    val siteId: Long,
    val siteName: String,
    val detailUrl: String,
    val magnetUri: String?,
)

/**
 * Deduplicated magnet item displayed in the search result list.
 */
data class AggregatedMagnetItem(
    val dedupKey: String,
    val infoHash: String?,
    val title: String,
    val sizeText: String,
    val sizeBytes: Long,
    val dateText: String,
    val magnetUri: String?,
    val sources: List<SiteSourceRef>,
    val seeders: Int? = null,
) {
    val primarySource: SiteSourceRef get() = sources.first()
}

/**
 * Live per-site execution state during a search or batch health check.
 */
sealed interface SiteSearchStatus {
    data object Pending : SiteSearchStatus
    data object Running : SiteSearchStatus
    data class Success(val count: Int, val latencyMs: Long) : SiteSearchStatus
    data class ChallengeRequired(val challengeUrl: String, val latencyMs: Long) : SiteSearchStatus
    data class Failed(val reason: String, val latencyMs: Long) : SiteSearchStatus
}

data class SiteExecutionState(
    val site: SiteRule,
    val status: SiteSearchStatus,
)

enum class SortOption(val label: String, val supportsDirection: Boolean = true) {
    RELEVANCE("综合", supportsDirection = false),
    SEEDERS_DESC("做种", supportsDirection = true),
    SIZE_DESC("体积", supportsDirection = true),
    DATE_DESC("时间", supportsDirection = true),
}

enum class MinSizeFilter(val label: String, val minBytes: Long) {
    ALL("大小", -1L),
    OVER_20_MB("> 20M", 20L * 1024 * 1024),
    OVER_100_MB("> 100M", 100L * 1024 * 1024),
    OVER_500_MB("> 500M", 500L * 1024 * 1024),
    OVER_1_GB("> 1G", 1024L * 1024 * 1024),
}

enum class DohProvider(val label: String, val url: String, val bootstrapIps: List<String>) {
    SYSTEM("系统默认 DNS", "", emptyList()),
    ALIDNS("阿里 AliDNS", "https://dns.alidns.com/dns-query", listOf("223.5.5.5", "223.6.6.6")),
    CLOUDFLARE("Cloudflare", "https://cloudflare-dns.com/dns-query", listOf("1.1.1.1", "1.0.0.1")),
    QUAD9("Quad9", "https://dns.quad9.net/dns-query", listOf("9.9.9.9", "149.112.112.112")),
}

enum class DefaultResultAction(val label: String) {
    ASK("弹出操作菜单"),
    COPY("直接复制磁力链"),
    OPEN_DOWNLOADER("直接唤起下载器"),
}

enum class ThemeMode(val label: String) {
    SYSTEM("跟随系统"),
    LIGHT("浅色"),
    DARK("深色"),
}

enum class ColorStyle(val label: String, val description: String) {
    VIVID("鲜明", "高饱和主色，背景保持近中性灰"),
    TINTED("微染", "背景表面融入柔和主题色相"),
    SOFT("柔和", "更克制温和的低饱和主色"),
    MONOCHROME("单色", "去除色相，仅保留纯粹明暗层次"),
}

enum class ProxyMode(val label: String) {
    DIRECT("直连"),
    HTTP("HTTP"),
    SOCKS5("SOCKS5"),
}

data class ProxyConfig(
    val mode: ProxyMode = ProxyMode.DIRECT,
    val host: String = "",
    val port: Int = DEFAULT_PORT,
) {
    val isActive: Boolean
        get() = mode != ProxyMode.DIRECT && isValidHost(host) && port in 1..65535

    val summaryLabel: String
        get() = if (isActive) "${mode.label} ${host.trim()}:$port" else mode.label

    companion object {
        const val DEFAULT_PORT = 7890
        private val HOST_VALID_REGEX = Regex("^[a-zA-Z0-9.\\-]+$")
        private val IPV6_LITERAL_REGEX = Regex("^\\[?[0-9a-fA-F:]+\\]?$")

        fun isValidHost(raw: String): Boolean {
            val trimmed = raw.trim()
            if (trimmed.isEmpty() || trimmed.length > 253) return false
            if (trimmed.contains("://") || trimmed.contains('/') || trimmed.any { it.isWhitespace() }) {
                return false
            }
            if (trimmed.startsWith("[") || trimmed.endsWith("]") || trimmed.contains(':')) {
                val unbracketed = trimmed.removePrefix("[").removeSuffix("]")
                // Reject host:port like 127.0.0.1:7890 (single colon with dots)
                if (unbracketed.contains('.') && unbracketed.count { it == ':' } == 1) return false
                return IPV6_LITERAL_REGEX.matches(trimmed) && unbracketed.count { it == ':' } >= 2
            }
            if (trimmed.startsWith('.') || trimmed.endsWith('.') || trimmed.contains("..")) return false
            return HOST_VALID_REGEX.matches(trimmed)
        }
    }
}
