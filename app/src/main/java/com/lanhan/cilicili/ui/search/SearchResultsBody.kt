package com.lanhan.cilicili.ui.search

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import kotlin.math.cos
import kotlin.math.exp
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
import com.lanhan.cilicili.ui.prism.PrismTypography
import com.lanhan.cilicili.ui.prism.prismPopupAnchor
import com.lanhan.cilicili.ui.prism.rememberPrismPopupAnchor
import com.lanhan.cilicili.ui.theme.PrismTheme

private const val StaggeredRowCount = 8
private const val StaggeredTotalMs = 520
private const val StaggerStep = 0.068f
private const val StaggerSpan = 0.52f

/**
 * Computes damped-spring jelly reveal pose (`alpha`, `translationYFactor`, `scale`) for the
 * first [StaggeredRowCount] visible rows from one shared `0..1` clock so row entrances stay
 * synchronized, never allocate per-row coroutines, and never replay during scroll recycling.
 */
private fun staggeredRevealPose(globalT: Float, rowIndex: Int): Triple<Float, Float, Float> {
    if (rowIndex >= StaggeredRowCount || globalT >= 1f) return Triple(1f, 0f, 1f)
    val start = rowIndex * StaggerStep
    val u = ((globalT - start) / StaggerSpan).coerceIn(0f, 1f)
    if (u <= 0f) return Triple(0f, 1f, 0.91f)
    if (u >= 1f) return Triple(1f, 0f, 1f)
    val rawJelly = 1f - exp(-3.9f * u) * cos(7.8f * u)
    val tailBlend = ((u - 0.85f) / 0.15f).coerceIn(0f, 1f)
    val jelly = rawJelly * (1f - tailBlend) + tailBlend
    val alpha = (u / 0.34f).coerceIn(0f, 1f)
    val translateFactor = 1f - jelly
    val scale = 0.91f + 0.09f * jelly
    return Triple(alpha, translateFactor, scale)
}

@Composable
private fun StaggeredSiteChipArrival(
    key: Any,
    content: @Composable () -> Unit,
) {
    val pop = remember(key) { Animatable(0f) }
    LaunchedEffect(key) {
        pop.animateTo(1f, spring(dampingRatio = 0.56f, stiffness = 420f))
    }
    Box(
        modifier = Modifier.graphicsLayer {
            val v = pop.value
            val s = 0.80f + 0.20f * v
            scaleX = s
            scaleY = s
            alpha = v.coerceIn(0f, 1f)
            transformOrigin = TransformOrigin.Center
        },
    ) {
        content()
    }
}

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
    val density = LocalDensity.current
    val listState = rememberLazyListState()
    val hasAnyFilter = state.facets.hasAnyFilter
    val hasResults = state.displayedResults.isNotEmpty()
    val doneSiteCount = state.siteStates.count {
        it.status !is SiteSearchStatus.Pending && it.status !is SiteSearchStatus.Running
    }
    val totalSiteCount = state.siteStates.size
    val awaitingInitialReveal = state.isSearching && (!hasResults || state.isBufferingInitialResults)
    val calmStop = state.isSearching && !awaitingInitialReveal
    val targetProgress = if (totalSiteCount > 0) {
        (doneSiteCount.toFloat() / totalSiteCount.toFloat()).coerceIn(0.06f, 1f)
    } else {
        0.06f
    }
    val animatedProgress by animateFloatAsState(
        targetValue = if (awaitingInitialReveal) targetProgress else 1f,
        animationSpec = tween(durationMillis = 220),
        label = "search_initial_progress",
    )
    val revealProgress = remember(state.searchSessionId, state.revealEpoch) { Animatable(0f) }
    val revealOffsetPx = with(density) { 34.dp.toPx() }

    // Scroll to top strictly on new searches or explicit sort/filter/manual-merge actions
    // (never forcibly yank rows during streaming updates).
    LaunchedEffect(
        state.searchSessionId,
        state.revealEpoch,
    ) {
        listState.scrollToItem(0)
    }

    // Play a single lockstep staggered jelly entrance strictly when the settled list appears
    // (after the 1.8s reveal buffer or on explicit merge/sort), never on scroll or +1 updates.
    LaunchedEffect(state.searchSessionId, state.revealEpoch, hasResults) {
        if (hasResults) {
            revealProgress.snapTo(0f)
            revealProgress.animateTo(1f, tween(StaggeredTotalMs, easing = LinearEasing))
        } else {
            revealProgress.snapTo(0f)
        }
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
                        useGlass = awaitingInitialReveal || (!state.isSearching && queryDirty),
                        containerColor = when {
                            awaitingInitialReveal -> scheme.onSurface
                            calmStop -> LocalSurfaceLevel.current.next.colorOf(scheme)
                            queryDirty -> scheme.primary
                            else -> LocalSurfaceLevel.current.next.colorOf(scheme)
                        },
                        contentColor = when {
                            awaitingInitialReveal -> scheme.pageBackground
                            calmStop -> scheme.onSurface
                            queryDirty -> scheme.onPrimary
                            else -> scheme.onSurfaceVariant
                        },
                    )
                },
            )
        },
        topOverlay = {
            AnimatedVisibility(
                visible = awaitingInitialReveal,
                enter = fadeIn(tween(150)),
                exit = fadeOut(tween(180)),
            ) {
                LinearProgressIndicator(
                    progress = { animatedProgress },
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
                        val statusSummary = if (state.isBufferingInitialResults) {
                            "返回 $doneSiteCount/${totalSiteCount}站"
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
                            StaggeredSiteChipArrival(key = siteState.site.id) {
                                SiteProgressFilterCapsule(
                                    siteState = siteState,
                                    isSelected = siteState.site.name in state.facets.selectedSiteNames,
                                    onClick = { onToggleSiteFilter(siteState.site.name) },
                                )
                            }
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
                        titleMaxLines = state.resultTitleMaxLines,
                        showDateAlways = state.showResultDateAlways,
                        showInfoHash = state.showResultInfoHash,
                        modifier = Modifier
                            .graphicsLayer {
                                val (a, yFactor, s) = staggeredRevealPose(revealProgress.value, idx)
                                if (a != 1f || yFactor != 0f || s != 1f) {
                                    alpha = a
                                    translationY = revealOffsetPx * yFactor
                                    scaleX = s
                                    scaleY = s
                                    transformOrigin = TransformOrigin(0.5f, 0.25f)
                                }
                            }
                            .animateItem(
                                fadeInSpec = null,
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
