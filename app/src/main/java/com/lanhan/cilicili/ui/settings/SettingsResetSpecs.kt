package com.lanhan.cilicili.ui.settings

import com.lanhan.cilicili.domain.model.AppSettings

/**
 * Single source of truth for per-page/per-section dirty tracking and scoped reset transforms.
 * Keeps top-bar Reset buttons, collapsed section badges, and actual resets strictly aligned.
 */
enum class SettingsResetScope(val label: String) {
    APPEARANCE_BASIC("外观基础设置"),
    APPEARANCE_ADVANCED("排版与触感设置"),
    APPEARANCE_ALL("外观设置"),
    DNS_BASIC("网络与 DNS 基础设置"),
    DNS_ADVANCED("网络进阶设置"),
    ENGINE_BASIC("检索基础设置"),
    ENGINE_ADVANCED("检索进阶设置"),
    SUBSCRIPTION_BASIC("订阅基础设置"),
    SUBSCRIPTION_ADVANCED("订阅进阶设置"),
    SUBSCRIPTION_ALL("订阅设置"),
    PRIVACY_BASIC("隐私基础设置"),
    PRIVACY_ADVANCED("进阶隐私设置"),
    PRIVACY_ALL("隐私设置"),
    DIAGNOSTICS("诊断与更新设置"),
}

object SettingsResetSpecs {
    private val defaults = AppSettings()

    fun modifiedCount(s: AppSettings, scope: SettingsResetScope): Int = when (scope) {
        SettingsResetScope.APPEARANCE_BASIC -> countDiff(
            s.themeMode != defaults.themeMode,
            s.colorStyle != defaults.colorStyle,
            s.seedColorArgb != defaults.seedColorArgb,
            s.pureBlack != defaults.pureBlack,
            s.liquidGlass != defaults.liquidGlass,
            s.dynamicColor != defaults.dynamicColor,
        )
        SettingsResetScope.APPEARANCE_ADVANCED -> countDiff(
            s.fontScalePercent != defaults.fontScalePercent,
            s.hapticFeedback != defaults.hapticFeedback,
            s.resultTitleMaxLines != defaults.resultTitleMaxLines,
            s.showResultDateAlways != defaults.showResultDateAlways,
            s.showResultInfoHash != defaults.showResultInfoHash,
        )
        SettingsResetScope.APPEARANCE_ALL ->
            modifiedCount(s, SettingsResetScope.APPEARANCE_BASIC) +
                modifiedCount(s, SettingsResetScope.APPEARANCE_ADVANCED)

        SettingsResetScope.DNS_BASIC -> countDiff(
            s.dohProvider != defaults.dohProvider,
            s.customDohUrl != defaults.customDohUrl,
            s.proxyConfig != defaults.proxyConfig,
        )
        SettingsResetScope.DNS_ADVANCED -> countDiff(
            s.dohIncludeIpv6 != defaults.dohIncludeIpv6,
            s.dohFallbackToSystem != defaults.dohFallbackToSystem,
            s.bypassPrivateNetworks != defaults.bypassPrivateNetworks,
            s.proxyBypassList != defaults.proxyBypassList,
            s.customUserAgent != defaults.customUserAgent,
            s.acceptLanguage != defaults.acceptLanguage,
            s.maxResponseSizeMb != defaults.maxResponseSizeMb,
            s.retryCount != defaults.retryCount,
        )

        SettingsResetScope.ENGINE_BASIC -> countDiff(
            s.defaultSortOption != defaults.defaultSortOption,
            s.defaultSortAscending != defaults.defaultSortAscending,
            s.defaultAction != defaults.defaultAction,
            s.downloaderPackage != defaults.downloaderPackage,
            s.appendPublicTrackers != defaults.appendPublicTrackers,
        )
        SettingsResetScope.ENGINE_ADVANCED -> countDiff(
            s.maxConcurrency != defaults.maxConcurrency,
            s.timeoutSeconds != defaults.timeoutSeconds,
            s.apiReadTimeoutSeconds != defaults.apiReadTimeoutSeconds,
            s.detailCacheSize != defaults.detailCacheSize,
            s.revealWindowMs != defaults.revealWindowMs,
            s.strictRelevanceFilter != defaults.strictRelevanceFilter,
            s.customTrackers != defaults.customTrackers,
            s.includeDisplayNameInMagnet != defaults.includeDisplayNameInMagnet,
            s.defaultProbeKeyword != defaults.defaultProbeKeyword,
            s.passiveHealthTracking != defaults.passiveHealthTracking,
            s.passiveFailureThreshold != defaults.passiveFailureThreshold,
        )

        SettingsResetScope.SUBSCRIPTION_BASIC -> countDiff(
            s.subscriptionUrl != defaults.subscriptionUrl,
            s.autoSyncSubscription != defaults.autoSyncSubscription,
            s.subscriptionSyncIntervalHours != defaults.subscriptionSyncIntervalHours,
        )
        SettingsResetScope.SUBSCRIPTION_ADVANCED -> countDiff(
            s.syncDeactivateMissing != defaults.syncDeactivateMissing,
        )
        SettingsResetScope.SUBSCRIPTION_ALL ->
            modifiedCount(s, SettingsResetScope.SUBSCRIPTION_BASIC) +
                modifiedCount(s, SettingsResetScope.SUBSCRIPTION_ADVANCED)

        SettingsResetScope.PRIVACY_BASIC -> countDiff(
            s.incognitoMode != defaults.incognitoMode,
            s.historyEnabled != defaults.historyEnabled,
            s.historyLimit != defaults.historyLimit,
            s.nsfwSafeMode != defaults.nsfwSafeMode,
        )
        SettingsResetScope.PRIVACY_ADVANCED -> countDiff(
            s.secureScreen != defaults.secureScreen,
            s.autoSecureInIncognito != defaults.autoSecureInIncognito,
        )
        SettingsResetScope.PRIVACY_ALL ->
            modifiedCount(s, SettingsResetScope.PRIVACY_BASIC) +
                modifiedCount(s, SettingsResetScope.PRIVACY_ADVANCED)

        SettingsResetScope.DIAGNOSTICS -> countDiff(
            s.includePreReleaseUpdates != defaults.includePreReleaseUpdates,
        )
    }

