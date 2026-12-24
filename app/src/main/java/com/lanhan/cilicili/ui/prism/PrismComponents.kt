package com.lanhan.cilicili.ui.prism

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.scale
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.lanhan.cilicili.ui.components.CiliIcons
import com.lanhan.cilicili.ui.theme.PrismTheme
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sign
import kotlin.math.sin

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

private fun dockRubberBand(overshoot: Float, limit: Float): Float {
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
                    val dt = if (lastNs == 0L) 1.0 / 60.0 else (ns - lastNs) / 1_000_000_000.0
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
                            val outsidePath = Path().apply {
                                fillType = PathFillType.EvenOdd
                                addRect(Rect(-pad, -pad, size.width + pad, size.height + pad))
                                addRoundRect(RoundRect(lensRect, lensCorner))
                            }
                            clipPath(outsidePath) {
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
                            val insidePath = Path().apply {
                                addRoundRect(RoundRect(lensRect, lensCorner))
                            }
                            clipPath(insidePath) {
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

/**
 * Clean borderless top app bar with status bar safe-area insets.
 */
@Composable
fun PrismTopBar(
    modifier: Modifier = Modifier,
    navigationIcon: (@Composable () -> Unit)? = null,
    title: @Composable () -> Unit,
    actions: @Composable RowScope.() -> Unit = {},
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .statusBarsPadding()
            .height(58.dp)
            .padding(horizontal = 20.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.weight(1f),
        ) {
            navigationIcon?.invoke()
            title()
        }
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            content = actions,
        )
    }
}

/**
 * Circular action button using subtle fill or Liquid Glass sheen with tactile spring press.
 */
@Composable
fun PrismIconButton(
    icon: ImageVector,
    contentDescription: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    size: Dp = 40.dp,
    iconSize: Dp = 20.dp,
    tint: Color = PrismTheme.colors.onSurface,
    containerColor: Color? = null,
    useGlass: Boolean = true,
) {
    val scheme = PrismTheme.colors
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed) 0.90f else 1f,
        animationSpec = spring(dampingRatio = 0.62f, stiffness = 560f),
        label = "iconBtnScale",
    )

    if (useGlass) {
        PrismGlassSurface(
            modifier = modifier
                .size(size)
                .scale(scale),
            shape = PrismShape.circle,
            kind = LiquidGlassKind.BarButton,
            useLiveBackdrop = false,
            shadowElevation = if (scheme.isDark) 4.dp else 3.dp,
        ) {
            Box(
                modifier = Modifier
                    .size(size)
                    .clickable(
                        interactionSource = interactionSource,
                        indication = null,
                        role = Role.Button,
                        onClick = onClick,
                    ),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = contentDescription,
                    tint = tint,
                    modifier = Modifier.size(iconSize),
                )
            }
        }
    } else {
        val bg = containerColor ?: LocalSurfaceLevel.current.next.colorOf(scheme)
        Box(
            modifier = modifier
                .size(size)
                .scale(scale)
                .clip(PrismShape.circle)
                .background(bg)
                .clickable(
                    interactionSource = interactionSource,
                    indication = ripple(color = scheme.onSurface.copy(alpha = 0.10f)),
                    role = Role.Button,
                    onClick = onClick,
                ),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = icon,
                contentDescription = contentDescription,
                tint = tint,
                modifier = Modifier.size(iconSize),
            )
        }
    }
}

/**
 * FlClash / iOS 26 inspired tactile toggle switch (`51×31.dp` capsule track):
 * - Smooth mid-crossing pill stretch (`sin(π * position)`),
 * - Elastic thumb swell on press (`25×25` → `34×24.dp`),
 * - Supports both taps (with a brief 180ms lens lift) and direct horizontal drags.
 */
@Composable
fun PrismSwitch(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    val scheme = PrismTheme.colors
    val haptic = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current
    val layoutDirection = LocalLayoutDirection.current
    val currentChecked by rememberUpdatedState(checked)
    val currentOnChanged by rememberUpdatedState(onCheckedChange)

    val toggleAnim = remember { Animatable(if (checked) 1f else 0f) }
    val pressAnim = remember { Animatable(0f) }
    var isDragging by remember { mutableStateOf(false) }
    var tapLiftJob by remember { mutableStateOf<kotlinx.coroutines.Job?>(null) }

    val toggleSpring = remember { spring<Float>(dampingRatio = 0.68f, stiffness = 460f) }
    val pressSpring = remember { spring<Float>(dampingRatio = 0.72f, stiffness = 700f) }

    LaunchedEffect(checked) {
        if (!isDragging) {
            val target = if (checked) 1f else 0f
            if (abs(toggleAnim.targetValue - target) > 0.001f) {
                toggleAnim.animateTo(target, toggleSpring)
            }
        }
    }

    val inactiveTrack = if (scheme.isDark) {
        Color.White.copy(alpha = 0.16f)
    } else {
        Color.Black.copy(alpha = 0.11f)
    }
    val progress = toggleAnim.value.coerceIn(0f, 1f)
    val lift = pressAnim.value.coerceIn(0f, 1f)
    val midStretch = sin(PI.toFloat() * progress)

    val trackColor = androidx.compose.ui.graphics.lerp(inactiveTrack, scheme.primary, progress)
    val knobColor = androidx.compose.ui.graphics.lerp(Color.White, scheme.onPrimary, progress)

    val trackW = 51.dp
    val trackH = 31.dp
    val restKnob = 25.dp
    val midKnobW = 33.dp
    val midKnobH = 22.dp
    val heldKnobW = 37.dp
    val heldKnobH = 25.dp

    val baseW = androidx.compose.ui.unit.lerp(restKnob, midKnobW, midStretch)
    val baseH = androidx.compose.ui.unit.lerp(restKnob, midKnobH, midStretch)
    val knobW = androidx.compose.ui.unit.lerp(baseW, heldKnobW, lift)
    val knobH = androidx.compose.ui.unit.lerp(baseH, heldKnobH, lift)
    val inset = (trackH - restKnob) / 2f
    val travelSpan = trackW - inset * 2f - restKnob
    val knobCenterX = inset + restKnob / 2f + travelSpan * toggleAnim.value
    val maxCenterX = trackW - knobW / 2f - 1.dp
    val minCenterX = knobW / 2f + 1.dp
    val clampedCenterX = knobCenterX.coerceIn(minOf(minCenterX, maxCenterX), maxOf(minCenterX, maxCenterX))

    val travelPx = with(density) { (trackW - trackH).toPx().coerceAtLeast(1f) }
    val touchSlopPx = with(density) { 6.dp.toPx() }

    Box(
        modifier = modifier
            .size(width = trackW, height = 36.dp)
            .alpha(if (enabled) 1f else 0.42f)
            .semantics {
                role = Role.Switch
                selected = checked
                onClick {
                    if (enabled) {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        currentOnChanged(!currentChecked)
                    }
                    enabled
                }
            }
            .pointerInput(enabled, layoutDirection) {
                if (!enabled) return@pointerInput
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    val startX = down.position.x
                    var dragging = false
                    tapLiftJob?.cancel()
                    scope.launch { pressAnim.animateTo(1f, pressSpring) }

                    var lastX = startX
                    var released = false
                    while (true) {
                        val event = awaitPointerEvent()
                        val change = event.changes.firstOrNull { it.id == down.id } ?: break
                        if (!change.pressed) {
                            released = true
                            break
                        }
                        val dx = change.position.x - lastX
                        lastX = change.position.x
                        if (!dragging && abs(change.position.x - startX) >= touchSlopPx) {
                            dragging = true
                            isDragging = true
                        }
                        if (dragging && dx != 0f) {
                            change.consume()
                            val dir = if (layoutDirection == LayoutDirection.Ltr) 1f else -1f
                            val next = (toggleAnim.value + (dx * dir) / travelPx).coerceIn(0f, 1f)
                            scope.launch { toggleAnim.snapTo(next) }
                        }
                    }

                    if (!dragging) {
                        if (released) {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            currentOnChanged(!currentChecked)
                            tapLiftJob?.cancel()
                            tapLiftJob = scope.launch {
                                delay(180L)
                                pressAnim.animateTo(0f, pressSpring)
                            }
                        } else {
                            scope.launch { pressAnim.animateTo(0f, pressSpring) }
                        }
                    } else {
                        isDragging = false
                        val nextChecked = toggleAnim.value >= 0.5f
                        scope.launch { pressAnim.animateTo(0f, pressSpring) }
                        if (released && nextChecked != currentChecked) {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            currentOnChanged(nextChecked)
                        } else {
                            val settle = if (currentChecked) 1f else 0f
                            scope.launch { toggleAnim.animateTo(settle, toggleSpring) }
                        }
                    }
                }
            },
        contentAlignment = Alignment.Center,
    ) {
        Box(
            modifier = Modifier
                .size(width = trackW, height = trackH)
                .clip(PrismShape.full)
                .background(trackColor),
        )
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(trackH)
                .drawWithContent {
                    val wPx = with(density) { knobW.toPx() }
                    val hPx = with(density) { knobH.toPx() }
                    val cxPx = with(density) { clampedCenterX.toPx() }
                    val leftPx = if (layoutDirection == LayoutDirection.Ltr) {
                        cxPx - wPx / 2f
                    } else {
                        size.width - cxPx - wPx / 2f
                    }
                    val topPx = (size.height - hPx) / 2f
                    val corner = CornerRadius(hPx * 0.5f)
                    // Soft elevated thumb shadow drawn cleanly behind the morphing knob.
                    drawRoundRect(
                        color = Color.Black.copy(alpha = (0.14f + 0.08f * lift)),
                        topLeft = Offset(leftPx, topPx + with(density) { 1.5.dp.toPx() }),
                        size = Size(wPx, hPx),
                        cornerRadius = corner,
                    )
                    drawRoundRect(
                        color = knobColor,
                        topLeft = Offset(leftPx, topPx),
                        size = Size(wPx, hPx),
                        cornerRadius = corner,
                    )
                },
        )
    }
}

