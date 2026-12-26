package com.lanhan.cilicili.ui.prism

import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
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
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.lanhan.cilicili.ui.theme.PrismTheme
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sign

/**
 * Navigation item model for [PrismNavigationDock].
 */
data class PrismDockItem(
    val route: String,
    val label: String,
    val icon: ImageVector,
    val selectedIcon: ImageVector = icon,
)

// Exact layout & spring constants from FlClash `prism_ui/lib/navigation_dock.dart` (iOS 27 measured).
private val DockBarHeight = 62.dp
private val DockBarPadding = 4.dp
private val DockEdgeMargin = 21.dp
private val DockShadowRoom = 8.dp
private val DockMaxItemExtent = 86.dp
private val DockWidestPhone = 440.dp
private val DockIconSize = 25.dp
private val DockLabelGap = 1.dp
private val DockLabelSize = 10.sp
private val DockLabelLineHeight = 12.sp
private val DockContentLift = 1.dp
private val DockLensGrowth = 8.dp
private const val DockLensIconMagnify = 0.10f
private const val DockPressGrowth = 1f / 8f
private const val DockMaxPressGrowthDp = 16f
private const val DockOverdrag = 0.35f
private const val DockPullLimit = 7f / 32f
private const val DockPullStretch = 0.5f
private const val DockJellyStretch = 0.14f
private const val DockJellySquash = 0.10f
private const val DockJellyAspect = 1.0f
private const val DockLiftSnap = 0.975f
private const val DockLiftReleaseDelta = 0.04f
private val DockGlowReach = 28.dp
private const val DockGlowGrowth = 3f
private const val DockGlowPeak = 0.06f

internal fun dockRubberBand(overshoot: Float, limit: Float): Float {
    val pull = 1f - 1f / (abs(overshoot) * 0.55f / limit + 1f)
    return limit * pull * sign(overshoot)
}

private fun dockSaturate(value: Float): Float =
    1f - 2f / (exp(2f * value) + 1f)

/**
 * Single lockstep physics controller matching FlClash `prism_ui/lib/navigation_dock.dart`:
 * advances all 7 closed-form [ContinuousSpring] oscillators together in one `withFrameNanos`
 * loop so retargeting on every pointer move never drops a frame or resets momentum.
 */
private class DockPhysicsState(initialIndex: Float) {
    val lens = ContinuousSpring(initialIndex)
    val lift = ContinuousSpring(0f)
    val swell = ContinuousSpring(0f)
    val stretch = ContinuousSpring(0f)
    val jelly = ContinuousSpring(0f, restTolerance = 3e-3)
    val glow = ContinuousSpring(0f)
    val glowSpread = ContinuousSpring(0f)

    var pointerDown: Boolean = false
    var dropping: Boolean = false
    var isLoopRunning: Boolean = false
    var glowCenter by mutableStateOf<Offset?>(null)
    var wakeSignal by mutableIntStateOf(0)
    var frameTick by mutableLongStateOf(0L)

    val anyActive: Boolean
        get() = lens.isActive || lift.isActive || swell.isActive ||
            stretch.isActive || jelly.isActive || glow.isActive || glowSpread.isActive ||
            (dropping && !pointerDown)

    fun wake() {
        if (!isLoopRunning) {
            wakeSignal++
        }
    }

    fun step(dtSec: Double) {
        lens.advance(dtSec)
        lift.advance(dtSec)
        swell.advance(dtSec)
        stretch.advance(dtSec)
        glow.advance(dtSec)
        glowSpread.advance(dtSec)

        // Exact FlClash `_wobble`: stretch under speed, squash back during braking.
        val vel = lens.velocity
        val braking = maxOf(0.0, -lens.acceleration * sign(vel))
        val jellyTarget = (DockJellyStretch * dockSaturate((abs(vel) / 3.0).toFloat()) -
            DockJellySquash * dockSaturate((braking / 25.0).toFloat()))
        if (abs(jellyTarget - jelly.target) > 0.002f) {
            jelly.springTo(jellyTarget, DockSprings.Jelly)
        }
        jelly.advance(dtSec)

        // Exact FlClash `_dropLift`: keep lens elevated until fully risen AND arrived at destination.
        if (dropping && !pointerDown && lift.value >= DockLiftSnap &&
            abs(lens.target - lens.value) <= DockLiftReleaseDelta
        ) {
            dropping = false
            lift.springTo(0f, DockSprings.Lift)
        }

        frameTick++
    }
}

