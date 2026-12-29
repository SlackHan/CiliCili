package com.lanhan.cilicili.domain.model

/**
 * Merge report for bookmark JSON restore, keyed primarily by InfoHash when present.
 */
data class BookmarkImportResult(
    val imported: Int,
    val updated: Int,
    val skipped: Int,
    val bookmarks: List<Bookmark>,
) {
    val summary: String
        get() = "导入 $imported 条，合并 $updated 条，跳过 $skipped 条"
}

object BookmarkImportMerger {
    fun merge(existing: List<Bookmark>, incoming: List<Bookmark>): BookmarkImportResult {
        val byKey = LinkedHashMap<String, Bookmark>()
        existing.forEach { byKey[canonicalKey(it)] = it }
        var imported = 0
        var updated = 0
        var skipped = 0
        for (item in incoming) {
            if (item.title.isBlank() && item.magnetUri.isNullOrBlank() && item.infoHash.isNullOrBlank()) {
                skipped += 1
                continue
            }
            val key = canonicalKey(item)
            val previous = byKey[key]
            if (previous == null) {
                byKey[key] = item.copy(dedupKey = item.dedupKey.ifBlank { key })
                imported += 1
            } else {
                byKey[key] = previous.copy(
                    title = item.title.ifBlank { previous.title },
                    magnetUri = item.magnetUri?.takeIf { it.isNotBlank() } ?: previous.magnetUri,
                    infoHash = item.infoHash?.takeIf { it.isNotBlank() } ?: previous.infoHash,
                    sizeText = item.sizeText.ifBlank { previous.sizeText },
                    sizeBytes = if (item.sizeBytes > 0L) item.sizeBytes else previous.sizeBytes,
                    dateText = item.dateText.ifBlank { previous.dateText },
                    seeders = item.seeders ?: previous.seeders,
                    primarySiteName = item.primarySiteName.ifBlank { previous.primarySiteName },
                    sourceNames = (previous.sourceNames + item.sourceNames).distinct(),
                    addedAt = minOf(previous.addedAt, item.addedAt.takeIf { it > 0L } ?: previous.addedAt),
                )
                updated += 1
            }
        }
        return BookmarkImportResult(
            imported = imported,
            updated = updated,
            skipped = skipped,
            bookmarks = byKey.values.toList(),
        )
    }

    fun canonicalKey(bookmark: Bookmark): String {
        val hash = bookmark.infoHash?.trim()?.lowercase().orEmpty()
        if (hash.length in 32..40) return hash
        val magnetHash = bookmark.magnetUri
            ?.let { com.lanhan.cilicili.domain.parser.MagnetNormalizer.extractHexInfoHash(it) }
            ?.lowercase()
        if (!magnetHash.isNullOrBlank()) return magnetHash
        return bookmark.dedupKey.ifBlank { "title:${bookmark.title.trim().lowercase()}" }
    }
}