/**
 * Calm iOS `UISegmentedControl`-inspired segmented picker with elevated neutral thumb lens,
 * spring physics, and horizontal drag scrubbing.
 */
@Composable
fun <T> PrismSegmentedControl(
    options: List<Pair<T, String>>,
    selected: T,
    onSelect: (T) -> Unit,
    modifier: Modifier = Modifier,
) {
    if (options.isEmpty()) return
    val scheme = PrismTheme.colors
    val haptic = LocalHapticFeedback.current
    val currentOnSelect by rememberUpdatedState(onSelect)
    val trackColor = if (LocalSurfaceLevel.current == SurfaceLevel.Page) {
        scheme.onSurface.copy(alpha = if (scheme.isDark) 0.11f else 0.07f)
    } else {
        LocalSurfaceLevel.current.next.colorOf(scheme)
    }
    val selectedIndex = options.indexOfFirst { it.first == selected }.coerceAtLeast(0)

    var draggingIdx by remember { mutableStateOf<Int?>(null) }
    var dragFraction by remember { mutableFloatStateOf(selectedIndex.toFloat()) }
    val isDragging = draggingIdx != null
    val activeIdx = (draggingIdx ?: selectedIndex).coerceIn(0, options.lastIndex)

    val thumbColor = if (scheme.isDark) {
        Color.White.copy(alpha = if (isDragging) 0.22f else 0.16f)
    } else {
        scheme.surfaceBright
    }

    BoxWithConstraints(
        modifier = modifier
            .fillMaxWidth()
            .height(40.dp)
            .clip(PrismShape.full)
            .background(trackColor)
            .padding(3.dp)
            .pointerInput(options.size) {
                var startX = 0f
                val slotW = size.width / options.size.toFloat()
                detectHorizontalDragGestures(
                    onDragStart = { offset ->
                        startX = offset.x
                        val idx = (offset.x / slotW).toInt().coerceIn(0, options.lastIndex)
                        draggingIdx = idx
                        dragFraction = idx.toFloat()
                    },
                    onHorizontalDrag = { change, dragAmount ->
                        change.consume()
                        startX += dragAmount
                        val raw = ((startX / slotW) - 0.5f).coerceIn(0f, options.lastIndex.toFloat())
                        dragFraction = raw
                        val idx = raw.roundToInt().coerceIn(0, options.lastIndex)
                        if (idx != draggingIdx) {
                            draggingIdx = idx
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        }
                    },
                    onDragEnd = {
                        val target = draggingIdx ?: selectedIndex
                        draggingIdx = null
                        currentOnSelect(options[target].first)
                    },
                    onDragCancel = {
                        draggingIdx = null
                    },
                )
            },
    ) {
        val segmentWidth = maxWidth / options.size
        val targetSlot = if (isDragging) dragFraction else selectedIndex.toFloat()
        val animatedSlot by animateFloatAsState(
            targetValue = targetSlot,
            animationSpec = spring(
                dampingRatio = if (isDragging) 0.85f else 0.80f,
                stiffness = if (isDragging) 780f else 420f,
            ),
            label = "segmentedThumb",
        )
        val thumbScale by animateFloatAsState(
            targetValue = if (isDragging) 1.03f else 1f,
            animationSpec = spring(dampingRatio = 0.72f, stiffness = 500f),
            label = "segmentedThumbScale",
        )

        Box(
            modifier = Modifier
                .offset(x = segmentWidth * animatedSlot)
                .width(segmentWidth)
                .fillMaxHeight()
                .scale(thumbScale)
                .prismSoftShadow(
                    elevation = 2.5.dp,
                    shape = PrismShape.full,
                    isDark = scheme.isDark,
                    ambientAlpha = 0.06f,
                    spotAlpha = 0.09f,
                )
                .clip(PrismShape.full)
                .background(thumbColor),
        )

        Row(modifier = Modifier.fillMaxWidth().fillMaxHeight()) {
            options.forEachIndexed { idx, (value, label) ->
                val isSelected = idx == activeIdx
                val textColor by animateColorAsState(
                    targetValue = if (isSelected) scheme.onSurface else scheme.onSurfaceVariant,
                    animationSpec = spring(stiffness = 440f),
                    label = "segText_$idx",
                )
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .clip(PrismShape.full)
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                            onClick = {
                                if (!isSelected) {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    currentOnSelect(value)
                                }
                            },
                        ),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = label,
                        style = PrismTypography.subheadlineMedium.copy(
                            fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
                        ),
                        color = textColor,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

/**
 * Modern capsule slider supporting both tap-to-seek and drag scrubbing, with active thumb pop
 * and haptic integer detents.
 */
@Composable
fun PrismSlider(
    label: String,
    valueText: String,
    value: Int,
    valueRange: IntRange,
    onValueChange: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val scheme = PrismTheme.colors
    val haptic = LocalHapticFeedback.current
    val currentValue by rememberUpdatedState(value)
    val currentCallback by rememberUpdatedState(onValueChange)
    val span = (valueRange.last - valueRange.first).coerceAtLeast(1)
    val targetFraction = ((value - valueRange.first).toFloat() / span.toFloat()).coerceIn(0f, 1f)
    val fraction by animateFloatAsState(
        targetValue = targetFraction,
        animationSpec = spring(dampingRatio = 0.85f, stiffness = 600f),
        label = "sliderFraction",
    )
    var isDragging by remember { mutableStateOf(false) }
    val thumbSize by animateDpAsState(
        targetValue = if (isDragging) 27.dp else 23.dp,
        animationSpec = spring(dampingRatio = 0.65f, stiffness = 520f),
        label = "sliderThumbSize",
    )

    fun mapOffsetToValue(xPx: Float, widthPx: Int, thumbPadPx: Float): Int {
        val usable = (widthPx - thumbPadPx).coerceAtLeast(1f)
        val f = ((xPx - thumbPadPx * 0.5f) / usable).coerceIn(0f, 1f)
        return (valueRange.first + f * span).roundToInt().coerceIn(valueRange.first, valueRange.last)
    }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = label,
                style = PrismTypography.bodyMedium,
                color = scheme.onSurface,
            )
            Text(
                text = valueText,
                style = PrismTypography.tabularSubheadline.copy(fontWeight = FontWeight.SemiBold),
                color = scheme.primary,
            )
        }

        BoxWithConstraints(
            modifier = Modifier
                .fillMaxWidth()
                .height(32.dp)
                .pointerInput(valueRange) {
                    detectTapGestures { offset ->
                        val mapped = mapOffsetToValue(offset.x, size.width, 24.dp.toPx())
                        if (mapped != currentValue) {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            currentCallback(mapped)
                        }
                    }
                }
                .pointerInput(valueRange) {
                    detectHorizontalDragGestures(
                        onDragStart = { offset ->
                            isDragging = true
                            val mapped = mapOffsetToValue(offset.x, size.width, 24.dp.toPx())
                            if (mapped != currentValue) {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                currentCallback(mapped)
                            }
                        },
                        onHorizontalDrag = { change, _ ->
                            change.consume()
                            val mapped = mapOffsetToValue(change.position.x, size.width, 24.dp.toPx())
                            if (mapped != currentValue) {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                currentCallback(mapped)
                            }
                        },
                        onDragEnd = { isDragging = false },
                        onDragCancel = { isDragging = false },
                    )
                },
            contentAlignment = Alignment.CenterStart,
        ) {
            val baseThumb = 23.dp
            val usableWidth = (maxWidth - baseThumb).coerceAtLeast(1.dp)
            val thumbCenterX = usableWidth * fraction + baseThumb / 2
            val thumbOffsetX = (thumbCenterX - thumbSize / 2).coerceIn(0.dp, (maxWidth - thumbSize).coerceAtLeast(0.dp))

            // Track background
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(6.dp)
                    .clip(PrismShape.full)
                    .background(scheme.surfaceContainerHighest),
            ) {
                Box(
                    modifier = Modifier
                        .width(thumbCenterX)
                        .fillMaxHeight()
                        .clip(PrismShape.full)
                        .background(scheme.primary),
                )
            }

            // Thumb
            Box(
                modifier = Modifier
                    .offset(x = thumbOffsetX)
                    .size(thumbSize)
                    .shadow(
                        elevation = if (isDragging) 5.dp else 3.dp,
                        shape = CircleShape,
                        ambientColor = Color.Black.copy(alpha = 0.22f),
                        spotColor = Color.Black.copy(alpha = 0.22f),
                    )
                    .clip(CircleShape)
                    .background(Color.White),
            )
        }
    }
}

