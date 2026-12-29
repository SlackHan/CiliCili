package com.lanhan.cilicili.data.local

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.MutablePreferences
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.lanhan.cilicili.domain.model.ColorStyle
import com.lanhan.cilicili.domain.model.DefaultResultAction
import com.lanhan.cilicili.domain.model.DohProvider
import com.lanhan.cilicili.domain.model.ProxyConfig
import com.lanhan.cilicili.domain.model.ProxyMode
import com.lanhan.cilicili.domain.model.SavedFilterTerm
import com.lanhan.cilicili.domain.model.SavedFilterTermCodec
import com.lanhan.cilicili.domain.model.SortOption
import com.lanhan.cilicili.domain.model.ThemeMode
import com.lanhan.cilicili.domain.port.SettingsStore
import com.lanhan.cilicili.domain.subscription.SubscriptionSources
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

typealias AppSettings = com.lanhan.cilicili.domain.model.AppSettings

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "cilicili_settings")

class SettingsRepository(private val context: Context) : SettingsStore {

    private object Keys {
        val DOH_PROVIDER = stringPreferencesKey("doh_provider")
        val CUSTOM_DOH_URL = stringPreferencesKey("custom_doh_url")
        val DOH_INCLUDE_IPV6 = booleanPreferencesKey("doh_include_ipv6")
        val DOH_FALLBACK_TO_SYSTEM = booleanPreferencesKey("doh_fallback_to_system")
        val PROXY_MODE = stringPreferencesKey("proxy_mode")
        val PROXY_HOST = stringPreferencesKey("proxy_host")
        val PROXY_PORT = intPreferencesKey("proxy_port")
        val PROXY_USERNAME = stringPreferencesKey("proxy_username")
        val PROXY_PASSWORD = stringPreferencesKey("proxy_password")
        val BYPASS_PRIVATE_NETWORKS = booleanPreferencesKey("bypass_private_networks")
        val PROXY_BYPASS_LIST = stringPreferencesKey("proxy_bypass_list")
        val CUSTOM_USER_AGENT = stringPreferencesKey("custom_user_agent")
        val ACCEPT_LANGUAGE = stringPreferencesKey("accept_language")
        val MAX_RESPONSE_SIZE_MB = intPreferencesKey("max_response_size_mb")
        val RETRY_COUNT = intPreferencesKey("retry_count")
        val MAX_CONCURRENCY = intPreferencesKey("max_concurrency")
        val TIMEOUT_SECONDS = intPreferencesKey("timeout_seconds")
        val API_READ_TIMEOUT_SECONDS = intPreferencesKey("api_read_timeout_seconds")
        val DETAIL_CACHE_SIZE = intPreferencesKey("detail_cache_size")
        val DEFAULT_SORT_OPTION = stringPreferencesKey("default_sort_option")
        val DEFAULT_SORT_ASCENDING = booleanPreferencesKey("default_sort_ascending")
        val REVEAL_WINDOW_MS = intPreferencesKey("reveal_window_ms")
        val STRICT_RELEVANCE_FILTER = booleanPreferencesKey("strict_relevance_filter")
        val DEFAULT_ACTION = stringPreferencesKey("default_action")
        val DOWNLOADER_PACKAGE = stringPreferencesKey("downloader_package")
        val APPEND_PUBLIC_TRACKERS = booleanPreferencesKey("append_public_trackers")
        val CUSTOM_TRACKERS = stringPreferencesKey("custom_trackers")
        val INCLUDE_DISPLAY_NAME = booleanPreferencesKey("include_display_name_in_magnet")
        val TRACKER_LIST_URL = stringPreferencesKey("tracker_list_url")
        val REMOTE_PUBLIC_TRACKERS = stringPreferencesKey("remote_public_trackers")
        val LAST_TRACKER_LIST_REFRESH_AT = longPreferencesKey("last_tracker_list_refresh_at")
        val LAST_TRACKER_LIST_REFRESH_SUMMARY = stringPreferencesKey("last_tracker_list_refresh_summary")
        val NSFW_SAFE_MODE = booleanPreferencesKey("nsfw_safe_mode")
        val DEFAULT_PROBE_KEYWORD = stringPreferencesKey("default_probe_keyword")
        val PASSIVE_HEALTH_TRACKING = booleanPreferencesKey("passive_health_tracking")
        val PASSIVE_FAILURE_THRESHOLD = intPreferencesKey("passive_failure_threshold")
        val INCOGNITO_MODE = booleanPreferencesKey("incognito_mode")
        val SECURE_SCREEN = booleanPreferencesKey("secure_screen")
        val AUTO_SECURE_IN_INCOGNITO = booleanPreferencesKey("auto_secure_in_incognito")
        val HISTORY_ENABLED = booleanPreferencesKey("history_enabled")
        val HISTORY_LIMIT = intPreferencesKey("history_limit")
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val COLOR_STYLE = stringPreferencesKey("color_style")
        val SEED_COLOR_ARGB = longPreferencesKey("seed_color_argb")
        val PURE_BLACK = booleanPreferencesKey("pure_black")
        val LIQUID_GLASS = booleanPreferencesKey("liquid_glass")
        val LIQUID_GLASS_MODE = stringPreferencesKey("liquid_glass_mode")
        val DYNAMIC_COLOR = booleanPreferencesKey("dynamic_color")
        val FONT_SCALE_PERCENT = intPreferencesKey("font_scale_percent")
        val HAPTIC_FEEDBACK = booleanPreferencesKey("haptic_feedback")
        val RESULT_TITLE_MAX_LINES = intPreferencesKey("result_title_max_lines")
        val SHOW_RESULT_DATE_ALWAYS = booleanPreferencesKey("show_result_date_always")
        val SHOW_RESULT_INFO_HASH = booleanPreferencesKey("show_result_info_hash")
        val PRO_NODE_MODE = booleanPreferencesKey("pro_node_mode")
        val SUBSCRIPTION_URL = stringPreferencesKey("subscription_url")
        val AUTO_SYNC_SUBSCRIPTION = booleanPreferencesKey("auto_sync_subscription")
        val SUBSCRIPTION_SYNC_INTERVAL_HOURS = intPreferencesKey("subscription_sync_interval_hours")
        val SYNC_DEACTIVATE_MISSING = booleanPreferencesKey("sync_deactivate_missing")
        val LAST_SUBSCRIPTION_SYNC_AT = longPreferencesKey("last_subscription_sync_at")
        val LAST_SUBSCRIPTION_SYNC_SUMMARY = stringPreferencesKey("last_subscription_sync_summary")
        val BUILT_IN_PUBLIC_SOURCES_SEEDED = booleanPreferencesKey("built_in_public_sources_seeded_v2")
        val INCLUDE_PRE_RELEASE_UPDATES = booleanPreferencesKey("include_pre_release_updates")
        val SAVED_FILTER_TERMS = stringPreferencesKey("saved_filter_terms_v1")
    }