    fun reset(s: AppSettings, scope: SettingsResetScope): AppSettings = when (scope) {
        SettingsResetScope.APPEARANCE_BASIC -> s.copy(
            themeMode = defaults.themeMode,
            colorStyle = defaults.colorStyle,
            seedColorArgb = defaults.seedColorArgb,
            pureBlack = defaults.pureBlack,
            liquidGlass = defaults.liquidGlass,
            dynamicColor = defaults.dynamicColor,
        )
        SettingsResetScope.APPEARANCE_ADVANCED -> s.copy(
            fontScalePercent = defaults.fontScalePercent,
            hapticFeedback = defaults.hapticFeedback,
            resultTitleMaxLines = defaults.resultTitleMaxLines,
            showResultDateAlways = defaults.showResultDateAlways,
            showResultInfoHash = defaults.showResultInfoHash,
        )
        SettingsResetScope.APPEARANCE_ALL -> reset(
            reset(s, SettingsResetScope.APPEARANCE_BASIC),
            SettingsResetScope.APPEARANCE_ADVANCED,
        )

        SettingsResetScope.DNS_BASIC -> s.copy(
            dohProvider = defaults.dohProvider,
            customDohUrl = defaults.customDohUrl,
            proxyConfig = defaults.proxyConfig,
        )
        SettingsResetScope.DNS_ADVANCED -> s.copy(
            dohIncludeIpv6 = defaults.dohIncludeIpv6,
            dohFallbackToSystem = defaults.dohFallbackToSystem,
            bypassPrivateNetworks = defaults.bypassPrivateNetworks,
            proxyBypassList = defaults.proxyBypassList,
            customUserAgent = defaults.customUserAgent,
            acceptLanguage = defaults.acceptLanguage,
            maxResponseSizeMb = defaults.maxResponseSizeMb,
            retryCount = defaults.retryCount,
        )

        SettingsResetScope.ENGINE_BASIC -> s.copy(
            defaultSortOption = defaults.defaultSortOption,
            defaultSortAscending = defaults.defaultSortAscending,
            defaultAction = defaults.defaultAction,
            downloaderPackage = defaults.downloaderPackage,
            appendPublicTrackers = defaults.appendPublicTrackers,
        )
        SettingsResetScope.ENGINE_ADVANCED -> s.copy(
            maxConcurrency = defaults.maxConcurrency,
            timeoutSeconds = defaults.timeoutSeconds,
            apiReadTimeoutSeconds = defaults.apiReadTimeoutSeconds,
            detailCacheSize = defaults.detailCacheSize,
            revealWindowMs = defaults.revealWindowMs,
            strictRelevanceFilter = defaults.strictRelevanceFilter,
            customTrackers = defaults.customTrackers,
            includeDisplayNameInMagnet = defaults.includeDisplayNameInMagnet,
            defaultProbeKeyword = defaults.defaultProbeKeyword,
            passiveHealthTracking = defaults.passiveHealthTracking,
            passiveFailureThreshold = defaults.passiveFailureThreshold,
        )

        SettingsResetScope.SUBSCRIPTION_BASIC -> s.copy(
            subscriptionUrl = defaults.subscriptionUrl,
            autoSyncSubscription = defaults.autoSyncSubscription,
            subscriptionSyncIntervalHours = defaults.subscriptionSyncIntervalHours,
        )
        SettingsResetScope.SUBSCRIPTION_ADVANCED -> s.copy(
            syncDeactivateMissing = defaults.syncDeactivateMissing,
        )
        SettingsResetScope.SUBSCRIPTION_ALL -> reset(
            reset(s, SettingsResetScope.SUBSCRIPTION_BASIC),
            SettingsResetScope.SUBSCRIPTION_ADVANCED,
        )

        SettingsResetScope.PRIVACY_BASIC -> s.copy(
            incognitoMode = defaults.incognitoMode,
            historyEnabled = defaults.historyEnabled,
            historyLimit = defaults.historyLimit,
            nsfwSafeMode = defaults.nsfwSafeMode,
        )
        SettingsResetScope.PRIVACY_ADVANCED -> s.copy(
            secureScreen = defaults.secureScreen,
            autoSecureInIncognito = defaults.autoSecureInIncognito,
        )
        SettingsResetScope.PRIVACY_ALL -> reset(
            reset(s, SettingsResetScope.PRIVACY_BASIC),
            SettingsResetScope.PRIVACY_ADVANCED,
        )

        SettingsResetScope.DIAGNOSTICS -> s.copy(
            includePreReleaseUpdates = defaults.includePreReleaseUpdates,
        )
    }

    private fun countDiff(vararg flags: Boolean): Int = flags.count { it }
}