/**
 * iOS 27 / FlClash inset grouped section (`listGroup = 26.dp` superellipse card).
 */
@Composable
fun PrismGroupedSection(
    modifier: Modifier = Modifier,
    title: String? = null,
    trailing: (@Composable () -> Unit)? = null,
    footer: String? = null,
    shadowElevation: Dp = 0.dp,
    content: @Composable ColumnScope.() -> Unit,
) {
    val scheme = PrismTheme.colors
    Column(modifier = modifier.fillMaxWidth()) {
        if (title != null || trailing != null) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 28.dp, vertical = 7.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (title != null) {
                    Text(
                        text = title,
                        style = PrismTypography.sectionHeader,
                        color = scheme.onSurfaceVariant,
                    )
                } else {
                    Spacer(Modifier.width(1.dp))
                }
                trailing?.invoke()
            }
        }

        PrismCard(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp),
            shape = PrismShape.listGroup,
            shadowElevation = shadowElevation,
        ) {
            Column(modifier = Modifier.fillMaxWidth(), content = content)
        }

        if (!footer.isNullOrBlank()) {
            Text(
                text = footer,
                style = PrismTypography.footnote,
                color = scheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 28.dp, vertical = 7.dp),
            )
        }
    }
}

/**
 * Minimal two-tier settings icon with zero extra background plate:
 * high-contrast inverted glyph (`onSurface`) directly on the card surface.
 */
@Composable
fun PrismGlyphBadge(
    icon: ImageVector,
    modifier: Modifier = Modifier,
    size: Dp = 24.dp,
    iconSize: Dp = 21.dp,
) {
    val scheme = PrismTheme.colors
    Box(
        modifier = modifier.size(size),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = scheme.onSurface.copy(alpha = 0.90f),
            modifier = Modifier.size(iconSize),
        )
    }
}

/**
 * Standard grouped list row with optional leading badge/icon, title, subtitle, and trailing widget.
 */