    override val settingsFlow: Flow<AppSettings> = context.dataStore.data.map(::readSettings)

    private fun readSettings(prefs: Preferences): AppSettings {
        val proxyMode = parseEnum(prefs[Keys.PROXY_MODE], ProxyMode.DIRECT)
        return AppSettings(
            dohProvider = parseEnum(prefs[Keys.DOH_PROVIDER], DohProvider.SYSTEM),
            customDohUrl = prefs[Keys.CUSTOM_DOH_URL].orEmpty(),
            dohIncludeIpv6 = prefs[Keys.DOH_INCLUDE_IPV6] ?: false,
            dohFallbackToSystem = prefs[Keys.DOH_FALLBACK_TO_SYSTEM] ?: true,
            proxyConfig = ProxyConfig(
                mode = proxyMode,
                host = prefs[Keys.PROXY_HOST].orEmpty(),
                port = prefs[Keys.PROXY_PORT] ?: ProxyConfig.DEFAULT_PORT,
                username = prefs[Keys.PROXY_USERNAME].orEmpty(),
                password = prefs[Keys.PROXY_PASSWORD].orEmpty(),
            ),
            bypassPrivateNetworks = prefs[Keys.BYPASS_PRIVATE_NETWORKS] ?: true,
            proxyBypassList = prefs[Keys.PROXY_BYPASS_LIST].orEmpty(),
            customUserAgent = prefs[Keys.CUSTOM_USER_AGENT].orEmpty(),
            acceptLanguage = prefs[Keys.ACCEPT_LANGUAGE]?.takeIf { it.isNotBlank() }
                ?: AppSettings.DEFAULT_ACCEPT_LANGUAGE,
            maxResponseSizeMb = prefs[Keys.MAX_RESPONSE_SIZE_MB] ?: AppSettings.DEFAULT_MAX_RESPONSE_MB,
            retryCount = prefs[Keys.RETRY_COUNT] ?: 0,
            maxConcurrency = prefs[Keys.MAX_CONCURRENCY] ?: AppSettings.DEFAULT_MAX_CONCURRENCY,
            timeoutSeconds = prefs[Keys.TIMEOUT_SECONDS] ?: AppSettings.DEFAULT_TIMEOUT_SECONDS,
            apiReadTimeoutSeconds = prefs[Keys.API_READ_TIMEOUT_SECONDS] ?: AppSettings.DEFAULT_API_READ_TIMEOUT_SECONDS,
            detailCacheSize = prefs[Keys.DETAIL_CACHE_SIZE] ?: AppSettings.DEFAULT_DETAIL_CACHE_SIZE,
            defaultSortOption = parseEnum(prefs[Keys.DEFAULT_SORT_OPTION], SortOption.RELEVANCE),
            defaultSortAscending = prefs[Keys.DEFAULT_SORT_ASCENDING] ?: false,
            revealWindowMs = prefs[Keys.REVEAL_WINDOW_MS] ?: AppSettings.DEFAULT_REVEAL_WINDOW_MS,
            strictRelevanceFilter = prefs[Keys.STRICT_RELEVANCE_FILTER] ?: true,
            defaultAction = parseEnum(prefs[Keys.DEFAULT_ACTION], DefaultResultAction.ASK),
            downloaderPackage = prefs[Keys.DOWNLOADER_PACKAGE].orEmpty(),
            appendPublicTrackers = prefs[Keys.APPEND_PUBLIC_TRACKERS] ?: true,
            customTrackers = prefs[Keys.CUSTOM_TRACKERS].orEmpty(),
            includeDisplayNameInMagnet = prefs[Keys.INCLUDE_DISPLAY_NAME] ?: true,
            trackerListUrl = prefs[Keys.TRACKER_LIST_URL]
                ?: com.lanhan.cilicili.domain.tracker.PublicTrackerList.DEFAULT_REMOTE_URL,
            remotePublicTrackers = prefs[Keys.REMOTE_PUBLIC_TRACKERS].orEmpty(),
            lastTrackerListRefreshAt = prefs[Keys.LAST_TRACKER_LIST_REFRESH_AT] ?: 0L,
            lastTrackerListRefreshSummary = prefs[Keys.LAST_TRACKER_LIST_REFRESH_SUMMARY].orEmpty(),
            defaultProbeKeyword = prefs[Keys.DEFAULT_PROBE_KEYWORD]?.takeIf { it.isNotBlank() }
                ?: AppSettings.DEFAULT_PROBE_KEYWORD,
            passiveHealthTracking = prefs[Keys.PASSIVE_HEALTH_TRACKING] ?: true,
            passiveFailureThreshold = prefs[Keys.PASSIVE_FAILURE_THRESHOLD] ?: AppSettings.DEFAULT_PASSIVE_FAILURE_THRESHOLD,
            themeMode = parseEnum(prefs[Keys.THEME_MODE], ThemeMode.SYSTEM),
            colorStyle = parseEnum(prefs[Keys.COLOR_STYLE], ColorStyle.VIVID),
            seedColorArgb = prefs[Keys.SEED_COLOR_ARGB] ?: DEFAULT_SEED_COLOR_ARGB,
            pureBlack = prefs[Keys.PURE_BLACK] ?: false,
            liquidGlass = when (prefs[Keys.LIQUID_GLASS_MODE]) {
                "NONE" -> false
                "STANDARD", "ULTRA" -> true
                else -> prefs[Keys.LIQUID_GLASS] ?: true
            },
            dynamicColor = prefs[Keys.DYNAMIC_COLOR] ?: false,
            fontScalePercent = prefs[Keys.FONT_SCALE_PERCENT] ?: AppSettings.DEFAULT_FONT_SCALE_PERCENT,
            hapticFeedback = prefs[Keys.HAPTIC_FEEDBACK] ?: true,
            resultTitleMaxLines = prefs[Keys.RESULT_TITLE_MAX_LINES] ?: AppSettings.DEFAULT_RESULT_TITLE_MAX_LINES,
            showResultDateAlways = prefs[Keys.SHOW_RESULT_DATE_ALWAYS] ?: false,
            showResultInfoHash = prefs[Keys.SHOW_RESULT_INFO_HASH] ?: false,
            proNodeMode = prefs[Keys.PRO_NODE_MODE] ?: false,
            subscriptionUrl = prefs[Keys.SUBSCRIPTION_URL] ?: DEFAULT_SUBSCRIPTION_URL,
            autoSyncSubscription = prefs[Keys.AUTO_SYNC_SUBSCRIPTION] ?: true,
            subscriptionSyncIntervalHours = prefs[Keys.SUBSCRIPTION_SYNC_INTERVAL_HOURS]
                ?: AppSettings.DEFAULT_SYNC_INTERVAL_HOURS,
            syncDeactivateMissing = prefs[Keys.SYNC_DEACTIVATE_MISSING] ?: true,
            lastSubscriptionSyncAt = prefs[Keys.LAST_SUBSCRIPTION_SYNC_AT] ?: 0L,
            lastSubscriptionSyncSummary = prefs[Keys.LAST_SUBSCRIPTION_SYNC_SUMMARY].orEmpty(),
            builtInPublicSourcesSeeded = prefs[Keys.BUILT_IN_PUBLIC_SOURCES_SEEDED] ?: false,
            incognitoMode = prefs[Keys.INCOGNITO_MODE] ?: false,
            secureScreen = prefs[Keys.SECURE_SCREEN] ?: false,
            autoSecureInIncognito = prefs[Keys.AUTO_SECURE_IN_INCOGNITO] ?: false,
            historyEnabled = prefs[Keys.HISTORY_ENABLED] ?: true,
            historyLimit = prefs[Keys.HISTORY_LIMIT] ?: AppSettings.DEFAULT_HISTORY_LIMIT,
            nsfwSafeMode = prefs[Keys.NSFW_SAFE_MODE] ?: false,
            includePreReleaseUpdates = prefs[Keys.INCLUDE_PRE_RELEASE_UPDATES] ?: false,
            savedFilterTerms = SavedFilterTermCodec.decode(prefs[Keys.SAVED_FILTER_TERMS]),
        ).clamped()
    }

