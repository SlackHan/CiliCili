package com.lanhan.cilicili.data.local

import com.lanhan.cilicili.domain.port.SearchHistoryStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

class SearchHistoryRepository(
    private val dao: SearchHistoryDao,
) : SearchHistoryStore {
    override val recentKeywordsFlow: Flow<List<String>> = dao.observeRecent().map { list ->
        list.map { it.keyword }
    }

    override suspend fun record(keyword: String, searchedAt: Long) {
        dao.upsert(SearchHistoryEntity(keyword = keyword, searchedAt = searchedAt))
    }

    override suspend fun delete(keyword: String) {
        dao.delete(keyword)
    }

    override suspend fun trimToLimit(limit: Int) {
        dao.trimToLimit(limit.coerceAtLeast(1))
    }

    override suspend fun clearAll() {
        dao.clearAll()
    }
}
