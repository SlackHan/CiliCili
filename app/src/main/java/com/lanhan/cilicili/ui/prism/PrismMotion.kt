package com.lanhan.cilicili.ui.prism

import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.runtime.Immutable
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Motion constants and closed-form spring simulation ported directly from
 * FlClash (`prism_ui/lib/motion.dart` and `navigation_dock.dart`).
 *
 * Unlike coroutine-driven `Animatable.animateTo`, [ContinuousSpring] preserves
 * `(value, velocity)` and never resets the frame clock when retargeted on every
 * pointer move at 60/90/120 Hz.
 */
object PrismMotion {
    const val FadeTabDurationMs: Int = 220
    val FadeTabEasing = CubicBezierEasing(0.42f, 0f, 0.58f, 1f)
}

@Immutable
data class SpringParams(
    val stiffness: Double,
    val dampingRatio: Double,
    val mass: Double = 1.0,
) {
    companion object {
        /**
         * Matches Flutter `SpringDescription.withDurationAndBounce(duration, bounce)`.
         */
        fun durationAndBounce(durationMs: Double, bounce: Double = 0.0): SpringParams {
            val d = (durationMs / 1000.0).coerceAtLeast(0.01)
            val omega = (2.0 * PI) / d
            val zeta = if (bounce >= 0.0) {
                (1.0 - bounce).coerceAtLeast(0.05)
            } else {
                1.0 / (1.0 + bounce).coerceAtLeast(0.05)
            }
            return SpringParams(stiffness = omega * omega, dampingRatio = zeta, mass = 1.0)
        }
    }
}

/**
 * Exact spring presets from FlClash `prism_ui/lib/navigation_dock.dart`.
 */
object DockSprings {
    val Track = SpringParams.durationAndBounce(durationMs = 120.0, bounce = 0.0)
    val Press = SpringParams(stiffness = 311.0, dampingRatio = 0.593)
    val Follow = SpringParams(stiffness = 1024.0, dampingRatio = 0.90)
    val Lift = SpringParams.durationAndBounce(durationMs = 250.0, bounce = 0.0)
    val Travel = SpringParams.durationAndBounce(durationMs = 400.0, bounce = 0.15)
    val Jelly = SpringParams(stiffness = 100.0, dampingRatio = 0.40)
    val GlowIn = SpringParams.durationAndBounce(durationMs = 100.0, bounce = 0.0)
    val GlowOut = SpringParams.durationAndBounce(durationMs = 500.0, bounce = 0.0)
}

/**
 * Exact spring presets from FlClash `prism_ui/lib/dialog.dart`, `popup.dart`, and `snap_sheet.dart`.
 */
object OverlaySprings {
    /** UIAlertController iOS 27 entry spring: mass 1, critically damped (~235ms crisp arrival). */
    val AlertEntry = SpringParams.durationAndBounce(durationMs = 235.0, bounce = 0.0)
    /** Subtle elastic press swell/pull on an open alert (`4.dp` swell, `3.dp` edge pull). */
    val AlertPress = SpringParams(stiffness = 380.0, dampingRatio = 0.62)
    /** Crisp fade-only dismissal for alerts (never scales out). */
    const val AlertDismissMs: Int = 185
    const val AlertEntryScale: Float = 1.18f

    /** Exact FlClash `popup.dart` open spring (`k=400, ζ=0.754`, peaks 1.028, settles ~450ms). */
    val PopupOpen = SpringParams(stiffness = 400.0, dampingRatio = 0.754)
    /** Delayed corner-radius relaxation spring (`k=324, ζ=0.75`, 70ms lag, squares capsule -> card). */
    val PopupCorners = SpringParams(stiffness = 324.0, dampingRatio = 0.75)
    /** Exact FlClash `dropletSpring` return (`k=165, ζ=0.80`, ~500ms smooth absorb into anchor). */
    val PopupDroplet = SpringParams(stiffness = 165.0, dampingRatio = 0.80)
    /** Popup open duration matching FlClash `_openDuration`. */
    const val PopupOpenDurationMs: Int = 450
    /** Popup menu soft shrink-out duration when no anchor exists. */
    const val PopupDismissMs: Int = 200
    /** Popup droplet return duration matching FlClash `_dismissDuration`. */
    const val PopupDropletDismissMs: Int = 500

    /** Sheet landing & drag release spring (`k=380, ζ=0.80`, iOS slight overshoot). */
    val SheetSettle = SpringParams(stiffness = 380.0, dampingRatio = 0.80)
    /** Sheet close duration fallback when dismissing programmatically. */
    const val SheetDismissMs: Int = 280
}

/**
 * Exact FlClash `prism_ui/lib/motion.dart` `riseAndFall` impulse curve (peaks at 1 at `peak`).
 */