    private fun writeSettings(prefs: MutablePreferences, raw: AppSettings) {
        val s = raw.clamped()
        prefs[Keys.DOH_PROVIDER] = s.dohProvider.name
        prefs[Keys.CUSTOM_DOH_URL] = s.customDohUrl
        prefs[Keys.DOH_INCLUDE_IPV6] = s.dohIncludeIpv6
        prefs[Keys.DOH_FALLBACK_TO_SYSTEM] = s.dohFallbackToSystem
        prefs[Keys.PROXY_MODE] = s.proxyConfig.mode.name
        prefs[Keys.PROXY_HOST] = s.proxyConfig.host
        prefs[Keys.PROXY_PORT] = s.proxyConfig.port
        prefs[Keys.PROXY_USERNAME] = s.proxyConfig.username
        prefs[Keys.PROXY_PASSWORD] = s.proxyConfig.password
        prefs[Keys.BYPASS_PRIVATE_NETWORKS] = s.bypassPrivateNetworks
        prefs[Keys.PROXY_BYPASS_LIST] = s.proxyBypassList
        prefs[Keys.CUSTOM_USER_AGENT] = s.customUserAgent
        prefs[Keys.ACCEPT_LANGUAGE] = s.acceptLanguage
        prefs[Keys.MAX_RESPONSE_SIZE_MB] = s.maxResponseSizeMb
        prefs[Keys.RETRY_COUNT] = s.retryCount
        prefs[Keys.MAX_CONCURRENCY] = s.maxConcurrency
        prefs[Keys.TIMEOUT_SECONDS] = s.timeoutSeconds
        prefs[Keys.API_READ_TIMEOUT_SECONDS] = s.apiReadTimeoutSeconds
        prefs[Keys.DETAIL_CACHE_SIZE] = s.detailCacheSize
        prefs[Keys.DEFAULT_SORT_OPTION] = s.defaultSortOption.name
        prefs[Keys.DEFAULT_SORT_ASCENDING] = s.defaultSortAscending
        prefs[Keys.REVEAL_WINDOW_MS] = s.revealWindowMs
        prefs[Keys.STRICT_RELEVANCE_FILTER] = s.strictRelevanceFilter
        prefs[Keys.DEFAULT_ACTION] = s.defaultAction.name
        prefs[Keys.DOWNLOADER_PACKAGE] = s.downloaderPackage
        prefs[Keys.APPEND_PUBLIC_TRACKERS] = s.appendPublicTrackers
        prefs[Keys.CUSTOM_TRACKERS] = s.customTrackers
        prefs[Keys.INCLUDE_DISPLAY_NAME] = s.includeDisplayNameInMagnet
        prefs[Keys.TRACKER_LIST_URL] = s.trackerListUrl
        prefs[Keys.REMOTE_PUBLIC_TRACKERS] = s.remotePublicTrackers
        prefs[Keys.LAST_TRACKER_LIST_REFRESH_AT] = s.lastTrackerListRefreshAt
        prefs[Keys.LAST_TRACKER_LIST_REFRESH_SUMMARY] = s.lastTrackerListRefreshSummary
        prefs[Keys.DEFAULT_PROBE_KEYWORD] = s.defaultProbeKeyword
        prefs[Keys.PASSIVE_HEALTH_TRACKING] = s.passiveHealthTracking
        prefs[Keys.PASSIVE_FAILURE_THRESHOLD] = s.passiveFailureThreshold
        prefs[Keys.INCOGNITO_MODE] = s.incognitoMode
        prefs[Keys.SECURE_SCREEN] = s.secureScreen
        prefs[Keys.AUTO_SECURE_IN_INCOGNITO] = s.autoSecureInIncognito
        prefs[Keys.HISTORY_ENABLED] = s.historyEnabled
        prefs[Keys.HISTORY_LIMIT] = s.historyLimit
        prefs[Keys.NSFW_SAFE_MODE] = s.nsfwSafeMode
        prefs[Keys.THEME_MODE] = s.themeMode.name
        prefs[Keys.COLOR_STYLE] = s.colorStyle.name
        prefs[Keys.SEED_COLOR_ARGB] = s.seedColorArgb
        prefs[Keys.PURE_BLACK] = s.pureBlack
        prefs[Keys.LIQUID_GLASS] = s.liquidGlass
        prefs.remove(Keys.LIQUID_GLASS_MODE)
        prefs[Keys.DYNAMIC_COLOR] = s.dynamicColor
        prefs[Keys.FONT_SCALE_PERCENT] = s.fontScalePercent
        prefs[Keys.HAPTIC_FEEDBACK] = s.hapticFeedback
        prefs[Keys.RESULT_TITLE_MAX_LINES] = s.resultTitleMaxLines
        prefs[Keys.SHOW_RESULT_DATE_ALWAYS] = s.showResultDateAlways
        prefs[Keys.SHOW_RESULT_INFO_HASH] = s.showResultInfoHash
        prefs[Keys.PRO_NODE_MODE] = s.proNodeMode
        prefs[Keys.SUBSCRIPTION_URL] = s.subscriptionUrl
        prefs[Keys.AUTO_SYNC_SUBSCRIPTION] = s.autoSyncSubscription
        prefs[Keys.SUBSCRIPTION_SYNC_INTERVAL_HOURS] = s.subscriptionSyncIntervalHours
        prefs[Keys.SYNC_DEACTIVATE_MISSING] = s.syncDeactivateMissing
        prefs[Keys.LAST_SUBSCRIPTION_SYNC_AT] = s.lastSubscriptionSyncAt
        prefs[Keys.LAST_SUBSCRIPTION_SYNC_SUMMARY] = s.lastSubscriptionSyncSummary
        prefs[Keys.BUILT_IN_PUBLIC_SOURCES_SEEDED] = s.builtInPublicSourcesSeeded
        prefs[Keys.INCLUDE_PRE_RELEASE_UPDATES] = s.includePreReleaseUpdates
        prefs[Keys.SAVED_FILTER_TERMS] = SavedFilterTermCodec.encode(s.savedFilterTerms)
    }

