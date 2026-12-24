package com.lanhan.cilicili.ui.search

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.Crossfade
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.lanhan.cilicili.domain.model.AggregatedMagnetItem
import com.lanhan.cilicili.domain.model.MinSizeFilter
import com.lanhan.cilicili.domain.model.SiteSearchStatus
import com.lanhan.cilicili.domain.model.SortOption
import com.lanhan.cilicili.ui.components.CiliIcons
import com.lanhan.cilicili.ui.components.CloudflareVerifyDialog
import com.lanhan.cilicili.ui.prism.LocalSurfaceLevel
import com.lanhan.cilicili.ui.prism.PrismCard
import com.lanhan.cilicili.ui.prism.PrismCorner
import com.lanhan.cilicili.ui.prism.PrismDivider
import com.lanhan.cilicili.ui.prism.PrismDropdownItem
import com.lanhan.cilicili.ui.prism.PrismDropdownMenu
import com.lanhan.cilicili.ui.prism.PrismEmptyState
import com.lanhan.cilicili.ui.prism.PrismFilledButton
import com.lanhan.cilicili.ui.prism.PrismGroupedSection
import com.lanhan.cilicili.ui.prism.PrismIconButton
import com.lanhan.cilicili.ui.prism.PrismListRow
import com.lanhan.cilicili.ui.prism.PrismPillChip
import com.lanhan.cilicili.ui.prism.PrismSearchField
import com.lanhan.cilicili.ui.prism.PrismSelectionCheck
import com.lanhan.cilicili.ui.prism.PrismShape
import com.lanhan.cilicili.ui.prism.PrismTonalButton
import com.lanhan.cilicili.ui.prism.PrismTopBar
import com.lanhan.cilicili.ui.prism.PrismTypography
import com.lanhan.cilicili.ui.prism.prismPopupAnchor
import com.lanhan.cilicili.ui.prism.rememberPrismPopupAnchor
import com.lanhan.cilicili.ui.theme.PrismTheme

