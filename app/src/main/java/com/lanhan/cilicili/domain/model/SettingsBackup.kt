package com.lanhan.cilicili.domain.model

import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

@Serializable
data class SettingsBackupPayload(
    val backupVersion: Int = CURRENT_VERSION,
    val exportedAt: Long = 0L,
    val includesSecrets: Boolean = false,
    val settings: AppSettingsBackupDto = AppSettingsBackupDto(),
) {
    companion object {
        const val CURRENT_VERSION = 1
    }
}

@Serializable
data class AppSettingsBackupDto(
    val dohProvider: String = DohProvider.SYSTEM.name,
    val customDohUrl: String = "",
    val dohIncludeIpv6: Boolean = false,
    val dohFallbackToSystem: Boolean = true,
    val proxyMode: String = ProxyMode.DIRECT.name,
    val proxyHost: String = "",
    val proxyPort: Int = ProxyConfig.DEFAULT_PORT,
    val proxyUsername: String = "",
    val proxyPassword: String = "",
    val bypassPrivateNetworks: Boolean = true,
    val proxyBypassList: String = "",
    val customUserAgent: String = "",
    val acceptLanguage: String = AppSettings.DEFAULT_ACCEPT_LANGUAGE,
    val maxResponseSizeMb: Int = AppSettings.DEFAULT_MAX_RESPONSE_MB,
    val retryCount: Int = 0,
    val maxConcurrency: Int = AppSettings.DEFAULT_MAX_CONCURRENCY,
    val timeoutSeconds: Int = AppSettings.DEFAULT_TIMEOUT_SECONDS,
    val apiReadTimeoutSeconds: Int = AppSettings.DEFAULT_API_READ_TIMEOUT_SECONDS,
    val detailCacheSize: Int = AppSettings.DEFAULT_DETAIL_CACHE_SIZE,
    val defaultSortOption: String = SortOption.RELEVANCE.name,
    val defaultSortAscending: Boolean = false,
    val revealWindowMs: Int = AppSettings.DEFAULT_REVEAL_WINDOW_MS,
    val strictRelevanceFilter: Boolean = true,
    val defaultAction: String = DefaultResultAction.ASK.name,
    val downloaderPackage: String = "",
    val appendPublicTrackers: Boolean = true,
    val customTrackers: String = "",
    val includeDisplayNameInMagnet: Boolean = true,
    val trackerListUrl: String = "",
    val defaultProbeKeyword: String = AppSettings.DEFAULT_PROBE_KEYWORD,
    val passiveHealthTracking: Boolean = true,
    val passiveFailureThreshold: Int = AppSettings.DEFAULT_PASSIVE_FAILURE_THRESHOLD,
    val themeMode: String = ThemeMode.SYSTEM.name,
    val colorStyle: String = ColorStyle.VIVID.name,
    val seedColorArgb: Long = AppSettings.DEFAULT_SEED_COLOR_ARGB,
    val pureBlack: Boolean = false,
    val liquidGlass: Boolean = true,
    val dynamicColor: Boolean = false,
    val fontScalePercent: Int = AppSettings.DEFAULT_FONT_SCALE_PERCENT,
    val hapticFeedback: Boolean = true,
    val resultTitleMaxLines: Int = AppSettings.DEFAULT_RESULT_TITLE_MAX_LINES,
    val showResultDateAlways: Boolean = false,
    val showResultInfoHash: Boolean = false,
    val proNodeMode: Boolean = false,
    val subscriptionUrl: String = "",
    val autoSyncSubscription: Boolean = true,
    val subscriptionSyncIntervalHours: Int = AppSettings.DEFAULT_SYNC_INTERVAL_HOURS,
    val syncDeactivateMissing: Boolean = true,
    val incognitoMode: Boolean = false,
    val secureScreen: Boolean = false,
    val autoSecureInIncognito: Boolean = false,
    val historyEnabled: Boolean = true,
    val historyLimit: Int = AppSettings.DEFAULT_HISTORY_LIMIT,
    val nsfwSafeMode: Boolean = false,
    val includePreReleaseUpdates: Boolean = false,
    val savedFilterTerms: List<SavedFilterTerm> = emptyList(),
)