    override suspend fun updateSettings(transform: (AppSettings) -> AppSettings) {
        context.dataStore.edit { prefs ->
            val current = readSettings(prefs)
            writeSettings(prefs, transform(current))
        }
    }

    override suspend fun setDohProvider(provider: DohProvider) = updateSettings { it.copy(dohProvider = provider) }
    override suspend fun setProxyConfig(config: ProxyConfig) = updateSettings { it.copy(proxyConfig = config) }
    override suspend fun setMaxConcurrency(value: Int) = updateSettings { it.copy(maxConcurrency = value) }
    override suspend fun setTimeoutSeconds(value: Int) = updateSettings { it.copy(timeoutSeconds = value) }
    override suspend fun setIncognitoMode(enabled: Boolean) = updateSettings { it.copy(incognitoMode = enabled) }
    override suspend fun setAppendPublicTrackers(enabled: Boolean) = updateSettings { it.copy(appendPublicTrackers = enabled) }
    override suspend fun setDefaultAction(action: DefaultResultAction) = updateSettings { it.copy(defaultAction = action) }
    override suspend fun setThemeMode(mode: ThemeMode) = updateSettings { it.copy(themeMode = mode) }
    override suspend fun setColorStyle(style: ColorStyle) = updateSettings { it.copy(colorStyle = style) }
    override suspend fun setSeedColorArgb(argb: Long) = updateSettings { it.copy(seedColorArgb = argb) }
    override suspend fun setPureBlack(enabled: Boolean) = updateSettings { it.copy(pureBlack = enabled) }
    override suspend fun setLiquidGlass(enabled: Boolean) = updateSettings { it.copy(liquidGlass = enabled) }
    override suspend fun setDynamicColor(enabled: Boolean) = updateSettings { it.copy(dynamicColor = enabled) }
    override suspend fun setProNodeMode(enabled: Boolean) = updateSettings { it.copy(proNodeMode = enabled) }
    override suspend fun setSubscriptionUrl(url: String) = updateSettings { it.copy(subscriptionUrl = url) }
    override suspend fun setAutoSyncSubscription(enabled: Boolean) = updateSettings { it.copy(autoSyncSubscription = enabled) }
    override suspend fun recordSubscriptionSync(timestampMs: Long, summary: String) = updateSettings {
        it.copy(lastSubscriptionSyncAt = timestampMs, lastSubscriptionSyncSummary = summary)
    }
    override suspend fun recordSubscriptionSyncFailure(summary: String) = updateSettings {
        it.copy(lastSubscriptionSyncSummary = summary)
    }
    override suspend fun recordTrackerListRefresh(
        timestampMs: Long,
        trackersRaw: String,
        summary: String,
    ) = updateSettings {
        it.copy(
            lastTrackerListRefreshAt = timestampMs,
            remotePublicTrackers = trackersRaw,
            lastTrackerListRefreshSummary = summary,
        )
    }
    override suspend fun recordTrackerListRefreshFailure(summary: String) = updateSettings {
        it.copy(lastTrackerListRefreshSummary = summary)
    }
    override suspend fun markBuiltInPublicSourcesSeeded() = updateSettings {
        it.copy(builtInPublicSourcesSeeded = true)
    }
    override suspend fun setSavedFilterTerms(terms: List<SavedFilterTerm>) = updateSettings {
        it.copy(savedFilterTerms = terms)
    }

    private inline fun <reified T : Enum<T>> parseEnum(raw: String?, fallback: T): T =
        raw?.let { runCatching { enumValueOf<T>(it) }.getOrNull() } ?: fallback

    companion object {
        const val DEFAULT_SEED_COLOR_ARGB = AppSettings.DEFAULT_SEED_COLOR_ARGB
        const val OFFICIAL_GITHUB_RAW_SUBSCRIPTION_URL = SubscriptionSources.OFFICIAL_GITHUB_RAW_URL
        const val OFFICIAL_CDN_SUBSCRIPTION_URL = SubscriptionSources.OFFICIAL_CDN_URL
        const val DEFAULT_SUBSCRIPTION_URL = SubscriptionSources.DEFAULT_URL
        val OFFICIAL_SUBSCRIPTION_PRESETS: List<Pair<String, String>> = SubscriptionSources.OFFICIAL_PRESETS

        fun subscriptionCandidateUrls(primaryUrl: String): List<String> =
            SubscriptionSources.candidateUrls(primaryUrl)
    }
}
