package com.lanhan.cilicili.ui.prism

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathOperation
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Faithful Jetpack Compose port of FlClash `prism_ui/lib/goo.dart` (`gooPairOutline`).
 *
 * Uses the exact polynomial smooth-minimum SDF field (`smoothMin`) and adaptive ray
 * casting with Douglas-Peucker simplification so any rounded menu platter and pill/circle
 * droplet fuse into one mathematically continuous iOS 27 pear-shaped metaball in any direction.
 */
internal object PrismGoo {
    private const val SEED_TURNS = 4
    private const val SQUIRCLE_SMOOTHING = 0.60f

    private enum class Reach { DEEP, FLOWING, CLEAR }

    data class GooOutlineResult(
        val path: Path,
        val platterPath: Path,
        val merged: Boolean,
        val depth: Float,
    )

    fun smoothMin(a: Float, b: Float, blend: Float): Float {
        if (blend <= 0f) return min(a, b)
        val h = (0.5f + 0.5f * (b - a) / blend).coerceIn(0f, 1f)
        return b + (a - b) * h - blend * h * (1f - h)
    }

    fun roundedDistance(rect: Rect, radius: Float, point: Offset): Float {
        val round = min(radius, rect.minDimension * 0.5f)
        val qx = abs(point.x - rect.center.x) - rect.width * 0.5f + round
        val qy = abs(point.y - rect.center.y) - rect.height * 0.5f + round
        val ox = max(qx, 0f)
        val oy = max(qy, 0f)
        return sqrt(ox * ox + oy * oy) + min(max(qx, qy), 0f) - round
    }

    private fun pillDistance(pill: Rect, point: Offset): Float =
        roundedDistance(pill, pill.minDimension * 0.5f, point)

    /**
     * Negative while [b] still swells [a]'s outline through [blend]; >= 0 once fully absorbed.
     */
    fun pairDepth(a: Rect, radius: Float, b: Rect, blend: Float): Float {
        val d1 = roundedDistance(a, radius, b.topLeft)
        val d2 = roundedDistance(a, radius, b.topRight)
        val d3 = roundedDistance(a, radius, b.bottomLeft)
        val d4 = roundedDistance(a, radius, b.bottomRight)
        return -max(max(d1, d2), max(d3, d4)) - blend
    }

    internal enum class GooBranch {
        PLATTER_ONLY,
        DOMINANT_DROPLET,
        DOMINANT_PLATTER,
        DROPLET_ABSORBS_PLATTER,
        FUSED,
    }

    internal fun resolveOutlineBranch(
        a: Rect,
        radius: Float,
        b: Rect?,
        blend: Float,
    ): GooBranch {
        if (b == null || b.isEmpty) return GooBranch.PLATTER_ONLY
        val clampedR = radius.coerceIn(0f, a.minDimension * 0.5f)
        if (pairDepth(a, clampedR, b, blend) >= 0f) return GooBranch.PLATTER_ONLY
        if (blend <= 0.5f) {
            return if (b.width * b.height > a.width * a.height) {
                GooBranch.DOMINANT_DROPLET
            } else {
                GooBranch.DOMINANT_PLATTER
            }
        }
        val pillRadius = b.minDimension * 0.5f
        if (pairDepth(b, pillRadius, a, blend) >= 0f) return GooBranch.DROPLET_ABSORBS_PLATTER
        return GooBranch.FUSED
    }