@Serializable
data class BookmarkExportDto(
    val title: String,
    val magnetUri: String? = null,
    val infoHash: String? = null,
    val sizeText: String = "",
    val sizeBytes: Long = -1L,
    val dateText: String = "",
    val seeders: Int? = null,
    val primarySiteName: String = "",
    val sourceNames: List<String> = emptyList(),
    val addedAt: Long = 0L,
    val dedupKey: String = "",
    val primarySiteId: Long = 0L,
    val detailUrl: String? = null,
)

/**
 * Pure serializer for portable versioned settings & bookmark backups.
 * Redacts proxy credentials by default unless [includeSecrets] is explicitly requested.
 */
object SettingsBackupCodec {
    private val json = Json {
        ignoreUnknownKeys = true
        prettyPrint = true
        encodeDefaults = true
    }

    fun encode(
        settings: AppSettings,
        includeSecrets: Boolean = false,
        exportedAt: Long = System.currentTimeMillis(),
    ): String {
        val dto = AppSettingsBackupDto(
            dohProvider = settings.dohProvider.name,
            customDohUrl = settings.customDohUrl,
            dohIncludeIpv6 = settings.dohIncludeIpv6,
            dohFallbackToSystem = settings.dohFallbackToSystem,
            proxyMode = settings.proxyConfig.mode.name,
            proxyHost = settings.proxyConfig.host,
            proxyPort = settings.proxyConfig.port,
            proxyUsername = if (includeSecrets) settings.proxyConfig.username else "",
            proxyPassword = if (includeSecrets) settings.proxyConfig.password else "",
            bypassPrivateNetworks = settings.bypassPrivateNetworks,
            proxyBypassList = settings.proxyBypassList,
            customUserAgent = settings.customUserAgent,
            acceptLanguage = settings.acceptLanguage,
            maxResponseSizeMb = settings.maxResponseSizeMb,
            retryCount = settings.retryCount,
            maxConcurrency = settings.maxConcurrency,
            timeoutSeconds = settings.timeoutSeconds,
            apiReadTimeoutSeconds = settings.apiReadTimeoutSeconds,
            detailCacheSize = settings.detailCacheSize,
            defaultSortOption = settings.defaultSortOption.name,
            defaultSortAscending = settings.defaultSortAscending,
            revealWindowMs = settings.revealWindowMs,
            strictRelevanceFilter = settings.strictRelevanceFilter,
            defaultAction = settings.defaultAction.name,
            downloaderPackage = settings.downloaderPackage,
            appendPublicTrackers = settings.appendPublicTrackers,
            customTrackers = settings.customTrackers,
            includeDisplayNameInMagnet = settings.includeDisplayNameInMagnet,
            trackerListUrl = settings.trackerListUrl,
            defaultProbeKeyword = settings.defaultProbeKeyword,
            passiveHealthTracking = settings.passiveHealthTracking,
            passiveFailureThreshold = settings.passiveFailureThreshold,
            themeMode = settings.themeMode.name,
            colorStyle = settings.colorStyle.name,
            seedColorArgb = settings.seedColorArgb,
            pureBlack = settings.pureBlack,
            liquidGlass = settings.liquidGlass,
            dynamicColor = settings.dynamicColor,
            fontScalePercent = settings.fontScalePercent,
            hapticFeedback = settings.hapticFeedback,
            resultTitleMaxLines = settings.resultTitleMaxLines,
            showResultDateAlways = settings.showResultDateAlways,
            showResultInfoHash = settings.showResultInfoHash,
            proNodeMode = settings.proNodeMode,
            subscriptionUrl = settings.subscriptionUrl,
            autoSyncSubscription = settings.autoSyncSubscription,
            subscriptionSyncIntervalHours = settings.subscriptionSyncIntervalHours,
            syncDeactivateMissing = settings.syncDeactivateMissing,
            incognitoMode = settings.incognitoMode,
            secureScreen = settings.secureScreen,
            autoSecureInIncognito = settings.autoSecureInIncognito,
            historyEnabled = settings.historyEnabled,
            historyLimit = settings.historyLimit,
            nsfwSafeMode = settings.nsfwSafeMode,
            includePreReleaseUpdates = settings.includePreReleaseUpdates,
            savedFilterTerms = settings.savedFilterTerms,
        )
        return json.encodeToString(
            SettingsBackupPayload(
                backupVersion = SettingsBackupPayload.CURRENT_VERSION,
                exportedAt = exportedAt,
                includesSecrets = includeSecrets,
                settings = dto,
            ),
        )
    }