@Composable
fun PrismListRow(
    title: String,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    titleColor: Color = PrismTheme.colors.onSurface,
    leading: (@Composable () -> Unit)? = null,
    trailing: (@Composable () -> Unit)? = null,
    onClick: (() -> Unit)? = null,
    enabled: Boolean = true,
    minHeight: Dp = 52.dp,
    verticalPadding: Dp = 12.dp,
) {
    val scheme = PrismTheme.colors
    val clickMod = if (onClick != null) {
        Modifier.clickable(
            enabled = enabled,
            interactionSource = remember { MutableInteractionSource() },
            indication = ripple(color = scheme.onSurface.copy(alpha = if (scheme.isDark) 0.10f else 0.07f)),
            onClick = onClick,
        )
    } else {
        Modifier
    }

    Row(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = minHeight)
            .then(clickMod)
            .padding(horizontal = 16.dp, vertical = verticalPadding),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        leading?.invoke()
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(
                text = title,
                style = PrismTypography.bodyMedium,
                color = if (enabled) titleColor else scheme.onSurfaceVariant,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            if (!subtitle.isNullOrBlank()) {
                Text(
                    text = subtitle,
                    style = PrismTypography.footnote,
                    color = scheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        trailing?.invoke()
    }
}

/**
 * Trailing checkmark for selected rows inside a grouped list (no heavy tinted row fill).
 */
@Composable
fun PrismSelectionCheck(
    selected: Boolean,
    modifier: Modifier = Modifier,
) {
    if (!selected) return
    Icon(
        imageVector = CiliIcons.Check,
        contentDescription = "已选择",
        tint = PrismTheme.colors.primary,
        modifier = modifier.size(20.dp),
    )
}

/**
 * Filled circular badge checkmark for selected standalone cards or color swatches.
 */
@Composable
fun PrismSelectionBadge(
    selected: Boolean,
    modifier: Modifier = Modifier,
    size: Dp = 20.dp,
    badgeColor: Color = PrismTheme.colors.primary,
    checkColor: Color = PrismTheme.colors.onPrimary,
) {
    if (!selected) return
    Box(
        modifier = modifier
            .size(size)
            .clip(CircleShape)
            .background(badgeColor),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = CiliIcons.Check,
            contentDescription = "已选择",
            tint = checkColor,
            modifier = Modifier.size(size * 0.65f),
        )
    }
}

/**
 * Capsule primary filled action button with tactile spring press scale & fade.
 */
@Composable
fun PrismFilledButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    containerColor: Color = PrismTheme.colors.primary,
    contentColor: Color = PrismTheme.colors.onPrimary,
    height: Dp = 44.dp,
    leadingIcon: ImageVector? = null,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val alpha by animateFloatAsState(
        targetValue = when {
            !enabled -> 0.42f
            pressed -> 0.84f
            else -> 1f
        },
        animationSpec = spring(stiffness = 620f),
        label = "filledBtnAlpha",
    )
    val scale by animateFloatAsState(
        targetValue = if (pressed && enabled) 0.96f else 1f,
        animationSpec = spring(dampingRatio = 0.62f, stiffness = 560f),
        label = "filledBtnScale",
    )

    Box(
        modifier = modifier
            .height(height)
            .scale(scale)
            .alpha(alpha)
            .clip(PrismShape.full)
            .background(containerColor)
            .clickable(
                enabled = enabled,
                interactionSource = interactionSource,
                indication = null,
                role = Role.Button,
                onClick = onClick,
            )
            .padding(horizontal = 18.dp),
        contentAlignment = Alignment.Center,
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            if (leadingIcon != null) {
                Icon(
                    imageVector = leadingIcon,
                    contentDescription = null,
                    tint = contentColor,
                    modifier = Modifier.size(16.dp),
                )
            }
            Text(
                text = text,
                style = PrismTypography.subheadlineMedium.copy(fontWeight = FontWeight.SemiBold),
                color = contentColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

/**
 * Capsule neutral secondary button automatically stepping one level above its parent surface,
 * with tactile spring press scale & fade.
 */
@Composable
fun PrismTonalButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    contentColor: Color = PrismTheme.colors.onSurface,
    containerColor: Color? = null,
    height: Dp = 44.dp,
    leadingIcon: ImageVector? = null,
) {
    val scheme = PrismTheme.colors
    val bg = containerColor ?: LocalSurfaceLevel.current.next.colorOf(scheme)
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val alpha by animateFloatAsState(
        targetValue = when {
            !enabled -> 0.42f
            pressed -> 0.80f
            else -> 1f
        },
        animationSpec = spring(stiffness = 620f),
        label = "tonalBtnAlpha",
    )
    val scale by animateFloatAsState(
        targetValue = if (pressed && enabled) 0.96f else 1f,
        animationSpec = spring(dampingRatio = 0.62f, stiffness = 560f),
        label = "tonalBtnScale",
    )

    Box(
        modifier = modifier
            .height(height)
            .scale(scale)
            .alpha(alpha)
            .clip(PrismShape.full)
            .background(bg)
            .clickable(
                enabled = enabled,
                interactionSource = interactionSource,
                indication = null,
                role = Role.Button,
                onClick = onClick,
            )
            .padding(horizontal = 16.dp),
        contentAlignment = Alignment.Center,
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            if (leadingIcon != null) {
                Icon(
                    imageVector = leadingIcon,
                    contentDescription = null,
                    tint = contentColor,
                    modifier = Modifier.size(16.dp),
                )
            }
            Text(
                text = text,
                style = PrismTypography.subheadlineMedium.copy(fontWeight = FontWeight.SemiBold),
                color = contentColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

/**
 * Borderless capsule pill chip with fluid color transitions, spring press feedback,
 * and optional subtle status dot breathing.
 */
@Composable
fun PrismPillChip(
    text: String,
    selected: Boolean = false,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    leadingDotColor: Color? = null,
    pulseDot: Boolean = false,
    leadingIcon: ImageVector? = null,
    selectedContainerColor: Color = PrismTheme.colors.primary,
    selectedContentColor: Color = PrismTheme.colors.onPrimary,
    unselectedContainerColor: Color? = null,
    unselectedContentColor: Color = PrismTheme.colors.onSurface,
    height: Dp = 32.dp,
) {
    val scheme = PrismTheme.colors
    val targetBg = if (selected) {
        selectedContainerColor
    } else {
        unselectedContainerColor ?: LocalSurfaceLevel.current.next.colorOf(scheme)
    }
    val targetFg = if (selected) selectedContentColor else unselectedContentColor
    val bg by animateColorAsState(
        targetValue = targetBg,
        animationSpec = spring(stiffness = 440f),
        label = "chipBg",
    )
    val fg by animateColorAsState(
        targetValue = targetFg,
        animationSpec = spring(stiffness = 440f),
        label = "chipFg",
    )
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed) 0.94f else 1f,
        animationSpec = spring(dampingRatio = 0.62f, stiffness = 560f),
        label = "chipScale",
    )

    val dotAlpha = if (pulseDot) {
        val transition = rememberInfiniteTransition(label = "chipDotPulse")
        val a by transition.animateFloat(
            initialValue = 1f,
            targetValue = 0.28f,
            animationSpec = infiniteRepeatable(
                animation = tween(720, easing = LinearEasing),
                repeatMode = RepeatMode.Reverse,
            ),
            label = "dotAlpha",
        )
        a
    } else {
        1f
    }

    Box(
        modifier = modifier
            .height(height)
            .scale(scale)
            .clip(PrismShape.full)
            .background(bg)
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                onClick = onClick,
            )
            .padding(horizontal = 12.dp),
        contentAlignment = Alignment.Center,
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp),
        ) {
            if (leadingDotColor != null) {
                Box(
                    modifier = Modifier
                        .size(7.dp)
                        .alpha(dotAlpha)
                        .clip(CircleShape)
                        .background(leadingDotColor),
                )
            }
            if (leadingIcon != null) {
                Icon(
                    imageVector = leadingIcon,
                    contentDescription = null,
                    tint = fg,
                    modifier = Modifier.size(14.dp),
                )
            }
            Text(
                text = text,
                style = PrismTypography.footnoteMedium.copy(
                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                    fontFeatureSettings = "tnum",
                ),
                color = fg,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

/**
 * Same-window floating Prism dropdown menu ported directly from FlClash `prism_ui/lib/popup.dart`:
 * - Renders inside [LocalPrismOverlayHost] (same Window as `NavHost` + `Dock`) so live Android 13+
 *   AGSL refraction, Gaussian blur, and contrast softening apply seamlessly over real content.
 * - Opens on `OverlaySprings.PopupOpen` (`k=400, ζ=0.754`, ~2.8% overshoot) + delayed corner
 *   relaxation (`k=324, ζ=0.75`, capsule -> `20.dp` card) and subtle vertical `riseAndFall` dip.
 * - Closes bidirectionally via `OverlaySprings.PopupDroplet` (`k=165, ζ=0.80`), fading rows
 *   quickly while shrinking and gliding the frosted droplet right back into its trigger anchor.
 */
@Composable
fun PrismDropdownMenu(
    expanded: Boolean,
    onDismissRequest: () -> Unit,
    modifier: Modifier = Modifier,
    anchor: PrismPopupAnchorState? = null,
    alignEnd: Boolean = true,
    anchorIcon: ImageVector? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    val host = LocalPrismOverlayHost.current
    val overlayId = remember { Any() }
    val density = LocalDensity.current
    val currentOnDismiss by rememberUpdatedState(onDismissRequest)
    val currentContent by rememberUpdatedState(content)
    val currentAnchor by rememberUpdatedState(anchor)

    val fallbackAnchor = remember { PrismPopupAnchorState() }
    if (anchor == null) {
        Spacer(
            modifier = Modifier
                .size(0.dp)
                .onGloballyPositioned { coords ->
                    if (coords.isAttached) {
                        val parent = coords.parentLayoutCoordinates
                        fallbackAnchor.boundsInRoot = parent?.boundsInRoot() ?: coords.boundsInRoot()
                    }
                },
        )
    }

    var isMounted by remember { mutableStateOf(expanded) }
    var isClosing by remember { mutableStateOf(false) }
    var returnStartScale by remember { mutableFloatStateOf(1f) }
    val openSpring = remember { ContinuousSpring(0f, restTolerance = 1e-3) }
    val cornerSpring = remember { ContinuousSpring(1f, restTolerance = 1e-3) }
    val returnSpring = remember { ContinuousSpring(0f, restTolerance = 1e-3) }
    var elapsedSec by remember { mutableFloatStateOf(0f) }
    var wakeSignal by remember { mutableIntStateOf(0) }
    var frameTick by remember { mutableLongStateOf(0L) }
    var isLoopRunning by remember { mutableStateOf(false) }
    var cornerStarted by remember { mutableStateOf(false) }

    androidx.compose.runtime.DisposableEffect(anchor) {
        onDispose {
            anchor?.sourceAlpha = 1f
        }
    }

    fun wake() {
        if (!isLoopRunning) wakeSignal++
    }

    LaunchedEffect(expanded) {
        if (expanded) {
            isMounted = true
            isClosing = false
            returnStartScale = 1f
            elapsedSec = 0f
            cornerStarted = false
            openSpring.jumpTo(0f)
            cornerSpring.jumpTo(1f)
            returnSpring.jumpTo(0f)
            openSpring.springTo(1f, OverlaySprings.PopupOpen)
            wake()
        } else if (isMounted && !isClosing) {
            isClosing = true
            returnStartScale = openSpring.value.coerceIn(0.20f, 1.04f)
            elapsedSec = 0f
            returnSpring.jumpTo(0f)
            returnSpring.springTo(1f, OverlaySprings.PopupDroplet)
            wake()
        }
    }

    LaunchedEffect(wakeSignal) {
        if (!openSpring.isActive && !cornerSpring.isActive && !returnSpring.isActive && !(isClosing && isMounted)) {
            return@LaunchedEffect
        }
        isLoopRunning = true
        try {
            var lastNs = 0L
            while (openSpring.isActive || cornerSpring.isActive || returnSpring.isActive || isClosing) {
                withFrameNanos { ns ->
                    val dt = if (lastNs == 0L) 1.0 / 60.0 else (ns - lastNs) / 1_000_000_000.0
                    lastNs = ns
                    elapsedSec += dt.toFloat()
                    if (!isClosing && !cornerStarted && elapsedSec >= 0.07f) {
                        cornerStarted = true
                        cornerSpring.springTo(0f, OverlaySprings.PopupCorners)
                    }
                    if (!isClosing) {
                        openSpring.advance(dt)
                        cornerSpring.advance(dt)
                        if (anchorIcon != null) {
                            val settledOpen = openSpring.value.coerceIn(0f, 1f)
                            currentAnchor?.sourceAlpha = ((settledOpen - 0.18f) / 0.25f).coerceIn(0f, 1f)
                        }
                    } else {
                        returnSpring.advance(dt)
                        if (anchorIcon != null) {
                            val fadeU = ((elapsedSec / 0.5f - 0.68f) / 0.32f).coerceIn(0f, 1f)
                            currentAnchor?.sourceAlpha = fadeU * fadeU * (3f - 2f * fadeU)
                        }
                    }
                    frameTick++
                }
                if (isClosing && elapsedSec * 1000f >= OverlaySprings.PopupDropletDismissMs) {
                    currentAnchor?.sourceAlpha = 1f
                    isClosing = false
                    isMounted = false
                    break
                }
            }
        } finally {
            isLoopRunning = false
            if (!isMounted) {
                currentAnchor?.sourceAlpha = 1f
            }
        }
    }

    if (isMounted && host != null) {
        RegisterPrismOverlay(
            id = overlayId,
            layer = PrismOverlayLayer.Menu,
            onBack = { currentOnDismiss() },
        ) {
            val scheme = PrismTheme.colors
            val overlayBackdrop = LocalOverlayGlassBackdrop.current
            val screenMarginPx = with(density) { 16.dp.toPx() }
            // Exact FlClash `_anchorOverlap = 8.0` so the droplet flows directly out of its control.
            val anchorOverlapPx = with(density) { 8.dp.toPx() }
            val blendMaxPx = with(density) { 28.dp.toPx() }
            val cardRadiusPx = with(density) { 20.dp.toPx() }
            val statusTopPx = WindowInsets.statusBars.getTop(density).toFloat()
            val navBottomPx = WindowInsets.navigationBars.getBottom(density).toFloat()
            val config = LocalConfiguration.current
            val fallbackWidthPx = with(density) { config.screenWidthDp.dp.toPx() }
            val fallbackHeightPx = with(density) { config.screenHeightDp.dp.toPx() }

            var rootSize by remember { mutableStateOf(IntSize.Zero) }
            var cardSize by remember { mutableStateOf(IntSize.Zero) }

            val anchorRect = (currentAnchor ?: fallbackAnchor).boundsInRoot
            val rootW = if (rootSize.width > 0) rootSize.width.toFloat() else fallbackWidthPx
            val rootH = if (rootSize.height > 0) rootSize.height.toFloat() else fallbackHeightPx
            val cardW = cardSize.width.toFloat().coerceAtLeast(1f)
            val cardH = cardSize.height.toFloat().coerceAtLeast(1f)

            val placedTopLeft = if (anchorRect != null && cardSize != IntSize.Zero) {
                val rawX = if (alignEnd) anchorRect.right - cardW else anchorRect.left
                val x = rawX.coerceIn(screenMarginPx, (rootW - cardW - screenMarginPx).coerceAtLeast(screenMarginPx))
                val belowY = anchorRect.bottom - anchorOverlapPx
                val aboveY = anchorRect.top - cardH + anchorOverlapPx
                val maxBottom = rootH - navBottomPx - screenMarginPx
                val minTop = statusTopPx + screenMarginPx
                val y = when {
                    belowY + cardH <= maxBottom -> belowY
                    aboveY >= minTop -> aboveY
                    else -> (maxBottom - cardH).coerceAtLeast(minTop)
                }
                Offset(x, y)
            } else {
                Offset(
                    x = (rootW - cardW - screenMarginPx).coerceAtLeast(screenMarginPx),
                    y = statusTopPx + with(density) { 64.dp.toPx() },
                )
            }

            val cardRect = Rect(placedTopLeft, Size(cardW, cardH))
            val cardCenter = cardRect.center
            val anchorCenter = anchorRect?.center ?: Offset(cardCenter.x, placedTopLeft.y + 8f)
            val aW = anchorRect?.width ?: with(density) { 38.dp.toPx() }
            val aH = anchorRect?.height ?: with(density) { 38.dp.toPx() }
            val aMin = min(aW, aH)
            val beyondW = maxOf(0f, aW - aH)
            val beyondH = maxOf(0f, aH - aW)

            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .onSizeChanged { rootSize = it }
                    .pointerInput(Unit) {
                        awaitEachGesture {
                            val down = awaitFirstDown(requireUnconsumed = false)
                            if (down.position.x < placedTopLeft.x ||
                                down.position.x > placedTopLeft.x + cardW ||
                                down.position.y < placedTopLeft.y ||
                                down.position.y > placedTopLeft.y + cardH
                            ) {
                                down.consume()
                                currentOnDismiss()
                            }
                        }
                    },
            ) {
                @Suppress("UNUSED_VARIABLE")
                val frame = frameTick

                val platterRect: Rect
                val platterRadiusPx: Float
                val dropletRect: Rect?
                val gooBlendPx: Float
                val contentAlpha: Float
                val contentBlurDp: Float
                val glyphAlpha: Float
                val glyphBlurDp: Float
                val rimFactor: Float
                val glassAlpha: Float

                if (!isClosing) {
                    // Exact FlClash `p_popup.dart` `_openingOf` math.
                    val p = openSpring.value
                    val settled = p.coerceIn(0f, 1f)
                    val startScale = (0.41f * aMin / cardW).coerceIn(0.08f, 0.8f)
                    val scale = startScale + (1f - startScale) * p
                    val curH = cardW + (cardH - cardW) * p
                    val toCardY = cardCenter.y - anchorCenter.y
                    val distY = abs(toCardY)
                    val signY = if (toCardY >= 0f) 1f else -1f
                    // Halved dip when paired with a droplet so the goo neck stays continuous.
                    val dipMag = (min(1f, distY / with(density) { 30.dp.toPx() }) * with(density) { 23.dp.toPx() } +
                        0.124f * distY) * 0.5f
                    val dip = signY * dipMag * riseAndFall(elapsedSec, 0.098f, 3.3f)
                    val beyondKeep = (1f - p).coerceIn(0f, 1f)
                    val cx = anchorCenter.x + (cardCenter.x - anchorCenter.x) * p
                    val cy = anchorCenter.y + (cardCenter.y - anchorCenter.y) * p + dip
                    val pw = maxOf(1f, cardW * scale + beyondW * beyondKeep)
                    val ph = maxOf(1f, curH * scale + beyondH * beyondKeep)
                    platterRect = Rect(cx - pw * 0.5f, cy - ph * 0.5f, cx + pw * 0.5f, cy + ph * 0.5f)

                    val corners = cardRadiusPx + cardW * 0.48f * cornerSpring.value
                    platterRadiusPx = maxOf(1f, min(curH * 0.5f, corners) * scale)

                    if (anchorRect != null) {
                        val dropScale = 1f + (0.25f - 1f) * p
                        val dw = maxOf(1f, aW * dropScale)
                        val dh = maxOf(1f, aH * dropScale)
                        val padIn = maxOf(aW, aH) * 0.25f * 0.5f + blendMaxPx + with(density) { 8.dp.toPx() }
                        val sunkX = anchorCenter.x + (cardCenter.x - anchorCenter.x) * 0.25f
                        val sunkY = anchorCenter.y + (cardCenter.y - anchorCenter.y) * 0.25f
                        val innerL = cardRect.left + padIn
                        val innerR = cardRect.right - padIn
                        val innerT = cardRect.top + padIn
                        val innerB = cardRect.bottom - padIn
                        val tx = if (innerL <= innerR) sunkX.coerceIn(innerL, innerR) else cardCenter.x
                        val ty = if (innerT <= innerB) sunkY.coerceIn(innerT, innerB) else cardCenter.y
                        val dcx = anchorCenter.x + (tx - anchorCenter.x) * p
                        val dcy = anchorCenter.y + (ty - anchorCenter.y) * p
                        dropletRect = Rect(dcx - dw * 0.5f, dcy - dh * 0.5f, dcx + dw * 0.5f, dcy + dh * 0.5f)
                    } else {
                        dropletRect = null
                    }
                    gooBlendPx = blendMaxPx
                    contentAlpha = settled
                    val blurBump = 1.9f * riseAndFall(elapsedSec, 0.069f, 2.1f)
                    contentBlurDp = kotlin.math.sqrt((4f * (1f - settled)).let { it * it } + blurBump * blurBump)
                    val under = min(1f, settled / 0.25f)
                    glyphAlpha = (1f - under).coerceIn(0f, 1f)
                    glyphBlurDp = 4f * under
                    rimFactor = settled
                    glassAlpha = 1f
                } else {
                    // Exact FlClash `p_popup.dart` `_paintReturn` math.
                    val t = elapsedSec
                    val ringing = 1f - ((t - 0.4f) / 0.1f).coerceIn(0f, 1f).let { it * it }
                    val progress = 1f + (returnSpring.value - 1f) * ringing
                    val remaining = (1f - progress).coerceIn(0f, 1f)
                    val toCardY = cardCenter.y - anchorCenter.y
                    val away = if (toCardY >= 0f) 1f else -1f
                    val dip = min(0.21f * abs(toCardY), with(density) { 22.dp.toPx() }) *
                        riseAndFall(t, 0.072f, 2.4f)
                    val lift = min(0.25f * abs(toCardY), with(density) { 19.dp.toPx() }) *
                        riseAndFall(t, 0.176f, 4.9f)
                    val targetScale = (0.41f * aMin / maxOf(cardW, cardH)).coerceIn(0.08f, 0.8f)
                    val scale = returnStartScale + (targetScale - returnStartScale) * progress
                    val beyondKeep = progress.coerceIn(0f, 1f)
                    val cx = cardCenter.x + (anchorCenter.x - cardCenter.x) * progress
                    val cy = cardCenter.y + (anchorCenter.y - cardCenter.y) * progress + away * dip * ringing
                    val pw = maxOf(1f, cardW * scale + beyondW * beyondKeep)
                    val ph = maxOf(1f, (cardH + (cardW - cardH) * progress) * scale + beyondH * beyondKeep)
                    platterRect = Rect(cx - pw * 0.5f, cy - ph * 0.5f, cx + pw * 0.5f, cy + ph * 0.5f)
                    platterRadiusPx = maxOf(1f, (cardRadiusPx + (cardW * 0.5f - cardRadiusPx) * progress) * scale)

                    if (anchorRect != null) {
                        val fromDx = anchorCenter.x + (cardCenter.x - anchorCenter.x) * 0.25f
                        val fromDy = anchorCenter.y + (cardCenter.y - anchorCenter.y) * 0.25f
                        val fromW = aW * 0.25f
                        val fromH = aH * 0.25f
                        val dw = maxOf(1f, fromW + (aW - fromW) * progress)
                        val dh = maxOf(1f, fromH + (aH - fromH) * progress)
                        val dcx = fromDx + (anchorCenter.x - fromDx) * progress
                        val dcy = fromDy + (anchorCenter.y - fromDy) * progress - away * lift * ringing
                        dropletRect = Rect(dcx - dw * 0.5f, dcy - dh * 0.5f, dcx + dw * 0.5f, dcy + dh * 0.5f)
                    } else {
                        dropletRect = null
                    }
                    val u = ((t / 0.5f - 0.6f) / 0.3f).coerceIn(0f, 1f)
                    val absorbed = u * u * (3f - 2f * u)
                    gooBlendPx = blendMaxPx * min(1f, t / 0.05f) * (1f - absorbed)
                    val outFrac = (t / 0.10f).coerceIn(0f, 1f)
                    val reveal = 1f - (1f - (1f - outFrac) * (1f - outFrac))
                    contentAlpha = reveal
                    contentBlurDp = 8f * (1f - reveal)
                    val glyphFrac = (t / 0.42f).coerceIn(0f, 1f)
                    val glyphEase = glyphFrac * glyphFrac * (3f - 2f * glyphFrac)
                    val fadeU = ((t / 0.5f - 0.68f) / 0.32f).coerceIn(0f, 1f)
                    val fadeEase = fadeU * fadeU * (3f - 2f * fadeU)
                    glyphAlpha = (0.2f + 0.8f * glyphEase) * if (anchorIcon != null) (1f - fadeEase * 0.85f) else 1f
                    glyphBlurDp = 0f

                    // Fade out smoothly during the final absorb window so the droplet hands back
                    // seamlessly to the real trigger button with zero 1-frame pop.
                    rimFactor = remaining * (1f - absorbed)
                    glassAlpha = if (anchorRect == null) remaining else (1f - fadeEase)
                }

                val gooPath = if (cardSize != IntSize.Zero) {
                    if (dropletRect != null) {
                        PrismGoo.pairOutline(
                            a = platterRect,
                            radius = platterRadiusPx,
                            b = dropletRect,
                            blend = gooBlendPx,
                            turns = 64,
                            tolerance = 0.25f,
                        )
                    } else {
                        Path().apply {
                            addRoundRect(RoundRect(platterRect, CornerRadius(platterRadiusPx)))
                        }
                    }
                } else {
                    Path()
                }
                val rawBounds = if (cardSize != IntSize.Zero) gooPath.getBounds() else Rect.Zero

                if (cardSize != IntSize.Zero && glassAlpha > 0.005f) {
                    PrismGooGlassCanvas(
                        gooPath = gooPath,
                        glassBounds = rawBounds,
                        cornerRadiusPx = platterRadiusPx,
                        backdropState = overlayBackdrop,
                        rimIntensity = rimFactor,
                        alpha = glassAlpha,
                        modifier = Modifier.fillMaxSize(),
                    )
                }

                // Trigger button glyph carried inside the moving droplet (fades out on open, re-forms on return).
                if (anchorIcon != null && dropletRect != null && glyphAlpha > 0.01f && cardSize != IntSize.Zero) {
                    val iconDp = with(density) { (min(dropletRect.width, dropletRect.height) * 0.52f).toDp() }
                        .coerceIn(14.dp, 20.dp)
                    val gBlurPx = with(density) { glyphBlurDp.dp.toPx() }
                    Icon(
                        imageVector = anchorIcon,
                        contentDescription = null,
                        tint = scheme.onSurface.copy(alpha = glyphAlpha),
                        modifier = Modifier
                            .offset {
                                IntOffset(
                                    (dropletRect.center.x - with(density) { iconDp.toPx() } * 0.5f).roundToInt(),
                                    (dropletRect.center.y - with(density) { iconDp.toPx() } * 0.5f).roundToInt(),
                                )
                            }
                            .size(iconDp)
                            .graphicsLayer {
                                if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.S && gBlurPx >= 0.5f) {
                                    renderEffect = android.graphics.RenderEffect.createBlurEffect(
                                        gBlurPx,
                                        gBlurPx,
                                        android.graphics.Shader.TileMode.DECAL,
                                    ).asComposeRenderEffect()
                                }
                            },
                    )
                }

                val cBlurPx = with(density) { contentBlurDp.dp.toPx() }
                val contentShape = SquircleShape(
                    with(density) { platterRadiusPx.toDp() }.coerceAtLeast(4.dp),
                    cornerSmoothing = 0.62f,
                )
                Column(
                    modifier = modifier
                        .offset {
                            IntOffset(placedTopLeft.x.roundToInt(), placedTopLeft.y.roundToInt())
                        }
                        .onSizeChanged { cardSize = it }
                        .widthIn(min = 148.dp, max = 264.dp)
                        .width(IntrinsicSize.Max)
                        .graphicsLayer {
                            translationX = platterRect.center.x - cardCenter.x
                            translationY = platterRect.center.y - cardCenter.y
                            scaleX = (platterRect.width / cardW).coerceAtLeast(0.10f)
                            scaleY = (platterRect.height / cardH).coerceAtLeast(0.10f)
                            alpha = if (cardSize == IntSize.Zero) 0f else contentAlpha
                            shape = contentShape
                            clip = true
                            transformOrigin = TransformOrigin.Center
                            if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.S && cBlurPx >= 0.5f) {
                                renderEffect = android.graphics.RenderEffect.createBlurEffect(
                                    cBlurPx,
                                    cBlurPx,
                                    android.graphics.Shader.TileMode.DECAL,
                                ).asComposeRenderEffect()
                            }
                        }
                        .padding(vertical = 6.dp, horizontal = 6.dp),
                    content = content,
                )
            }
        }
    }
}

@Composable
fun PrismDropdownItem(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    textColor: Color = PrismTheme.colors.onSurface,
    selected: Boolean = false,
    leadingIcon: ImageVector? = null,
    trailing: (@Composable () -> Unit)? = null,
) {
    val scheme = PrismTheme.colors
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val rowBg by animateColorAsState(
        targetValue = if (pressed) {
            scheme.onSurface.copy(alpha = if (scheme.isDark) 0.11f else 0.07f)
        } else {
            Color.Transparent
        },
        animationSpec = tween(durationMillis = if (pressed) 55 else 150),
        label = "menuRowPress",
    )
    val resolvedInk = if (selected) scheme.primary else textColor

    Row(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 42.dp)
            .clip(SquircleShape(13.dp, cornerSmoothing = 0.6f))
            .background(rowBg)
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                onClick = onClick,
            )
            .padding(horizontal = 12.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        if (leadingIcon != null) {
            Icon(
                imageVector = leadingIcon,
                contentDescription = null,
                tint = if (selected) scheme.primary else textColor.copy(alpha = 0.88f),
                modifier = Modifier.size(18.dp),
            )
        }
        Text(
            text = text,
            style = PrismTypography.calloutMedium.copy(
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
            ),
            color = resolvedInk,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f, fill = false),
        )
        if (trailing != null) {
            Spacer(Modifier.width(20.dp))
            Spacer(Modifier.weight(1f))
            trailing()
        }
    }
}

