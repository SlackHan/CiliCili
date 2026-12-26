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
import com.lanhan.cilicili.domain.model.LiquidGlassMode
import com.lanhan.cilicili.domain.model.ProxyConfig
import com.lanhan.cilicili.domain.model.ProxyMode
import com.lanhan.cilicili.domain.model.SavedFilterTerm
import com.lanhan.cilicili.domain.model.SavedFilterTermCodec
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
        val LIQUID_GLASS_MODE = stringPreferencesKey("liquid_glass_mode")
        val DYNAMIC_COLOR = booleanPreferencesKey("dynamic_color")
        val PRO_NODE_MODE = booleanPreferencesKey("pro_node_mode")
        val SUBSCRIPTION_URL = stringPreferencesKey("subscription_url")
        val AUTO_SYNC_SUBSCRIPTION = booleanPreferencesKey("auto_sync_subscription")
        val LAST_SUBSCRIPTION_SYNC_AT = longPreferencesKey("last_subscription_sync_at")
        val LAST_SUBSCRIPTION_SYNC_SUMMARY = stringPreferencesKey("last_subscription_sync_summary")
        val BUILT_IN_PUBLIC_SOURCES_SEEDED = booleanPreferencesKey("built_in_public_sources_seeded_v2")
        val SAVED_FILTER_TERMS = stringPreferencesKey("saved_filter_terms_v1")
    }

    override val settingsFlow: Flow<AppSettings> = context.dataStore.data.map { prefs ->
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
            timeoutSeconds = (prefs[Keys.TIMEOUT_SECONDS] ?: 10).coerceIn(5, 30),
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
            liquidGlassMode = prefs[Keys.LIQUID_GLASS_MODE]
                ?.let { runCatching { LiquidGlassMode.valueOf(it) }.getOrNull() }
                ?: when (prefs[Keys.LIQUID_GLASS]) {
                    false -> LiquidGlassMode.NONE
                    else -> LiquidGlassMode.ULTRA
                },
            dynamicColor = prefs[Keys.DYNAMIC_COLOR] ?: false,
            proNodeMode = prefs[Keys.PRO_NODE_MODE] ?: false,
            subscriptionUrl = prefs[Keys.SUBSCRIPTION_URL] ?: DEFAULT_SUBSCRIPTION_URL,
            autoSyncSubscription = prefs[Keys.AUTO_SYNC_SUBSCRIPTION] ?: true,
            subscriptionSyncIntervalHours = 24,
            lastSubscriptionSyncAt = prefs[Keys.LAST_SUBSCRIPTION_SYNC_AT] ?: 0L,
            lastSubscriptionSyncSummary = prefs[Keys.LAST_SUBSCRIPTION_SYNC_SUMMARY].orEmpty(),
            builtInPublicSourcesSeeded = prefs[Keys.BUILT_IN_PUBLIC_SOURCES_SEEDED] ?: false,
            savedFilterTerms = SavedFilterTermCodec.decode(prefs[Keys.SAVED_FILTER_TERMS]),
        )
    }

    override suspend fun setDohProvider(provider: DohProvider) {
        context.dataStore.edit { it[Keys.DOH_PROVIDER] = provider.name }
    }

    override suspend fun setProxyConfig(config: ProxyConfig) {
        context.dataStore.edit {
            it[Keys.PROXY_MODE] = config.mode.name
            it[Keys.PROXY_HOST] = config.host.trim()
            it[Keys.PROXY_PORT] = config.port.coerceIn(1, 65535)
        }
    }

    override suspend fun setMaxConcurrency(value: Int) {
        context.dataStore.edit { it[Keys.MAX_CONCURRENCY] = value.coerceIn(2, 12) }
    }

    override suspend fun setTimeoutSeconds(value: Int) {
        context.dataStore.edit { it[Keys.TIMEOUT_SECONDS] = value.coerceIn(5, 30) }
    }

    override suspend fun setIncognitoMode(enabled: Boolean) {
        context.dataStore.edit { it[Keys.INCOGNITO_MODE] = enabled }
    }

    override suspend fun setAppendPublicTrackers(enabled: Boolean) {
        context.dataStore.edit { it[Keys.APPEND_PUBLIC_TRACKERS] = enabled }
    }

    override suspend fun setDefaultAction(action: DefaultResultAction) {
        context.dataStore.edit { it[Keys.DEFAULT_ACTION] = action.name }
    }

    override suspend fun setThemeMode(mode: ThemeMode) {
        context.dataStore.edit { it[Keys.THEME_MODE] = mode.name }
    }

    override suspend fun setColorStyle(style: ColorStyle) {
        context.dataStore.edit { it[Keys.COLOR_STYLE] = style.name }
    }

    override suspend fun setSeedColorArgb(argb: Long) {
        context.dataStore.edit { it[Keys.SEED_COLOR_ARGB] = argb or 0xFF000000L }
    }

    override suspend fun setPureBlack(enabled: Boolean) {
        context.dataStore.edit { it[Keys.PURE_BLACK] = enabled }
    }

    override suspend fun setLiquidGlassMode(mode: LiquidGlassMode) {
        context.dataStore.edit {
            it[Keys.LIQUID_GLASS_MODE] = mode.name
            it[Keys.LIQUID_GLASS] = mode != LiquidGlassMode.NONE
        }
    }

    override suspend fun setDynamicColor(enabled: Boolean) {
        context.dataStore.edit { it[Keys.DYNAMIC_COLOR] = enabled }
    }

    override suspend fun setProNodeMode(enabled: Boolean) {
        context.dataStore.edit { it[Keys.PRO_NODE_MODE] = enabled }
    }

    override suspend fun setSubscriptionUrl(url: String) {
        context.dataStore.edit { it[Keys.SUBSCRIPTION_URL] = url.trim() }
    }

    override suspend fun setAutoSyncSubscription(enabled: Boolean) {
        context.dataStore.edit { it[Keys.AUTO_SYNC_SUBSCRIPTION] = enabled }
    }

    override suspend fun recordSubscriptionSync(timestampMs: Long, summary: String) {
        context.dataStore.edit {
            it[Keys.LAST_SUBSCRIPTION_SYNC_AT] = timestampMs
            it[Keys.LAST_SUBSCRIPTION_SYNC_SUMMARY] = summary
        }
    }

    override suspend fun recordSubscriptionSyncFailure(summary: String) {
        context.dataStore.edit {
            it[Keys.LAST_SUBSCRIPTION_SYNC_SUMMARY] = summary
        }
    }

    override suspend fun markBuiltInPublicSourcesSeeded() {
        context.dataStore.edit { it[Keys.BUILT_IN_PUBLIC_SOURCES_SEEDED] = true }
    }

    override suspend fun setSavedFilterTerms(terms: List<SavedFilterTerm>) {
        context.dataStore.edit { it[Keys.SAVED_FILTER_TERMS] = SavedFilterTermCodec.encode(terms) }
    }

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
