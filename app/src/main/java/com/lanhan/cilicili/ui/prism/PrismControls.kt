package com.lanhan.cilicili.ui.prism

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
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
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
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
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.lanhan.cilicili.domain.model.LiquidGlassMode
import com.lanhan.cilicili.ui.theme.PrismTheme
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * FlClash / iOS 26 tactile toggle switch (`51×31.dp` capsule track):
 * - Smooth mid-crossing pill stretch (`sin(π * position)`),
 * - Elastic thumb swell on press (`25×25` → `37×25.dp`),
 * - Transforms lifted thumb into a clear `LensGlass` droplet when Liquid Glass is active.
 */
@Composable
fun PrismSwitch(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    val scheme = PrismTheme.colors
    val glassMode = LocalLiquidGlassMode.current
    val glassEnabled = LocalLiquidGlassEnabled.current && glassMode != LiquidGlassMode.NONE
    val ultra = glassMode == LiquidGlassMode.ULTRA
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

    val trackColor = lerp(inactiveTrack, scheme.primary, progress)
    val knobColor = lerp(Color.White, scheme.onPrimary, progress)

    val trackW = 51.dp
    val trackH = 31.dp
    val restKnob = 25.dp
    val midKnobW = 33.dp
    val midKnobH = 22.dp
    val heldKnobW = 37.dp
    val heldKnobH = 26.dp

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
                    drawThumbLensDroplet(
                        rect = Rect(leftPx, topPx, leftPx + wPx, topPx + hPx),
                        fillColor = knobColor,
                        lift = lift,
                        glassEnabled = glassEnabled,
                        ultra = ultra,
                        isDark = scheme.isDark,
                        density = density,
                    )
                },
        )
    }
}

private val SegFollowSpring = SpringParams(stiffness = 500.0, dampingRatio = 39.0 / (2.0 * kotlin.math.sqrt(500.0)))
private val SegSlideSpring = SpringParams(stiffness = 240.25, dampingRatio = 26.35 / (2.0 * kotlin.math.sqrt(240.25)))
private val SegLiftSpring = SpringParams(stiffness = 600.0, dampingRatio = 48.0 / (2.0 * kotlin.math.sqrt(600.0)))
private val SegStretchSpring = SpringParams(stiffness = 162.0, dampingRatio = 7.6 / (2.0 * kotlin.math.sqrt(162.0)))

private class SegmentedPhysicsState(initialSlot: Float) {
    val slot = ContinuousSpring(initialSlot, restTolerance = 1e-3)
    val lift = ContinuousSpring(0f, restTolerance = 2e-3)
    val stretch = ContinuousSpring(1f, restTolerance = 3e-3)

    var dragging = false
    var isLoopRunning = false
    var wakeSignal by mutableIntStateOf(0)
    var frameTick by mutableLongStateOf(0L)

    val anyActive: Boolean
        get() = slot.isActive || lift.isActive || stretch.isActive

    fun wake() {
        if (!isLoopRunning) wakeSignal++
    }

    fun step(dtSec: Double, slotWidthPx: Float) {
        slot.advance(dtSec)
        val velPx = abs(slot.velocity) * slotWidthPx
        val stretchTarget = (1.0 + 1.2e-4 * velPx).toFloat().coerceIn(0.8f, 1.32f)
        stretch.springTo(stretchTarget, SegStretchSpring)
        stretch.advance(dtSec)
        if (!dragging && abs(slot.target - slot.value) * slotWidthPx <= 22f && lift.target > 0f) {
            lift.springTo(0f, SegLiftSpring)
        }
        lift.advance(dtSec)
        frameTick++
    }
}