    fun decodeToSettings(
        rawJson: String,
        current: AppSettings = AppSettings(),
    ): Result<AppSettings> = runCatching {
        val payload = json.decodeFromString<SettingsBackupPayload>(rawJson.trim())
        require(payload.backupVersion in 1..SettingsBackupPayload.CURRENT_VERSION) {
            "不支持的备份版本: ${payload.backupVersion}"
        }
        val dto = payload.settings
        val parsedProxyMode = parseEnum(dto.proxyMode, ProxyMode.DIRECT)
        val mergedProxy = ProxyConfig(
            mode = parsedProxyMode,
            host = dto.proxyHost,
            port = dto.proxyPort,
            username = if (payload.includesSecrets) dto.proxyUsername else current.proxyConfig.username.takeIf { dto.proxyHost == current.proxyConfig.host }.orEmpty(),
            password = if (payload.includesSecrets) dto.proxyPassword else current.proxyConfig.password.takeIf { dto.proxyHost == current.proxyConfig.host }.orEmpty(),
        )
        current.copy(
            dohProvider = parseEnum(dto.dohProvider, DohProvider.SYSTEM),
            customDohUrl = dto.customDohUrl,
            dohIncludeIpv6 = dto.dohIncludeIpv6,
            dohFallbackToSystem = dto.dohFallbackToSystem,
            proxyConfig = mergedProxy,
            bypassPrivateNetworks = dto.bypassPrivateNetworks,
            proxyBypassList = dto.proxyBypassList,
            customUserAgent = dto.customUserAgent,
            acceptLanguage = dto.acceptLanguage.ifBlank { AppSettings.DEFAULT_ACCEPT_LANGUAGE },
            maxResponseSizeMb = dto.maxResponseSizeMb,
            retryCount = dto.retryCount,
            maxConcurrency = dto.maxConcurrency,
            timeoutSeconds = dto.timeoutSeconds,
            apiReadTimeoutSeconds = dto.apiReadTimeoutSeconds,
            detailCacheSize = dto.detailCacheSize,
            defaultSortOption = parseEnum(dto.defaultSortOption, SortOption.RELEVANCE),
            defaultSortAscending = dto.defaultSortAscending,
            revealWindowMs = dto.revealWindowMs,
            strictRelevanceFilter = dto.strictRelevanceFilter,
            defaultAction = parseEnum(dto.defaultAction, DefaultResultAction.ASK),
            downloaderPackage = dto.downloaderPackage,
            appendPublicTrackers = dto.appendPublicTrackers,
            customTrackers = dto.customTrackers,
            includeDisplayNameInMagnet = dto.includeDisplayNameInMagnet,
            trackerListUrl = dto.trackerListUrl.ifBlank { current.trackerListUrl },
            defaultProbeKeyword = dto.defaultProbeKeyword.ifBlank { AppSettings.DEFAULT_PROBE_KEYWORD },
            passiveHealthTracking = dto.passiveHealthTracking,
            passiveFailureThreshold = dto.passiveFailureThreshold,
            themeMode = parseEnum(dto.themeMode, ThemeMode.SYSTEM),
            colorStyle = parseEnum(dto.colorStyle, ColorStyle.VIVID),
            seedColorArgb = dto.seedColorArgb,
            pureBlack = dto.pureBlack,
            liquidGlass = dto.liquidGlass,
            dynamicColor = dto.dynamicColor,
            fontScalePercent = dto.fontScalePercent,
            hapticFeedback = dto.hapticFeedback,
            resultTitleMaxLines = dto.resultTitleMaxLines,
            showResultDateAlways = dto.showResultDateAlways,
            showResultInfoHash = dto.showResultInfoHash,
            proNodeMode = dto.proNodeMode,
            subscriptionUrl = dto.subscriptionUrl.ifBlank { current.subscriptionUrl },
            autoSyncSubscription = dto.autoSyncSubscription,
            subscriptionSyncIntervalHours = dto.subscriptionSyncIntervalHours,
            syncDeactivateMissing = dto.syncDeactivateMissing,
            incognitoMode = dto.incognitoMode,
            secureScreen = dto.secureScreen,
            autoSecureInIncognito = dto.autoSecureInIncognito,
            historyEnabled = dto.historyEnabled,
            historyLimit = dto.historyLimit,
            nsfwSafeMode = dto.nsfwSafeMode,
            includePreReleaseUpdates = dto.includePreReleaseUpdates,
            savedFilterTerms = dto.savedFilterTerms.filter { it.term.isNotBlank() },
        ).clamped()
    }