@Composable
fun SearchScreen(
    viewModel: SearchViewModel,
    snackbarHostState: SnackbarHostState,
    onOpenSites: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val focusManager = LocalFocusManager.current
    val scheme = PrismTheme.colors

    var showSiteStatusSheet by remember { mutableStateOf(false) }
    var showSortMenu by remember { mutableStateOf(false) }
    var showSizeMenu by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        viewModel.effects.collect { effect ->
            when (effect) {
                is SearchEffect.CopyToClipboard -> {
                    copyText(context, effect.text)
                    snackbarHostState.showSnackbar(effect.label)
                }
                is SearchEffect.OpenMagnet -> {
                    val opened = launchMagnetIntent(context, effect.magnetUri)
                    if (!opened) {
                        copyText(context, effect.magnetUri)
                        snackbarHostState.showSnackbar("未检测到磁力下载器，已自动复制磁力链接")
                    }
                }
                is SearchEffect.Message -> snackbarHostState.showSnackbar(effect.text)
            }
        }
    }

    val isHome = state.activeKeyword.isEmpty()

    BackHandler(enabled = !isHome) {
        focusManager.clearFocus()
        viewModel.clearSearch()
    }

    val bottomInset = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val dockClearance = 104.dp + bottomInset

    // Pure calm canvas — zero fake neon/purple nebula orbs (Apple HIG restraint).
    Column(
        modifier = modifier
            .fillMaxSize()
            .background(scheme.pageBackground),
    ) {
        if (isHome) {
            PrismTopBar(
                title = {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        CiliBrandMark(stealth = state.incognitoMode, size = 24.dp)
                        Text(
                            text = "CiliCili",
                            style = PrismTypography.title1,
                            color = scheme.onSurface,
                        )
                        StealthModeBadge(visible = state.incognitoMode)
                    }
                },
                actions = {
                    val nodeSummary = if (state.healthySiteCount > 0) {
                        "${state.healthySiteCount}/${state.totalSiteCount}"
                    } else {
                        "${state.enabledSiteCount}/${state.totalSiteCount}"
                    }
                    val pillInteraction = remember { MutableInteractionSource() }
                    val pillPressed by pillInteraction.collectIsPressedAsState()
                    val pillScale by animateFloatAsState(
                        targetValue = if (pillPressed) 0.92f else 1f,
                        animationSpec = spring(dampingRatio = 0.62f, stiffness = 560f),
                        label = "nodePillScale",
                    )
                    Row(
                        modifier = Modifier
                            .height(36.dp)
                            .scale(pillScale)
                            .clip(PrismShape.full)
                            .background(LocalSurfaceLevel.current.next.colorOf(scheme))
                            .clickable(
                                interactionSource = pillInteraction,
                                indication = null,
                                onClick = onOpenSites,
                            )
                            .padding(horizontal = 11.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(7.dp)
                                .clip(CircleShape)
                                .background(
                                    if (state.healthySiteCount > 0) scheme.success
                                    else scheme.onSurfaceVariant.copy(alpha = 0.42f),
                                ),
                        )
                        Text(
                            text = nodeSummary,
                            style = PrismTypography.tabularCaption.copy(fontWeight = FontWeight.SemiBold),
                            color = scheme.onSurfaceVariant,
                            maxLines = 1,
                        )
                    }
                    BookmarksEntryBadge(
                        count = state.bookmarks.size,
                        onClick = { viewModel.setShowBookmarksSheet(true) },
                    )
                },
            )

            SearchHomeBody(
                state = state,
                showSortMenu = showSortMenu,
                dockClearance = dockClearance,
                onToggleSortMenu = { showSortMenu = it },
                onQueryChange = viewModel::onQueryChange,
                onSubmitSearch = {
                    focusManager.clearFocus()
                    viewModel.submitSearch()
                },
                onToggleIncognito = viewModel::toggleIncognito,
                onSelectOrToggleSort = viewModel::selectOrToggleSort,
                onClickHistory = { kw ->
                    focusManager.clearFocus()
                    viewModel.submitSearch(kw)
                },
                onDeleteHistory = viewModel::deleteHistoryItem,
                onClearHistory = viewModel::clearHistory,
            )
        } else {
            SearchResultsBody(
                state = state,
                showSortMenu = showSortMenu,
                showSizeMenu = showSizeMenu,
                dockClearance = dockClearance,
                onToggleSortMenu = { showSortMenu = it },
                onToggleSizeMenu = { showSizeMenu = it },
                onQueryChange = viewModel::onQueryChange,
                onSubmitSearch = {
                    focusManager.clearFocus()
                    viewModel.submitSearch()
                },
                onCancelSearch = viewModel::cancelSearch,
                onBackHome = {
                    focusManager.clearFocus()
                    viewModel.clearSearch()
                },
                onSelectOrToggleSort = viewModel::selectOrToggleSort,
                onSelectMinSize = viewModel::setMinSizeFilter,
                onSecondaryFilterChange = viewModel::onSecondaryFilterChange,
                onToggleSiteFilter = viewModel::toggleSiteFilter,
                onClearFilters = viewModel::clearSecondaryFilters,
                onOpenSiteStates = { showSiteStatusSheet = true },
                onResultClicked = viewModel::onResultClicked,
                onToggleBookmark = viewModel::toggleBookmark,
                onCopyClick = { viewModel.executeMagnetAction(it, MagnetIntentAction.COPY) },
                onDownloadClick = { viewModel.executeMagnetAction(it, MagnetIntentAction.OPEN_DOWNLOADER) },
                onLoadNextPage = viewModel::loadNextPage,
            )
        }
    }

    state.sheetItem?.let { item ->
        ResultActionBottomSheet(
            item = item,
            isBookmarked = state.bookmarkedKeys.contains(item.dedupKey),
            onDismiss = viewModel::dismissSheet,
            onToggleBookmark = { viewModel.toggleBookmark(item) },
            onCopyMagnet = { viewModel.executeMagnetAction(item, MagnetIntentAction.COPY) },
            onOpenDownloader = { viewModel.executeMagnetAction(item, MagnetIntentAction.OPEN_DOWNLOADER) },
        )
    }

    if (showSiteStatusSheet) {
        SiteStatusBottomSheet(
            siteStates = state.siteStates,
            selectedSiteName = state.selectedSiteName,
            onDismiss = { showSiteStatusSheet = false },
            onToggleSiteFilter = viewModel::toggleSiteFilter,
            onVerifyCf = { siteState, challengeUrl ->
                showSiteStatusSheet = false
                viewModel.openCfChallengeForSite(siteState.site, challengeUrl)
            },
        )
    }

    if (state.showBookmarksSheet) {
        BookmarksBottomSheet(
            bookmarks = state.bookmarks,
            incognitoMode = state.incognitoMode,
            resolvingDedupKey = state.resolvingDedupKey,
            onDismiss = { viewModel.setShowBookmarksSheet(false) },
            onCopyAllMagnets = viewModel::copyAllBookmarkedMagnets,
            onClearAll = viewModel::clearAllBookmarks,
            onCopyBookmark = { bookmark ->
                viewModel.executeBookmarkAction(bookmark, MagnetIntentAction.COPY)
            },
            onDownloadBookmark = { bookmark ->
                viewModel.executeBookmarkAction(bookmark, MagnetIntentAction.OPEN_DOWNLOADER)
            },
            onRemoveBookmark = viewModel::removeBookmark,
        )
    }

    state.cfChallengeTarget?.let { target ->
        CloudflareVerifyDialog(
            siteName = target.siteName,
            targetUrl = target.challengeUrl,
            onVerified = viewModel::onCfVerified,
            onDismiss = viewModel::dismissCfChallenge,
        )
    }
}

