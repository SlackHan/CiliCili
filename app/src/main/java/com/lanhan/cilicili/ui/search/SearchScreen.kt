package com.lanhan.cilicili.ui.search

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.lanhan.cilicili.ui.components.CloudflareVerifyDialog
import com.lanhan.cilicili.ui.prism.LiquidGlassKind
import com.lanhan.cilicili.ui.prism.LocalLiquidGlassEnabled
import com.lanhan.cilicili.ui.prism.LocalSurfaceLevel
import com.lanhan.cilicili.ui.prism.PrismFloatingHeaderScaffold
import com.lanhan.cilicili.ui.prism.PrismGlassSurface
import com.lanhan.cilicili.ui.prism.PrismShape
import com.lanhan.cilicili.ui.prism.PrismTopBar
import com.lanhan.cilicili.ui.prism.PrismTypography
import com.lanhan.cilicili.ui.prism.prismElasticPress
import com.lanhan.cilicili.ui.prism.rememberPrismElasticPressState
import com.lanhan.cilicili.ui.theme.PrismTheme

@Composable
fun SearchScreen(
    viewModel: SearchViewModel,
    snackbarHostState: SnackbarHostState,
    onOpenSites: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val latestDownloaderPackage by rememberUpdatedState(state.downloaderPackage)
    val context = LocalContext.current
    val focusManager = LocalFocusManager.current
    val scheme = PrismTheme.colors

    var showSiteStatusSheet by remember { mutableStateOf(false) }
    var showFilterSheet by remember { mutableStateOf(false) }
    var showSortMenu by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        viewModel.effects.collect { effect ->
            when (effect) {
                is SearchEffect.CopyToClipboard -> {
                    copyText(context, effect.text)
                    snackbarHostState.showSnackbar(effect.label)
                }
                is SearchEffect.OpenMagnet -> {
                    val opened = launchMagnetIntent(context, effect.magnetUri, latestDownloaderPackage)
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
    Box(
        modifier = modifier
            .fillMaxSize()
            .background(scheme.pageBackground),
    ) {
        if (isHome) {
            val glassEnabled = LocalLiquidGlassEnabled.current
            PrismFloatingHeaderScaffold(
                modifier = Modifier.fillMaxSize(),
                topBar = {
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
                            }
                        },
                        actions = {
                            val nodeSummary = if (state.healthySiteCount > 0) {
                                "${state.healthySiteCount}/${state.totalSiteCount}"
                            } else {
                                "${state.enabledSiteCount}/${state.totalSiteCount}"
                            }
                            val pillInteraction = remember { MutableInteractionSource() }
                            val pressState = rememberPrismElasticPressState()
                            val pillContent: @Composable () -> Unit = {
                                Row(
                                    modifier = Modifier
                                        .height(40.dp)
                                        .clickable(
                                            interactionSource = pillInteraction,
                                            indication = null,
                                            onClick = onOpenSites,
                                        )
                                        .padding(horizontal = 12.dp),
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
                            }
                            if (glassEnabled) {
                                PrismGlassSurface(
                                    modifier = Modifier
                                        .height(40.dp)
                                        .prismElasticPress(
                                            state = pressState,
                                            maxGrowth = 12.dp,
                                            pullEnabled = true,
                                            enableGlow = true,
                                        ),
                                    shape = PrismShape.full,
                                    kind = LiquidGlassKind.Pill,
                                    useLiveBackdrop = true,
                                    shadowElevation = if (scheme.isDark) 5.dp else 4.dp,
                                    touchGlowCenter = pressState.glowCenter,
                                    touchGlowStrength = 0.14f * pressState.glow.value * pressState.glow.value,
                                    touchGlowReachPx = 76f * (1f + 3f * pressState.glowSpread.value),
                                ) {
                                    pillContent()
                                }
                            } else {
                                Box(
                                    modifier = Modifier
                                        .height(40.dp)
                                        .prismElasticPress(state = pressState, maxGrowth = 10.dp, pullEnabled = false)
                                        .clip(PrismShape.full)
                                        .background(LocalSurfaceLevel.current.next.colorOf(scheme)),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    pillContent()
                                }
                            }
                            BookmarksEntryBadge(
                                count = state.bookmarks.size,
                                onClick = { viewModel.setShowBookmarksSheet(true) },
                            )
                        },
                    )
                },
            ) { topContentPadding ->
                SearchHomeBody(
                    state = state,
                    showSortMenu = showSortMenu,
                    topContentPadding = topContentPadding,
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
            }
        } else {
            SearchResultsBody(
                state = state,
                showSortMenu = showSortMenu,
                dockClearance = dockClearance,
                onToggleSortMenu = { showSortMenu = it },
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
                onOpenFilterSheet = { showFilterSheet = true },
                onRemoveFacetChip = viewModel::removeFacetChip,
                onToggleSiteFilter = viewModel::toggleSiteFilter,
                onClearFilters = viewModel::clearSecondaryFilters,
                onOpenSiteStates = { showSiteStatusSheet = true },
                onResultClicked = viewModel::onResultClicked,
                onToggleBookmark = viewModel::toggleBookmark,
                onCopyClick = { viewModel.executeMagnetAction(it, MagnetIntentAction.COPY) },
                onDownloadClick = { viewModel.executeMagnetAction(it, MagnetIntentAction.OPEN_DOWNLOADER) },
                onLoadNextPage = viewModel::loadNextPage,
                onApplyPendingResults = viewModel::applyPendingResults,
            )
        }
    }

    state.sheetItem?.let { item ->
        ResultActionBottomSheet(
            item = item,
            isBookmarked = state.bookmarkedKeys.contains(item.dedupKey),
            onDismiss = viewModel::dismissSheet,
            onToggleBookmark = { viewModel.toggleBookmark(item) },
            filePreview = state.sheetFiles,
            onCopyMagnet = { viewModel.executeMagnetAction(item, MagnetIntentAction.COPY) },
            onOpenDownloader = { viewModel.executeMagnetAction(item, MagnetIntentAction.OPEN_DOWNLOADER) },
            onOpenOriginalPage = item.primarySource.detailUrl.takeIf { it.startsWith("http") }?.let { url ->
                {
                    launchOriginalPage(context, url)
                }
            },
        )
    }

    if (showFilterSheet) {
        SearchFilterBottomSheet(
            initialFacets = state.facets,
            savedTerms = state.savedFilterTerms,
            relevantItems = state.relevantResults,
            isSearching = state.isSearching,
            hasAnyMultiSource = state.hasAnyMultiSource,
            hasAnySeeders = state.hasAnySeeders,
            missingDateCount = state.missingDateCount,
            onAddSavedTerm = viewModel::addSavedFilterTerm,
            onTogglePinTerm = viewModel::togglePinFilterTerm,
            onFlipTermPolarity = viewModel::flipFilterTermPolarity,
            onDeleteSavedTerm = viewModel::deleteFilterTerm,
            onApply = viewModel::applyFacets,
            onDismiss = { showFilterSheet = false },
        )
    }

    if (showSiteStatusSheet) {
        SiteStatusBottomSheet(
            siteStates = state.siteStates,
            selectedSiteNames = state.facets.selectedSiteNames,
            onDismiss = { showSiteStatusSheet = false },
            onToggleSiteFilter = viewModel::toggleSiteFilter,
            onVerifyCf = { siteState, challengeUrl ->
                showSiteStatusSheet = false
                viewModel.openCfChallengeForSite(siteState.site, challengeUrl)
            },
            onRetrySite = { siteState -> viewModel.retrySiteSearch(siteState.site.id) },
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
            proxyConfig = state.proxyConfig,
            onVerified = viewModel::onCfVerified,
            onDismiss = viewModel::dismissCfChallenge,
        )
    }
}
