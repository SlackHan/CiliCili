package com.lanhan.cilicili.data.local

import android.content.Context
import androidx.datastore.core.DataStore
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
import com.lanhan.cilicili.domain.model.ThemeMode
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "cilicili_settings")

data class AppSettings(
    val dohProvider: DohProvider = DohProvider.SYSTEM,
    val proxyConfig: ProxyConfig = ProxyConfig(),
    val maxConcurrency: Int = 6,
    val timeoutSeconds: Int = 12,
    val incognitoMode: Boolean = false,
    val appendPublicTrackers: Boolean = true,
    val defaultAction: DefaultResultAction = DefaultResultAction.ASK,
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val colorStyle: ColorStyle = ColorStyle.VIVID,
    val seedColorArgb: Long = SettingsRepository.DEFAULT_SEED_COLOR_ARGB,
    val pureBlack: Boolean = false,
    val liquidGlass: Boolean = true,
    val dynamicColor: Boolean = false,
    val subscriptionUrl: String = SettingsRepository.DEFAULT_SUBSCRIPTION_URL,
    val autoSyncSubscription: Boolean = true,
    val subscriptionSyncIntervalHours: Int = 24,
    val lastSubscriptionSyncAt: Long = 0L,
    val lastSubscriptionSyncSummary: String = "",
    val builtInPublicSourcesSeeded: Boolean = false,
)

class SettingsRepository(private val context: Context) {

    private object Keys {
        val DOH_PROVIDER = stringPreferencesKey("doh_provider")
        val PROXY_MODE = stringPreferencesKey("proxy_mode")
        val PROXY_HOST = stringPreferencesKey("proxy_host")
        val PROXY_PORT = intPreferencesKey("proxy_port")
        val MAX_CONCURRENCY = intPreferencesKey("max_concurrency")
        val TIMEOUT_SECONDS = intPreferencesKey("timeout_seconds")
        val INCOGNITO_MODE = booleanPreferencesKey("incognito_mode")
        val APPEND_PUBLIC_TRACKERS = booleanPreferencesKey("append_public_trackers")
        val DEFAULT_ACTION = stringPreferencesKey("default_action")
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val COLOR_STYLE = stringPreferencesKey("color_style")
        val SEED_COLOR_ARGB = longPreferencesKey("seed_color_argb")
        val PURE_BLACK = booleanPreferencesKey("pure_black")
        val LIQUID_GLASS = booleanPreferencesKey("liquid_glass")
        val DYNAMIC_COLOR = booleanPreferencesKey("dynamic_color")
        val SUBSCRIPTION_URL = stringPreferencesKey("subscription_url")
        val AUTO_SYNC_SUBSCRIPTION = booleanPreferencesKey("auto_sync_subscription")
        val LAST_SUBSCRIPTION_SYNC_AT = longPreferencesKey("last_subscription_sync_at")
        val LAST_SUBSCRIPTION_SYNC_SUMMARY = stringPreferencesKey("last_subscription_sync_summary")
        val BUILT_IN_PUBLIC_SOURCES_SEEDED = booleanPreferencesKey("built_in_public_sources_seeded_v2")
    }

    val settingsFlow: Flow<AppSettings> = context.dataStore.data.map { prefs ->
        val proxyMode = prefs[Keys.PROXY_MODE]
            ?.let { runCatching { ProxyMode.valueOf(it) }.getOrNull() }
            ?: ProxyMode.DIRECT
        val proxyHost = prefs[Keys.PROXY_HOST].orEmpty().trim()
        val proxyPort = (prefs[Keys.PROXY_PORT] ?: ProxyConfig.DEFAULT_PORT).coerceIn(1, 65535)
        AppSettings(
            dohProvider = prefs[Keys.DOH_PROVIDER]
                ?.let { runCatching { DohProvider.valueOf(it) }.getOrNull() }
                ?: DohProvider.SYSTEM,
            proxyConfig = ProxyConfig(mode = proxyMode, host = proxyHost, port = proxyPort),
            maxConcurrency = (prefs[Keys.MAX_CONCURRENCY] ?: 6).coerceIn(2, 12),
            timeoutSeconds = (prefs[Keys.TIMEOUT_SECONDS] ?: 12).coerceIn(5, 30),
            incognitoMode = prefs[Keys.INCOGNITO_MODE] ?: false,
            appendPublicTrackers = prefs[Keys.APPEND_PUBLIC_TRACKERS] ?: true,
            defaultAction = prefs[Keys.DEFAULT_ACTION]
                ?.let { runCatching { DefaultResultAction.valueOf(it) }.getOrNull() }
                ?: DefaultResultAction.ASK,
            themeMode = prefs[Keys.THEME_MODE]
                ?.let { runCatching { ThemeMode.valueOf(it) }.getOrNull() }
                ?: ThemeMode.SYSTEM,
            colorStyle = prefs[Keys.COLOR_STYLE]
                ?.let { runCatching { ColorStyle.valueOf(it) }.getOrNull() }
                ?: ColorStyle.VIVID,
            seedColorArgb = prefs[Keys.SEED_COLOR_ARGB] ?: DEFAULT_SEED_COLOR_ARGB,
            pureBlack = prefs[Keys.PURE_BLACK] ?: false,
            liquidGlass = prefs[Keys.LIQUID_GLASS] ?: true,
            dynamicColor = prefs[Keys.DYNAMIC_COLOR] ?: false,
            subscriptionUrl = prefs[Keys.SUBSCRIPTION_URL] ?: DEFAULT_SUBSCRIPTION_URL,
            autoSyncSubscription = prefs[Keys.AUTO_SYNC_SUBSCRIPTION] ?: true,
            subscriptionSyncIntervalHours = 24,
            lastSubscriptionSyncAt = prefs[Keys.LAST_SUBSCRIPTION_SYNC_AT] ?: 0L,
            lastSubscriptionSyncSummary = prefs[Keys.LAST_SUBSCRIPTION_SYNC_SUMMARY].orEmpty(),
            builtInPublicSourcesSeeded = prefs[Keys.BUILT_IN_PUBLIC_SOURCES_SEEDED] ?: false,
        )
    }

