package com.lanhan.cilicili.di

import android.app.Application
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import com.lanhan.cilicili.data.local.BookmarkRepository
import com.lanhan.cilicili.data.local.CiliDatabase
import com.lanhan.cilicili.data.local.SearchHistoryRepository
import com.lanhan.cilicili.data.local.SettingsRepository
import com.lanhan.cilicili.data.local.SiteRuleRepository
import com.lanhan.cilicili.data.network.HttpClientFactory
import com.lanhan.cilicili.data.network.NetworkClientConfig
import com.lanhan.cilicili.data.network.NetworkRequestConfig
import com.lanhan.cilicili.data.network.SiteHttpFetcher
import com.lanhan.cilicili.data.network.SiteSessionStore
import com.lanhan.cilicili.domain.diagnostics.DiagnosticsLog
import com.lanhan.cilicili.domain.model.AppSettings
import com.lanhan.cilicili.domain.parser.SiteParserRegistry
import com.lanhan.cilicili.domain.port.BookmarkStore
import com.lanhan.cilicili.domain.port.RemoteTextFetcher
import com.lanhan.cilicili.domain.port.SearchHistoryStore
import com.lanhan.cilicili.domain.port.SessionStore
import com.lanhan.cilicili.domain.port.SettingsStore
import com.lanhan.cilicili.domain.port.SiteFetcher
import com.lanhan.cilicili.domain.port.SiteRuleStore
import com.lanhan.cilicili.domain.search.SearchOrchestrator
import com.lanhan.cilicili.domain.search.SiteHealthChecker
import com.lanhan.cilicili.domain.subscription.SubscriptionSyncUseCase
import com.lanhan.cilicili.domain.tracker.PublicTrackerRefreshUseCase
import com.lanhan.cilicili.domain.update.AppUpdateChecker
import com.lanhan.cilicili.ui.search.SearchViewModel
import com.lanhan.cilicili.ui.settings.SettingsViewModel
import com.lanhan.cilicili.ui.sites.SitesViewModel
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import okhttp3.OkHttpClient

/**
 * Application-scoped dependency composition root binding concrete data/network
 * implementations to domain ports and constructing typed ViewModel factories.
 */
class AppContainer(application: Application) {
    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val database: CiliDatabase = CiliDatabase.build(application)

    val diagnosticsLog: DiagnosticsLog = DiagnosticsLog()
    val settingsStore: SettingsStore = SettingsRepository(application)
    val siteRuleStore: SiteRuleStore = SiteRuleRepository(
        application,
        database.siteRuleDao(),
        database.subscriptionTombstoneDao(),
        database,
    )
    val bookmarkStore: BookmarkStore = BookmarkRepository(database.bookmarkDao())
    val searchHistoryStore: SearchHistoryStore = SearchHistoryRepository(database.searchHistoryDao())
    val sessionStore: SessionStore = SiteSessionStore(application)

    private val clientInitialized = CompletableDeferred<Unit>()

    @Volatile
    private var latestSettings: AppSettings = AppSettings()

    @Volatile
    private var currentClient: OkHttpClient = HttpClientFactory.create()

    @Volatile
    private var lastConfig: NetworkClientConfig = NetworkClientConfig()

    private val httpFetcher = SiteHttpFetcher(
        clientProvider = {
            clientInitialized.await()
            currentClient
        },
        sessionStore = sessionStore,
        requestConfigProvider = {
            val s = latestSettings
            NetworkRequestConfig(
                customUserAgent = s.customUserAgent,
                acceptLanguage = s.acceptLanguage,
                maxResponseBytes = s.maxResponseSizeMb * 1024 * 1024,
                retryCount = s.retryCount,
                apiReadTimeoutMs = s.apiReadTimeoutSeconds * 1000L,
            )
        },
        diagnosticsLog = diagnosticsLog,
    )

    val parserRegistry: SiteParserRegistry = SiteParserRegistry.default()
    val siteFetcher: SiteFetcher = httpFetcher
    val remoteTextFetcher: RemoteTextFetcher = httpFetcher