/**
 * Floating navigation dock modeled directly on FlClash `prism_ui/lib/navigation_dock.dart`:
 * - Compact centered capsule (`274.dp` for 3 destinations, `62.dp` height, `21.dp` edge margin)
 *   so items never stretch into a bulky full-width "three-segment" sausage.
 * - Two-part frosted `LiquidGlassStyle.pill` bar with soft `normal.y^4` top/bottom-only highlight.
 * - Sunk accent-tinted resting platter (tone `4.0` dark / `90.0` light at 85%), fading into a
 *   translucent droplet lens drawn directly in the inner `lensRect` coordinate space (zero drift).
 * - Lockstep closed-form spring physics (`ContinuousSpring` + `withFrameNanos`) preserving velocity
 *   across every pointer move, with acceleration-stretch / brake-squash jelly and delayed drop-lift.
 */
@Composable
fun PrismNavigationDock(
    items: List<PrismDockItem>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    if (items.isEmpty()) return
    val scheme = PrismTheme.colors
    val glassEnabled = LocalLiquidGlassEnabled.current
    val haptic = LocalHapticFeedback.current
    val density = LocalDensity.current
    val layoutDirection = LocalLayoutDirection.current
    val currentOnSelect by rememberUpdatedState(onSelect)
    val currentSelectedIndex by rememberUpdatedState(selectedIndex.coerceIn(0, items.lastIndex))

    val navBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val bottomMargin = maxOf(DockEdgeMargin, navBottom)
    val maxDockWidth = if (items.size >= 5) {
        DockWidestPhone - DockEdgeMargin * 2
    } else {
        DockMaxItemExtent * items.size + DockBarPadding * 4
    }

    val physics = remember { DockPhysicsState(selectedIndex.coerceIn(0, items.lastIndex).toFloat()) }

    LaunchedEffect(physics.wakeSignal) {
        if (!physics.anyActive) return@LaunchedEffect
        physics.isLoopRunning = true
        try {
            var lastNs = 0L
            while (physics.anyActive) {
                withFrameNanos { ns ->
                    val dt = frameDeltaSec(lastNs, ns)
                    lastNs = ns
                    physics.step(dt)
                }
            }
        } finally {
            physics.isLoopRunning = false
            if (physics.anyActive) {
                physics.wake()
            }
        }
    }

    LaunchedEffect(selectedIndex, items.size) {
        if (!physics.pointerDown) {
            val target = selectedIndex.coerceIn(0, items.lastIndex).toFloat()
            if (abs(physics.lens.target - target) > 0.001f) {
                physics.lens.springTo(target, DockSprings.Travel)
                physics.wake()
            }
        }
    }

    val barPaddingPx = with(density) { DockBarPadding.toPx() }
    val lensGrowthPx = with(density) { DockLensGrowth.toPx() }
    val maxPressGrowthPx = with(density) { DockMaxPressGrowthDp.dp.toPx() }
    val glowReachBasePx = with(density) { DockGlowReach.toPx() }
    val touchSlopPx = with(density) { 8.dp.toPx() }

    val restingPlatterColor = if (glassEnabled) {
        dockPlatterColor(scheme)
    } else {
        SurfaceLevel.floatingOf(scheme).next.colorOf(scheme)
    }

    val shadowStrength = if (scheme.isDark) 3.0f else 1.0f

    Box(
        modifier = modifier
            .fillMaxWidth()
            .padding(
                start = DockEdgeMargin,
                top = DockShadowRoom,
                end = DockEdgeMargin,
                bottom = bottomMargin,
            ),
        contentAlignment = Alignment.Center,
    ) {
        BoxWithConstraints(
            modifier = Modifier
                .widthIn(max = maxDockWidth)
                .fillMaxWidth()
                .height(DockBarHeight)
                .graphicsLayer {
                    @Suppress("UNUSED_VARIABLE")
                    val tick = physics.frameTick
                    val maxSide = maxOf(size.width, size.height, 1f)
                    val swell = 1f + physics.swell.value * min(DockPressGrowth * 2f, maxPressGrowthPx / maxSide)
                    val stretchX = physics.stretch.value
                    scaleX = swell * (1f + abs(stretchX) / maxOf(size.width, 1f) * DockPullStretch)
                    scaleY = swell
                    translationX = stretchX
                    transformOrigin = TransformOrigin.Center
                }
                .pointerInput(items.size, layoutDirection) {
                    val count = items.size
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        val barWidth = size.width.toFloat()
                        val barHeight = size.height.toFloat()
                        val span = (barWidth - barPaddingPx * 2f).coerceAtLeast(1f)
                        val lensW = (span + barPaddingPx * 2f * (count - 1)) / count
                        val overlap = if (count > 1) (lensW * count - span) / (count - 1) else 0f
                        val inset = overlap / 2f
                        val cellW = (lensW - overlap).coerceAtLeast(1f)
                        val lastIdx = count - 1

                        fun positionOf(localX: Float): Float {
                            val dirX = if (layoutDirection == LayoutDirection.Ltr) localX else barWidth - localX
                            val raw = ((dirX - barPaddingPx - inset) / cellW) - 0.5f
                            return when {
                                raw < 0f -> dockRubberBand(raw, DockOverdrag)
                                raw > lastIdx -> lastIdx + dockRubberBand(raw - lastIdx, DockOverdrag)
                                else -> raw
                            }
                        }

                        fun indexOf(pos: Float): Int =
                            pos.roundToInt().coerceIn(0, lastIdx)

                        physics.pointerDown = true
                        physics.dropping = false
                        val pressX = down.position.x
                        var pressedIndex = indexOf(positionOf(pressX))
                        var dragging = false
                        val tracker = VelocityTracker()
                        tracker.addPosition(down.uptimeMillis, down.position)

                        physics.glowCenter = down.position
                        physics.glowSpread.jumpTo(0f)
                        physics.glow.springTo(1f, DockSprings.GlowIn)
                        physics.swell.springTo(1f, DockSprings.Press)
                        physics.lift.springTo(1f, DockSprings.Lift)
                        physics.lens.springTo(pressedIndex.toFloat(), DockSprings.Travel)
                        physics.wake()

                        var pointerUp = false
                        var lastUpX = pressX
                        while (true) {
                            val event = awaitPointerEvent()
                            val change = event.changes.firstOrNull { it.id == down.id } ?: break
                            if (!change.pressed) {
                                pointerUp = true
                                lastUpX = change.position.x
                                tracker.addPosition(change.uptimeMillis, change.position)
                                break
                            }
                            if (change.positionChange() != Offset.Zero) {
                                tracker.addPosition(change.uptimeMillis, change.position)
                                physics.glowCenter = change.position
                                val curX = change.position.x
                                if (!dragging && abs(curX - pressX) >= touchSlopPx) {
                                    dragging = true
                                }
                                if (dragging) {
                                    change.consume()
                                    val overshoot = curX - curX.coerceIn(0f, barWidth)
                                    val limit = min(barWidth, barHeight) * DockPullLimit
                                    physics.stretch.springTo(dockRubberBand(overshoot, limit), DockSprings.Track)
                                    val pos = positionOf(curX)
                                    physics.lens.springTo(pos, DockSprings.Follow)
                                    physics.wake()
                                    val idx = indexOf(pos)
                                    if (idx != pressedIndex) {
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        pressedIndex = idx
                                    }
                                }
                            }
                        }

                        // Project a brief fling (0.1s) clamped to ±1 slot like FlClash `_fling`.
                        var commitIndex = pressedIndex
                        if (pointerUp && dragging) {
                            val dirSign = if (layoutDirection == LayoutDirection.Ltr) 1f else -1f
                            val vx = tracker.calculateVelocity().x * dirSign
                            val leadSlots = (vx / cellW) * 0.1f
                            val projected = (positionOf(lastUpX) + leadSlots)
                                .roundToInt()
                                .coerceIn((pressedIndex - 1).coerceAtLeast(0), (pressedIndex + 1).coerceAtMost(lastIdx))
                            if (projected != commitIndex) {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                commitIndex = projected
                            }
                        }

                        physics.pointerDown = false
                        physics.dropping = true
                        val targetIndex = if (pointerUp) commitIndex else currentSelectedIndex
                        physics.lens.springTo(targetIndex.toFloat(), DockSprings.Travel)
                        physics.stretch.springTo(0f, DockSprings.Press)
                        physics.swell.springTo(0f, DockSprings.Press)
                        physics.glow.springTo(0f, DockSprings.GlowOut)
                        physics.glowSpread.springTo(1f, DockSprings.GlowOut)
                        physics.wake()

                        if (pointerUp && targetIndex != currentSelectedIndex) {
                            currentOnSelect(targetIndex)
                        }
                    }
                },
        ) {
            @Suppress("UNUSED_VARIABLE")
            val tick = physics.frameTick

            val barWidthPx = with(density) { maxWidth.toPx() }
            val barHeightPx = with(density) { maxHeight.toPx() }
            val innerWidthPx = (barWidthPx - barPaddingPx * 2f).coerceAtLeast(1f)
            val innerHeightPx = (barHeightPx - barPaddingPx * 2f).coerceAtLeast(1f)
            val count = items.size
            val lensBaseWidthPx = (innerWidthPx + barPaddingPx * 2f * (count - 1)) / count
            val overlapPx = if (count > 1) (lensBaseWidthPx * count - innerWidthPx) / (count - 1) else 0f
            val insetPx = overlapPx / 2f
            val cellWidthPx = (lensBaseWidthPx - overlapPx).coerceAtLeast(1f)
            val insetDp = with(density) { insetPx.toDp() }
            val cellWidthDp = with(density) { cellWidthPx.toDp() }

            val lift = physics.lift.value.coerceIn(0f, 1f)
            val jelly = physics.jelly.value
            val pos = physics.lens.value
            val centerFromStartPx = insetPx + (pos + 0.5f) * cellWidthPx
            val growthPx = lensGrowthPx * 2f * lift
            val lensWidthPx = (lensBaseWidthPx + growthPx) * (1f + jelly)
            val lensHeightPx = (innerHeightPx + growthPx) * (1f - jelly * DockJellyAspect)
            val lensLeftPx = if (layoutDirection == LayoutDirection.Ltr) {
                centerFromStartPx - lensWidthPx / 2f
            } else {
                innerWidthPx - centerFromStartPx - lensWidthPx / 2f
            }
            val lensTopPx = (innerHeightPx - lensHeightPx) / 2f
            val lensRect = Rect(
                left = lensLeftPx,
                top = lensTopPx,
                right = lensLeftPx + lensWidthPx,
                bottom = lensTopPx + lensHeightPx,
            )

            // 1) Glass bar background (clipped strictly to the pill shape, carries two-part haze + rim).
            PrismGlassSurface(
                modifier = Modifier
                    .matchParentSize()
                    .then(
                        if (!glassEnabled) {
                            Modifier.prismSoftShadow(
                                elevation = 12.dp,
                                shape = PrismShape.full,
                                isDark = scheme.isDark,
                                ambientAlpha = 0.08f * shadowStrength,
                                spotAlpha = 0.04f * shadowStrength,
                            )
                        } else {
                            Modifier
                        },
                    ),
                shape = PrismShape.full,
                kind = LiquidGlassKind.Dock,
                useLiveBackdrop = true,
                touchGlowCenter = physics.glowCenter,
                touchGlowStrength = DockGlowPeak * physics.glow.value * physics.glow.value,
                touchGlowReachPx = glowReachBasePx * (1f + DockGlowGrowth * physics.glowSpread.value),
            ) {}

            // 2) Unclipped inner coordinate space: draw platter, lifted lens, and dual-layer clips
            //    directly in this single coordinate space using `lensRect` (zero layout-constraint clamping!).
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(DockBarPadding),
            ) {
                val lensCorner = CornerRadius(lensRect.height * 0.5f)

                // 2a) Resting platter (dark: sunk tone 4.0 @ 0.85; light: tone 90.0 @ 0.85); fades as lens lifts.
                val platterAlpha = if (glassEnabled) {
                    restingPlatterColor.alpha * (1f - lift)
                } else {
                    1f
                }
                if (platterAlpha > 0.005f) {
                    Spacer(
                        modifier = Modifier
                            .fillMaxSize()
                            .drawWithContent {
                                drawRoundRect(
                                    color = restingPlatterColor.copy(alpha = platterAlpha),
                                    topLeft = lensRect.topLeft,
                                    size = lensRect.size,
                                    cornerRadius = lensCorner,
                                )
                            },
                    )
                }

                // 2b) Lifted clear droplet lens drawn strictly at `lensRect` (breaks symmetrically ±8dp out).
                if (glassEnabled && lift > 1f / 255f) {
                    PrismLensGlass(
                        lensRect = lensRect,
                        lift = lift,
                        modifier = Modifier.fillMaxSize(),
                    )
                }

                val outsideClipPath = remember { Path().apply { fillType = PathFillType.EvenOdd } }
                val insideClipPath = remember { Path() }

                // 2c) Destinations OUTSIDE the lens (`onSurfaceVariant`), cut out with EvenOdd lens hole.
                DockDestinationsRow(
                    items = items,
                    insetDp = insetDp,
                    cellWidthDp = cellWidthDp,
                    tint = scheme.onSurfaceVariant,
                    iconScale = 1f,
                    modifier = Modifier
                        .fillMaxSize()
                        .drawWithContent {
                            val pad = with(density) { 24.dp.toPx() }
                            outsideClipPath.reset()
                            outsideClipPath.addRect(Rect(-pad, -pad, size.width + pad, size.height + pad))
                            outsideClipPath.addRoundRect(RoundRect(lensRect, lensCorner))
                            clipPath(outsideClipPath) {
                                this@drawWithContent.drawContent()
                            }
                        },
                )

                // 2d) Destinations INSIDE the lens (`primary`); only the icon scales gently so Chinese
                //     label strokes stay razor-aligned across the clip edge during horizontal sliding.
                DockDestinationsRow(
                    items = items,
                    insetDp = insetDp,
                    cellWidthDp = cellWidthDp,
                    tint = scheme.primary,
                    iconScale = 1f + DockLensIconMagnify * lift,
                    modifier = Modifier
                        .fillMaxSize()
                        .drawWithContent {
                            insideClipPath.reset()
                            insideClipPath.addRoundRect(RoundRect(lensRect, lensCorner))
                            clipPath(insideClipPath) {
                                this@drawWithContent.drawContent()
                            }
                        },
                )

                // 2e) Accessibility semantics overlay (zero visual output, preserves TalkBack focus & actions).
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = insetDp),
                ) {
                    items.forEachIndexed { index, item ->
                        Spacer(
                            modifier = Modifier
                                .width(cellWidthDp)
                                .fillMaxHeight()
                                .semantics {
                                    role = Role.Tab
                                    selected = index == selectedIndex
                                    onClick(label = item.label) {
                                        currentOnSelect(index)
                                        true
                                    }
                                },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun DockDestinationsRow(
    items: List<PrismDockItem>,
    insetDp: Dp,
    cellWidthDp: Dp,
    tint: Color,
    iconScale: Float,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier.padding(horizontal = insetDp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        items.forEach { item ->
            Box(
                modifier = Modifier
                    .width(cellWidthDp)
                    .fillMaxHeight(),
                contentAlignment = Alignment.Center,
            ) {
                Column(
                    modifier = Modifier.padding(start = 2.dp, end = 2.dp, bottom = DockContentLift),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(DockLabelGap),
                ) {
                    Icon(
                        imageVector = item.selectedIcon,
                        contentDescription = null,
                        tint = tint,
                        modifier = Modifier
                            .size(DockIconSize)
                            .graphicsLayer {
                                scaleX = iconScale
                                scaleY = iconScale
                            },
                    )
                    Text(
                        text = item.label,
                        style = PrismTypography.caption2.copy(
                            fontSize = DockLabelSize,
                            lineHeight = DockLabelLineHeight,
                            fontWeight = FontWeight.Medium,
                            letterSpacing = 0.sp,
                        ),
                        color = tint,
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}