    fun pairResult(
        a: Rect,
        radius: Float,
        b: Rect?,
        blend: Float,
        turns: Int = 96,
        tolerance: Float = 0.15f,
    ): GooOutlineResult {
        val clampedR = radius.coerceIn(0f, a.minDimension * 0.5f)
        val platter = buildSquircleOrRound(a, clampedR)
        val branch = resolveOutlineBranch(a = a, radius = clampedR, b = b, blend = blend)
        if (b == null || b.isEmpty) {
            return GooOutlineResult(path = platter, platterPath = platter, merged = true, depth = Float.MAX_VALUE)
        }
        val depth = pairDepth(a, clampedR, b, blend)
        val pillRadius = b.minDimension * 0.5f
        return when (branch) {
            GooBranch.PLATTER_ONLY -> GooOutlineResult(
                path = platter,
                platterPath = platter,
                merged = true,
                depth = depth,
            )
            GooBranch.DOMINANT_PLATTER -> GooOutlineResult(
                path = platter,
                platterPath = platter,
                merged = false,
                depth = depth,
            )
            GooBranch.DOMINANT_DROPLET,
            GooBranch.DROPLET_ABSORBS_PLATTER,
            -> GooOutlineResult(
                path = buildSquircleOrRound(b, pillRadius),
                platterPath = platter,
                merged = false,
                depth = depth,
            )
            GooBranch.FUSED -> {
                val pill = buildSquircleOrRound(b, pillRadius)
                val bridge = traceBridge(a, clampedR, b, blend, turns = turns, tolerance = tolerance)
                val merged = Path()
                merged.op(platter, pill, PathOperation.Union)
                val result = if (bridge == null) {
                    merged
                } else {
                    Path().apply { op(merged, bridge, PathOperation.Union) }
                }
                GooOutlineResult(path = result, platterPath = platter, merged = false, depth = depth)
            }
        }
    }

    fun pairOutline(
        a: Rect,
        radius: Float,
        b: Rect,
        blend: Float,
        turns: Int = 96,
        tolerance: Float = 0.15f,
    ): Path = pairResult(a = a, radius = radius, b = b, blend = blend, turns = turns, tolerance = tolerance).path

    fun buildSquircleOrRound(rect: Rect, radius: Float): Path {
        val r = radius.coerceIn(0f, rect.minDimension * 0.5f)
        return buildSquirclePath(
            size = Size(rect.width, rect.height),
            topLeftPx = r,
            topRightPx = r,
            bottomRightPx = r,
            bottomLeftPx = r,
            cornerSmoothing = SQUIRCLE_SMOOTHING,
        ).apply {
            translate(Offset(rect.left, rect.top))
        }
    }

