package com.lanhan.cilicili.ui.prism

import android.graphics.BlurMaskFilter
import android.graphics.LinearGradient as AndroidLinearGradient
import android.graphics.Paint as AndroidPaint
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.Shader as AndroidShader
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.asAndroidPath
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import kotlin.math.min

internal fun Shape.toGlassPath(
    size: Size,
    layoutDirection: LayoutDirection,
    density: Density,
): Path = when (val outline = createOutline(size, layoutDirection, density)) {
    is Outline.Generic -> outline.path
    is Outline.Rounded -> Path().apply { addRoundRect(outline.roundRect) }
    is Outline.Rectangle -> Path().apply { addRect(outline.rect) }
}

/**
 * Draws the exact FlClash `prism_ui/shaders/liquid_glass.frag` pill rim highlight:
 * - Highlight intensity follows `normal.y^2` strictly along the top and bottom straight spans,
 *   vanishing smoothly to `0` at the left and right semicircle equators (zero white side brackets!).
 * - Dark mode omits the outer hairline (`hairline = 0`) so smoked obsidian glass floats cleanly
 *   on OLED `#000000` with zero sticker outline.
 * - Light mode adds a whisper-soft `hairline` (`0.35`) contact edge around the frosted pill.
 */
internal fun androidx.compose.ui.graphics.drawscope.DrawScope.drawFlClashPillRim(
    outlinePath: Path,
    isDark: Boolean,
    density: Density,
    rimStrength: Float = if (isDark) 0.14f else 0.48f,
    hairlineStrength: Float = if (isDark) 0f else 0.28f,
    rimDepth: Dp = 1.4.dp,
) {
    val peak = rimStrength.coerceIn(0f, 1f)
    if (peak > 0.005f) {
        // Steeper normal.y^4 falloff confined gently to top/bottom straight spans with soft blur
        // so dark-mode capsules never show sharp wireframe lines along their rounded ends.
        val softHighlightBrush = Brush.verticalGradient(
            0.00f to Color.White.copy(alpha = peak),
            0.08f to Color.White.copy(alpha = peak * 0.54f),
            0.18f to Color.White.copy(alpha = peak * 0.18f),
            0.30f to Color.Transparent,
            0.70f to Color.Transparent,
            0.82f to Color.White.copy(alpha = peak * 0.18f),
            0.92f to Color.White.copy(alpha = peak * 0.54f),
            1.00f to Color.White.copy(alpha = peak),
            startY = 0f,
            endY = size.height,
        )
        val blurPx = with(density) { (if (isDark) 1.35.dp else 0.9.dp).toPx() }
        val strokePx = with(density) { (rimDepth * 1.5f).toPx() }
        clipPath(outlinePath) {
            drawIntoCanvas { canvas ->
                val paint = AndroidPaint(AndroidPaint.ANTI_ALIAS_FLAG).apply {
                    style = AndroidPaint.Style.STROKE
                    strokeWidth = strokePx
                    shader = (softHighlightBrush as androidx.compose.ui.graphics.ShaderBrush).createShader(size)
                    maskFilter = BlurMaskFilter(blurPx, BlurMaskFilter.Blur.NORMAL)
                }
                canvas.nativeCanvas.drawPath(outlinePath.asAndroidPath(), paint)
            }
        }
    }

    // Light-mode whisper contact seal (kLine = 0.67dp). Dark mode stays 0.
    if (hairlineStrength > 0.005f) {
        val alpha = (if (isDark) 0.14f else 0.065f) * hairlineStrength.coerceIn(0f, 1f)
        drawPath(
            path = outlinePath,
            color = Color.Black.copy(alpha = alpha),
            style = Stroke(width = with(density) { 0.67.dp.toPx() }),
        )
    }
}

/**
 * Draws a restrained, photorealistic monochrome Liquid Glass `InnerShadow` + `45° Highlight`
 * for non-dock floating chrome (`BarButton`, `Pill`, `Dialog`).
 */
