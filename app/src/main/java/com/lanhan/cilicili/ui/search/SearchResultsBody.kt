package com.lanhan.cilicili.ui.search

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.lanhan.cilicili.domain.model.AggregatedMagnetItem
import com.lanhan.cilicili.domain.model.SiteSearchStatus
import com.lanhan.cilicili.domain.model.SortOption
import com.lanhan.cilicili.ui.components.CiliIcons
import com.lanhan.cilicili.ui.prism.LiquidGlassKind
import com.lanhan.cilicili.ui.prism.LocalSurfaceLevel
import com.lanhan.cilicili.ui.prism.PrismCorner
import com.lanhan.cilicili.ui.prism.PrismEmptyState
import com.lanhan.cilicili.ui.prism.PrismFilledButton
import com.lanhan.cilicili.ui.prism.PrismFloatingHeaderScaffold
import com.lanhan.cilicili.ui.prism.PrismGlassSurface
import com.lanhan.cilicili.ui.prism.PrismIconButton
import com.lanhan.cilicili.ui.prism.PrismPillChip
import com.lanhan.cilicili.ui.prism.PrismSearchField
import com.lanhan.cilicili.ui.prism.PrismShape
import com.lanhan.cilicili.ui.prism.PrismTonalButton
import com.lanhan.cilicili.ui.prism.PrismTopBar
import androidx.compose.runtime.remember
import com.lanhan.cilicili.ui.prism.PrismTypography
import com.lanhan.cilicili.ui.prism.prismPopupAnchor
import com.lanhan.cilicili.ui.prism.rememberPrismPopupAnchor
import com.lanhan.cilicili.ui.theme.PrismTheme