/**
 * Borderless filled capsule search input matching iOS / FlClash search bars,
 * with subtle focus tint shift and animated clear button.
 */
@Composable
fun PrismSearchField(
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    modifier: Modifier = Modifier,
    height: Dp = 40.dp,
    containerColor: Color? = null,
    leading: (@Composable () -> Unit)? = null,
    imeAction: ImeAction = ImeAction.Search,
    onImeAction: () -> Unit = {},
) {
    val scheme = PrismTheme.colors
    var focused by remember { mutableStateOf(false) }
    val baseBg = containerColor ?: LocalSurfaceLevel.current.next.colorOf(scheme)
    val animatedBg by animateColorAsState(
        targetValue = if (focused && !scheme.isDark) {
            scheme.surfaceBright
        } else {
            baseBg
        },
        animationSpec = spring(stiffness = 460f),
        label = "searchFieldBg",
    )

    Row(
        modifier = modifier
            .height(height)
            .prismSoftShadow(
                elevation = if (focused) 2.dp else 0.dp,
                shape = PrismShape.full,
                isDark = scheme.isDark,
                ambientAlpha = 0.05f,
                spotAlpha = 0.06f,
            )
            .clip(PrismShape.full)
            .background(animatedBg)
            .padding(start = 14.dp, end = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        if (leading != null) {
            leading()
        } else {
            Icon(
                imageVector = CiliIcons.Search,
                contentDescription = null,
                tint = if (focused) scheme.primary else scheme.onSurfaceVariant,
                modifier = Modifier.size(17.dp),
            )
        }

        BasicTextField(
            value = value,
            onValueChange = onValueChange,
            modifier = Modifier
                .weight(1f)
                .onFocusChanged { focused = it.isFocused },
            singleLine = true,
            textStyle = PrismTypography.callout.copy(color = scheme.onSurface),
            cursorBrush = SolidColor(scheme.primary),
            keyboardOptions = KeyboardOptions(imeAction = imeAction),
            keyboardActions = KeyboardActions(onAny = { onImeAction() }),
            decorationBox = { inner ->
                Box(contentAlignment = Alignment.CenterStart) {
                    if (value.isEmpty()) {
                        Text(
                            text = placeholder,
                            style = PrismTypography.callout,
                            color = scheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    inner()
                }
            },
        )

        AnimatedVisibility(
            visible = value.isNotEmpty(),
            enter = fadeIn(tween(120)) + scaleIn(initialScale = 0.65f, animationSpec = spring(dampingRatio = 0.7f)),
            exit = fadeOut(tween(100)) + scaleOut(targetScale = 0.65f),
        ) {
            Box(
                modifier = Modifier
                    .size(20.dp)
                    .clip(CircleShape)
                    .background(scheme.onSurfaceVariant.copy(alpha = 0.22f))
                    .clickable { onValueChange("") },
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
    }
}

/**
 * Borderless filled text field for dialogs and sheets.
 */
@Composable
fun PrismFilledTextField(
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    modifier: Modifier = Modifier,
    singleLine: Boolean = true,
    minHeight: Dp = 46.dp,
    maxLines: Int = if (singleLine) 1 else 6,
    textStyle: androidx.compose.ui.text.TextStyle = PrismTypography.body,
) {
    val scheme = PrismTheme.colors
    val bg = LocalSurfaceLevel.current.next.colorOf(scheme)
    val shape = if (singleLine) PrismShape.full else PrismShape.md

    Box(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = minHeight)
            .clip(shape)
            .background(bg)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        contentAlignment = if (singleLine) Alignment.CenterStart else Alignment.TopStart,
    ) {
        BasicTextField(
            value = value,
            onValueChange = onValueChange,
            modifier = Modifier.fillMaxWidth(),
            singleLine = singleLine,
            maxLines = maxLines,
            textStyle = textStyle.copy(color = scheme.onSurface),
            cursorBrush = SolidColor(scheme.primary),
            decorationBox = { inner ->
                if (value.isEmpty()) {
                    Text(
                        text = placeholder,
                        style = textStyle,
                        color = scheme.onSurfaceVariant,
                        maxLines = if (singleLine) 1 else 3,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                inner()
            },
        )
    }
}

/**
 * Smooth shimmer placeholder brush calibrated for light & dark surface ladders.
 */
@Composable
fun rememberPrismShimmerBrush(): Brush {
    val scheme = PrismTheme.colors
    val base = if (scheme.isDark) {
        Color.White.copy(alpha = 0.06f)
    } else {
        Color.Black.copy(alpha = 0.055f)
    }
    val highlight = if (scheme.isDark) {
        Color.White.copy(alpha = 0.14f)
    } else {
        Color.Black.copy(alpha = 0.11f)
    }
    val transition = rememberInfiniteTransition(label = "prismShimmer")
    val progress by transition.animateFloat(
        initialValue = -0.5f,
        targetValue = 1.5f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1250, easing = LinearEasing),
            repeatMode = RepeatMode.Restart,
        ),
        label = "shimmerOffset",
    )
    return Brush.linearGradient(
        colors = listOf(base, highlight, base),
        start = Offset(progress * 600f, 0f),
        end = Offset(progress * 600f + 360f, 180f),
    )
}

/**
 * iOS 27 / FlClash `UIAlertController`-style dialog rendered in the same-window [LocalPrismOverlayHost]:
 * - Samples live [LocalOverlayGlassBackdrop] (blur `16.dp` + contrast softening + `LiquidGlassRim.alert`)
 *   with zero separate-window dim flash or API 31/32 compositor inconsistencies.
 * - Enters on one critically damped spring (`235ms`, `scale: 1.18 → 1.0`, `alpha: 0 → 1`).
 * - Dismisses via fade-only (`185ms`, `scale` held at `1.0`).
 * - Supports elastic jelly press/edge-pull (`4.dp` swell, `3.dp` rubber-band pull) and FlClash
 *   button press fade-to-40% (no bouncy shrink on alert actions).
 */
@Composable
fun PrismAlertDialog(
    onDismissRequest: () -> Unit,
    title: String,
    message: String? = null,
    content: (@Composable ColumnScope.() -> Unit)? = null,
    confirmText: String,
    onConfirm: () -> Unit,
    confirmEnabled: Boolean = true,
    confirmDestructive: Boolean = false,
    dismissText: String = "取消",
    onDismiss: (() -> Unit)? = onDismissRequest,
) {
    val density = LocalDensity.current
    val scope = rememberCoroutineScope()
    val overlayId = remember { Any() }

    val entrySpring = remember { ContinuousSpring(0f, restTolerance = 1e-3) }
    val pressSpring = remember { ContinuousSpring(0f, restTolerance = 1e-3) }
    val pullXSpring = remember { ContinuousSpring(0f, restTolerance = 1e-2) }
    val pullYSpring = remember { ContinuousSpring(0f, restTolerance = 1e-2) }
    val exitAlpha = remember { Animatable(1f) }
    var isDismissing by remember { mutableStateOf(false) }
    var wakeSignal by remember { mutableIntStateOf(0) }
    var frameTick by remember { mutableLongStateOf(0L) }
    var isLoopRunning by remember { mutableStateOf(false) }

    fun wake() {
        if (!isLoopRunning) wakeSignal++
    }

    fun anySpringActive(): Boolean =
        entrySpring.isActive || pressSpring.isActive || pullXSpring.isActive || pullYSpring.isActive

    LaunchedEffect(Unit) {
        entrySpring.jumpTo(0f)
        entrySpring.springTo(1f, OverlaySprings.AlertEntry)
        wake()
    }

    LaunchedEffect(wakeSignal) {
        if (!anySpringActive()) return@LaunchedEffect
        isLoopRunning = true
        try {
            var lastNs = 0L
            while (anySpringActive()) {
                withFrameNanos { ns ->
                    val dt = if (lastNs == 0L) 1.0 / 60.0 else (ns - lastNs) / 1_000_000_000.0
                    lastNs = ns
                    entrySpring.advance(dt)
                    pressSpring.advance(dt)
                    pullXSpring.advance(dt)
                    pullYSpring.advance(dt)
                    frameTick++
                }
            }
        } finally {
            isLoopRunning = false
            if (anySpringActive()) wake()
        }
    }

    fun dismissSmoothly(afterDismiss: () -> Unit) {
        if (isDismissing) return
        isDismissing = true
        scope.launch {
            exitAlpha.animateTo(
                targetValue = 0f,
                animationSpec = tween(OverlaySprings.AlertDismissMs, easing = PrismMotion.FadeTabEasing),
            )
            afterDismiss()
            isDismissing = false
            exitAlpha.snapTo(1f)
        }
    }

    val swellGrowthPx = with(density) { 4.dp.toPx() }
    val maxPullPx = with(density) { 3.dp.toPx() }
    val currentOnDismissRequest by rememberUpdatedState(onDismissRequest)
    val currentOnConfirm by rememberUpdatedState(onConfirm)
    val currentOnDismiss by rememberUpdatedState(onDismiss)

    RegisterPrismOverlay(
        id = overlayId,
        layer = PrismOverlayLayer.Alert,
        onBack = { dismissSmoothly { currentOnDismissRequest() } },
    ) {
        val scheme = PrismTheme.colors
        val overlayBackdrop = LocalOverlayGlassBackdrop.current
        val scrimColor = scheme.scrim

        Box(
            modifier = Modifier
                .fillMaxSize()
                .imePadding()
                .drawWithContent {
                    @Suppress("UNUSED_VARIABLE")
                    val tick = frameTick
                    val vis = if (isDismissing) exitAlpha.value else entrySpring.value.coerceIn(0f, 1f)
                    drawRect(color = scrimColor.copy(alpha = scrimColor.alpha * vis))
                    drawContent()
                }
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = { dismissSmoothly { currentOnDismissRequest() } },
                ),
            contentAlignment = Alignment.Center,
        ) {
            var alertRootOffset by remember { mutableStateOf<Offset?>(null) }
            Box(
                modifier = Modifier
                    .padding(horizontal = 24.dp, vertical = 16.dp)
                    .widthIn(max = 348.dp)
                    .fillMaxWidth()
                    .onGloballyPositioned { coords ->
                        if (coords.isAttached) {
                            alertRootOffset = coords.positionInRoot()
                        }
                    },
            ) {
                PrismGlassSurface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                            onClick = {},
                        )
                        .pointerInput(Unit) {
                            awaitEachGesture {
                                val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                                pressSpring.springTo(1f, OverlaySprings.AlertPress)
                                wake()
                                while (true) {
                                    val event = awaitPointerEvent(pass = PointerEventPass.Initial)
                                    val change = event.changes.firstOrNull { it.id == down.id } ?: break
                                    if (!change.pressed) break
                                    val overX = change.position.x - change.position.x.coerceIn(0f, size.width.toFloat())
                                    val overY = change.position.y - change.position.y.coerceIn(0f, size.height.toFloat())
                                    pullXSpring.springTo(
                                        if (overX != 0f) dockRubberBand(overX, maxPullPx) else 0f,
                                        DockSprings.Track,
                                    )
                                    pullYSpring.springTo(
                                        if (overY != 0f) dockRubberBand(overY, maxPullPx) else 0f,
                                        DockSprings.Track,
                                    )
                                    wake()
                                }
                                pressSpring.springTo(0f, OverlaySprings.AlertPress)
                                pullXSpring.springTo(0f, OverlaySprings.AlertPress)
                                pullYSpring.springTo(0f, OverlaySprings.AlertPress)
                                wake()
                            }
                        }
                        .graphicsLayer {
                            @Suppress("UNUSED_VARIABLE")
                            val tick = frameTick
                            val e = entrySpring.value
                            val entryScale = if (isDismissing) {
                                1f
                            } else {
                                OverlaySprings.AlertEntryScale + (1f - OverlaySprings.AlertEntryScale) * e
                            }
                            val maxSide = maxOf(size.width, size.height, 1f)
                            val pressScale = 1f + pressSpring.value * (swellGrowthPx / maxSide)
                            scaleX = entryScale * pressScale
                            scaleY = entryScale * pressScale
                            translationX = pullXSpring.value
                            translationY = pullYSpring.value
                            alpha = if (isDismissing) exitAlpha.value else (e * 1.45f).coerceIn(0f, 1f)
                        },
                    shape = PrismShape.alert,
                    kind = LiquidGlassKind.Dialog,
                    useLiveBackdrop = true,
                    backdropOverride = overlayBackdrop,
                    rootOffsetOverride = alertRootOffset,
                ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 24.dp, end = 24.dp, top = 24.dp, bottom = 18.dp),
                ) {
                    Text(
                        text = title,
                        style = PrismTypography.title3,
                        color = scheme.onSurface,
                    )
                    if (!message.isNullOrBlank()) {
                        Spacer(Modifier.height(6.dp))
                        Text(
                            text = message,
                            style = PrismTypography.callout,
                            color = scheme.onSurfaceVariant,
                        )
                    }
                    if (content != null) {
                        Spacer(Modifier.height(14.dp))
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                            content = content,
                        )
                    }
                    Spacer(Modifier.height(22.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        if (currentOnDismiss != null) {
                            AlertActionButton(
                                text = dismissText,
                                onClick = { dismissSmoothly { currentOnDismiss?.invoke() } },
                                isDefault = false,
                                destructive = false,
                                enabled = true,
                                modifier = Modifier.weight(1f),
                            )
                        }
                        AlertActionButton(
                            text = confirmText,
                            onClick = { dismissSmoothly { currentOnConfirm() } },
                            isDefault = !confirmDestructive,
                            destructive = confirmDestructive,
                            enabled = confirmEnabled,
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
            }
            }
        }
    }
}

/**
 * Matches FlClash `prism_ui/lib/dialog.dart` `_AlertAction`:
 * calm fill fade-to-40% (light) / 50% (dark default) on press with zero shrink jitter.
 */
@Composable
private fun AlertActionButton(
    text: String,
    onClick: () -> Unit,
    isDefault: Boolean,
    destructive: Boolean,
    enabled: Boolean,
    modifier: Modifier = Modifier,
) {
    val scheme = PrismTheme.colors
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val plainFill = if (scheme.isDark) Color.White.copy(alpha = 0.12f) else Color.Black.copy(alpha = 0.06f)
    val baseFill = if (isDefault) scheme.primary else plainFill
    val pressedShare = when {
        isDefault && scheme.isDark -> 0.5f
        !isDefault && scheme.isDark -> 1.0f
        else -> 0.4f
    }
    val targetFill = when {
        !enabled -> plainFill
        pressed -> if (!isDefault && scheme.isDark) Color.White.copy(alpha = 0.20f) else baseFill.copy(alpha = baseFill.alpha * pressedShare)
        else -> baseFill
    }
    val animatedFill by animateColorAsState(
        targetValue = targetFill,
        animationSpec = tween(durationMillis = if (pressed) 55 else 150),
        label = "alertActionFill",
    )
    val fg = when {
        !enabled -> scheme.onSurface.copy(alpha = 0.38f)
        isDefault -> scheme.onPrimary
        destructive -> scheme.destructive
        else -> scheme.onSurface
    }
    Box(
        modifier = modifier
            .height(48.dp)
            .clip(PrismShape.full)
            .background(animatedFill)
            .clickable(
                enabled = enabled,
                interactionSource = interactionSource,
                indication = null,
                role = Role.Button,
                onClick = onClick,
            )
            .padding(horizontal = 16.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = text,
            style = PrismTypography.subheadlineMedium.copy(
                fontWeight = if (isDefault) FontWeight.SemiBold else FontWeight.Medium,
            ),
            color = fg,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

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

    val rubberLimitPx = with(density) { 100.dp.toPx() }
    val dismissThresholdFrac = 0.30f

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
                    val dt = if (lastNs == 0L) 1.0 / 60.0 else (ns - lastNs) / 1_000_000_000.0
                    lastNs = ns
                    offsetSpring.advance(dt)
                    frameTick++
                }
                if (isClosing && (!offsetSpring.isActive || offsetSpring.value >= 0.985f)) {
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
        val clampedPx = if (rawPx < 0f) {
            -rubberLimitPx * (1f - 1f / (abs(rawPx) * 0.55f / rubberLimitPx + 1f))
        } else {
            rawPx
        }
        offsetSpring.jumpTo((clampedPx / sheetHeightPx.coerceAtLeast(1f)).coerceIn(-0.4f, 1.15f))
        frameTick++
    }

    fun releaseDrag(velocityYPxPerSec: Float) {
        isDragging = false
        val curPx = offsetSpring.value * sheetHeightPx
        // UIScrollView.DecelerationRate.fast projection (0.099s).
        val projectedPx = curPx + velocityYPxPerSec * 0.099f
        if (projectedPx > sheetHeightPx * dismissThresholdFrac || velocityYPxPerSec > with(density) { 1100.dp.toPx() }) {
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
                        onClick = { dismissSmoothly() },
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

/**
 * Centered empty state block following clean spacing without boxed borders.
 */
@Composable
fun PrismEmptyState(
    title: String,
    subtitle: String? = null,
    icon: ImageVector? = null,
    modifier: Modifier = Modifier,
    action: (@Composable () -> Unit)? = null,
) {
    val scheme = PrismTheme.colors
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 32.dp, vertical = 28.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        if (icon != null) {
            Box(
                modifier = Modifier
                    .size(58.dp)
                    .clip(PrismShape.lg)
                    .background(LocalSurfaceLevel.current.next.colorOf(scheme)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = scheme.onSurfaceVariant.copy(alpha = 0.85f),
                    modifier = Modifier.size(26.dp),
                )
            }
        }
        Text(
            text = title,
            style = PrismTypography.headline,
            color = scheme.onSurface,
            textAlign = TextAlign.Center,
        )
        if (!subtitle.isNullOrBlank()) {
            Text(
                text = subtitle,
                style = PrismTypography.subheadline,
                color = scheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
        }
        action?.let {
            Spacer(Modifier.height(6.dp))
            it()
        }
    }
}