internal fun riseAndFall(timeSec: Float, peakSec: Float, sharpness: Float): Float {
    if (timeSec <= 0f || peakSec <= 0f) return 0f
    val x = timeSec / peakSec
    return kotlin.math.exp(sharpness * kotlin.math.ln(x.coerceAtLeast(1e-5f)) + sharpness * (1f - x))
        .coerceIn(0f, 1.25f)
}

/**
 * Computes a bounded frame delta in seconds from monotonic `withFrameNanos` timestamps.
 * Uses `1/60s` on the first frame (`lastNs == 0L`), ignores negative clock skew, and clamps
 * warm-up or GC stalls to [maxDtSec] so short springs and droplet openings never skip ahead.
 */
internal fun frameDeltaSec(
    lastNs: Long,
    currentNs: Long,
    maxDtSec: Double = 1.0 / 30.0,
): Double {
    if (lastNs == 0L) return 1.0 / 60.0
    return ((currentNs - lastNs) / 1_000_000_000.0).coerceIn(0.0, maxDtSec)
}

/**
 * Analytical damped harmonic oscillator matching Flutter `SpringSimulation`
 * (underdamped, critically damped, and overdamped closed-form solutions).
 *
 * Drive one or more springs together from a single `withFrameNanos` loop:
 * retargeting via [springTo] keeps continuous momentum with zero allocations.
 */
class ContinuousSpring(
    initialValue: Float,
    private val restTolerance: Double = 1e-3,
) {
    var value: Float = initialValue
        private set

    var target: Float = initialValue
        private set

    var velocity: Double = 0.0
        private set

    var isActive: Boolean = false
        private set

    private var activeParams: SpringParams = DockSprings.Travel
    private var startOffset: Double = 0.0
    private var startVelocity: Double = 0.0
    private var elapsedSec: Double = 0.0

    val acceleration: Double
        get() {
            if (!isActive) return 0.0
            val p = activeParams
            val omega = sqrt(p.stiffness / p.mass)
            val damping = 2.0 * p.dampingRatio * omega * p.mass
            return (p.stiffness * (target.toDouble() - value.toDouble()) - damping * velocity) / p.mass
        }

    fun jumpTo(newValue: Float) {
        value = newValue
        target = newValue
        velocity = 0.0
        elapsedSec = 0.0
        isActive = false
    }

    fun springTo(newTarget: Float, params: SpringParams) {
        if (isActive && abs(newTarget - target) < 1e-5f && params == activeParams) {
            return
        }
        val currentDist = abs(newTarget.toDouble() - value.toDouble())
        val omega = sqrt(params.stiffness / params.mass)
        if (currentDist < restTolerance && abs(velocity) < restTolerance * omega) {
            jumpTo(newTarget)
            return
        }
        startOffset = value.toDouble() - newTarget.toDouble()
        startVelocity = velocity
        target = newTarget
        activeParams = params
        elapsedSec = 0.0
        isActive = true
    }

    /**
     * Advances the closed-form solution by [dtSec]. Returns `true` if still moving.
     */
    fun advance(dtSec: Double): Boolean {
        if (!isActive) return false
        elapsedSec += dtSec.coerceIn(0.0, 0.05)

        val p = activeParams
        val omega0 = sqrt(p.stiffness / p.mass)
        val zeta = p.dampingRatio
        val t = elapsedSec
        val y0 = startOffset
        val v0 = startVelocity

        val y: Double
        val v: Double

        when {
            zeta < 1.0 - 1e-4 -> {
                val omegaD = omega0 * sqrt(1.0 - zeta * zeta)
                val r = -zeta * omega0
                val decay = exp(r * t)
                val c1 = y0
                val c2 = (v0 - r * c1) / omegaD
                val cosT = cos(omegaD * t)
                val sinT = sin(omegaD * t)
                y = decay * (c1 * cosT + c2 * sinT)
                v = decay * ((r * c1 + omegaD * c2) * cosT + (r * c2 - omegaD * c1) * sinT)
            }
            zeta <= 1.0 + 1e-4 -> {
                val r = -omega0
                val decay = exp(r * t)
                val c1 = y0
                val c2 = v0 - r * c1
                y = decay * (c1 + c2 * t)
                v = decay * (c2 + r * (c1 + c2 * t))
            }
            else -> {
                val gamma = omega0 * sqrt(zeta * zeta - 1.0)
                val r1 = -zeta * omega0 + gamma
                val r2 = -zeta * omega0 - gamma
                val c2 = (v0 - r1 * y0) / (r2 - r1)
                val c1 = y0 - c2
                val e1 = exp(r1 * t)
                val e2 = exp(r2 * t)
                y = c1 * e1 + c2 * e2
                v = c1 * r1 * e1 + c2 * r2 * e2
            }
        }

        if (abs(y) < restTolerance && abs(v) < restTolerance * omega0) {
            value = target
            velocity = 0.0
            isActive = false
            return false
        }

        value = (target.toDouble() + y).toFloat()
        velocity = v
        return true
    }
}