    val searchOrchestrator: SearchOrchestrator = SearchOrchestrator(
        fetcher = siteFetcher,
        parserRegistry = parserRegistry,
        maxDetailCacheSizeProvider = { latestSettings.detailCacheSize },
    )
    val siteHealthChecker: SiteHealthChecker = SiteHealthChecker(
        fetcher = siteFetcher,
        ruleStore = siteRuleStore,
        parserRegistry = parserRegistry,
    )
    val appUpdateChecker: AppUpdateChecker = AppUpdateChecker(
        remoteTextFetcher = remoteTextFetcher,
    )
    val subscriptionSyncUseCase: SubscriptionSyncUseCase = SubscriptionSyncUseCase(
        siteRuleStore = siteRuleStore,
        settingsStore = settingsStore,
        remoteTextFetcher = remoteTextFetcher,
    )
    val publicTrackerRefreshUseCase: PublicTrackerRefreshUseCase = PublicTrackerRefreshUseCase(
        settingsStore = settingsStore,
        remoteTextFetcher = remoteTextFetcher,
    )

    @Volatile
    private var started = false

    fun start() {
        if (started) return
        synchronized(this) {
            if (started) return
            started = true
        }
        appScope.launch {
            subscriptionSyncUseCase.runStartupBootstrap()
        }
        appScope.launch {
            settingsStore.settingsFlow.collect { s ->
                latestSettings = s
            }
        }
        appScope.launch {
            settingsStore.settingsFlow
                .map { it.historyLimit }
                .distinctUntilChanged()
                .collect { limit -> searchHistoryStore.trimToLimit(limit) }
        }
        appScope.launch {
            settingsStore.settingsFlow
                .map {
                    NetworkClientConfig(
                        dohProvider = it.dohProvider,
                        customDohUrl = it.customDohUrl,
                        dohIncludeIpv6 = it.dohIncludeIpv6,
                        dohFallbackToSystem = it.dohFallbackToSystem,
                        timeoutSeconds = it.timeoutSeconds,
                        proxyConfig = it.proxyConfig,
                        bypassPrivateNetworks = it.bypassPrivateNetworks,
                        proxyBypassList = it.proxyBypassList,
                    )
                }
                .distinctUntilChanged()
                .collect { config ->
                    if (lastConfig != config) {
                        lastConfig = config
                        val previousClient = currentClient
                        currentClient = HttpClientFactory.create(config)
                        previousClient.connectionPool.evictAll()
                        diagnosticsLog.info(
                            "net",
                            "重建网络客户端: dns=${config.dohProvider.name}, proxy=${config.proxyConfig.mode.name}, timeout=${config.timeoutSeconds}s",
                        )
                    }
                    clientInitialized.complete(Unit)
                }
        }
    }

    fun searchViewModelFactory(): ViewModelProvider.Factory = object : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T = SearchViewModel(
            siteRuleStore = siteRuleStore,
            settingsStore = settingsStore,
            bookmarkStore = bookmarkStore,
            searchHistoryStore = searchHistoryStore,
            sessionStore = sessionStore,
            searchOrchestrator = searchOrchestrator,
        ) as T
    }

    fun sitesViewModelFactory(): ViewModelProvider.Factory = object : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T = SitesViewModel(
            siteRuleStore = siteRuleStore,
            settingsStore = settingsStore,
            sessionStore = sessionStore,
            searchOrchestrator = searchOrchestrator,
            siteHealthChecker = siteHealthChecker,
            subscriptionSyncUseCase = subscriptionSyncUseCase,
        ) as T
    }

    fun settingsViewModelFactory(): ViewModelProvider.Factory = object : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T = SettingsViewModel(
            settingsStore = settingsStore,
            sessionStore = sessionStore,
            searchHistoryStore = searchHistoryStore,
            updateChecker = appUpdateChecker,
            siteRuleStore = siteRuleStore,
            bookmarkStore = bookmarkStore,
            subscriptionSyncUseCase = subscriptionSyncUseCase,
            remoteTextFetcher = remoteTextFetcher,
            diagnosticsLog = diagnosticsLog,
            publicTrackerRefreshUseCase = publicTrackerRefreshUseCase,
        ) as T
    }
}
