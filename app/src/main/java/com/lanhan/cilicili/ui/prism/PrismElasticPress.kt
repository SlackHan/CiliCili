package com.lanhan.cilicili.ui.prism

import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlin.math.abs
import kotlin.math.min

private const val ElasticPressGrowth = 1f / 8f
private const val ElasticPullLimitRatio = 7f / 32f
private const val ElasticPullStretch = 0.5f
private const val ElasticLiftSnap = 0.975f

/**
 * Shared physics & fingertip glow state for FlClash `ElasticPress`-style interactive controls.
 *
 * Drives outward press swell, rubber-band drag pull, directional stretch, and radial touch glow
 * strictly in the draw layer (`graphicsLayer`) so sibling layout, hit testing, and popup anchor
 * measurements stay perfectly still at rest.
 */
@Stable
internal class PrismElasticPressState {
    val lift = ContinuousSpring(0f)
    val pullX = ContinuousSpring(0f)
    val pullY = ContinuousSpring(0f)
    val glow = ContinuousSpring(0f)
    val glowSpread = ContinuousSpring(0f)

    var pointerDown: Boolean = false
    var releasing: Boolean = false
    var isLoopRunning: Boolean = false
    var glowCenter by mutableStateOf<Offset?>(null)
    var wakeSignal by mutableIntStateOf(0)
    var frameTick by mutableLongStateOf(0L)

    val anyActive: Boolean
        get() = lift.isActive || pullX.isActive || pullY.isActive ||
            glow.isActive || glowSpread.isActive || (releasing && !pointerDown)

    fun wake() {
        if (!isLoopRunning) {
            wakeSignal++
        }
    }

    fun onDown(position: Offset, enableGlow: Boolean) {
        pointerDown = true
        releasing = false
        lift.springTo(1f, DockSprings.Press)
        if (enableGlow) {
            glowCenter = position
            glowSpread.jumpTo(0f)
            glow.springTo(1f, DockSprings.GlowIn)
        }
        wake()
    }

    fun onMove(
        position: Offset,
        origin: Offset,
        width: Float,
        height: Float,
        pullEnabled: Boolean,
        pullPastEdges: Boolean,
        maxPullPx: Float?,
        enableGlow: Boolean,
    ) {
        if (enableGlow) {
            glowCenter = position
        }
        if (!pullEnabled) return
        val limit = maxPullPx ?: (min(width, height) * ElasticPullLimitRatio).coerceAtLeast(1f)
        val dx: Float
        val dy: Float
        if (pullPastEdges) {
            dx = position.x - position.x.coerceIn(0f, width)
            dy = position.y - position.y.coerceIn(0f, height)
        } else {
            dx = position.x - origin.x
            dy = position.y - origin.y
        }
        pullX.springTo(dockRubberBand(dx, limit), DockSprings.Track)
        pullY.springTo(dockRubberBand(dy, limit), DockSprings.Track)
        wake()
    }

    fun onRelease(enableGlow: Boolean) {
        if (!pointerDown && !releasing) return
        pointerDown = false
        pullX.springTo(0f, DockSprings.Press)
        pullY.springTo(0f, DockSprings.Press)
        if (enableGlow) {
            glow.springTo(0f, DockSprings.GlowOut)
            glowSpread.springTo(1f, DockSprings.GlowOut)
        }
        releasing = true
        settleIfReady()
        wake()
    }

    private fun settleIfReady() {
        if (releasing && !pointerDown && lift.value >= ElasticLiftSnap) {
            releasing = false
            lift.springTo(0f, DockSprings.Press)
        }
    }

    fun step(dtSec: Double) {
        lift.advance(dtSec)
        pullX.advance(dtSec)
        pullY.advance(dtSec)
        glow.advance(dtSec)
        glowSpread.advance(dtSec)
        settleIfReady()
        frameTick++
    }
}

