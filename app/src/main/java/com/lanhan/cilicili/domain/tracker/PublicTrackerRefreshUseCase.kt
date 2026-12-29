package com.lanhan.cilicili.domain.tracker

import com.lanhan.cilicili.domain.port.RemoteTextFetcher
import com.lanhan.cilicili.domain.port.SettingsStore
import kotlinx.coroutines.flow.first

/**
 * Refreshes the cached public tracker list from a remote source without touching
 * the user's manual custom tracker text.
 */
class PublicTrackerRefreshUseCase(
    private val settingsStore: SettingsStore,
    private val remoteTextFetcher: RemoteTextFetcher,
    private val nowMs: () -> Long = System::currentTimeMillis,
) {
    suspend fun refresh(urlOverride: String? = null): Result<Int> {
        val settings = settingsStore.settingsFlow.first()
        val primary = urlOverride?.trim().orEmpty().ifBlank { settings.trackerListUrl }
        val fetched = remoteTextFetcher.fetchTextWithFallback(PublicTrackerList.candidateUrls(primary))
        return fetched.fold(
            onSuccess = { body ->
                val parsed = PublicTrackerList.parse(body)
                if (parsed.isEmpty()) {
                    settingsStore.recordTrackerListRefreshFailure("远程 Tracker 列表为空或格式无效")
                    Result.failure(IllegalStateException("远程 Tracker 列表为空或格式无效"))
                } else {
                    settingsStore.recordTrackerListRefresh(
                        timestampMs = nowMs(),
                        trackersRaw = parsed.joinToString("\n"),
                        summary = "已更新 ${parsed.size} 条公共 Tracker",
                    )
                    Result.success(parsed.size)
                }
            },
            onFailure = { err ->
                settingsStore.recordTrackerListRefreshFailure(
                    "拉取 Tracker 失败: ${err.message ?: "网络异常"}",
                )
                Result.failure(err)
            },
        )
    }
}
