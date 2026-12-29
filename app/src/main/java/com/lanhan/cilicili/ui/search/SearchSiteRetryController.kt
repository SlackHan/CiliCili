package com.lanhan.cilicili.ui.search

import com.lanhan.cilicili.domain.model.RawSiteResult
import com.lanhan.cilicili.domain.model.SiteRule
import com.lanhan.cilicili.domain.model.SiteSearchStatus
import com.lanhan.cilicili.domain.search.SearchOrchestrator
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * Per-site manual retry jobs that refuse to write back after the search session, keyword, or page changes.
 */
internal class SearchSiteRetryController(
    private val scope: CoroutineScope,
    private val orchestrator: SearchOrchestrator,
) {
    private val jobs = HashMap<Long, Job>()

    fun cancelAll() {
        jobs.values.forEach { it.cancel() }
        jobs.clear()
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
        jobs.remove(site.id)?.cancel()
        jobs[site.id] = scope.launch {
            onRunning()
            val (status, items) = orchestrator.searchSingleSite(site, keyword, page)
            if (!isCurrent(sessionId, keyword, page)) return@launch
            rawResults.update { list -> list.filterNot { it.siteId == site.id } + items }
            onSettled(status)
        }
    }
}