    private fun traceBridge(
        a: Rect,
        radius: Float,
        b: Rect,
        blend: Float,
        turns: Int,
        tolerance: Float,
    ): Path? {
        if (blend <= 0f || b.isEmpty) return null
        val center = b.center
        val limit = b.maxDimension * 0.5f + a.maxDimension + blend

        fun field(pt: Offset): Float =
            smoothMin(roundedDistance(a, radius, pt), pillDistance(b, pt), blend)

        fun reach(dx: Float, dy: Float): Offset {
            var inside = 0f
            var distance = 0f
            while (distance < limit) {
                val px = center.x + dx * distance
                val py = center.y + dy * distance
                val pt = Offset(px, py)
                val toA = roundedDistance(a, radius, pt)
                if (toA < -blend) {
                    return pt
                }
                val depth = smoothMin(toA, pillDistance(b, pt), blend)
                if (depth >= 0f) {
                    var outside = distance
                    repeat(4) {
                        val mid = (inside + outside) * 0.5f
                        if (field(Offset(center.x + dx * mid, center.y + dy * mid)) < 0f) {
                            inside = mid
                        } else {
                            outside = mid
                        }
                    }
                    break
                }
                inside = distance
                distance += max(0.75f, min(-depth, toA + blend))
            }
            return Offset(center.x + dx * inside, center.y + dy * inside)
        }

        val ends = arrayOfNulls<Offset>(turns)
        val depths = FloatArray(turns)
        val twoPi = (2.0 * PI).toFloat()

        fun reachOf(turn: Int): Reach {
            val d = depths[turn % turns]
            return when {
                d < -blend -> Reach.DEEP
                d < blend -> Reach.FLOWING
                else -> Reach.CLEAR
            }
        }

        fun cast(turn: Int) {
            val angle = (turn.toFloat() / turns) * twoPi
            val end = reach(cos(angle), sin(angle))
            ends[turn] = end
            depths[turn] = roundedDistance(a, radius, end)
        }

        fun skip(from: Int, to: Int) {
            for (t in from + 1 until to) {
                if (ends[t] == null) depths[t] = depths[from]
            }
        }

        fun refine(from: Int, to: Int) {
            if (to - from < 2) return
            val alike = reachOf(from) == reachOf(to)
            if (alike && reachOf(from) != Reach.FLOWING) {
                skip(from, to)
                return
            }
            val mid = (from + to) / 2
            cast(mid)
            val eFrom = ends[from]
            val eTo = ends[to % turns]
            val eMid = ends[mid]
            if (alike &&
                reachOf(mid) == reachOf(from) &&
                eFrom != null && eTo != null && eMid != null &&
                offChord(eFrom, eTo, eMid) <= tolerance
            ) {
                skip(from, to)
                return
            }
            refine(from, mid)
            refine(mid, to)
        }

        var t = 0
        while (t < turns) {
            cast(t)
            t += SEED_TURNS
        }
        t = 0
        while (t < turns) {
            refine(t, t + SEED_TURNS)
            t += SEED_TURNS
        }

        var hasFlow = false
        for (i in 0 until turns) {
            if (depths[i] < blend) {
                hasFlow = true
                break
            }
        }
        if (!hasFlow) return null

        val firstClear = (0 until turns).firstOrNull { depths[it] >= blend } ?: 0
        val path = Path()
        val fan = ArrayList<Int>(turns)

        fun closeFan() {
            if (fan.size > 1) {
                val rim = ArrayList<Offset>(fan.size)
                for (idx in fan.indices) {
                    val turn = fan[idx]
                    val end = ends[turn] ?: continue
                    val isDeepPrev = idx > 0 && depths[fan[idx - 1]] < -blend
                    val isDeepCur = depths[turn] < -blend
                    val isDeepNext = idx < fan.lastIndex && depths[fan[idx + 1]] < -blend
                    if (idx == 0 || idx == fan.lastIndex || !isDeepPrev || !isDeepCur || !isDeepNext) {
                        rim.add(end)
                    }
                }
                val simplified = douglasPeucker(rim, tolerance)
                if (simplified.size >= 2) {
                    path.moveTo(center.x, center.y)
                    for (pt in simplified) path.lineTo(pt.x, pt.y)
                    path.close()
                }
            }
            fan.clear()
        }

        for (i in 0..turns) {
            val turn = (firstClear + i) % turns
            if (depths[turn] < blend) {
                fan.add(turn)
            } else {
                closeFan()
            }
        }
        closeFan()
        return path
    }

    private fun offChord(from: Offset, to: Offset, pt: Offset): Float {
        val cx = to.x - from.x
        val cy = to.y - from.y
        val len = sqrt(cx * cx + cy * cy)
        val ox = pt.x - from.x
        val oy = pt.y - from.y
        return if (len == 0f) sqrt(ox * ox + oy * oy) else abs(ox * cy - oy * cx) / len
    }

    private fun douglasPeucker(points: List<Offset>, tolerance: Float): List<Offset> {
        if (points.size < 3) return points
        val kept = BooleanArray(points.size)
        kept[0] = true
        kept[points.lastIndex] = true

        fun split(from: Int, to: Int) {
            var farthest = 0f
            var at = -1
            for (i in from + 1 until to) {
                val off = offChord(points[from], points[to], points[i])
                if (off > farthest) {
                    farthest = off
                    at = i
                }
            }
            if (at >= 0 && farthest > tolerance) {
                kept[at] = true
                split(from, at)
                split(at, to)
            }
        }

        split(0, points.lastIndex)
        val result = ArrayList<Offset>(points.size)
        for (i in points.indices) {
            if (kept[i]) result.add(points[i])
        }
        return result
    }
}