internal fun androidx.compose.ui.graphics.drawscope.DrawScope.drawOpticalGlassBevel(
    outlinePath: Path,
    isDark: Boolean,
    intensity: Float = 1f,
    density: Density,
) {
    val scale = intensity.coerceIn(0f, 1.3f)
    if (scale <= 0.01f) return

    // 1) Subtle recessed InnerShadow clipped strictly inside the glass perimeter (gives physical thickness).
    val innerShadowBlurPx = with(density) { 6.dp.toPx() }
    val innerShadowAlpha = (if (isDark) 0.42f else 0.08f) * scale
    val outerPad = innerShadowBlurPx * 3f
    val invertedShadowPath = Path().apply {
        fillType = PathFillType.EvenOdd
        addRect(
            Rect(
                left = -outerPad,
                top = -outerPad,
                right = size.width + outerPad,
                bottom = size.height + outerPad,
            ),
        )
        addPath(outlinePath, offset = Offset(0f, with(density) { -1.2.dp.toPx() }))
    }
    clipPath(outlinePath) {
        drawIntoCanvas { canvas ->
            val paint = AndroidPaint(AndroidPaint.ANTI_ALIAS_FLAG).apply {
                color = Color.Black.copy(alpha = innerShadowAlpha).toArgb()
                maskFilter = BlurMaskFilter(innerShadowBlurPx, BlurMaskFilter.Blur.NORMAL)
            }
            canvas.nativeCanvas.drawPath(invertedShadowPath.asAndroidPath(), paint)
        }

        // 2) Soft corner-to-corner inner light bevel (zero flat-side wireframe!).
        val topBevelBlurPx = with(density) { 2.8.dp.toPx() }
        val topBevelColor = Color.White.copy(alpha = (if (isDark) 0.14f else 0.50f) * scale)
        val topHighlightBrush = Brush.linearGradient(
            0.00f to topBevelColor,
            0.16f to Color.Transparent,
            0.84f to Color.Transparent,
            1.00f to Color.White.copy(alpha = (if (isDark) 0.08f else 0.30f) * scale),
            start = Offset.Zero,
            end = Offset(size.width, size.height),
        )
        drawIntoCanvas { canvas ->
            val shaderPaint = AndroidPaint(AndroidPaint.ANTI_ALIAS_FLAG).apply {
                style = AndroidPaint.Style.STROKE
                strokeWidth = with(density) { 2.0.dp.toPx() }
                shader = (topHighlightBrush as androidx.compose.ui.graphics.ShaderBrush).createShader(size)
                maskFilter = BlurMaskFilter(topBevelBlurPx, BlurMaskFilter.Blur.NORMAL)
            }
            canvas.nativeCanvas.drawPath(outlinePath.asAndroidPath(), shaderPaint)
        }

        // 3) Crisp opposing-shoulder hairline highlight (strictly diagonal, 0% on flat waist).
        val hairlineWidthPx = with(density) { (if (isDark) 0.65.dp else 0.85.dp).toPx() }
        val shoulderTop = Color.White.copy(alpha = (if (isDark) 0.42f else 0.85f) * scale)
        val shoulderBottom = Color.White.copy(alpha = (if (isDark) 0.26f else 0.60f) * scale)
        val directionalBrush = Brush.linearGradient(
            0.00f to shoulderTop,
            0.10f to shoulderTop.copy(alpha = shoulderTop.alpha * 0.28f),
            0.22f to Color.Transparent,
            0.78f to Color.Transparent,
            0.90f to shoulderBottom.copy(alpha = shoulderBottom.alpha * 0.28f),
            1.00f to shoulderBottom,
            start = Offset.Zero,
            end = Offset(size.width, size.height),
        )
        drawPath(
            path = outlinePath,
            brush = directionalBrush,
            style = Stroke(width = hairlineWidthPx),
            blendMode = if (isDark) BlendMode.Plus else BlendMode.SrcOver,
        )
    }

    // 4) Whisper-soft outer contact edge (prevents pure-black washout without a harsh white ring).
    drawPath(
        path = outlinePath,
        color = if (isDark) {
            Color.White.copy(alpha = 0.08f * scale)
        } else {
            Color.Black.copy(alpha = 0.045f * scale)
        },
        style = Stroke(width = with(density) { 0.5.dp.toPx() }),
    )
}

/**
 * Draws FlClash `LiquidGlassRim.alert` / `LiquidGlassRim.menu` optics (`p_liquid_glass.dart`):
 * - Outer `0.67.dp` dark contact line shaded `[side, corner, flat, flat, corner, side]` horizontally.
 * - Soft `BlendMode.Plus` highlight strongest at top/bottom centers, fading cleanly to `0` on sides.
 */