@Composable
private fun SearchHomeBody(
    state: SearchUiState,
    showSortMenu: Boolean,
    dockClearance: androidx.compose.ui.unit.Dp,
    onToggleSortMenu: (Boolean) -> Unit,
    onQueryChange: (String) -> Unit,
    onSubmitSearch: () -> Unit,
    onToggleIncognito: () -> Unit,
    onSelectOrToggleSort: (SortOption) -> Unit,
    onClickHistory: (String) -> Unit,
    onDeleteHistory: (String) -> Unit,
    onClearHistory: () -> Unit,
) {
    val scheme = PrismTheme.colors
    val haptic = LocalHapticFeedback.current
    val stealth = state.incognitoMode

    val cardColor by animateColorAsState(
        targetValue = if (stealth) scheme.stealthWash else LocalSurfaceLevel.current.next.colorOf(scheme),
        animationSpec = spring(stiffness = 380f),
        label = "heroCardColor",
    )

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(top = 18.dp, bottom = dockClearance),
        verticalArrangement = Arrangement.spacedBy(22.dp),
    ) {
        // Minimal Hero Search Command Stage (zero layout shift on stealth toggle)
        item(key = "home_hero_card") {
            // Strict iOS 26 separation: content cards remain pure matte borderless surfaces.
            PrismCard(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp),
                shape = PrismShape.xxl,
                colorOverride = cardColor,
                shadowElevation = 8.dp,
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    val hasQuery = state.query.isNotEmpty()
                    val submitInteraction = remember { MutableInteractionSource() }
                    val submitPressed by submitInteraction.collectIsPressedAsState()
                    val submitScale by animateFloatAsState(
                        targetValue = if (submitPressed) 0.89f else 1f,
                        animationSpec = spring(dampingRatio = 0.62f, stiffness = 560f),
                        label = "heroSubmitScale",
                    )

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(52.dp)
                            .clip(PrismShape.full)
                            .background(LocalSurfaceLevel.current.next.colorOf(scheme))
                            .padding(start = 18.dp, end = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        SearchLeadingGlyph(incognitoMode = stealth)

                        BasicTextField(
                            value = state.query,
                            onValueChange = onQueryChange,
                            modifier = Modifier.weight(1f),
                            singleLine = true,
                            textStyle = PrismTypography.bodyMedium.copy(color = scheme.onSurface),
                            cursorBrush = SolidColor(if (stealth) scheme.stealthInk else scheme.primary),
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                            keyboardActions = KeyboardActions(onSearch = { onSubmitSearch() }),
                            decorationBox = { inner ->
                                Box(contentAlignment = Alignment.CenterStart) {
                                    if (state.query.isEmpty()) {
                                        Crossfade(
                                            targetState = stealth,
                                            animationSpec = tween(200),
                                            label = "homePlaceholder",
                                        ) { isStealth ->
                                            Text(
                                                text = if (isStealth) "无痕搜索…" else "搜索…",
                                                style = PrismTypography.body,
                                                color = if (isStealth) {
                                                    scheme.stealthInk.copy(alpha = 0.78f)
                                                } else {
                                                    scheme.onSurfaceVariant
                                                },
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                            )
                                        }
                                    }
                                    inner()
                                }
                            },
                        )

                        AnimatedVisibility(
                            visible = hasQuery,
                            enter = fadeIn(tween(120)) + scaleIn(initialScale = 0.65f, animationSpec = spring(dampingRatio = 0.7f)),
                            exit = fadeOut(tween(100)) + scaleOut(targetScale = 0.65f),
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(22.dp)
                                    .clip(CircleShape)
                                    .background(scheme.onSurfaceVariant.copy(alpha = 0.22f))
                                    .clickable { onQueryChange("") },
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    imageVector = CiliIcons.Close,
                                    contentDescription = "清除",
                                    tint = scheme.onSurface,
                                    modifier = Modifier.size(11.dp),
                                )
                            }
                        }

                        Box(
                            modifier = Modifier
                                .size(40.dp)
                                .scale(submitScale)
                                .clip(CircleShape)
                                .background(
                                    if (stealth) scheme.stealthInk else scheme.primary,
                                )
                                .clickable(
                                    interactionSource = submitInteraction,
                                    indication = null,
                                    onClick = onSubmitSearch,
                                ),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = CiliIcons.Search,
                                contentDescription = "搜索",
                                tint = if (stealth) {
                                    if (scheme.isDark) Color(0xFF101322) else Color.White
                                } else {
                                    scheme.onPrimary
                                },
                                modifier = Modifier.size(18.dp),
                            )
                        }
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 2.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        val stealthInteraction = remember { MutableInteractionSource() }
                        val stealthPressed by stealthInteraction.collectIsPressedAsState()
                        val stealthScale by animateFloatAsState(
                            targetValue = if (stealthPressed) 0.90f else 1f,
                            animationSpec = spring(dampingRatio = 0.62f, stiffness = 560f),
                            label = "stealthToggleScale",
                        )
                        val stealthBg by animateColorAsState(
                            targetValue = if (stealth) {
                                scheme.stealthInk
                            } else {
                                LocalSurfaceLevel.current.next.colorOf(scheme)
                            },
                            animationSpec = spring(stiffness = 440f),
                            label = "stealthToggleBg",
                        )
                        Box(
                            modifier = Modifier
                                .size(36.dp)
                                .scale(stealthScale)
                                .clip(CircleShape)
                                .background(stealthBg)
                                .clickable(
                                    interactionSource = stealthInteraction,
                                    indication = null,
                                    onClick = {
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        onToggleIncognito()
                                    },
                                ),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = CiliIcons.Incognito,
                                contentDescription = "无痕模式",
                                tint = if (stealth) {
                                    if (scheme.isDark) Color(0xFF101322) else Color.White
                                } else {
                                    scheme.onSurfaceVariant
                                },
                                modifier = Modifier.size(18.dp),
                            )
                        }

                        Box {
                            val sortAnchor = rememberPrismPopupAnchor()
                            PrismPillChip(
                                text = state.sortOption.displayLabel(state.sortAscending),
                                selected = false,
                                onClick = { onToggleSortMenu(true) },
                                leadingIcon = CiliIcons.Sort,
                                height = 36.dp,
                                modifier = Modifier.prismPopupAnchor(sortAnchor),
                            )
                            SortDropdownMenu(
                                expanded = showSortMenu,
                                selected = state.sortOption,
                                ascending = state.sortAscending,
                                onDismiss = { onToggleSortMenu(false) },
                                onSelectOrToggle = onSelectOrToggleSort,
                                anchor = sortAnchor,
                                alignEnd = false,
                            )
                        }

                        Spacer(Modifier.weight(1f))

                        if (state.signalBars.isNotEmpty()) {
                            NodeSignalBars(
                                bars = state.signalBars,
                                modifier = Modifier.padding(end = 4.dp),
                            )
                        }
                    }
                }
            }
        }

        // Recent Search History (Inset Grouped Section)
        if (state.history.isNotEmpty()) {
            item(key = "home_history_section") {
                PrismGroupedSection(
                    title = "近期",
                    trailing = {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            StealthModeBadge(visible = stealth)
                            Text(
                                text = "清空",
                                style = PrismTypography.footnoteMedium.copy(fontWeight = FontWeight.SemiBold),
                                color = scheme.primary,
                                modifier = Modifier
                                    .clip(PrismShape.full)
                                    .clickable(onClick = onClearHistory)
                                    .padding(horizontal = 8.dp, vertical = 2.dp),
                            )
                        }
                    },
                ) {
                    state.history.forEachIndexed { idx, kw ->
                        if (idx > 0) {
                            PrismDivider(insetStart = 52.dp, insetEnd = 16.dp)
                        }
                        PrismListRow(
                            title = kw,
                            leading = {
                                Box(
                                    modifier = Modifier.size(24.dp),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Icon(
                                        imageVector = CiliIcons.History,
                                        contentDescription = null,
                                        tint = scheme.onSurfaceVariant,
                                        modifier = Modifier.size(18.dp),
                                    )
                                }
                            },
                            trailing = {
                                Box(
                                    modifier = Modifier
                                        .size(30.dp)
                                        .clip(CircleShape)
                                        .clickable { onDeleteHistory(kw) },
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Icon(
                                        imageVector = CiliIcons.Close,
                                        contentDescription = "删除",
                                        tint = scheme.onSurfaceVariant.copy(alpha = 0.72f),
                                        modifier = Modifier.size(14.dp),
                                    )
                                }
                            },
                            onClick = { onClickHistory(kw) },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SearchResultsBody(
    state: SearchUiState,
    showSortMenu: Boolean,
    showSizeMenu: Boolean,
    dockClearance: androidx.compose.ui.unit.Dp,
    onToggleSortMenu: (Boolean) -> Unit,
    onToggleSizeMenu: (Boolean) -> Unit,
    onQueryChange: (String) -> Unit,
    onSubmitSearch: () -> Unit,
    onCancelSearch: () -> Unit,
    onBackHome: () -> Unit,
    onSelectOrToggleSort: (SortOption) -> Unit,
    onSelectMinSize: (MinSizeFilter) -> Unit,
    onSecondaryFilterChange: (String) -> Unit,
    onToggleSiteFilter: (String?) -> Unit,
    onClearFilters: () -> Unit,
    onOpenSiteStates: () -> Unit,
    onResultClicked: (AggregatedMagnetItem) -> Unit,
    onToggleBookmark: (AggregatedMagnetItem) -> Unit,
    onCopyClick: (AggregatedMagnetItem) -> Unit,
    onDownloadClick: (AggregatedMagnetItem) -> Unit,
    onLoadNextPage: () -> Unit,
) {
    val scheme = PrismTheme.colors
    val stealth = state.incognitoMode
    val listState = rememberLazyListState()
    var userScrolledAway by remember(state.searchSessionId) { mutableStateOf(false) }
    var filterInputExpanded by remember(state.searchSessionId) { mutableStateOf(false) }
    val hasSecondaryFilter = state.secondaryFilterQuery.isNotBlank() || !state.selectedSiteName.isNullOrBlank()
    val hasAnyFilter = state.minSizeFilter != MinSizeFilter.ALL || hasSecondaryFilter

    // Track whether the user manually scrolled away from the top of the list.
    LaunchedEffect(listState, state.searchSessionId) {
        snapshotFlow { listState.isScrollInProgress to listState.firstVisibleItemIndex }
            .collect { (scrolling, firstIdx) ->
                if (scrolling && firstIdx > 0) {
                    userScrolledAway = true
                } else if (firstIdx == 0 && listState.firstVisibleItemScrollOffset == 0) {
                    userScrolledAway = false
                }
            }
    }

    // Reset list to top on new search session or explicit sort/filter changes.
    LaunchedEffect(
        state.searchSessionId,
        state.sortOption,
        state.sortAscending,
        state.minSizeFilter,
        state.selectedSiteName,
    ) {
        userScrolledAway = false
        listState.scrollToItem(0)
    }

    // Keep pinned at top during streaming arrivals until the user scrolls down manually.
    LaunchedEffect(state.displayedResults.firstOrNull()?.dedupKey, state.displayedResults.size) {
        if (!userScrolledAway && state.displayedResults.isNotEmpty()) {
            listState.scrollToItem(0)
        }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        // Pinned compact top search bar only — filter strip scrolls away with content (Scheme D)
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
                )
            },
            actions = {
                PrismFilledButton(
                    text = if (state.isSearching) "停止" else "搜索",
                    onClick = { if (state.isSearching) onCancelSearch() else onSubmitSearch() },
                    height = 40.dp,
                    containerColor = if (state.isSearching) scheme.onSurface else scheme.primary,
                    contentColor = if (state.isSearching) scheme.pageBackground else scheme.onPrimary,
                )
            },
        )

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

        val successCount = state.siteStates.count { it.status is SiteSearchStatus.Success }
        val cfCount = state.siteStates.count { it.status is SiteSearchStatus.ChallengeRequired }
        val results = state.displayedResults

        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(top = 4.dp, bottom = dockClearance),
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
                        val statusSummary = buildString {
                            append("${results.size} · ${successCount}站")
                            if (cfCount > 0) append(" · 盾$cfCount")
                        }
                        PrismPillChip(
                            text = statusSummary,
                            selected = false,
                            onClick = onOpenSiteStates,
                            leadingDotColor = if (cfCount > 0) scheme.warning else scheme.success,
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
                            )
                        }

                        Box {
                            val sizeAnchor = rememberPrismPopupAnchor()
                            val active = state.minSizeFilter != MinSizeFilter.ALL
                            PrismPillChip(
                                text = state.minSizeFilter.label,
                                selected = active,
                                onClick = { onToggleSizeMenu(true) },
                                height = 33.dp,
                                modifier = Modifier.prismPopupAnchor(sizeAnchor),
                            )
                            PrismDropdownMenu(
                                expanded = showSizeMenu,
                                onDismissRequest = { onToggleSizeMenu(false) },
                                anchor = sizeAnchor,
                                alignEnd = false,
                            ) {
                                MinSizeFilter.entries.forEach { filter ->
                                    PrismDropdownItem(
                                        text = filter.label,
                                        selected = filter == state.minSizeFilter,
                                        trailing = { PrismSelectionCheck(selected = filter == state.minSizeFilter) },
                                        onClick = {
                                            onSelectMinSize(filter)
                                            onToggleSizeMenu(false)
                                        },
                                    )
                                }
                            }
                        }

                        // Collapsible secondary filter icon toggle
                        val filterActive = filterInputExpanded || hasSecondaryFilter
                        Box(
                            modifier = Modifier
                                .size(33.dp)
                                .clip(CircleShape)
                                .background(
                                    if (filterActive) scheme.primary
                                    else LocalSurfaceLevel.current.next.colorOf(scheme),
                                )
                                .clickable { filterInputExpanded = !filterInputExpanded },
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = CiliIcons.Filter,
                                contentDescription = "筛选",
                                tint = if (filterActive) scheme.onPrimary else scheme.onSurface,
                                modifier = Modifier.size(15.dp),
                            )
                        }

                        state.siteStates.forEach { siteState ->
                            SiteProgressFilterCapsule(
                                siteState = siteState,
                                isSelected = state.selectedSiteName == siteState.site.name,
                                onClick = { onToggleSiteFilter(siteState.site.name) },
                            )
                        }
                    }

                    AnimatedVisibility(visible = filterInputExpanded || hasSecondaryFilter) {
                        SecondaryFilterToolbar(
                            secondaryQuery = state.secondaryFilterQuery,
                            selectedSiteName = state.selectedSiteName,
                            displayedCount = results.size,
                            totalCount = state.totalAggregatedCount,
                            onSecondaryQueryChange = onSecondaryFilterChange,
                            onClearSiteFilter = { onToggleSiteFilter(null) },
                        )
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
                            title = if (state.totalAggregatedCount > 0) {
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

private fun copyText(context: Context, text: String) {
    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
    cm.setPrimaryClip(ClipData.newPlainText("magnet", text))
}

private fun launchMagnetIntent(context: Context, magnetUri: String): Boolean {
    val intent = Intent(Intent.ACTION_VIEW, Uri.parse(magnetUri)).apply {
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
    return runCatching {
        context.startActivity(intent)
        true
    }.getOrDefault(false)
}
