package com.lanhan.cilicili

import android.graphics.Color as AndroidColor
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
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
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.lanhan.cilicili.data.local.AppSettings
import com.lanhan.cilicili.domain.model.ThemeMode
import com.lanhan.cilicili.ui.components.CiliIcons
import com.lanhan.cilicili.ui.prism.LiquidGlassKind
import com.lanhan.cilicili.ui.prism.LocalLiquidGlassBackdrop
import com.lanhan.cilicili.ui.prism.LocalOverlayGlassBackdrop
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
import com.lanhan.cilicili.ui.settings.SettingsDnsScreen
import com.lanhan.cilicili.ui.settings.SettingsEngineScreen
import com.lanhan.cilicili.ui.settings.SettingsRoutes
import com.lanhan.cilicili.ui.settings.SettingsScreen
import com.lanhan.cilicili.ui.settings.SettingsViewModel
import com.lanhan.cilicili.ui.sites.SitesScreen
import com.lanhan.cilicili.ui.sites.SitesViewModel
import com.lanhan.cilicili.ui.theme.CiliTheme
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

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val container = (application as CiliApplication).container

        setContent {
            val settings by container.settingsRepository.settingsFlow
                .collectAsStateWithLifecycle(initialValue = AppSettings())

            val darkTheme = when (settings.themeMode) {
                ThemeMode.SYSTEM -> isSystemInDarkTheme()
                ThemeMode.LIGHT -> false
                ThemeMode.DARK -> true
            }

            SideEffect {
                val barStyle = if (darkTheme) {
                    SystemBarStyle.dark(AndroidColor.TRANSPARENT)
                } else {
                    SystemBarStyle.light(AndroidColor.TRANSPARENT, AndroidColor.TRANSPARENT)
                }
                enableEdgeToEdge(statusBarStyle = barStyle, navigationBarStyle = barStyle)
            }

            CiliTheme(
                themeMode = settings.themeMode,
                colorStyle = settings.colorStyle,
                seedColorArgb = settings.seedColorArgb,
                pureBlack = settings.pureBlack,
                liquidGlass = settings.liquidGlass,
                dynamicColor = settings.dynamicColor,
            ) {
                CiliMainApp(
                    container = container,
                    liquidGlassEnabled = settings.liquidGlass,
                )
            }
        }
    }
}

@Composable
private fun CiliMainApp(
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

    val searchViewModel: SearchViewModel = viewModel(factory = SearchViewModel.Factory(container))
    val sitesViewModel: SitesViewModel = viewModel(factory = SitesViewModel.Factory(container))
    val settingsViewModel: SettingsViewModel = viewModel(factory = SettingsViewModel.Factory(container))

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
        com.lanhan.cilicili.ui.prism.LocalPrismOverlayHost provides overlayHostState,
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
                        SitesScreen(
                            viewModel = sitesViewModel,
                            snackbarHostState = snackbarHostState,
                        )
                    }
                    composable(TopRoute.SETTINGS.route) {
                        SettingsScreen(
                            viewModel = settingsViewModel,
                            snackbarHostState = snackbarHostState,
                            onOpenAppearance = { navController.navigate(SettingsRoutes.APPEARANCE) },
                            onOpenDns = { navController.navigate(SettingsRoutes.DNS) },
                            onOpenEngine = { navController.navigate(SettingsRoutes.ENGINE) },
                        )
                    }
                    composable(
                        route = SettingsRoutes.APPEARANCE,
                        enterTransition = { slideInHorizontally(tween(340, easing = AppleNavEasing)) { it } },
                        exitTransition = { slideOutHorizontally(tween(300, easing = AppleNavEasing)) { -it / 3 } + fadeOut(tween(260)) },
                        popEnterTransition = { slideInHorizontally(tween(300, easing = AppleNavEasing)) { -it / 3 } + fadeIn(tween(260)) },
                        popExitTransition = { slideOutHorizontally(tween(320, easing = AppleNavEasing)) { it } },
                    ) {
                        SettingsAppearanceScreen(
                            viewModel = settingsViewModel,
                            onBack = { navController.popBackStack() },
                        )
                    }
                    composable(
                        route = SettingsRoutes.DNS,
                        enterTransition = { slideInHorizontally(tween(340, easing = AppleNavEasing)) { it } },
                        exitTransition = { slideOutHorizontally(tween(300, easing = AppleNavEasing)) { -it / 3 } + fadeOut(tween(260)) },
                        popEnterTransition = { slideInHorizontally(tween(300, easing = AppleNavEasing)) { -it / 3 } + fadeIn(tween(260)) },
                        popExitTransition = { slideOutHorizontally(tween(320, easing = AppleNavEasing)) { it } },
                    ) {
                        SettingsDnsScreen(
                            viewModel = settingsViewModel,
                            onBack = { navController.popBackStack() },
                        )
                    }
                    composable(
                        route = SettingsRoutes.ENGINE,
                        enterTransition = { slideInHorizontally(tween(340, easing = AppleNavEasing)) { it } },
                        exitTransition = { slideOutHorizontally(tween(300, easing = AppleNavEasing)) { -it / 3 } + fadeOut(tween(260)) },
                        popEnterTransition = { slideInHorizontally(tween(300, easing = AppleNavEasing)) { -it / 3 } + fadeIn(tween(260)) },
                        popExitTransition = { slideOutHorizontally(tween(320, easing = AppleNavEasing)) { it } },
                    ) {
                        SettingsEngineScreen(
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
