package com.lanhan.cilicili.ui.navigation

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.LocalViewModelStoreOwner
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.lanhan.cilicili.di.AppContainer
import com.lanhan.cilicili.ui.components.CiliIcons
import com.lanhan.cilicili.ui.prism.LiquidGlassKind
import com.lanhan.cilicili.ui.prism.LocalLiquidGlassBackdrop
import com.lanhan.cilicili.ui.prism.LocalOverlayGlassBackdrop
import com.lanhan.cilicili.ui.prism.LocalPrismOverlayHost
import com.lanhan.cilicili.ui.prism.PrismDockItem
import com.lanhan.cilicili.ui.prism.PrismGlassSurface
import com.lanhan.cilicili.ui.prism.PrismMotion
import com.lanhan.cilicili.ui.prism.PrismNavigationDock
import com.lanhan.cilicili.ui.prism.PrismOverlayHost
import com.lanhan.cilicili.ui.prism.PrismShape
import com.lanhan.cilicili.ui.prism.PrismTypography
import com.lanhan.cilicili.ui.prism.liquidGlassBackdropSource
import com.lanhan.cilicili.ui.prism.rememberLiquidGlassBackdropState
import com.lanhan.cilicili.ui.prism.rememberPrismOverlayHost
import com.lanhan.cilicili.ui.search.SearchScreen
import com.lanhan.cilicili.ui.search.SearchViewModel
import com.lanhan.cilicili.ui.settings.SettingsAppearanceScreen
import com.lanhan.cilicili.ui.settings.SettingsDiagnosticsScreen
import com.lanhan.cilicili.ui.settings.SettingsDnsAdvancedScreen
import com.lanhan.cilicili.ui.settings.SettingsDnsScreen
import com.lanhan.cilicili.ui.settings.SettingsEngineAdvancedScreen
import com.lanhan.cilicili.ui.settings.SettingsEngineScreen
import com.lanhan.cilicili.ui.settings.SettingsPrivacyScreen
import com.lanhan.cilicili.ui.settings.SettingsRoutes
import com.lanhan.cilicili.ui.settings.SettingsScreen
import com.lanhan.cilicili.ui.settings.SettingsSubscriptionScreen
import com.lanhan.cilicili.ui.settings.SettingsViewModel
import com.lanhan.cilicili.ui.sites.SitesScreen
import com.lanhan.cilicili.ui.sites.SitesViewModel
import com.lanhan.cilicili.ui.theme.PrismTheme

private val AppleNavEasing = CubicBezierEasing(0.32f, 0.72f, 0f, 1f)

private enum class TopRoute(
    val route: String,
    val label: String,
    val icon: ImageVector,
    val selectedIcon: ImageVector,
) {
    SEARCH("search", "检索", CiliIcons.Search, CiliIcons.SearchSelected),
    SITES("sites", "节点", CiliIcons.Nodes, CiliIcons.NodesSelected),
    SETTINGS("settings", "设置", CiliIcons.Settings, CiliIcons.SettingsSelected),
}

private fun NavGraphBuilder.prismSubScreen(
    route: String,
    content: @Composable () -> Unit,
) {
    composable(
        route = route,
        enterTransition = { slideInHorizontally(tween(340, easing = AppleNavEasing)) { it } },
        exitTransition = { slideOutHorizontally(tween(300, easing = AppleNavEasing)) { -it / 3 } + fadeOut(tween(260)) },
        popEnterTransition = { slideInHorizontally(tween(300, easing = AppleNavEasing)) { -it / 3 } + fadeIn(tween(260)) },
        popExitTransition = { slideOutHorizontally(tween(320, easing = AppleNavEasing)) { it } },
    ) {
        content()
    }
}

