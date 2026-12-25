package com.lanhan.cilicili.ui.prism

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned

/**
 * Tracks a trigger control's live bounding rect and pristine [GraphicsLayer] snapshot
 * in root window coordinates so [PrismDropdownMenu] can hide the real control for the
 * entire open/return lifecycle and carry the full button (background, icon, and text)
 * inside the morphing glass droplet — mirroring FlClash `PopupAnchor._captureSource`.
 */
@Stable
class PrismPopupAnchorState(
    internal val snapshotLayer: GraphicsLayer? = null,
) {
    var boundsInRoot by mutableStateOf<Rect?>(null)
        internal set
    var sourceAlpha by mutableStateOf(1f)
        internal set
    @Volatile
    internal var freezeSnapshot: Boolean = false
    @Volatile
    internal var hasSnapshot: Boolean = false
}

@Composable
fun rememberPrismPopupAnchor(): PrismPopupAnchorState {
    val snapshotLayer = rememberGraphicsLayer()
    return remember(snapshotLayer) { PrismPopupAnchorState(snapshotLayer) }
}

fun Modifier.prismPopupAnchor(anchor: PrismPopupAnchorState): Modifier =
    this
        .onGloballyPositioned { coords ->
            if (coords.isAttached) {
                anchor.boundsInRoot = coords.boundsInRoot()
            }
        }
        .graphicsLayer {
            alpha = anchor.sourceAlpha
        }
        .drawWithContent {
            val layer = anchor.snapshotLayer
            if (layer != null && !anchor.freezeSnapshot && size.width > 0f && size.height > 0f) {
                layer.record {
                    this@drawWithContent.drawContent()
                }
                anchor.hasSnapshot = true
                drawLayer(layer)
            } else {
                drawContent()
            }
        }

internal enum class PrismOverlayLayer(val zOrder: Int) {
    Sheet(10),
    Alert(20),
    Menu(30),
}

@Stable
internal class PrismOverlayEntry(
    val id: Any,
    val layer: PrismOverlayLayer,
    content: @Composable () -> Unit,
    onBack: () -> Unit,
) {
    var content by mutableStateOf(content)
    var onBack by mutableStateOf(onBack)
}

/**
 * Same-window portal host rendered inside `MainActivity`'s root `Box`, above `NavHost`
 * and `PrismNavigationDock`.
 *
 * Rendering overlays in the same window lets menus, alerts, and floating sheets sample
 * the live [LocalOverlayGlassBackdrop] (page content + Dock underneath) with Android 13+
 * AGSL refraction/blur and eliminates Android `PopupWindow`/`Dialog` window-dim flashes.
 */
@Stable
class PrismOverlayHostState {
    internal val entries = mutableStateListOf<PrismOverlayEntry>()

    val hasActiveOverlay: Boolean
        get() = entries.isNotEmpty()

    /** Top-most overlay in paint order; System Back is delivered exclusively to this entry. */
    internal val topmostEntry: PrismOverlayEntry?
        get() = entries.lastOrNull()

    /**
     * Delivers System Back to the top-most overlay only. Lower layers stay mounted
     * until a later Back press after the current top entry is removed.
     */
    internal fun dispatchBackToTopmost(): Boolean {
        val top = topmostEntry ?: return false
        top.onBack()
        return true
    }

    internal fun upsert(
        id: Any,
        layer: PrismOverlayLayer,
        content: @Composable () -> Unit,
        onBack: () -> Unit,
    ) {
        val existing = entries.firstOrNull { it.id === id }
        if (existing != null) {
            existing.content = content
            existing.onBack = onBack
        } else {
            val entry = PrismOverlayEntry(id, layer, content, onBack)
            val insertAt = entries.indexOfFirst { it.layer.zOrder > layer.zOrder }
            if (insertAt >= 0) {
                entries.add(insertAt, entry)
            } else {
                entries.add(entry)
            }
        }
    }

    internal fun remove(id: Any) {
        entries.removeAll { it.id === id }
    }
}

val LocalPrismOverlayHost = compositionLocalOf<PrismOverlayHostState?> { null }

/**
 * Optional second backdrop source capturing both `NavHost` and floating `PrismNavigationDock`
 * exclusively when an overlay is mounted, incurring zero overhead during normal scrolling.
 */
val LocalOverlayGlassBackdrop = compositionLocalOf<LiquidGlassBackdropState?> { null }

@Composable
fun rememberPrismOverlayHost(): PrismOverlayHostState = remember { PrismOverlayHostState() }

/**
 * Renders active same-window overlays in strict layer order (`Sheet -> Alert -> Menu`)
 * and intercepts system Back for the topmost overlay.
 */
@Composable
fun PrismOverlayHost(
    hostState: PrismOverlayHostState,
    modifier: Modifier = Modifier,
) {
    val topEntry = hostState.topmostEntry
    BackHandler(enabled = topEntry != null) {
        hostState.dispatchBackToTopmost()
    }

    if (hostState.entries.isNotEmpty()) {
        Box(modifier = modifier.fillMaxSize()) {
            hostState.entries.forEach { entry ->
                androidx.compose.runtime.key(entry.id) {
                    entry.content()
                }
            }
        }
    }
}

/**
 * Helper to declaratively mount an overlay into [LocalPrismOverlayHost] while keeping
 * its lifecycle bound to the caller's composition.
 */
@Composable
internal fun RegisterPrismOverlay(
    id: Any,
    layer: PrismOverlayLayer,
    onBack: () -> Unit,
    content: @Composable () -> Unit,
) {
    val host = LocalPrismOverlayHost.current ?: error("PrismOverlayHost is missing in composition tree")
    SideEffect {
        host.upsert(id = id, layer = layer, content = content, onBack = onBack)
    }
    DisposableEffect(host, id) {
        onDispose {
            host.remove(id)
        }
    }
}