@Composable
internal fun rememberPrismElasticPressState(): PrismElasticPressState {
    val state = remember { PrismElasticPressState() }
    LaunchedEffect(state.wakeSignal) {
        if (!state.anyActive) return@LaunchedEffect
        state.isLoopRunning = true
        try {
            var lastNs = 0L
            while (state.anyActive) {
                withFrameNanos { ns ->
                    val dt = frameDeltaSec(lastNs, ns)
                    lastNs = ns
                    state.step(dt)
                }
            }
        } finally {
            state.isLoopRunning = false
            if (state.anyActive) {
                state.wake()
            }
        }
    }
    return state
}

/**
 * Computes outward press swell + directional rubber-band stretch, matching FlClash
 * `ElasticPress.growthOf` and `_RenderPressTransform._transform`.
 */
internal fun elasticPressScale(
    longestSidePx: Float,
    widthPx: Float,
    heightPx: Float,
    liftValue: Float,
    pullXPx: Float,
    pullYPx: Float,
    maxGrowthPx: Float,
): Pair<Float, Float> {
    val safeLongest = longestSidePx.coerceAtLeast(1f)
    val growth = min(ElasticPressGrowth * 2f, maxGrowthPx / safeLongest)
    val swell = 1f + liftValue * growth
    val scaleX = swell * (1f + abs(pullXPx) / widthPx.coerceAtLeast(1f) * ElasticPullStretch)
    val scaleY = swell * (1f + abs(pullYPx) / heightPx.coerceAtLeast(1f) * ElasticPullStretch)
    return scaleX to scaleY
}

/**
 * Attaches FlClash `ElasticPress` outward swell, rubber-band finger pull, and directional stretch
 * purely in the graphics layer without consuming pointer events from inner `clickable` handlers.
 * If an ancestor scroll container consumes the move, the control springs smoothly back to rest.
 */
internal fun Modifier.prismElasticPress(
    state: PrismElasticPressState? = null,
    enabled: Boolean = true,
    maxGrowth: Dp = 12.dp,
    maxPull: Dp? = null,
    pullEnabled: Boolean = true,
    pullPastEdges: Boolean = false,
    enableGlow: Boolean = false,
): Modifier = composed {
    val pressState = state ?: rememberPrismElasticPressState()
    val density = LocalDensity.current
    val maxGrowthPx = with(density) { maxGrowth.toPx() }
    val maxPullPx = maxPull?.let { with(density) { it.toPx() } }

    this
        .pointerInput(enabled, pullEnabled, pullPastEdges, maxPullPx, enableGlow) {
            if (!enabled) {
                pressState.onRelease(enableGlow)
                return@pointerInput
            }
            awaitPointerEventScope {
                while (true) {
                    val downEvent = awaitPointerEvent(pass = PointerEventPass.Initial)
                    val down = downEvent.changes.firstOrNull { it.pressed && !it.previousPressed }
                        ?: continue
                    val origin = down.position
                    val activeId = down.id
                    pressState.onDown(origin, enableGlow)

                    while (true) {
                        val event = awaitPointerEvent(pass = PointerEventPass.Final)
                        val change = event.changes.firstOrNull { it.id == activeId }
                        if (change == null || !change.pressed || (change.isConsumed && !pullEnabled)) {
                            pressState.onRelease(enableGlow)
                            break
                        }
                        pressState.onMove(
                            position = change.position,
                            origin = origin,
                            width = size.width.toFloat(),
                            height = size.height.toFloat(),
                            pullEnabled = pullEnabled,
                            pullPastEdges = pullPastEdges,
                            maxPullPx = maxPullPx,
                            enableGlow = enableGlow,
                        )
                    }
                }
            }
        }
        .graphicsLayer {
            @Suppress("UNUSED_VARIABLE")
            val tick = pressState.frameTick
            val px = pressState.pullX.value
            val py = pressState.pullY.value
            val l = pressState.lift.value
            if (l != 0f || px != 0f || py != 0f) {
                val (sx, sy) = elasticPressScale(
                    longestSidePx = maxOf(size.width, size.height),
                    widthPx = size.width,
                    heightPx = size.height,
                    liftValue = l,
                    pullXPx = px,
                    pullYPx = py,
                    maxGrowthPx = maxGrowthPx,
                )
                scaleX = sx
                scaleY = sy
                translationX = px
                translationY = py
                transformOrigin = TransformOrigin.Center
            }
        }
}
