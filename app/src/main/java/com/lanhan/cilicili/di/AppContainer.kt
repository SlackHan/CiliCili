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
import com.lanhan.cilicili.data.network.SiteHttpFetcher
import com.lanhan.cilicili.data.network.SiteSessionStore
import com.lanhan.cilicili.domain.model.DohProvider
import com.lanhan.cilicili.domain.model.ProxyConfig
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

    val settingsStore: SettingsStore = SettingsRepository(application)
    val siteRuleStore: SiteRuleStore = SiteRuleRepository(application, database.siteRuleDao())
    val bookmarkStore: BookmarkStore = BookmarkRepository(database.bookmarkDao())
    val searchHistoryStore: SearchHistoryStore = SearchHistoryRepository(database.searchHistoryDao())
    val sessionStore: SessionStore = SiteSessionStore(application)

    private val clientInitialized = CompletableDeferred<Unit>()

    @Volatile
    private var currentClient: OkHttpClient = HttpClientFactory.create()

    @Volatile
    private var lastConfig: Triple<DohProvider, Int, ProxyConfig> =
        Triple(DohProvider.SYSTEM, 12, ProxyConfig())

    private val httpFetcher = SiteHttpFetcher(
        clientProvider = {
            clientInitialized.await()
            currentClient
        },
        sessionStore = sessionStore,
    )

    val parserRegistry: SiteParserRegistry = SiteParserRegistry.default()
    val siteFetcher: SiteFetcher = httpFetcher
    val remoteTextFetcher: RemoteTextFetcher = httpFetcher

    val searchOrchestrator: SearchOrchestrator = SearchOrchestrator(
        fetcher = siteFetcher,
        parserRegistry = parserRegistry,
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
            settingsStore.settingsFlow
                .map { Triple(it.dohProvider, it.timeoutSeconds, it.proxyConfig) }
                .distinctUntilChanged()
                .collect { config ->
                    if (lastConfig != config) {
                        lastConfig = config
                        val previousClient = currentClient
                        currentClient = HttpClientFactory.create(
                            dohProvider = config.first,
                            timeoutSeconds = config.second,
                            proxyConfig = config.third,
                        )
                        previousClient.connectionPool.evictAll()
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
        ) as T
    }
}