    fun encodeBookmarksJson(bookmarks: List<Bookmark>): String {
        val dtos = bookmarks.map {
            BookmarkExportDto(
                title = it.title,
                magnetUri = it.magnetUri,
                infoHash = it.infoHash,
                sizeText = it.sizeText,
                sizeBytes = it.sizeBytes,
                dateText = it.dateText,
                seeders = it.seeders,
                primarySiteName = it.primarySiteName,
                sourceNames = it.sourceNames,
                addedAt = it.addedAt,
                dedupKey = it.dedupKey,
                primarySiteId = it.primarySiteId,
                detailUrl = it.detailUrl,
            )
        }
        return json.encodeToString(dtos)
    }

    fun formatBookmarksAsMagnetText(
        bookmarks: List<Bookmark>,
        formatMagnet: (String) -> String = { it },
    ): String =
        bookmarks.mapNotNull { it.magnetUri?.takeIf(String::isNotBlank) }
            .map(formatMagnet)
            .distinct()
            .joinToString("\n")

    fun decodeBookmarksJson(rawJson: String): Result<List<Bookmark>> = runCatching {
        val dtos = json.decodeFromString<List<BookmarkExportDto>>(rawJson.trim())
        dtos.map { dto ->
            val hash = dto.infoHash?.trim()?.lowercase()?.takeIf { it.isNotBlank() }
            val key = dto.dedupKey.ifBlank {
                hash ?: "title:${dto.title.trim().lowercase()}"
            }
            Bookmark(
                dedupKey = key,
                title = dto.title,
                magnetUri = dto.magnetUri,
                infoHash = hash,
                sizeText = dto.sizeText,
                sizeBytes = dto.sizeBytes,
                dateText = dto.dateText,
                seeders = dto.seeders,
                primarySiteId = dto.primarySiteId,
                primarySiteName = dto.primarySiteName,
                detailUrl = dto.detailUrl,
                sourceNames = dto.sourceNames,
                addedAt = dto.addedAt.takeIf { it > 0L } ?: System.currentTimeMillis(),
            )
        }
    }

    private inline fun <reified T : Enum<T>> parseEnum(raw: String, fallback: T): T =
        runCatching { enumValueOf<T>(raw.trim()) }.getOrDefault(fallback)
}
