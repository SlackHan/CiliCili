package com.lanhan.cilicili.ui.search

import com.lanhan.cilicili.domain.model.RawSiteResult
import com.lanhan.cilicili.domain.model.SiteRule
import com.lanhan.cilicili.domain.model.SiteSearchStatus
import com.lanhan.cilicili.domain.search.SearchOrchestrator
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update

/**
 * Per-site manual retry jobs that refuse to write back after the search session, keyword, or page changes.
 */
internal class SearchSiteRetryController(
    private val jobs: SessionScopedJobRegistry,
    private val orchestrator: SearchOrchestrator,
) {
    fun cancelAll() {
        jobs.cancelPrefix(KEY_PREFIX)
    }

    fun retry(
        site: SiteRule,
        keyword: String,
        page: Int,
        sessionId: Long,
        isCurrent: (Long, String, Int) -> Boolean,
        rawResults: MutableStateFlow<List<RawSiteResult>>,
        onRunning: () -> Unit,
        onSettled: (SiteSearchStatus) -> Unit,
    ) {
        jobs.launch("$KEY_PREFIX${site.id}", sessionId) { launchedSession ->
            onRunning()
            val (status, items) = orchestrator.searchSingleSite(site, keyword, page)
            if (!jobs.isCurrent(launchedSession) || !isCurrent(sessionId, keyword, page)) return@launch
            rawResults.update { list -> list.filterNot { it.siteId == site.id } + items }
            onSettled(status)
        }
    }

    companion object {
        const val KEY_PREFIX = "retry:"
    }
}