internal fun androidx.compose.ui.graphics.drawscope.DrawScope.drawFlClashOverlayRim(
    outlinePath: Path,
    isDark: Boolean,
    isAlert: Boolean,
    intensity: Float,
    density: Density,
    bounds: Rect = Rect(Offset.Zero, size),
    cornerRadiusPx: Float = 0f,
) {
    val k = intensity.coerceIn(0f, 1.2f)
    if (k <= 0.01f || bounds.width <= 1f || bounds.height <= 1f) return

    // Exact FlClash LiquidGlassRim values (dark: alert 0.75/0.10/0.03/0.22, menu 0.27/0.10/0.02/0.22;
    // light: alert 0.35/0.22/0.12/0.16, menu 0.25/0.15/0.09/0.16).
    val side = (if (isDark) (if (isAlert) 0.75f else 0.27f) else (if (isAlert) 0.35f else 0.25f)) * k * 0.72f
    val corner = (if (isDark) (if (isAlert) 0.10f else 0.10f) else (if (isAlert) 0.22f else 0.15f)) * k * 0.72f
    val flat = (if (isDark) (if (isAlert) 0.03f else 0.02f) else (if (isAlert) 0.12f else 0.09f)) * k * 0.72f
    val shine = (if (isDark) 0.22f else 0.16f) * k

    val across = (min(cornerRadiusPx, bounds.minDimension * 0.5f) / bounds.width).coerceIn(0.05f, 0.40f)
    val lineBrush = Brush.horizontalGradient(
        0.00f to Color.Black.copy(alpha = side),
        (across * 0.25f) to Color.Black.copy(alpha = corner),
        across to Color.Black.copy(alpha = flat),
        (1f - across) to Color.Black.copy(alpha = flat),
        (1f - across * 0.25f) to Color.Black.copy(alpha = corner),
        1.00f to Color.Black.copy(alpha = side),
        startX = bounds.left,
        endX = bounds.right,
    )
    drawPath(
        path = outlinePath,
        brush = lineBrush,
        style = Stroke(width = with(density) { 0.67.dp.toPx() }),
    )

    // Top/bottom-centered added-light highlight aligned strictly to `bounds.top..bounds.bottom`
    // (fixes root-coordinate misalignment when drawn inside full-screen overlay canvases).
    val blurPx = with(density) { (if (isDark) 1.4.dp else 1.1.dp).toPx() }
    val strokePx = with(density) { 1.8.dp.toPx() }
    val peakColor = Color.White.copy(alpha = shine).toArgb()
    val midColor = Color.White.copy(alpha = shine * 0.55f).toArgb()
    val sheenShader = AndroidLinearGradient(
        0f,
        bounds.top,
        0f,
        bounds.bottom,
        intArrayOf(
            peakColor,
            midColor,
            android.graphics.Color.TRANSPARENT,
            android.graphics.Color.TRANSPARENT,
            midColor,
            peakColor,
        ),
        floatArrayOf(0.00f, 0.12f, 0.30f, 0.70f, 0.88f, 1.00f),
        AndroidShader.TileMode.CLAMP,
    )
    clipPath(outlinePath) {
        drawIntoCanvas { canvas ->
            val paint = AndroidPaint(AndroidPaint.ANTI_ALIAS_FLAG).apply {
                style = AndroidPaint.Style.STROKE
                strokeWidth = strokePx
                shader = sheenShader
                maskFilter = BlurMaskFilter(blurPx, BlurMaskFilter.Blur.NORMAL)
                xfermode = PorterDuffXfermode(PorterDuff.Mode.ADD)
            }
            canvas.nativeCanvas.drawPath(outlinePath.asAndroidPath(), paint)
        }
    }
}

internal fun defaultGlassShadow(kind: LiquidGlassKind): Dp = when (kind) {
    LiquidGlassKind.Dock -> 12.dp
    LiquidGlassKind.Dialog -> 28.dp
    LiquidGlassKind.Menu -> 22.dp
    LiquidGlassKind.BarButton -> 5.dp
    LiquidGlassKind.Pill -> 5.dp
}
