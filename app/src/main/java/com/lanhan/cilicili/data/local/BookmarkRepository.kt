package com.lanhan.cilicili.data.local

import com.lanhan.cilicili.domain.model.Bookmark
import com.lanhan.cilicili.domain.port.BookmarkStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

class BookmarkRepository(
    private val dao: BookmarkDao,
) : BookmarkStore {
    override val bookmarksFlow: Flow<List<Bookmark>> = dao.observeAll().map { entities ->
        entities.map { it.toDomain() }
    }

    override suspend fun upsert(bookmark: Bookmark) {
        dao.upsert(bookmark.toEntity())
    }

    override suspend fun upsertAll(bookmarks: List<Bookmark>) {
        if (bookmarks.isEmpty()) return
        dao.upsertAll(bookmarks.map { it.toEntity() })
    }

    override suspend fun updateResolvedMagnet(dedupKey: String, magnetUri: String, infoHash: String?) {
        dao.updateResolvedMagnet(dedupKey = dedupKey, magnetUri = magnetUri, infoHash = infoHash)
    }

    override suspend fun deleteByKey(dedupKey: String) {
        dao.deleteByKey(dedupKey)
    }

    override suspend fun clearAll() {
        dao.clearAll()
    }
}

fun BookmarkEntity.toDomain(): Bookmark {
    val parsedNames = sourceNames
        .split(",")
        .map { it.trim() }
        .filter { it.isNotBlank() }
    return Bookmark(
        dedupKey = dedupKey,
        title = title,
        magnetUri = magnetUri,
        infoHash = infoHash,
        sizeText = sizeText,
        sizeBytes = sizeBytes,
        dateText = dateText,
        seeders = seeders,
        primarySiteId = primarySiteId,
        primarySiteName = primarySiteName,
        detailUrl = detailUrl,
        sourceNames = parsedNames,
        addedAt = addedAt,
    )
}

fun Bookmark.toEntity(): BookmarkEntity = BookmarkEntity(
    dedupKey = dedupKey,
    title = title,
    magnetUri = magnetUri,
    infoHash = infoHash,
    sizeText = sizeText,
    sizeBytes = sizeBytes,
    dateText = dateText,
    seeders = seeders,
    peers = null,
    primarySiteId = primarySiteId,
    primarySiteName = primarySiteName,
    detailUrl = detailUrl,
    sourceNames = sourceNames
        .map { it.trim() }
        .filter { it.isNotBlank() }
        .distinct()
        .joinToString(",")
        .ifBlank { primarySiteName },
    addedAt = addedAt,
)
