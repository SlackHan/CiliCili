package com.lanhan.cilicili.ui.prism

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import com.lanhan.cilicili.ui.theme.PrismTheme
import kotlin.math.abs

/**
 * Floating iOS 27 / FlClash `snap_sheet.dart` bottom sheet inside [LocalPrismOverlayHost]:
 * - `8.dp` inset from left/right/bottom (`max(8.dp, navBottom)`) with `38.dp` continuous corners.
 * - Dark-mode `ElevatedSurfaceScope` lifts surfaces one tier above the page.
 * - Live scrim synchronized with spring progress + vertical rubber-band drag past top detent
 *   (`coefficient = 0.55`, `extent = 100.dp`) and `UIScrollView.DecelerationRate.fast` release
 *   projection (`0.099s`) via [NestedScrollConnection] and drag handle.
 */
@Composable
fun PrismBottomSheet(
    onDismissRequest: () -> Unit,
    skipPartiallyExpanded: Boolean = true,
    content: @Composable ColumnScope.() -> Unit,
) {
    val density = LocalDensity.current
    val overlayId = remember { Any() }
    val currentOnDismiss by rememberUpdatedState(onDismissRequest)
    val currentContent by rememberUpdatedState(content)

    val offsetSpring = remember { ContinuousSpring(1f, restTolerance = 1e-3) } // 1 = hidden, 0 = resting, <0 = overdrag up
    var isClosing by remember { mutableStateOf(false) }
    var isDragging by remember { mutableStateOf(false) }
    var sheetHeightPx by remember { mutableFloatStateOf(with(density) { 420.dp.toPx() }) }
    var wakeSignal by remember { mutableIntStateOf(0) }
    var frameTick by remember { mutableLongStateOf(0L) }
    var isLoopRunning by remember { mutableStateOf(false) }

    val rubberLimitPx = with(density) { SheetRubberBandExtentDp.dp.toPx() }
    val dismissThresholdFrac = SheetDismissThresholdFrac
    val flingDismissPxPerSec = with(density) { SheetFlingDismissVelocityDpPerSec.dp.toPx() }

    fun wake() {
        if (!isLoopRunning) wakeSignal++
    }

    fun dismissSmoothly() {
        if (isClosing) return
        isClosing = true
        offsetSpring.springTo(1f, OverlaySprings.SheetSettle)
        wake()
    }

    LaunchedEffect(Unit) {
        offsetSpring.jumpTo(1f)
        offsetSpring.springTo(0f, OverlaySprings.SheetSettle)
        wake()
    }

    LaunchedEffect(wakeSignal) {
        if (!offsetSpring.isActive && !isClosing) return@LaunchedEffect
        isLoopRunning = true
        try {
            var lastNs = 0L
            while (offsetSpring.isActive || isClosing) {
                withFrameNanos { ns ->
                    val dt = frameDeltaSec(lastNs, ns)
                    lastNs = ns
                    offsetSpring.advance(dt)
                    frameTick++
                }
                if (isClosing && (!offsetSpring.isActive || offsetSpring.value >= 0.985f)) {
                    offsetSpring.jumpTo(1f)
                    frameTick++
                    currentOnDismiss()
                    break
                }
            }
        } finally {
            isLoopRunning = false
        }
    }

    fun applyDragDeltaPx(dy: Float) {
        val curPx = offsetSpring.value * sheetHeightPx
        val rawPx = curPx + dy
        val clampedPx = sheetRubberBandOffsetPx(rawPx, rubberLimitPx)
        offsetSpring.jumpTo(sheetDragOffsetFraction(clampedPx, sheetHeightPx))
        frameTick++
    }

    fun releaseDrag(velocityYPxPerSec: Float) {
        isDragging = false
        val curPx = offsetSpring.value * sheetHeightPx
        if (
            shouldDismissBottomSheetRelease(
                curPx = curPx,
                velocityYPxPerSec = velocityYPxPerSec,
                sheetHeightPx = sheetHeightPx,
                dismissThresholdFrac = dismissThresholdFrac,
                flingThresholdPxPerSec = flingDismissPxPerSec,
            )
        ) {
            dismissSmoothly()
        } else {
            offsetSpring.springTo(0f, OverlaySprings.SheetSettle)
            wake()
        }
    }

    val nestedConnection = remember {
        object : NestedScrollConnection {
            override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                if (isClosing) return Offset.Zero
                // If sheet is already pulled down, consume upward drag to pull sheet back up first.
                if (offsetSpring.value > 0.001f && available.y < 0f && source == NestedScrollSource.UserInput) {
                    isDragging = true
                    applyDragDeltaPx(available.y)
                    return Offset(0f, available.y)
                }
                return Offset.Zero
            }

            override fun onPostScroll(
                consumed: Offset,
                available: Offset,
                source: NestedScrollSource,
            ): Offset {
                if (isClosing || source != NestedScrollSource.UserInput) return Offset.Zero
                if (available.y != 0f) {
                    isDragging = true
                    applyDragDeltaPx(available.y)
                    return Offset(0f, available.y)
                }
                return Offset.Zero
            }

            override suspend fun onPreFling(available: Velocity): Velocity {
                if (isDragging || abs(offsetSpring.value) > 0.002f) {
                    releaseDrag(available.y)
                    return available
                }
                return Velocity.Zero
            }

            override suspend fun onPostFling(consumed: Velocity, available: Velocity): Velocity {
                if (isDragging || abs(offsetSpring.value) > 0.002f) {
                    releaseDrag(available.y)
                }
                return Velocity.Zero
            }
        }
    }

    RegisterPrismOverlay(
        id = overlayId,
        layer = PrismOverlayLayer.Sheet,
        onBack = { dismissSmoothly() },
    ) {
        val baseScheme = PrismTheme.colors
        val navBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
        val statusTop = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
        val config = LocalConfiguration.current
        val maxCardHeight = (config.screenHeightDp.dp - statusTop - navBottom - 28.dp).coerceAtLeast(240.dp)
        val sheetShape = remember { SquircleShape(38.dp, cornerSmoothing = 0.65f) }
        val handleWidth by animateDpAsState(
            targetValue = if (isDragging) 48.dp else 36.dp,
            animationSpec = spring(dampingRatio = 0.65f, stiffness = 460f),
            label = "floatingSheetHandleW",
        )

        ElevatedSurfaceScope {
            val elevated = PrismTheme.colors
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .drawWithContent {
                        @Suppress("UNUSED_VARIABLE")
                        val tick = frameTick
                        val vis = (1f - offsetSpring.value).coerceIn(0f, 1f)
                        drawRect(color = baseScheme.scrim.copy(alpha = baseScheme.scrim.alpha * vis))
                        drawContent()
                    }
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = {
                            if (shouldDismissSheetOnScrimTap(isClosing)) dismissSmoothly()
                        },
                    ),
                contentAlignment = Alignment.BottomCenter,
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .imePadding()
                        .padding(
                            start = 8.dp,
                            end = 8.dp,
                            bottom = maxOf(8.dp, navBottom),
                        )
                        .heightIn(max = maxCardHeight)
                        .onSizeChanged {
                            if (it.height > 0) sheetHeightPx = it.height.toFloat()
                        }
                        .graphicsLayer {
                            @Suppress("UNUSED_VARIABLE")
                            val tick = frameTick
                            val frac = offsetSpring.value
                            val h = sheetHeightPx.coerceAtLeast(1f)
                            translationY = if (frac >= 0f) frac * (h + with(density) { 48.dp.toPx() }) else 0f
                            val stretch = if (frac < 0f) (1f + (-frac) * 0.08f).coerceAtMost(1.045f) else 1f
                            scaleY = stretch
                            scaleX = if (frac < 0f) (1f - (-frac) * 0.015f).coerceAtLeast(0.985f) else 1f
                            transformOrigin = TransformOrigin(0.5f, 1f)
                        }
                        .prismSoftShadow(
                            elevation = if (elevated.isDark) 24.dp else 18.dp,
                            shape = sheetShape,
                            isDark = elevated.isDark,
                            ambientAlpha = if (elevated.isDark) 0.34f else 0.14f,
                            spotAlpha = if (elevated.isDark) 0.24f else 0.10f,
                        )
                        .clip(sheetShape)
                        .background(elevated.pageBackground)
                        .drawWithContent {
                            drawContent()
                            val rimPath = sheetShape.toGlassPath(size, layoutDirection, density)
                            drawPath(
                                path = rimPath,
                                color = if (elevated.isDark) Color.White.copy(alpha = 0.09f) else Color.Black.copy(alpha = 0.05f),
                                style = Stroke(width = with(density) { 0.67.dp.toPx() }),
                            )
                        }
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                            onClick = {},
                        )
                        .nestedScroll(nestedConnection),
                ) {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        // Tactile grabber header draggable directly without scroll conflict.
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .pointerInput(Unit) {
                                    val tracker = VelocityTracker()
                                    awaitEachGesture {
                                        val down = awaitFirstDown(requireUnconsumed = false)
                                        tracker.resetTracking()
                                        tracker.addPosition(down.uptimeMillis, down.position)
                                        isDragging = true
                                        while (true) {
                                            val event = awaitPointerEvent()
                                            val change = event.changes.firstOrNull { it.id == down.id } ?: break
                                            if (!change.pressed) {
                                                tracker.addPosition(change.uptimeMillis, change.position)
                                                break
                                            }
                                            val dy = change.positionChange().y
                                            if (dy != 0f) {
                                                change.consume()
                                                tracker.addPosition(change.uptimeMillis, change.position)
                                                applyDragDeltaPx(dy)
                                            }
                                        }
                                        releaseDrag(tracker.calculateVelocity().y)
                                    }
                                }
                                .padding(top = 10.dp, bottom = 10.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(width = handleWidth, height = 4.dp)
                                    .clip(PrismShape.full)
                                    .background(elevated.onSurfaceVariant.copy(alpha = 0.30f)),
                            )
                        }
                        currentContent(this)
                    }
                }
            }
        }
    }
}

