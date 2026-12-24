package com.lanhan.cilicili.domain.subscription

/**
 * Canonical remote subscription endpoints and fallback mirror resolution.
 */
object SubscriptionSources {
    const val OFFICIAL_GITHUB_RAW_URL =
        "https://raw.githubusercontent.com/SlackHan/CiliCili/main/rules/sites_live.json"
    const val OFFICIAL_CDN_URL =
        "https://fastly.jsdelivr.net/gh/SlackHan/CiliCili@main/rules/sites_live.json"
    const val DEFAULT_URL = OFFICIAL_GITHUB_RAW_URL

    val OFFICIAL_PRESETS: List<Pair<String, String>> = listOf(
        "填入官方源 (GitHub Raw)" to OFFICIAL_GITHUB_RAW_URL,
        "填入官方源 (CDN 镜像)" to OFFICIAL_CDN_URL,
    )

    /**
     * Returns candidate URLs to attempt when syncing [primaryUrl]. For official CiliCili
     * subscription endpoints, automatically appends the alternate official mirror as fallback
     * without altering user-configured third-party subscription URLs.
     */
    fun candidateUrls(primaryUrl: String): List<String> {
        val clean = primaryUrl.trim()
        if (clean.isEmpty()) return emptyList()
        return when (clean) {
            OFFICIAL_GITHUB_RAW_URL -> listOf(OFFICIAL_GITHUB_RAW_URL, OFFICIAL_CDN_URL)
            OFFICIAL_CDN_URL -> listOf(OFFICIAL_CDN_URL, OFFICIAL_GITHUB_RAW_URL)
            else -> listOf(clean)
        }
    }
}
