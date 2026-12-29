package com.lanhan.cilicili.domain.port

import com.lanhan.cilicili.domain.model.AppSettings
import com.lanhan.cilicili.domain.model.Bookmark
import com.lanhan.cilicili.domain.model.ColorStyle
import com.lanhan.cilicili.domain.model.DefaultResultAction
import com.lanhan.cilicili.domain.model.DohProvider
import com.lanhan.cilicili.domain.model.ProxyConfig
import com.lanhan.cilicili.domain.model.SavedFilterTerm
import com.lanhan.cilicili.domain.model.SiteHealthStatus
import com.lanhan.cilicili.domain.model.SiteRule
import com.lanhan.cilicili.domain.model.ThemeMode
import com.lanhan.cilicili.domain.subscription.SubscriptionSyncResult
import kotlinx.coroutines.flow.Flow

interface SiteRuleStore {
    val allRulesFlow: Flow<List<SiteRule>>
    val enabledRulesFlow: Flow<List<SiteRule>>

    suspend fun ensureSeeded()
    suspend fun seedMissingPublicSources(): Int
    suspend fun resetToDefaults(preserveApiSources: Boolean = true): Int
    suspend fun importFromJson(
        rawJson: String,
        replaceAll: Boolean = false,
        preserveApiSources: Boolean = true,
        deactivateMissingPublicSites: Boolean = false,
    ): Int
    suspend fun syncFromSubscriptionJson(
        rawJson: String,
        replaceAll: Boolean = false,
        preserveApiSources: Boolean = true,
        deactivateMissingPublicSites: Boolean = false,
    ): SubscriptionSyncResult
    suspend fun exportToJson(includeSelfHostedApi: Boolean = false): String
    suspend fun setEnabled(id: Long, enabled: Boolean)
    suspend fun upsertRule(rule: SiteRule)
    suspend fun deleteRule(id: Long)
    suspend fun nextCustomRuleId(): Long
    suspend fun nextSortOrder(): Int
    suspend fun updateHealth(
        id: Long,
        status: SiteHealthStatus,
        latencyMs: Long?,
        errorMessage: String?,
    )
    suspend fun enableOnlyHealthy()
    suspend fun disableUnavailable()
    suspend fun enableAll()
}

interface SettingsStore {
    val settingsFlow: Flow<AppSettings>

    suspend fun setDohProvider(provider: DohProvider)
    suspend fun setProxyConfig(config: ProxyConfig)
    suspend fun setMaxConcurrency(value: Int)
    suspend fun setTimeoutSeconds(value: Int)
    suspend fun setIncognitoMode(enabled: Boolean)
    suspend fun setAppendPublicTrackers(enabled: Boolean)
    suspend fun setDefaultAction(action: DefaultResultAction)
    suspend fun setThemeMode(mode: ThemeMode)
    suspend fun setColorStyle(style: ColorStyle)
    suspend fun setSeedColorArgb(argb: Long)
    suspend fun setPureBlack(enabled: Boolean)
    suspend fun setLiquidGlass(enabled: Boolean)
    suspend fun setDynamicColor(enabled: Boolean)
    suspend fun setProNodeMode(enabled: Boolean)
    suspend fun setSubscriptionUrl(url: String)
    suspend fun setAutoSyncSubscription(enabled: Boolean)
    suspend fun recordSubscriptionSync(timestampMs: Long, summary: String)
    suspend fun recordSubscriptionSyncFailure(summary: String)
    suspend fun recordTrackerListRefresh(timestampMs: Long, trackersRaw: String, summary: String)
    suspend fun recordTrackerListRefreshFailure(summary: String)
    suspend fun markBuiltInPublicSourcesSeeded()
    suspend fun setSavedFilterTerms(terms: List<SavedFilterTerm>)
    suspend fun updateSettings(transform: (AppSettings) -> AppSettings)
}

interface BookmarkStore {
    val bookmarksFlow: Flow<List<Bookmark>>

    suspend fun upsert(bookmark: Bookmark)
    suspend fun upsertAll(bookmarks: List<Bookmark>) {
        bookmarks.forEach { upsert(it) }
    }
    suspend fun updateResolvedMagnet(dedupKey: String, magnetUri: String, infoHash: String?)
    suspend fun deleteByKey(dedupKey: String)
    suspend fun clearAll()
}

interface SearchHistoryStore {
    val recentKeywordsFlow: Flow<List<String>>

    suspend fun record(keyword: String, searchedAt: Long = System.currentTimeMillis())
    suspend fun delete(keyword: String)
    suspend fun trimToLimit(limit: Int) {}
    suspend fun clearAll()
}