internal const val SheetDismissThresholdFrac = 0.30f
internal const val SheetFlingDismissVelocityDpPerSec = 1100f
internal const val SheetReleaseProjectionSec = 0.099f
internal const val SheetRubberBandExtentDp = 100f
internal const val SheetRubberBandCoefficient = 0.55f

/**
 * Snap-sheet release: dismiss when the `0.099s` projected offset exceeds 30% of
 * sheet height, or when the downward fling exceeds `1100.dp/s`.
 */
internal fun shouldDismissBottomSheetRelease(
    curPx: Float,
    velocityYPxPerSec: Float,
    sheetHeightPx: Float,
    dismissThresholdFrac: Float = SheetDismissThresholdFrac,
    flingThresholdPxPerSec: Float,
    projectionSec: Float = SheetReleaseProjectionSec,
): Boolean {
    val projectedPx = curPx + velocityYPxPerSec * projectionSec
    return projectedPx > sheetHeightPx * dismissThresholdFrac ||
        velocityYPxPerSec > flingThresholdPxPerSec
}

internal fun sheetRubberBandOffsetPx(
    rawPx: Float,
    rubberLimitPx: Float,
    coefficient: Float = SheetRubberBandCoefficient,
): Float {
    if (rawPx >= 0f) return rawPx
    return -rubberLimitPx * (1f - 1f / (abs(rawPx) * coefficient / rubberLimitPx + 1f))
}

internal fun sheetDragOffsetFraction(
    clampedPx: Float,
    sheetHeightPx: Float,
): Float = (clampedPx / sheetHeightPx.coerceAtLeast(1f)).coerceIn(-0.4f, 1.15f)

internal fun shouldDismissSheetOnScrimTap(isClosing: Boolean): Boolean = !isClosing
