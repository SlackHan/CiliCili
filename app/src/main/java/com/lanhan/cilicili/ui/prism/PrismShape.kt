package com.lanhan.cilicili.ui.prism

import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Immutable
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import kotlin.math.min

/**
 * Corner radius scale aligned with FlClash `prism_ui/lib/shape.dart`.
 * Selected by a component's shortest side so pills, cards, sheets, and alerts keep
 * harmonious continuous curvature.
 */
object PrismCorner {
    val None: Dp = 0.dp
    val Xs: Dp = 4.dp
    val Sm: Dp = 8.dp
    val Md: Dp = 16.dp
    val Lg: Dp = 20.dp
    val Xl: Dp = 24.dp
    val ListGroup: Dp = 26.dp
    val Xxl: Dp = 28.dp
    val Alert: Dp = 34.dp
    val Full: Dp = 1000.dp

    /**
     * Snaps to the largest token at or below one third of [shortestSide].
     */
    fun fit(shortestSide: Dp): Dp {
        val limit = shortestSide / 3f
        return when {
            limit >= Xxl -> Xxl
            limit >= Xl -> Xl
            limit >= Lg -> Lg
            limit >= Md -> Md
            limit >= Sm -> Sm
            limit >= Xs -> Xs
            else -> None
        }
    }
}

/**
 * Continuous-curvature superellipse-like rounded rectangle shape inspired by iOS / FlClash.
 */
@Immutable
data class SquircleShape(
    val topStart: Dp,
    val topEnd: Dp,
    val bottomEnd: Dp,
    val bottomStart: Dp,
    val cornerSmoothing: Float = 0.6f,
) : Shape {
    constructor(radius: Dp, cornerSmoothing: Float = 0.6f) : this(
        topStart = radius,
        topEnd = radius,
        bottomEnd = radius,
        bottomStart = radius,
        cornerSmoothing = cornerSmoothing,
    )

    override fun createOutline(
        size: Size,
        layoutDirection: LayoutDirection,
        density: Density,
    ): Outline {
        if (size.width <= 0f || size.height <= 0f) {
            return Outline.Generic(Path())
        }
        val isRtl = layoutDirection == LayoutDirection.Rtl
        val tl = with(density) { (if (isRtl) topEnd else topStart).toPx() }
        val tr = with(density) { (if (isRtl) topStart else topEnd).toPx() }
        val br = with(density) { (if (isRtl) bottomStart else bottomEnd).toPx() }
        val bl = with(density) { (if (isRtl) bottomEnd else bottomStart).toPx() }

        val path = buildSquirclePath(
            size = size,
            topLeftPx = tl,
            topRightPx = tr,
            bottomRightPx = br,
            bottomLeftPx = bl,
            cornerSmoothing = cornerSmoothing,
        )
        return Outline.Generic(path)
    }
}

/**
 * Builds a continuous-curvature path reusable by both [SquircleShape] and
 * [PrismGlassSurface]'s optical specular rim renderer.
 */
