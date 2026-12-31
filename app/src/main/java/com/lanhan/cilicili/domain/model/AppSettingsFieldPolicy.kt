package com.lanhan.cilicili.domain.model

/**
 * Explicit classification of every [AppSettings] and nested [ProxyConfig] property for backup
 * redaction. Reflection tests fail CI when a new property is added without updating these sets.
 */
object AppSettingsFieldPolicy {
    enum class BackupClass {
        SAFE_TO_EXPORT,
        REDACT_SECRET,
        RUNTIME_ONLY,
    }

    val backupClass: Map<String, BackupClass> = mapOf(
        "dohProvider" to BackupClass.SAFE_TO_EXPORT,
        "customDohUrl" to BackupClass.SAFE_TO_EXPORT,
        "dohIncludeIpv6" to BackupClass.SAFE_TO_EXPORT,
        "dohFallbackToSystem" to BackupClass.SAFE_TO_EXPORT,
        "proxyConfig" to BackupClass.SAFE_TO_EXPORT,
        "bypassPrivateNetworks" to BackupClass.SAFE_TO_EXPORT,
        "proxyBypassList" to BackupClass.SAFE_TO_EXPORT,
        "customUserAgent" to BackupClass.SAFE_TO_EXPORT,
        "acceptLanguage" to BackupClass.SAFE_TO_EXPORT,
        "maxResponseSizeMb" to BackupClass.SAFE_TO_EXPORT,
        "retryCount" to BackupClass.SAFE_TO_EXPORT,
        "maxConcurrency" to BackupClass.SAFE_TO_EXPORT,
        "timeoutSeconds" to BackupClass.SAFE_TO_EXPORT,
        "apiReadTimeoutSeconds" to BackupClass.SAFE_TO_EXPORT,
        "detailCacheSize" to BackupClass.SAFE_TO_EXPORT,
        "defaultSortOption" to BackupClass.SAFE_TO_EXPORT,
        "defaultSortAscending" to BackupClass.SAFE_TO_EXPORT,
        "revealWindowMs" to BackupClass.SAFE_TO_EXPORT,
        "strictRelevanceFilter" to BackupClass.SAFE_TO_EXPORT,
        "defaultAction" to BackupClass.SAFE_TO_EXPORT,
        "downloaderPackage" to BackupClass.SAFE_TO_EXPORT,
        "appendPublicTrackers" to BackupClass.SAFE_TO_EXPORT,
        "customTrackers" to BackupClass.SAFE_TO_EXPORT,
        "includeDisplayNameInMagnet" to BackupClass.SAFE_TO_EXPORT,
        "trackerListUrl" to BackupClass.SAFE_TO_EXPORT,
        "remotePublicTrackers" to BackupClass.RUNTIME_ONLY,
        "lastTrackerListRefreshAt" to BackupClass.RUNTIME_ONLY,
        "lastTrackerListRefreshSummary" to BackupClass.RUNTIME_ONLY,
        "defaultProbeKeyword" to BackupClass.SAFE_TO_EXPORT,
        "passiveHealthTracking" to BackupClass.SAFE_TO_EXPORT,
        "passiveFailureThreshold" to BackupClass.SAFE_TO_EXPORT,
        "themeMode" to BackupClass.SAFE_TO_EXPORT,
        "colorStyle" to BackupClass.SAFE_TO_EXPORT,
        "seedColorArgb" to BackupClass.SAFE_TO_EXPORT,
        "pureBlack" to BackupClass.SAFE_TO_EXPORT,
        "liquidGlass" to BackupClass.SAFE_TO_EXPORT,
        "dynamicColor" to BackupClass.SAFE_TO_EXPORT,
        "fontScalePercent" to BackupClass.SAFE_TO_EXPORT,
        "hapticFeedback" to BackupClass.SAFE_TO_EXPORT,
        "resultTitleMaxLines" to BackupClass.SAFE_TO_EXPORT,
        "showResultDateAlways" to BackupClass.SAFE_TO_EXPORT,
        "showResultInfoHash" to BackupClass.SAFE_TO_EXPORT,
        "proNodeMode" to BackupClass.SAFE_TO_EXPORT,
        "subscriptionUrl" to BackupClass.SAFE_TO_EXPORT,
        "autoSyncSubscription" to BackupClass.SAFE_TO_EXPORT,
        "subscriptionSyncIntervalHours" to BackupClass.SAFE_TO_EXPORT,
        "syncDeactivateMissing" to BackupClass.SAFE_TO_EXPORT,
        "lastSubscriptionSyncAt" to BackupClass.RUNTIME_ONLY,
        "lastSubscriptionSyncSummary" to BackupClass.RUNTIME_ONLY,
        "builtInPublicSourcesSeeded" to BackupClass.RUNTIME_ONLY,
        "incognitoMode" to BackupClass.SAFE_TO_EXPORT,
        "secureScreen" to BackupClass.SAFE_TO_EXPORT,
        "autoSecureInIncognito" to BackupClass.SAFE_TO_EXPORT,
        "historyEnabled" to BackupClass.SAFE_TO_EXPORT,
        "historyLimit" to BackupClass.SAFE_TO_EXPORT,
        "nsfwSafeMode" to BackupClass.SAFE_TO_EXPORT,
        "includePreReleaseUpdates" to BackupClass.SAFE_TO_EXPORT,
        "savedFilterTerms" to BackupClass.SAFE_TO_EXPORT,
    )

    val proxyBackupClass: Map<String, BackupClass> = mapOf(
        "mode" to BackupClass.SAFE_TO_EXPORT,
        "host" to BackupClass.SAFE_TO_EXPORT,
        "port" to BackupClass.SAFE_TO_EXPORT,
        "username" to BackupClass.REDACT_SECRET,
        "password" to BackupClass.REDACT_SECRET,
    )
}
