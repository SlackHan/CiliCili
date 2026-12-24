package com.lanhan.cilicili.ui.search

import com.lanhan.cilicili.domain.model.Bookmark
import com.lanhan.cilicili.domain.model.SiteRule
import com.lanhan.cilicili.domain.parser.MagnetNormalizer
import com.lanhan.cilicili.domain.port.BookmarkStore
import com.lanhan.cilicili.domain.search.DetailResolveResult
import com.lanhan.cilicili.domain.search.SearchOrchestrator
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit

internal data class BatchBookmarkCopyResult(
    val clipboardText: String?,
    val message: String,
)

/**
 * Resolves any two-step bookmarks missing direct magnet URIs concurrently, persists
 * resolved links back in place, deduplicates, and formats optional public trackers.
 */
internal suspend fun resolveBookmarkedMagnetsForCopy(
    bookmarks: List<Bookmark>,
    rulesById: Map<Long, SiteRule>,
    searchOrchestrator: SearchOrchestrator,
    bookmarkStore: BookmarkStore,
    formatMagnet: (String) -> String,
    onPendingFound: suspend (Int) -> Unit,
): BatchBookmarkCopyResult {
    if (bookmarks.isEmpty()) {
        return BatchBookmarkCopyResult(clipboardText = null, message = "收藏夹为空")
    }

    val resolvedMagnets = LinkedHashMap<String, String>()
    val pendingBookmarks = mutableListOf<Bookmark>()

    for (bookmark in bookmarks) {
        val direct = bookmark.magnetUri?.takeIf { it.isNotBlank() }
            ?: bookmark.infoHash?.takeIf { it.isNotBlank() }?.let {
                MagnetNormalizer.buildMagnetUri(it, bookmark.title)
            }
        if (direct != null) {
            resolvedMagnets[bookmark.dedupKey] = direct
        } else if (!bookmark.detailUrl.isNullOrBlank()) {
            pendingBookmarks.add(bookmark)
        }
    }

    if (pendingBookmarks.isNotEmpty()) {
        onPendingFound(pendingBookmarks.size)
        val semaphore = Semaphore(4)
        val resolvedPairs = coroutineScope {
            pendingBookmarks.map { bookmark ->
                async {
                    semaphore.withPermit {
                        val res = searchOrchestrator.resolveMagnet(
                            item = bookmark.toAggregatedMagnetItem(),
                            rulesById = rulesById,
                        )
                        bookmark to res
                    }
                }
            }.awaitAll()
        }
        for ((bookmark, res) in resolvedPairs) {
            if (res is DetailResolveResult.Success) {
                resolvedMagnets[bookmark.dedupKey] = res.magnetUri
                bookmarkStore.updateResolvedMagnet(
                    dedupKey = bookmark.dedupKey,
                    magnetUri = res.magnetUri,
                    infoHash = res.infoHash,
                )
            }
        }
    }

    val magnets = resolvedMagnets.values
        .map(formatMagnet)
        .distinct()
    if (magnets.isEmpty()) {
        return BatchBookmarkCopyResult(
            clipboardText = null,
            message = "未提取到可用磁力链接，部分站点可能需要过盾验证",
        )
    }

    val failedCount = bookmarks.count { it.dedupKey !in resolvedMagnets }
    val dedupedCount = (resolvedMagnets.size - magnets.size).coerceAtLeast(0)
    val details = buildList {
        if (dedupedCount > 0) add("已去重 $dedupedCount 条")
        if (failedCount > 0) add("$failedCount 条未能解析")
    }
    val suffix = if (details.isNotEmpty()) "（${details.joinToString("，")}）" else ""
    return BatchBookmarkCopyResult(
        clipboardText = magnets.joinToString("\n"),
        message = "已批量复制 ${magnets.size} 条磁力链$suffix",
    )
}
