package com.lanhan.cilicili.ui.settings

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.lanhan.cilicili.BuildConfig
import com.lanhan.cilicili.domain.model.AppSettings
import com.lanhan.cilicili.domain.model.ColorStyle
import com.lanhan.cilicili.domain.model.DefaultResultAction
import com.lanhan.cilicili.domain.model.DohProvider
import com.lanhan.cilicili.domain.model.LiquidGlassMode
import com.lanhan.cilicili.domain.model.ProxyConfig
import com.lanhan.cilicili.domain.model.ThemeMode
import com.lanhan.cilicili.domain.port.SearchHistoryStore
import com.lanhan.cilicili.domain.port.SessionStore
import com.lanhan.cilicili.domain.port.SettingsStore
import com.lanhan.cilicili.domain.update.AppUpdateChecker
import com.lanhan.cilicili.domain.update.ReleaseInfo
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

@Immutable
data class SettingsUiState(
    val settings: AppSettings = AppSettings(),
    val verifiedCfHostCount: Int = 0,
    val historyCount: Int = 0,
    val isCheckingUpdate: Boolean = false,
    val latestRelease: ReleaseInfo? = null,
)

class SettingsViewModel(
    private val settingsStore: SettingsStore,
    private val sessionStore: SessionStore,
    private val searchHistoryStore: SearchHistoryStore,
    private val updateChecker: AppUpdateChecker,
    private val currentVersionProvider: () -> String = { BuildConfig.VERSION_NAME },
) : ViewModel() {

    private val _messages = Channel<String>(Channel.BUFFERED)
    val messages = _messages.receiveAsFlow()

    private val _isCheckingUpdate = MutableStateFlow(false)
    private val _latestRelease = MutableStateFlow<ReleaseInfo?>(null)

    val uiState: StateFlow<SettingsUiState> = combine(
        settingsStore.settingsFlow,
        sessionStore.verifiedHostsFlow,
        searchHistoryStore.recentKeywordsFlow,
        _isCheckingUpdate,
        _latestRelease,
    ) { settings, hosts, history, isCheckingUpdate, latestRelease ->
        SettingsUiState(
            settings = settings,
            verifiedCfHostCount = hosts.size,
            historyCount = history.size,
            isCheckingUpdate = isCheckingUpdate,
            latestRelease = latestRelease,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), SettingsUiState())

    fun setDohProvider(provider: DohProvider) {
        viewModelScope.launch { settingsStore.setDohProvider(provider) }
    }

    fun setProxyConfig(config: ProxyConfig) {
        viewModelScope.launch {
            settingsStore.setProxyConfig(config)
            val msg = if (config.isActive) "已启用代理 ${config.summaryLabel}" else "已切换为直连模式"
            _messages.send(msg)
        }
    }

    fun setMaxConcurrency(value: Int) {
        viewModelScope.launch { settingsStore.setMaxConcurrency(value) }
    }

    fun setTimeoutSeconds(value: Int) {
        viewModelScope.launch { settingsStore.setTimeoutSeconds(value) }
    }

    fun setIncognitoMode(enabled: Boolean) {
        viewModelScope.launch { settingsStore.setIncognitoMode(enabled) }
    }

    fun setAppendPublicTrackers(enabled: Boolean) {
        viewModelScope.launch { settingsStore.setAppendPublicTrackers(enabled) }
    }

    fun setDefaultAction(action: DefaultResultAction) {
        viewModelScope.launch { settingsStore.setDefaultAction(action) }
    }

    fun setThemeMode(mode: ThemeMode) {
        viewModelScope.launch { settingsStore.setThemeMode(mode) }
    }

    fun setColorStyle(style: ColorStyle) {
        viewModelScope.launch { settingsStore.setColorStyle(style) }
    }

    fun setSeedColorArgb(argb: Long) {
        viewModelScope.launch { settingsStore.setSeedColorArgb(argb) }
    }

    fun setPureBlack(enabled: Boolean) {
        viewModelScope.launch { settingsStore.setPureBlack(enabled) }
    }

    fun setLiquidGlassMode(mode: LiquidGlassMode) {
        viewModelScope.launch { settingsStore.setLiquidGlassMode(mode) }
    }

    fun setDynamicColor(enabled: Boolean) {
        viewModelScope.launch { settingsStore.setDynamicColor(enabled) }
    }

    fun setProNodeMode(enabled: Boolean) {
        viewModelScope.launch { settingsStore.setProNodeMode(enabled) }
    }

    fun clearCfSessions() {
        sessionStore.clearAll()
        viewModelScope.launch { _messages.send("已清除全部站点过盾 Cookie 缓存") }
    }

    fun clearSearchHistory() {
        viewModelScope.launch {
            searchHistoryStore.clearAll()
            _messages.send("已清空本地搜索历史")
        }
    }

    fun checkForUpdate() {
        if (_isCheckingUpdate.value) return
        viewModelScope.launch {
            _isCheckingUpdate.value = true
            try {
                val currentVersion = currentVersionProvider()
                updateChecker.checkForUpdate(currentVersion)
                    .onSuccess { release ->
                        if (release.hasUpdate) {
                            _latestRelease.value = release
                        } else {
                            _messages.send("当前已是最新版本 (v$currentVersion)")
                        }
                    }
                    .onFailure { err ->
                        _messages.send("检查更新失败: ${err.message ?: "网络异常"}")
                    }
            } finally {
                _isCheckingUpdate.value = false
            }
        }
    }

    fun dismissUpdateDialog() {
        _latestRelease.value = null
    }
}
