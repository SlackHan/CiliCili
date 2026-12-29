package com.lanhan.cilicili.domain.subscription

import com.lanhan.cilicili.domain.port.RemoteTextFetcher
import com.lanhan.cilicili.domain.port.SettingsStore
import com.lanhan.cilicili.domain.port.SiteRuleStore
import kotlinx.coroutines.flow.first

/**
 * Coordinates first-launch rule seeding and automatic or manual remote rule subscription sync.
 */
class SubscriptionSyncUseCase(
    private val siteRuleStore: SiteRuleStore,
    private val settingsStore: SettingsStore,
    private val remoteTextFetcher: RemoteTextFetcher,
    private val nowMs: () -> Long = System::currentTimeMillis,
) {
    /**
     * Seeds default bundled rules on first launch, appends newly shipped public sources
     * once per install, and performs a background incremental sync when the interval elapsed.
     */
    suspend fun runStartupBootstrap() {
        siteRuleStore.ensureSeeded()
        val settings = settingsStore.settingsFlow.first()
        if (!settings.builtInPublicSourcesSeeded) {
            siteRuleStore.seedMissingPublicSources()
            settingsStore.markBuiltInPublicSourcesSeeded()
        }
        if (settings.autoSyncSubscription && settings.subscriptionUrl.isNotBlank()) {
            val intervalMs = settings.subscriptionSyncIntervalHours.coerceAtLeast(1) * 3_600_000L
            if (nowMs() - settings.lastSubscriptionSyncAt >= intervalMs) {
                syncFromCandidates(
                    primaryUrl = settings.subscriptionUrl,
                    replaceAll = false,
                    modeLabel = "自动同步",
                )
            }
        }
    }

    /**
     * Persists [url] as the active subscription endpoint and performs a manual sync.
     */
    suspend fun syncManual(url: String, replaceAll: Boolean): Result<SubscriptionSyncResult> {
        val cleanUrl = url.trim()
        if (cleanUrl.isEmpty()) {
            return Result.failure(IllegalArgumentException("订阅链接为空"))
        }
        settingsStore.setSubscriptionUrl(cleanUrl)
        return syncFromCandidates(
            primaryUrl = cleanUrl,
            replaceAll = replaceAll,
            modeLabel = "手动同步",
        )
    }

    private suspend fun syncFromCandidates(
        primaryUrl: String,
        replaceAll: Boolean,
        modeLabel: String,
    ): Result<SubscriptionSyncResult> {
        val urls = SubscriptionSources.candidateUrls(primaryUrl)
        val settings = settingsStore.settingsFlow.first()
        val fetched = remoteTextFetcher.fetchTextWithFallback(urls)
        return fetched.fold(
            onSuccess = { text ->
                runCatching {
                    siteRuleStore.syncFromSubscriptionJson(
                        rawJson = text,
                        replaceAll = replaceAll,
                        preserveApiSources = true,
                        deactivateMissingPublicSites = settings.syncDeactivateMissing && !replaceAll,
                    )
                }.onSuccess { result ->
                    settingsStore.recordSubscriptionSync(
                        timestampMs = nowMs(),
                        summary = result.summary(modeLabel),
                    )
                }.onFailure { err ->
                    settingsStore.recordSubscriptionSyncFailure(
                        "$modeLabel 解析失败: ${err.message ?: "格式错误"}",
                    )
                }
            },
            onFailure = { err ->
                settingsStore.recordSubscriptionSyncFailure(
                    "$modeLabel 拉取失败: ${err.message ?: "网络异常"}",
                )
                Result.failure(err)
            },
        )
    }
}
