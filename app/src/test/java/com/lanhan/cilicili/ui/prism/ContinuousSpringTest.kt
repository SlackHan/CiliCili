package com.lanhan.cilicili.ui.prism

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

class ContinuousSpringTest {

    @Test
    fun underdampedSpringOvershootsAndSettles() {
        val spring = ContinuousSpring(0f)
        spring.springTo(1f, OverlaySprings.PopupOpen)

        var maxVal = 0f
        repeat(120) {
            spring.advance(1.0 / 60.0)
            if (spring.value > maxVal) maxVal = spring.value
        }

        // k=400, zeta=0.754 produces ~2.7% overshoot before settling cleanly at 1.
        assertTrue("Expected slight overshoot (>1.01), got $maxVal", maxVal > 1.01f)
        assertTrue("Overshoot should remain gentle (<1.06), got $maxVal", maxVal < 1.06f)
        assertEquals(1f, spring.value, 0.005f)
        assertFalse(spring.isActive)
    }

    @Test
    fun criticallyDampedAlertEntryDoesNotOvershoot() {
        val spring = ContinuousSpring(0f)
        spring.springTo(1f, OverlaySprings.AlertEntry)

        var maxVal = 0f
        repeat(90) {
            spring.advance(1.0 / 60.0)
            if (spring.value > maxVal) maxVal = spring.value
        }

        assertTrue("Critically damped spring should not overshoot: $maxVal", maxVal <= 1.002f)
        assertEquals(1f, spring.value, 0.005f)
    }

    @Test
    fun overdampedSpringConvergesMonotonically() {
        val spring = ContinuousSpring(0f)
        val overdamped = SpringParams(stiffness = 220.0, dampingRatio = 1.6)
        spring.springTo(1f, overdamped)

        var prev = spring.value
        repeat(180) {
            spring.advance(1.0 / 60.0)
            assertTrue("Overdamped spring moved backwards: $prev -> ${spring.value}", spring.value >= prev - 1e-4f)
            prev = spring.value
        }
        assertEquals(1f, spring.value, 0.005f)
    }

    @Test
    fun retargetingPreservesVelocityContinuity() {
        val spring = ContinuousSpring(0f)
        spring.springTo(1f, DockSprings.Travel)
        repeat(5) { spring.advance(1.0 / 60.0) }
        val velocityBefore = spring.velocity
        val valueBefore = spring.value

        spring.springTo(2f, DockSprings.Follow)

        assertTrue("Expected non-zero velocity mid-flight", abs(velocityBefore) > 0.1)
        assertEquals(valueBefore, spring.value, 1e-5f)
        assertEquals(velocityBefore, spring.velocity, 1e-5)
    }

    @Test
    fun riseAndFallPeaksNearTargetTime() {
        assertEquals(0f, riseAndFall(0f, 0.098f, 3.3f), 1e-4f)
        assertEquals(1f, riseAndFall(0.098f, 0.098f, 3.3f), 0.01f)
        assertTrue(riseAndFall(0.6f, 0.098f, 3.3f) < 0.01f)
    }

    @Test
    fun frameDeltaSecClampsStallsAndHandlesFirstFrame() {
        assertEquals(1.0 / 60.0, frameDeltaSec(lastNs = 0L, currentNs = 1_000_000_000L), 1e-6)
        assertEquals(1.0 / 120.0, frameDeltaSec(lastNs = 1_000_000_000L, currentNs = 1_008_333_333L), 1e-6)
        // Warm-up / shader stall (200ms) must clamp to 1/30s so short droplet openings are not skipped.
        assertEquals(1.0 / 30.0, frameDeltaSec(lastNs = 1_000_000_000L, currentNs = 1_200_000_000L), 1e-6)
        // Clock skew must not advance backwards.
        assertEquals(0.0, frameDeltaSec(lastNs = 2_000_000_000L, currentNs = 1_500_000_000L), 1e-9)
    }
}