fun buildSquirclePath(
    size: Size,
    topLeftPx: Float,
    topRightPx: Float,
    bottomRightPx: Float,
    bottomLeftPx: Float,
    cornerSmoothing: Float = 0.6f,
): Path {
    val w = size.width
    val h = size.height
    val maxR = min(w, h) * 0.5f

    val tl = topLeftPx.coerceIn(0f, maxR)
    val tr = topRightPx.coerceIn(0f, maxR)
    val br = bottomRightPx.coerceIn(0f, maxR)
    val bl = bottomLeftPx.coerceIn(0f, maxR)

    // When all corners saturate into a true capsule/pill or smoothing is zero, emit exact round rect.
    val isCapsule = (tl >= maxR - 0.5f && tr >= maxR - 0.5f && br >= maxR - 0.5f && bl >= maxR - 0.5f)
    if (cornerSmoothing <= 0.01f || isCapsule) {
        return Path().apply {
            addRoundRect(
                RoundRect(
                    left = 0f,
                    top = 0f,
                    right = w,
                    bottom = h,
                    topLeftCornerRadius = CornerRadius(tl),
                    topRightCornerRadius = CornerRadius(tr),
                    bottomRightCornerRadius = CornerRadius(br),
                    bottomLeftCornerRadius = CornerRadius(bl),
                ),
            )
        }
    }

    val s = cornerSmoothing.coerceIn(0f, 1f)
    // Cubic Bezier control factor giving softer shoulder transitions than a circular arc (0.55228).
    // Blended toward a superellipse shoulder where `ext` lengthens the straight-to-curve blend slightly.
    fun extFor(r: Float, availX: Float, availY: Float): Float {
        if (r <= 0f) return 0f
        val ideal = r * (1f + 0.28f * s)
        return min(ideal, min(availX, availY))
    }

    val halfW = w * 0.5f
    val halfH = h * 0.5f
    val tlE = extFor(tl, halfW, halfH)
    val trE = extFor(tr, halfW, halfH)
    val brE = extFor(br, halfW, halfH)
    val blE = extFor(bl, halfW, halfH)

    // Handle pull factor keeps mid-corner tightness pleasing without pinching.
    val pull = 0.58f - 0.14f * s

    return Path().apply {
        // Start along top edge after top-left corner
        moveTo(tlE, 0f)

        // Top edge -> Top-right corner
        lineTo(w - trE, 0f)
        if (tr > 0f) {
            cubicTo(
                x1 = w - trE + trE * pull,
                y1 = 0f,
                x2 = w,
                y2 = trE - trE * pull,
                x3 = w,
                y3 = trE,
            )
        }

        // Right edge -> Bottom-right corner
        lineTo(w, h - brE)
        if (br > 0f) {
            cubicTo(
                x1 = w,
                y1 = h - brE + brE * pull,
                x2 = w - brE + brE * pull,
                y2 = h,
                x3 = w - brE,
                y3 = h,
            )
        }

        // Bottom edge -> Bottom-left corner
        lineTo(blE, h)
        if (bl > 0f) {
            cubicTo(
                x1 = blE - blE * pull,
                y1 = h,
                x2 = 0f,
                y2 = h - blE + blE * pull,
                x3 = 0f,
                y3 = h - blE,
            )
        }

        // Left edge -> Top-left corner
        lineTo(0f, tlE)
        if (tl > 0f) {
            cubicTo(
                x1 = 0f,
                y1 = tlE - tlE * pull,
                x2 = tlE - tlE * pull,
                y2 = 0f,
                x3 = tlE,
                y3 = 0f,
            )
        }

        close()
    }
}

object PrismShape {
    val none: SquircleShape = SquircleShape(PrismCorner.None)
    val xs: SquircleShape = SquircleShape(PrismCorner.Xs)
    val sm: SquircleShape = SquircleShape(PrismCorner.Sm)
    val md: SquircleShape = SquircleShape(PrismCorner.Md)
    val lg: SquircleShape = SquircleShape(PrismCorner.Lg)
    val xl: SquircleShape = SquircleShape(PrismCorner.Xl)
    val listGroup: SquircleShape = SquircleShape(PrismCorner.ListGroup)
    val xxl: SquircleShape = SquircleShape(PrismCorner.Xxl)
    val alert: SquircleShape = SquircleShape(PrismCorner.Alert)
    val full: SquircleShape = SquircleShape(PrismCorner.Full, cornerSmoothing = 0f)
    val circle: Shape = CircleShape

    fun all(corner: Dp): SquircleShape = SquircleShape(corner)

    fun top(corner: Dp): SquircleShape = SquircleShape(
        topStart = corner,
        topEnd = corner,
        bottomEnd = 0.dp,
        bottomStart = 0.dp,
    )

    fun vertical(top: Dp = PrismCorner.None, bottom: Dp = PrismCorner.None): SquircleShape =
        SquircleShape(
            topStart = top,
            topEnd = top,
            bottomEnd = bottom,
            bottomStart = bottom,
        )
}