/**
 * iOS 27 / FlClash `UISegmentedControl`-inspired picker:
 * - Closed-form `ContinuousSpring` physics with velocity-driven jelly stretch/squash
 *   (area-preserving `height / stretch^1.07`),
 * - Unclipped lifted thumb breaking outside the track and morphing into clear `LensGlass`,
 * - Dual-layer label clipping across the moving lens edge.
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
    val glassMode = LocalLiquidGlassMode.current
    val glassEnabled = LocalLiquidGlassEnabled.current && glassMode != LiquidGlassMode.NONE
    val ultra = glassMode == LiquidGlassMode.ULTRA
    val density = LocalDensity.current
    val haptic = LocalHapticFeedback.current
    val layoutDirection = LocalLayoutDirection.current
    val currentOnSelect by rememberUpdatedState(onSelect)

    val trackColor = if (LocalSurfaceLevel.current == SurfaceLevel.Page) {
        scheme.onSurface.copy(alpha = if (scheme.isDark) 0.11f else 0.07f)
    } else {
        LocalSurfaceLevel.current.next.colorOf(scheme)
    }
    val selectedIndex = options.indexOfFirst { it.first == selected }.coerceAtLeast(0)
    val physics = remember { SegmentedPhysicsState(selectedIndex.toFloat()) }
    var slotWidthPx by remember { mutableStateOf(80f) }

    LaunchedEffect(physics.wakeSignal) {
        if (!physics.anyActive) return@LaunchedEffect
        physics.isLoopRunning = true
        try {
            var lastNs = 0L
            while (physics.anyActive) {
                withFrameNanos { ns ->
                    val dt = frameDeltaSec(lastNs, ns)
                    lastNs = ns
                    physics.step(dt, slotWidthPx.coerceAtLeast(24f))
                }
            }
        } finally {
            physics.isLoopRunning = false
            if (physics.anyActive) physics.wake()
        }
    }

    LaunchedEffect(selectedIndex, options.size) {
        if (!physics.dragging) {
            val target = selectedIndex.toFloat()
            if (abs(physics.slot.target - target) > 0.001f) {
                val travelPx = abs(target - physics.slot.value) * slotWidthPx
                if (travelPx > 22f) physics.lift.springTo(1f, SegLiftSpring)
                physics.slot.springTo(target, SegSlideSpring)
                physics.wake()
            }
        }
    }

    val insetPx = with(density) { 3.dp.toPx() }
    val liftGrowthXPx = with(density) { 7.dp.toPx() }
    val liftGrowthYPx = with(density) { 4.5.dp.toPx() }
    val touchSlopPx = with(density) { 5.dp.toPx() }
    val thumbColor = if (scheme.isDark) Color.White.copy(alpha = 0.18f) else scheme.surfaceBright

    BoxWithConstraints(
        modifier = modifier
            .fillMaxWidth()
            .height(40.dp)
            .pointerInput(options.size, layoutDirection) {
                val count = options.size
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    val innerW = (size.width - insetPx * 2f).coerceAtLeast(1f)
                    val segW = innerW / count
                    slotWidthPx = segW
                    val dirX = if (layoutDirection == LayoutDirection.Ltr) down.position.x else size.width - down.position.x
                    val startIdx = (((dirX - insetPx) / segW).toInt()).coerceIn(0, count - 1)
                    var hoveredIdx = startIdx
                    var dragging = false
                    val startX = down.position.x
                    var pointerUp = false

                    while (true) {
                        val event = awaitPointerEvent()
                        val change = event.changes.firstOrNull { it.id == down.id } ?: break
                        if (!change.pressed) {
                            pointerUp = true
                            break
                        }
                        val moveDx = abs(change.position.x - startX)
                        if (!dragging && moveDx >= touchSlopPx) {
                            dragging = true
                            physics.dragging = true
                            physics.lift.springTo(1f, SegLiftSpring)
                            physics.wake()
                        }
                        if (dragging) {
                            change.consume()
                            val curX = if (layoutDirection == LayoutDirection.Ltr) change.position.x else size.width - change.position.x
                            val rawSlot = ((curX - insetPx) / segW) - 0.5f
                            val clamped = when {
                                rawSlot < 0f -> dockRubberBand(rawSlot, 0.22f)
                                rawSlot > count - 1 -> (count - 1) + dockRubberBand(rawSlot - (count - 1), 0.22f)
                                else -> rawSlot
                            }
                            physics.slot.springTo(clamped, SegFollowSpring)
                            physics.wake()
                            val idx = rawSlot.roundToInt().coerceIn(0, count - 1)
                            if (idx != hoveredIdx) {
                                hoveredIdx = idx
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            }
                        }
                    }

                    physics.dragging = false
                    if (dragging) {
                        physics.lift.springTo(0f, SegLiftSpring)
                        physics.slot.springTo(hoveredIdx.toFloat(), SegSlideSpring)
                        physics.wake()
                        if (pointerUp && hoveredIdx != selectedIndex) {
                            currentOnSelect(options[hoveredIdx].first)
                        }
                    } else if (pointerUp && startIdx != selectedIndex) {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        physics.lift.springTo(1f, SegLiftSpring)
                        physics.slot.springTo(startIdx.toFloat(), SegSlideSpring)
                        physics.wake()
                        currentOnSelect(options[startIdx].first)
                    }
                }
            },
    ) {
        val barWidthPx = with(density) { maxWidth.toPx() }
        val barHeightPx = with(density) { maxHeight.toPx() }
        val innerWPx = (barWidthPx - insetPx * 2f).coerceAtLeast(1f)
        val innerHPx = (barHeightPx - insetPx * 2f).coerceAtLeast(1f)
        val segWPx = innerWPx / options.size
        slotWidthPx = segWPx

        // 1) Track capsule clipped neatly to pill.
        Box(
            modifier = Modifier
                .fillMaxSize()
                .clip(PrismShape.full)
                .background(trackColor),
        )

        fun currentLensRect(): Rect {
            val lift = physics.lift.value.coerceIn(0f, 1f)
            val stretch = physics.stretch.value.coerceIn(0.76f, 1.32f)
            val w = (segWPx + liftGrowthXPx * 2f * lift) * stretch
            val h = (innerHPx + liftGrowthYPx * 2f * lift) / stretch.toDouble().pow(1.07).toFloat()
            val pos = physics.slot.value
            val cxFromStart = insetPx + (pos + 0.5f) * segWPx
            val cx = if (layoutDirection == LayoutDirection.Ltr) cxFromStart else barWidthPx - cxFromStart
            val cy = barHeightPx * 0.5f
            return Rect(cx - w * 0.5f, cy - h * 0.5f, cx + w * 0.5f, cy + h * 0.5f)
        }

        // 2) Labels OUTSIDE the lens (`onSurfaceVariant`).
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(3.dp)
                .drawWithContent {
                    @Suppress("UNUSED_VARIABLE")
                    val tick = physics.frameTick
                    val rect = currentLensRect()
                    val localRect = rect.translate(-insetPx, -insetPx)
                    val outside = Path().apply {
                        fillType = PathFillType.EvenOdd
                        addRect(Rect(-insetPx * 4f, -insetPx * 4f, size.width + insetPx * 4f, size.height + insetPx * 4f))
                        addRoundRect(RoundRect(localRect, CornerRadius(localRect.height * 0.5f)))
                    }
                    clipPath(outside) { this@drawWithContent.drawContent() }
                },
        ) {
            options.forEach { (value, label) ->
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                            onClick = {
                                if (value != selected) {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    currentOnSelect(value)
                                }
                            },
                        ),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = label,
                        style = PrismTypography.subheadlineMedium.copy(fontWeight = FontWeight.Medium),
                        color = scheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }

        // 3) Unclipped morphing thumb lens (breaks cleanly past track bounds during drags/slides).
        Box(
            modifier = Modifier
                .fillMaxSize()
                .drawWithContent {
                    @Suppress("UNUSED_VARIABLE")
                    val tick = physics.frameTick
                    drawThumbLensDroplet(
                        rect = currentLensRect(),
                        fillColor = thumbColor,
                        lift = physics.lift.value,
                        glassEnabled = glassEnabled,
                        ultra = ultra,
                        isDark = scheme.isDark,
                        density = density,
                    )
                },
        )

        // 4) Labels INSIDE the lens (`onSurface`, crisp & clipped cleanly to the moving droplet).
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(3.dp)
                .drawWithContent {
                    @Suppress("UNUSED_VARIABLE")
                    val tick = physics.frameTick
                    val rect = currentLensRect()
                    val localRect = rect.translate(-insetPx, -insetPx)
                    val inside = Path().apply {
                        addRoundRect(RoundRect(localRect, CornerRadius(localRect.height * 0.5f)))
                    }
                    clipPath(inside) { this@drawWithContent.drawContent() }
                },
        ) {
            options.forEach { (_, label) ->
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight(),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = label,
                        style = PrismTypography.subheadlineMedium.copy(fontWeight = FontWeight.SemiBold),
                        color = scheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}