    suspend fun setDohProvider(provider: DohProvider) {
        context.dataStore.edit { it[Keys.DOH_PROVIDER] = provider.name }
    }

    suspend fun setProxyConfig(config: ProxyConfig) {
        context.dataStore.edit {
            it[Keys.PROXY_MODE] = config.mode.name
            it[Keys.PROXY_HOST] = config.host.trim()
            it[Keys.PROXY_PORT] = config.port.coerceIn(1, 65535)
        }
    }

    suspend fun setMaxConcurrency(value: Int) {
        context.dataStore.edit { it[Keys.MAX_CONCURRENCY] = value.coerceIn(2, 12) }
    }

    suspend fun setTimeoutSeconds(value: Int) {
        context.dataStore.edit { it[Keys.TIMEOUT_SECONDS] = value.coerceIn(5, 30) }
    }

    suspend fun setIncognitoMode(enabled: Boolean) {
        context.dataStore.edit { it[Keys.INCOGNITO_MODE] = enabled }
    }

    suspend fun setAppendPublicTrackers(enabled: Boolean) {
        context.dataStore.edit { it[Keys.APPEND_PUBLIC_TRACKERS] = enabled }
    }

    suspend fun setDefaultAction(action: DefaultResultAction) {
        context.dataStore.edit { it[Keys.DEFAULT_ACTION] = action.name }
    }

    suspend fun setThemeMode(mode: ThemeMode) {
        context.dataStore.edit { it[Keys.THEME_MODE] = mode.name }
    }

    suspend fun setColorStyle(style: ColorStyle) {
        context.dataStore.edit { it[Keys.COLOR_STYLE] = style.name }
    }

    suspend fun setSeedColorArgb(argb: Long) {
        context.dataStore.edit { it[Keys.SEED_COLOR_ARGB] = argb or 0xFF000000L }
    }

    suspend fun setPureBlack(enabled: Boolean) {
        context.dataStore.edit { it[Keys.PURE_BLACK] = enabled }
    }

    suspend fun setLiquidGlass(enabled: Boolean) {
        context.dataStore.edit { it[Keys.LIQUID_GLASS] = enabled }
    }

    suspend fun setDynamicColor(enabled: Boolean) {
        context.dataStore.edit { it[Keys.DYNAMIC_COLOR] = enabled }
    }

    suspend fun setSubscriptionUrl(url: String) {
        context.dataStore.edit { it[Keys.SUBSCRIPTION_URL] = url.trim() }
    }

    suspend fun setAutoSyncSubscription(enabled: Boolean) {
        context.dataStore.edit { it[Keys.AUTO_SYNC_SUBSCRIPTION] = enabled }
    }

    suspend fun recordSubscriptionSync(timestampMs: Long, summary: String) {
        context.dataStore.edit {
            it[Keys.LAST_SUBSCRIPTION_SYNC_AT] = timestampMs
            it[Keys.LAST_SUBSCRIPTION_SYNC_SUMMARY] = summary
        }
    }

    suspend fun recordSubscriptionSyncFailure(summary: String) {
        context.dataStore.edit {
            it[Keys.LAST_SUBSCRIPTION_SYNC_SUMMARY] = summary
        }
    }

    suspend fun markBuiltInPublicSourcesSeeded() {
        context.dataStore.edit { it[Keys.BUILT_IN_PUBLIC_SOURCES_SEEDED] = true }
    }

    companion object {
        const val DEFAULT_SEED_COLOR_ARGB = 0xFF007AFFL
        const val OFFICIAL_GITHUB_RAW_SUBSCRIPTION_URL =
            "https://raw.githubusercontent.com/SlackHan/CiliCili/main/rules/sites_live.json"
        const val OFFICIAL_CDN_SUBSCRIPTION_URL =
            "https://fastly.jsdelivr.net/gh/SlackHan/CiliCili@main/rules/sites_live.json"
        const val DEFAULT_SUBSCRIPTION_URL = OFFICIAL_GITHUB_RAW_SUBSCRIPTION_URL

        val OFFICIAL_SUBSCRIPTION_PRESETS: List<Pair<String, String>> = listOf(
            "填入官方源 (GitHub Raw)" to OFFICIAL_GITHUB_RAW_SUBSCRIPTION_URL,
            "填入官方源 (CDN 镜像)" to OFFICIAL_CDN_SUBSCRIPTION_URL,
        )

        /**
         * Returns candidate URLs to attempt when syncing [primaryUrl]. For official CiliCili
         * subscription endpoints, automatically appends the alternate official mirror as fallback
         * without altering user-configured third-party subscription URLs.
         */
        fun subscriptionCandidateUrls(primaryUrl: String): List<String> {
            val clean = primaryUrl.trim()
            if (clean.isEmpty()) return emptyList()
            return when (clean) {
                OFFICIAL_GITHUB_RAW_SUBSCRIPTION_URL -> listOf(
                    OFFICIAL_GITHUB_RAW_SUBSCRIPTION_URL,
                    OFFICIAL_CDN_SUBSCRIPTION_URL,
                )
                OFFICIAL_CDN_SUBSCRIPTION_URL -> listOf(
                    OFFICIAL_CDN_SUBSCRIPTION_URL,
                    OFFICIAL_GITHUB_RAW_SUBSCRIPTION_URL,
                )
                else -> listOf(clean)
            }
        }
    }
}
