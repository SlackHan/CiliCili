package com.lanhan.cilicili.ui.prism

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.junit4.ComposeContentTestRule
import androidx.compose.ui.test.onNodeWithTag
import com.lanhan.cilicili.domain.model.LiquidGlassMode
import com.lanhan.cilicili.domain.model.ThemeMode
import com.lanhan.cilicili.ui.theme.CiliTheme

/**
 * Shared Compose harness for overlay / dropdown interaction tests.
 *
 * Test classes reuse SDK 35 (already opened by [PrismLiquidGlassTierTest]) with a stub
 * [Application] and legacy SQLite so Robolectric 4.14.1 never starts
 * [com.lanhan.cilicili.CiliApplication] or opens a sixth SDK sandbox.
 */
internal object PrismComposeTags {
    const val PAGE = "prism_compose_page"
    const val ANCHOR = "prism_compose_anchor"
    const val OVERLAY_LOWER = "prism_overlay_lower"
    const val OVERLAY_TOP = "prism_overlay_top"
    const val OVERLAY_LOWER_SCRIM = "prism_overlay_lower_scrim"
    const val OVERLAY_TOP_SCRIM = "prism_overlay_top_scrim"
    const val SHEET_BODY = "prism_sheet_body"
}

@Composable
internal fun PrismComposeTestHost(
    liquidGlass: Boolean = false,
    liquidGlassMode: LiquidGlassMode = if (liquidGlass) LiquidGlassMode.ULTRA else LiquidGlassMode.NONE,
    content: @Composable () -> Unit,
) {
    val hostState = rememberPrismOverlayHost()
    CiliTheme(
        themeMode = ThemeMode.LIGHT,
        liquidGlassMode = liquidGlassMode,
    ) {
        CompositionLocalProvider(LocalPrismOverlayHost provides hostState) {
            Box(modifier = Modifier.fillMaxSize()) {
                content()
                PrismOverlayHost(hostState = hostState)
            }
        }
    }
}

@Composable
internal fun PrismTestOverlay(
    id: Any,
    layer: PrismOverlayLayer,
    label: String,
    contentTag: String,
    scrimTag: String,
    onDismiss: () -> Unit,
) {
    RegisterPrismOverlay(
        id = id,
        layer = layer,
        onBack = onDismiss,
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .testTag(scrimTag)
                .clickable(onClick = onDismiss),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = label,
                modifier = Modifier.testTag(contentTag),
            )
        }
    }
}

internal fun ComposeContentTestRule.advanceOverlayClock(millis: Long) {
    mainClock.advanceTimeBy(millis)
    waitForIdle()
}

internal fun ComposeContentTestRule.settleOverlayMotion(millis: Long = 800L) {
    waitForIdle()
    mainClock.advanceTimeBy(millis)
    waitForIdle()
}

@Composable
internal fun rememberOverlayId(): Any = remember { Any() }

internal fun ComposeContentTestRule.onTaggedNode(tag: String): SemanticsNodeInteraction =
    onNodeWithTag(tag, useUnmergedTree = true)
