package com.lanhan.cilicili

import android.app.Application
import com.lanhan.cilicili.data.local.CiliDatabase
import com.lanhan.cilicili.data.local.SettingsRepository
import com.lanhan.cilicili.data.local.SiteRuleRepository
import com.lanhan.cilicili.data.network.HttpClientFactory
import com.lanhan.cilicili.data.network.SiteHttpFetcher
import com.lanhan.cilicili.data.network.SiteSessionStore
import com.lanhan.cilicili.domain.model.DohProvider
import com.lanhan.cilicili.domain.search.SearchOrchestrator
import com.lanhan.cilicili.domain.search.SiteHealthChecker
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import okhttp3.OkHttpClient

class AppContainer(application: Application) {
    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    val database: CiliDatabase = CiliDatabase.build(application)
    val settingsRepository = SettingsRepository(application)
    val siteRuleRepository = SiteRuleRepository(application, database.siteRuleDao())
    val searchHistoryDao = database.searchHistoryDao()
    val sessionStore = SiteSessionStore(application)

    private val clientInitialized = CompletableDeferred<Unit>()

    @Volatile
    private var currentClient: OkHttpClient = HttpClientFactory.create()

    @Volatile
    private var lastConfig: Triple<DohProvider, Int, com.lanhan.cilicili.domain.model.ProxyConfig> =
        Triple(DohProvider.SYSTEM, 12, com.lanhan.cilicili.domain.model.ProxyConfig())

    val fetcher = SiteHttpFetcher(
        clientProvider = {
            clientInitialized.await()
            currentClient
        },
        sessionStore = sessionStore,
    )
    val searchOrchestrator = SearchOrchestrator(fetcher)
    val siteHealthChecker = SiteHealthChecker(fetcher, siteRuleRepository)

    init {
        appScope.launch {
            settingsRepository.settingsFlow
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
        appScope.launch {
            siteRuleRepository.ensureSeeded()
            val settings = settingsRepository.settingsFlow.first()
            if (!settings.builtInPublicSourcesSeeded) {
                siteRuleRepository.seedMissingPublicSources()
                settingsRepository.markBuiltInPublicSourcesSeeded()
            }
            if (settings.autoSyncSubscription && settings.subscriptionUrl.isNotBlank()) {
                val intervalMs = settings.subscriptionSyncIntervalHours.coerceAtLeast(1) * 3_600_000L
                if (System.currentTimeMillis() - settings.lastSubscriptionSyncAt >= intervalMs) {
                    val urls = SettingsRepository.subscriptionCandidateUrls(settings.subscriptionUrl)
                    searchOrchestrator.fetchRemoteTextWithFallback(urls).onSuccess { text ->
                        runCatching {
                            siteRuleRepository.importFromJson(
                                rawJson = text,
                                replaceAll = false,
                                preserveApiSources = true,
                                deactivateMissingPublicSites = true,
                            )
                        }.onSuccess { count ->
                            settingsRepository.recordSubscriptionSync(
                                timestampMs = System.currentTimeMillis(),
                                summary = "自动同步 $count 条规则",
                            )
                        }.onFailure { err ->
                            settingsRepository.recordSubscriptionSyncFailure(
                                "自动同步解析失败: ${err.message ?: "格式错误"}",
                            )
                        }
                    }.onFailure { err ->
                        settingsRepository.recordSubscriptionSyncFailure(
                            "自动同步拉取失败: ${err.message ?: "网络异常"}",
                        )
                    }
                }
            }
        }
    }
}

class CiliApplication : Application() {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
    }
}