@Composable
internal fun SearchResultsBody(
    state: SearchUiState,
    showSortMenu: Boolean,
    dockClearance: androidx.compose.ui.unit.Dp,
    onToggleSortMenu: (Boolean) -> Unit,
    onQueryChange: (String) -> Unit,
    onSubmitSearch: () -> Unit,
    onCancelSearch: () -> Unit,
    onBackHome: () -> Unit,
    onSelectOrToggleSort: (SortOption) -> Unit,
    onOpenFilterSheet: () -> Unit,
    onRemoveFacetChip: (String) -> Unit,
    onToggleSiteFilter: (String?) -> Unit,
    onClearFilters: () -> Unit,
    onOpenSiteStates: () -> Unit,
    onResultClicked: (AggregatedMagnetItem) -> Unit,
    onToggleBookmark: (AggregatedMagnetItem) -> Unit,
    onCopyClick: (AggregatedMagnetItem) -> Unit,
    onDownloadClick: (AggregatedMagnetItem) -> Unit,
    onLoadNextPage: () -> Unit,
    onApplyPendingResults: () -> Unit,
) {
    val scheme = PrismTheme.colors
    val stealth = state.incognitoMode
    val listState = rememberLazyListState()
    val hasAnyFilter = state.facets.hasAnyFilter

    // Scroll to top strictly on new searches or explicit sort/filter/manual-merge actions
    // (never forcibly yank rows during streaming updates).
    LaunchedEffect(
        state.searchSessionId,
        state.revealEpoch,
    ) {
        listState.scrollToItem(0)
    }

    PrismFloatingHeaderScaffold(
        modifier = Modifier.fillMaxSize(),
        topBar = {
            PrismTopBar(
                navigationIcon = {
                    PrismIconButton(
                        icon = CiliIcons.ArrowBack,
                        contentDescription = "返回首页",
                        onClick = onBackHome,
                        size = 40.dp,
                    )
                },
                title = {
                    PrismSearchField(
                        value = state.query,
                        onValueChange = onQueryChange,
                        placeholder = "搜索…",
                        modifier = Modifier.fillMaxWidth(),
                        height = 40.dp,
                        containerColor = if (stealth) scheme.stealthWash else LocalSurfaceLevel.current.next.colorOf(scheme),
                        leading = { SearchLeadingGlyph(incognitoMode = stealth, iconSize = 17.dp, label = "resultsPrompt") },
                        onImeAction = onSubmitSearch,
                        useGlass = !stealth,
                    )
                },
                actions = {
                    val queryDirty = state.query.trim() != state.activeKeyword.trim()
                    PrismFilledButton(
                        text = if (state.isSearching) "停止" else "搜索",
                        onClick = { if (state.isSearching) onCancelSearch() else onSubmitSearch() },
                        height = 40.dp,
                        useGlass = state.isSearching || queryDirty,
                        containerColor = when {
                            state.isSearching -> scheme.onSurface
                            queryDirty -> scheme.primary
                            else -> LocalSurfaceLevel.current.next.colorOf(scheme)
                        },
                        contentColor = when {
                            state.isSearching -> scheme.pageBackground
                            queryDirty -> scheme.onPrimary
                            else -> scheme.onSurfaceVariant
                        },
                    )
                },
            )
        },
        topOverlay = {
            AnimatedVisibility(
                visible = state.isSearching || state.isLoadingMore,
                enter = fadeIn(tween(150)),
                exit = fadeOut(tween(180)),
            ) {
                LinearProgressIndicator(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp)
                        .height(2.dp)
                        .clip(PrismShape.full),
                    color = scheme.primary,
                    trackColor = scheme.surfaceContainerHighest.copy(alpha = 0.65f),
                )
            }
        },
        bottomOverlay = {
            // Thumb-friendly floating glass pill inside LocalBarGlassBackdrop (zero recursion)
            // positioned above the navigation dock with zero overlap on top bar or filter strip.
            AnimatedVisibility(
                visible = state.pendingNewResultCount > 0 && !state.isBufferingInitialResults,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = dockClearance - 10.dp),
                enter = fadeIn(tween(180)) + slideInVertically(tween(220)) { it / 2 },
                exit = fadeOut(tween(140)) + slideOutVertically(tween(160)) { it / 2 },
            ) {
                PrismGlassSurface(
                    modifier = Modifier.height(36.dp),
                    shape = PrismShape.full,
                    kind = LiquidGlassKind.TintedPill,
                    useLiveBackdrop = true,
                    tintOverride = scheme.primary,
                    shadowElevation = if (scheme.isDark) 6.dp else 5.dp,
                    onClick = onApplyPendingResults,
                ) {
                    Row(
                        modifier = Modifier
                            .height(36.dp)
                            .padding(horizontal = 14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                    ) {
                        Icon(
                            imageVector = CiliIcons.Refresh,
                            contentDescription = null,
                            tint = scheme.onPrimary,
                            modifier = Modifier.size(14.dp),
                        )
                        Text(
                            text = "+${state.pendingNewResultCount} 条新结果",
                            style = PrismTypography.tabularCaption.copy(fontWeight = FontWeight.SemiBold),
                            color = scheme.onPrimary,
                            maxLines = 1,
                        )
                    }
                }
            }
        },
    ) { topContentPadding ->
        val hitSiteCount = state.siteStates.count {
            it.status is SiteSearchStatus.Success && it.status.count > 0
        }
        val cfCount = state.siteStates.count { it.status is SiteSearchStatus.ChallengeRequired }
        val visibleSiteChips = remember(state.siteStates, state.facets.selectedSiteNames) {
            filterAndSortSiteChips(state.siteStates, state.facets.selectedSiteNames)
        }
        val activeFacetChips = remember(state.facets, state.savedFilterTerms) {
            activeFilterChipLabels(state.facets, state.savedFilterTerms)
        }
        val activeFacetCount = activeFacetChips.size
        val results = state.displayedResults

        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(top = topContentPadding + 4.dp, bottom = dockClearance),
        ) {
            // Scroll-away filter chip strip + collapsible secondary filter bar
            item(key = "results_filter_header") {
                Column(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState())
                            .padding(horizontal = 16.dp, vertical = 6.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        val doneSiteCount = state.siteStates.count {
                            it.status !is SiteSearchStatus.Pending && it.status !is SiteSearchStatus.Running
                        }
                        val statusSummary = if (state.isBufferingInitialResults) {
                            "返回 $doneSiteCount/${state.siteStates.size}站"
                        } else {
                            buildString {
                                append("${results.size} · ${hitSiteCount}站")
                                if (cfCount > 0) append(" · 盾$cfCount")
                            }
                        }
                        PrismPillChip(
                            text = statusSummary,
                            selected = false,
                            onClick = onOpenSiteStates,
                            leadingDotColor = when {
                                state.isBufferingInitialResults -> scheme.primary
                                cfCount > 0 -> scheme.warning
                                else -> scheme.success
                            },
                            pulseDot = state.isSearching,
                            height = 33.dp,
                        )

                        Box {
                            val resultsSortAnchor = rememberPrismPopupAnchor()
                            val active = state.sortOption != SortOption.RELEVANCE
                            PrismPillChip(
                                text = state.sortOption.displayLabel(state.sortAscending),
                                selected = active,
                                onClick = { onToggleSortMenu(true) },
                                leadingIcon = CiliIcons.Sort,
                                height = 33.dp,
                                modifier = Modifier.prismPopupAnchor(resultsSortAnchor),
                            )
                            SortDropdownMenu(
                                expanded = showSortMenu,
                                selected = state.sortOption,
                                ascending = state.sortAscending,
                                onDismiss = { onToggleSortMenu(false) },
                                onSelectOrToggle = onSelectOrToggleSort,
                                anchor = resultsSortAnchor,
                                alignEnd = false,
                                showSeedersOption = state.hasAnySeeders,
                            )
                        }

                        // Filter sheet trigger (shows active count when deep facets are applied)
                        if (activeFacetCount > 0) {
                            Row(
                                modifier = Modifier
                                    .height(33.dp)
                                    .clip(PrismShape.full)
                                    .background(scheme.primary)
                                    .clickable(onClick = onOpenFilterSheet)
                                    .padding(horizontal = 11.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                Icon(
                                    imageVector = CiliIcons.Filter,
                                    contentDescription = "筛选",
                                    tint = scheme.onPrimary,
                                    modifier = Modifier.size(14.dp),
                                )
                                Text(
                                    text = "$activeFacetCount",
                                    style = PrismTypography.tabularCaption.copy(fontWeight = FontWeight.SemiBold),
                                    color = scheme.onPrimary,
                                )
                            }
                        } else {
                            Box(
                                modifier = Modifier
                                    .size(33.dp)
                                    .clip(CircleShape)
                                    .background(LocalSurfaceLevel.current.next.colorOf(scheme))
                                    .clickable(onClick = onOpenFilterSheet),
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    imageVector = CiliIcons.Filter,
                                    contentDescription = "筛选",
                                    tint = scheme.onSurface,
                                    modifier = Modifier.size(15.dp),
                                )
                            }
                        }

                        activeFacetChips.forEach { (key, label, isPinned) ->
                            PrismPillChip(
                                text = "$label ×",
                                selected = true,
                                onClick = { onRemoveFacetChip(key) },
                                leadingDotColor = if (isPinned) scheme.onPrimary else null,
                                height = 33.dp,
                            )
                        }

                        visibleSiteChips.forEach { siteState ->
                            SiteProgressFilterCapsule(
                                siteState = siteState,
                                isSelected = siteState.site.name in state.facets.selectedSiteNames,
                                onClick = { onToggleSiteFilter(siteState.site.name) },
                            )
                        }
                    }

                    Spacer(Modifier.height(6.dp))
                }
            }

            if (results.isEmpty() && state.isSearching) {
                // Match final row geometry with silky shimmer skeleton (no load_more_footer while empty).
                item(key = "results_loading_placeholder") {
                    SearchResultsSkeletonGroup(rowCount = 5)
                }
            } else if (results.isEmpty()) {
                item(key = "results_empty_state") {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 64.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        PrismEmptyState(
                            icon = CiliIcons.Search,
                            title = if (state.totalAggregatedCount > 0 && hasAnyFilter) {
                                "已过滤 ${state.totalAggregatedCount} 条结果"
                            } else if (state.totalAggregatedCount > 0) {
                                "无匹配结果"
                            } else {
                                "未找到「${state.activeKeyword}」"
                            },
                            action = {
                                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                    if (hasAnyFilter) {
                                        PrismFilledButton(
                                            text = "重置筛选",
                                            onClick = onClearFilters,
                                            height = 40.dp,
                                        )
                                    }
                                    PrismTonalButton(
                                        text = "各站响应",
                                        onClick = onOpenSiteStates,
                                        height = 40.dp,
                                    )
                                }
                            },
                        )
                    }
                }
            } else {
                // Continuous inset-grouped results list (26dp outer corners, 14% inset hairlines)
                itemsIndexed(
                    items = results,
                    key = { _, item -> item.dedupKey },
                ) { idx, item ->
                    val isFirst = idx == 0
                    val isLast = idx == results.lastIndex
                    val shape = when {
                        isFirst && isLast -> PrismShape.listGroup
                        isFirst -> PrismShape.top(PrismCorner.ListGroup)
                        isLast -> PrismShape.vertical(top = PrismCorner.None, bottom = PrismCorner.ListGroup)
                        else -> PrismShape.none
                    }
                    CompactMagnetResultRow(
                        item = item,
                        isBookmarked = state.bookmarkedKeys.contains(item.dedupKey),
                        isResolving = state.resolvingDedupKey == item.dedupKey,
                        positionShape = shape,
                        showTopDivider = !isFirst,
                        onRowClick = { onResultClicked(item) },
                        onToggleBookmark = { onToggleBookmark(item) },
                        onCopyClick = { onCopyClick(item) },
                        onDownloadClick = { onDownloadClick(item) },
                        onSiteClick = { siteName -> onToggleSiteFilter(siteName) },
                        modifier = Modifier.animateItem(
                            fadeInSpec = tween(220),
                            placementSpec = null,
                        ),
                    )
                }

                item(key = "load_more_footer") {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 14.dp),
                    ) {
                        PrismTonalButton(
                            text = if (state.isLoadingMore) "加载中…" else "下一页",
                            onClick = onLoadNextPage,
                            enabled = !state.isSearching && !state.isLoadingMore,
                            modifier = Modifier.fillMaxWidth(),
                            height = 42.dp,
                        )
                    }
                }
            }
        }
    }
}
