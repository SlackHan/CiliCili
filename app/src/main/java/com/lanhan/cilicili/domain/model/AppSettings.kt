package com.lanhan.cilicili.domain.model

import com.lanhan.cilicili.domain.subscription.SubscriptionSources

/**
 * User-configurable application settings stored via preferences.
 */
data class AppSettings(
    // Network & DNS
    val dohProvider: DohProvider = DohProvider.SYSTEM,
    val customDohUrl: String = "",
    val dohIncludeIpv6: Boolean = false,
    val dohFallbackToSystem: Boolean = true,
    val proxyConfig: ProxyConfig = ProxyConfig(),
    val bypassPrivateNetworks: Boolean = true,
    val proxyBypassList: String = "",
    val customUserAgent: String = "",
    val acceptLanguage: String = DEFAULT_ACCEPT_LANGUAGE,
    val maxResponseSizeMb: Int = DEFAULT_MAX_RESPONSE_MB,
    val retryCount: Int = 0,
    // Search & Engine
    val maxConcurrency: Int = DEFAULT_MAX_CONCURRENCY,
    val timeoutSeconds: Int = DEFAULT_TIMEOUT_SECONDS,
    val apiReadTimeoutSeconds: Int = DEFAULT_API_READ_TIMEOUT_SECONDS,
    val detailCacheSize: Int = DEFAULT_DETAIL_CACHE_SIZE,
    val defaultSortOption: SortOption = SortOption.RELEVANCE,
    val defaultSortAscending: Boolean = false,
    val revealWindowMs: Int = DEFAULT_REVEAL_WINDOW_MS,
    val strictRelevanceFilter: Boolean = true,
    val defaultAction: DefaultResultAction = DefaultResultAction.ASK,
    val downloaderPackage: String = "",
    val appendPublicTrackers: Boolean = true,
    val customTrackers: String = "",
    val includeDisplayNameInMagnet: Boolean = true,
    val trackerListUrl: String = com.lanhan.cilicili.domain.tracker.PublicTrackerList.DEFAULT_REMOTE_URL,
    val remotePublicTrackers: String = "",
    val lastTrackerListRefreshAt: Long = 0L,
    val lastTrackerListRefreshSummary: String = "",
    val defaultProbeKeyword: String = DEFAULT_PROBE_KEYWORD,
    val passiveHealthTracking: Boolean = true,
    val passiveFailureThreshold: Int = DEFAULT_PASSIVE_FAILURE_THRESHOLD,
    // Appearance & Layout
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val colorStyle: ColorStyle = ColorStyle.VIVID,
    val seedColorArgb: Long = DEFAULT_SEED_COLOR_ARGB,
    val pureBlack: Boolean = false,
    val liquidGlass: Boolean = true,
    val dynamicColor: Boolean = false,
    val fontScalePercent: Int = DEFAULT_FONT_SCALE_PERCENT,
    val hapticFeedback: Boolean = true,
    val resultTitleMaxLines: Int = DEFAULT_RESULT_TITLE_MAX_LINES,
    val showResultDateAlways: Boolean = false,
    val showResultInfoHash: Boolean = false,
    // Nodes & Subscription
    val proNodeMode: Boolean = false,
    val subscriptionUrl: String = SubscriptionSources.DEFAULT_URL,
    val autoSyncSubscription: Boolean = true,
    val subscriptionSyncIntervalHours: Int = DEFAULT_SYNC_INTERVAL_HOURS,
    val syncDeactivateMissing: Boolean = true,
    val lastSubscriptionSyncAt: Long = 0L,
    val lastSubscriptionSyncSummary: String = "",
    val builtInPublicSourcesSeeded: Boolean = false,
    // Privacy & History
    val incognitoMode: Boolean = false,
    val secureScreen: Boolean = false,
    val autoSecureInIncognito: Boolean = false,
    val historyEnabled: Boolean = true,
    val historyLimit: Int = DEFAULT_HISTORY_LIMIT,
    val nsfwSafeMode: Boolean = false,
    // Updates
    val includePreReleaseUpdates: Boolean = false,
    // Saved filters
    val savedFilterTerms: List<SavedFilterTerm> = emptyList(),
) {
    /** Clamps all numeric bounds and trims strings into safe runtime ranges. */
    fun clamped(): AppSettings = copy(
        customDohUrl = customDohUrl.trim(),
        proxyConfig = proxyConfig.copy(
            host = proxyConfig.host.trim(),
            port = proxyConfig.port.coerceIn(1, 65535),
        ),
        proxyBypassList = proxyBypassList.trim(),
        customUserAgent = customUserAgent.trim(),
        acceptLanguage = acceptLanguage.trim(),
        maxResponseSizeMb = maxResponseSizeMb.coerceIn(MIN_RESPONSE_MB, MAX_RESPONSE_MB),
        retryCount = retryCount.coerceIn(0, MAX_RETRY_COUNT),
        maxConcurrency = maxConcurrency.coerceIn(MIN_CONCURRENCY, MAX_CONCURRENCY),
        timeoutSeconds = timeoutSeconds.coerceIn(MIN_TIMEOUT_SECONDS, MAX_TIMEOUT_SECONDS),
        apiReadTimeoutSeconds = apiReadTimeoutSeconds.coerceIn(MIN_API_READ_TIMEOUT_SECONDS, MAX_API_READ_TIMEOUT_SECONDS),
        detailCacheSize = detailCacheSize.coerceIn(0, MAX_DETAIL_CACHE_SIZE),
        revealWindowMs = revealWindowMs.coerceIn(0, MAX_REVEAL_WINDOW_MS),
        downloaderPackage = downloaderPackage.trim(),
        customTrackers = customTrackers.trim(),
        trackerListUrl = trackerListUrl.trim().ifBlank {
            com.lanhan.cilicili.domain.tracker.PublicTrackerList.DEFAULT_REMOTE_URL
        },
        remotePublicTrackers = remotePublicTrackers.trim(),
        defaultProbeKeyword = defaultProbeKeyword.trim(),
        passiveFailureThreshold = passiveFailureThreshold.coerceIn(1, MAX_PASSIVE_FAILURE_THRESHOLD),
        seedColorArgb = seedColorArgb or 0xFF000000L,
        fontScalePercent = fontScalePercent.coerceIn(MIN_FONT_SCALE_PERCENT, MAX_FONT_SCALE_PERCENT),
        resultTitleMaxLines = resultTitleMaxLines.coerceIn(1, MAX_RESULT_TITLE_LINES),
        subscriptionUrl = subscriptionUrl.trim(),
        subscriptionSyncIntervalHours = subscriptionSyncIntervalHours.coerceIn(1, MAX_SYNC_INTERVAL_HOURS),
        historyLimit = historyLimit.coerceIn(MIN_HISTORY_LIMIT, MAX_HISTORY_LIMIT),
    )

    companion object {
        const val DEFAULT_SEED_COLOR_ARGB = 0xFF007AFFL
        const val DEFAULT_ACCEPT_LANGUAGE = "zh-CN,zh;q=0.9,en;q=0.8"
        const val DEFAULT_MAX_RESPONSE_MB = 8
        const val MIN_RESPONSE_MB = 2
        const val MAX_RESPONSE_MB = 32
        const val MAX_RETRY_COUNT = 2
        const val DEFAULT_MAX_CONCURRENCY = 6
        const val MIN_CONCURRENCY = 1
        const val MAX_CONCURRENCY = 16
        const val DEFAULT_TIMEOUT_SECONDS = 10
        const val MIN_TIMEOUT_SECONDS = 5
        const val MAX_TIMEOUT_SECONDS = 60
        const val DEFAULT_API_READ_TIMEOUT_SECONDS = 45
        const val MIN_API_READ_TIMEOUT_SECONDS = 15
        const val MAX_API_READ_TIMEOUT_SECONDS = 90
        const val DEFAULT_DETAIL_CACHE_SIZE = 512
        const val MAX_DETAIL_CACHE_SIZE = 2048
        const val DEFAULT_REVEAL_WINDOW_MS = 1800
        const val MAX_REVEAL_WINDOW_MS = 5000
        const val DEFAULT_PROBE_KEYWORD = "ubuntu"
        const val DEFAULT_PASSIVE_FAILURE_THRESHOLD = 2
        const val MAX_PASSIVE_FAILURE_THRESHOLD = 5
        const val DEFAULT_FONT_SCALE_PERCENT = 100
        const val MIN_FONT_SCALE_PERCENT = 85
        const val MAX_FONT_SCALE_PERCENT = 120
        const val DEFAULT_RESULT_TITLE_MAX_LINES = 2
        const val MAX_RESULT_TITLE_LINES = 4
        const val DEFAULT_SYNC_INTERVAL_HOURS = 24
        const val MAX_SYNC_INTERVAL_HOURS = 168
        const val DEFAULT_HISTORY_LIMIT = 30
        const val MIN_HISTORY_LIMIT = 10
        const val MAX_HISTORY_LIMIT = 100
        val SYNC_INTERVAL_PRESETS: List<Pair<Int, String>> = listOf(
            6 to "6h",
            12 to "12h",
            24 to "24h",
            72 to "3天",
            168 to "7天",
        )
        val HISTORY_LIMIT_PRESETS: List<Int> = listOf(10, 20, 30, 50, 100)
    }
}