@Composable
fun CiliMainApp(
    container: AppContainer,
    liquidGlassEnabled: Boolean,
) {
    val navController = rememberNavController()
    val snackbarHostState = remember { SnackbarHostState() }
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route ?: TopRoute.SEARCH.route
    val isTopLevelRoute = TopRoute.entries.any { it.route == currentRoute }
    val selectedIndex = when {
        currentRoute.startsWith("settings") -> TopRoute.SETTINGS.ordinal
        else -> TopRoute.entries.indexOfFirst { it.route == currentRoute }.coerceAtLeast(0)
    }

    val activityOwner = checkNotNull(LocalViewModelStoreOwner.current)
    val searchViewModel: SearchViewModel = viewModel(
        viewModelStoreOwner = activityOwner,
        factory = container.searchViewModelFactory(),
    )
    val settingsViewModel: SettingsViewModel = viewModel(
        viewModelStoreOwner = activityOwner,
        factory = container.settingsViewModelFactory(),
    )

    LaunchedEffect(settingsViewModel) {
        settingsViewModel.messages.collect { msg ->
            snackbarHostState.showSnackbar(msg)
        }
    }

    val backdropState = rememberLiquidGlassBackdropState()
    val overlayBackdropState = rememberLiquidGlassBackdropState()
    val overlayHostState = rememberPrismOverlayHost()
    val dockItems = remember {
        TopRoute.entries.map {
            PrismDockItem(
                route = it.route,
                label = it.label,
                icon = it.icon,
                selectedIcon = it.selectedIcon,
            )
        }
    }

    fun navigateTopLevel(target: TopRoute) {
        navController.navigate(target.route) {
            popUpTo(navController.graph.findStartDestination().id) {
                saveState = true
            }
            launchSingleTop = true
            restoreState = true
        }
    }

    CompositionLocalProvider(
        LocalLiquidGlassBackdrop provides backdropState,
        LocalOverlayGlassBackdrop provides overlayBackdropState,
        LocalPrismOverlayHost provides overlayHostState,
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(PrismTheme.colors.pageBackground),
        ) {
            // Outer capture layer (active strictly while an overlay is mounted) captures
            // both NavHost and the floating Dock so same-window menus, alerts, and sheets
            // refract & blur everything underneath with zero recursion.
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .liquidGlassBackdropSource(
                        state = overlayBackdropState,
                        enabled = liquidGlassEnabled && overlayHostState.hasActiveOverlay,
                    ),
            ) {
                // Content layer recorded as backdrop source for the sibling floating glass Dock.
                NavHost(
                    navController = navController,
                    startDestination = TopRoute.SEARCH.route,
                    modifier = Modifier
                        .fillMaxSize()
                        .liquidGlassBackdropSource(
                            state = backdropState,
                            enabled = liquidGlassEnabled,
                        ),
                    enterTransition = {
                        fadeIn(tween(PrismMotion.FadeTabDurationMs, easing = PrismMotion.FadeTabEasing))
                    },
                    exitTransition = {
                        fadeOut(tween(PrismMotion.FadeTabDurationMs, easing = PrismMotion.FadeTabEasing))
                    },
                ) {
                    composable(TopRoute.SEARCH.route) {
                        SearchScreen(
                            viewModel = searchViewModel,
                            snackbarHostState = snackbarHostState,
                            onOpenSites = { navigateTopLevel(TopRoute.SITES) },
                        )
                    }
                    composable(TopRoute.SITES.route) {
                        val sitesViewModel: SitesViewModel = viewModel(
                            viewModelStoreOwner = activityOwner,
                            factory = container.sitesViewModelFactory(),
                        )
                        SitesScreen(
                            viewModel = sitesViewModel,
                            snackbarHostState = snackbarHostState,
                        )
                    }
                    composable(TopRoute.SETTINGS.route) {
                        SettingsScreen(
                            viewModel = settingsViewModel,
                            onOpenRoute = { route, expandKey ->
                                if (expandKey != null) settingsViewModel.ensureSectionExpanded(expandKey)
                                navController.navigate(route)
                            },
                        )
                    }
                    prismSubScreen(SettingsRoutes.APPEARANCE) {
                        SettingsAppearanceScreen(
                            viewModel = settingsViewModel,
                            onBack = { navController.popBackStack() },
                        )
                    }
                    prismSubScreen(SettingsRoutes.DNS) {
                        SettingsDnsScreen(
                            viewModel = settingsViewModel,
                            onOpenAdvanced = { navController.navigate(SettingsRoutes.DNS_ADVANCED) },
                            onBack = { navController.popBackStack() },
                        )
                    }
                    prismSubScreen(SettingsRoutes.DNS_ADVANCED) {
                        SettingsDnsAdvancedScreen(
                            viewModel = settingsViewModel,
                            onBack = { navController.popBackStack() },
                        )
                    }
                    prismSubScreen(SettingsRoutes.ENGINE) {
                        SettingsEngineScreen(
                            viewModel = settingsViewModel,
                            onOpenAdvanced = { navController.navigate(SettingsRoutes.ENGINE_ADVANCED) },
                            onBack = { navController.popBackStack() },
                        )
                    }
                    prismSubScreen(SettingsRoutes.ENGINE_ADVANCED) {
                        SettingsEngineAdvancedScreen(
                            viewModel = settingsViewModel,
                            onBack = { navController.popBackStack() },
                        )
                    }
                    prismSubScreen(SettingsRoutes.SUBSCRIPTION) {
                        SettingsSubscriptionScreen(
                            viewModel = settingsViewModel,
                            onBack = { navController.popBackStack() },
                        )
                    }
                    prismSubScreen(SettingsRoutes.PRIVACY) {
                        SettingsPrivacyScreen(
                            viewModel = settingsViewModel,
                            onBack = { navController.popBackStack() },
                        )
                    }
                    prismSubScreen(SettingsRoutes.DIAGNOSTICS) {
                        SettingsDiagnosticsScreen(
                            viewModel = settingsViewModel,
                            onBack = { navController.popBackStack() },
                        )
                    }
                }

                // Floating capsule Snackbar positioned cleanly above the Dock (or bottom edge on sub-pages).
                SnackbarHost(
                    hostState = snackbarHostState,
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .navigationBarsPadding()
                        .padding(horizontal = 20.dp)
                        .padding(bottom = if (isTopLevelRoute) 86.dp else 20.dp),
                ) { data ->
                    PrismGlassSurface(
                        shape = PrismShape.full,
                        kind = LiquidGlassKind.Pill,
                        useLiveBackdrop = true,
                    ) {
                        Text(
                            text = data.visuals.message,
                            style = PrismTypography.subheadlineMedium,
                            color = PrismTheme.colors.onSurface,
                            modifier = Modifier.padding(horizontal = 18.dp, vertical = 12.dp),
                        )
                    }
                }

                // Sibling floating Liquid Glass navigation dock (hidden on settings sub-pages).
                AnimatedVisibility(
                    visible = isTopLevelRoute,
                    modifier = Modifier.align(Alignment.BottomCenter),
                    enter = fadeIn(tween(220, easing = AppleNavEasing)) +
                        slideInVertically(tween(280, easing = AppleNavEasing)) { it / 2 },
                    exit = fadeOut(tween(150, easing = AppleNavEasing)) +
                        slideOutVertically(tween(200, easing = AppleNavEasing)) { it / 2 },
                ) {
                    PrismNavigationDock(
                        items = dockItems,
                        selectedIndex = selectedIndex,
                        onSelect = { idx -> navigateTopLevel(TopRoute.entries[idx]) },
                    )
                }
            }

            // Same-window portal overlay host rendering Sheet -> Alert -> Menu above Dock & NavHost.
            PrismOverlayHost(hostState = overlayHostState)
        }
    }
}
