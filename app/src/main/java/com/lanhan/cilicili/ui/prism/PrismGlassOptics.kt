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
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import kotlin.math.abs
import kotlin.math.min

/**
 * Reusable native paint/shader/path scratch holder for glass rim renderers so 120 Hz scrolling
 * incurs zero per-frame allocations of [Path], [AndroidPaint], [BlurMaskFilter], or shaders.
 */
internal class GlassOpticsScratch {
    val addXfermode = PorterDuffXfermode(PorterDuff.Mode.ADD)
    val rimPaint = AndroidPaint(AndroidPaint.ANTI_ALIAS_FLAG).apply {
        style = AndroidPaint.Style.STROKE
    }
    var lastHeight = -1f
    var lastTop = Float.NaN
    var lastBottom = Float.NaN
    var lastBlurPx = -1f
    var lastStrokePx = -1f
    var lastPeakColor = 0
    var lastMidColor = 0
    var cachedShader: AndroidLinearGradient? = null

    fun ensureAdditiveSheen(
        top: Float,
        bottom: Float,
        blurPx: Float,
        strokePx: Float,
        peakColor: Int,
        midColor: Int,
        fractions: FloatArray,
    ): AndroidPaint {
        val safeBlur = blurPx.coerceAtLeast(0.5f)
        if (abs(safeBlur - lastBlurPx) > 0.1f) {
            rimPaint.maskFilter = BlurMaskFilter(safeBlur, BlurMaskFilter.Blur.NORMAL)
            lastBlurPx = safeBlur
        }
        if (abs(strokePx - lastStrokePx) > 0.05f) {
            rimPaint.strokeWidth = strokePx
            lastStrokePx = strokePx
        }
        if (cachedShader == null ||
            top != lastTop ||
            bottom != lastBottom ||
            peakColor != lastPeakColor ||
            midColor != lastMidColor
        ) {
            cachedShader = AndroidLinearGradient(
                0f,
                top,
                0f,
                bottom,
                intArrayOf(
                    peakColor,
                    midColor,
                    android.graphics.Color.TRANSPARENT,
                    android.graphics.Color.TRANSPARENT,
                    midColor,
                    peakColor,
                ),
                fractions,
                AndroidShader.TileMode.CLAMP,
            )
            rimPaint.shader = cachedShader
            lastTop = top
            lastBottom = bottom
            lastPeakColor = peakColor
            lastMidColor = midColor
        }
        rimPaint.xfermode = addXfermode
        return rimPaint
    }

    fun ensurePillSheen(
        height: Float,
        blurPx: Float,
        strokePx: Float,
        peak: Float,
    ): AndroidPaint {
        val safeBlur = blurPx.coerceAtLeast(0.5f)
        val peakArgb = Color.White.copy(alpha = peak).toArgb()
        val midArgb = Color.White.copy(alpha = peak * 0.54f).toArgb()
        val lowArgb = Color.White.copy(alpha = peak * 0.18f).toArgb()
        if (abs(safeBlur - lastBlurPx) > 0.1f) {
            rimPaint.maskFilter = BlurMaskFilter(safeBlur, BlurMaskFilter.Blur.NORMAL)
            lastBlurPx = safeBlur
        }
        if (abs(strokePx - lastStrokePx) > 0.05f) {
            rimPaint.strokeWidth = strokePx
            lastStrokePx = strokePx
        }
        if (cachedShader == null || height != lastHeight || peakArgb != lastPeakColor) {
            cachedShader = AndroidLinearGradient(
                0f,
                0f,
                0f,
                height,
                intArrayOf(
                    peakArgb,
                    midArgb,
                    lowArgb,
                    android.graphics.Color.TRANSPARENT,
                    android.graphics.Color.TRANSPARENT,
                    lowArgb,
                    midArgb,
                    peakArgb,
                ),
                PILL_STOP_FRACTIONS,
                AndroidShader.TileMode.CLAMP,
            )
            rimPaint.shader = cachedShader
            lastHeight = height
            lastPeakColor = peakArgb
        }
        rimPaint.xfermode = null
        return rimPaint
    }
}

private val PILL_STOP_FRACTIONS = floatArrayOf(0.00f, 0.08f, 0.18f, 0.30f, 0.70f, 0.82f, 0.92f, 1.00f)
private val BAR_STOP_FRACTIONS = floatArrayOf(0.00f, 0.14f, 0.32f, 0.68f, 0.86f, 1.00f)
private val OVERLAY_STOP_FRACTIONS = floatArrayOf(0.00f, 0.12f, 0.30f, 0.70f, 0.88f, 1.00f)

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
    scratch: GlassOpticsScratch? = null,
) {
    val peak = rimStrength.coerceIn(0f, 1f)
    if (peak > 0.005f) {
        // Steeper normal.y^4 falloff confined gently to top/bottom straight spans with soft blur
        // so dark-mode capsules never show sharp wireframe lines along their rounded ends.
        val blurPx = with(density) { (if (isDark) 1.35.dp else 0.9.dp).toPx() }
        val strokePx = with(density) { (rimDepth * 1.5f).toPx() }
        val paint = scratch?.ensurePillSheen(size.height, blurPx, strokePx, peak)
            ?: AndroidPaint(AndroidPaint.ANTI_ALIAS_FLAG).apply {
                style = AndroidPaint.Style.STROKE
                strokeWidth = strokePx
                val peakArgb = Color.White.copy(alpha = peak).toArgb()
                val midArgb = Color.White.copy(alpha = peak * 0.54f).toArgb()
                val lowArgb = Color.White.copy(alpha = peak * 0.18f).toArgb()
                shader = AndroidLinearGradient(
                    0f, 0f, 0f, size.height,
                    intArrayOf(
                        peakArgb, midArgb, lowArgb,
                        android.graphics.Color.TRANSPARENT, android.graphics.Color.TRANSPARENT,
                        lowArgb, midArgb, peakArgb,
                    ),
                    PILL_STOP_FRACTIONS,
                    AndroidShader.TileMode.CLAMP,
                )
                maskFilter = BlurMaskFilter(blurPx, BlurMaskFilter.Blur.NORMAL)
            }
        clipPath(outlinePath) {
            drawIntoCanvas { canvas ->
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
    bounds: Rect,
    cornerRadiusPx: Float = 0f,
    scratch: GlassOpticsScratch? = null,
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
    val paint = scratch?.ensureAdditiveSheen(
        top = bounds.top,
        bottom = bounds.bottom,
        blurPx = blurPx,
        strokePx = strokePx,
        peakColor = peakColor,
        midColor = midColor,
        fractions = OVERLAY_STOP_FRACTIONS,
    ) ?: AndroidPaint(AndroidPaint.ANTI_ALIAS_FLAG).apply {
        style = AndroidPaint.Style.STROKE
        strokeWidth = strokePx
        shader = AndroidLinearGradient(
            0f, bounds.top, 0f, bounds.bottom,
            intArrayOf(
                peakColor, midColor,
                android.graphics.Color.TRANSPARENT, android.graphics.Color.TRANSPARENT,
                midColor, peakColor,
            ),
            OVERLAY_STOP_FRACTIONS,
            AndroidShader.TileMode.CLAMP,
        )
        maskFilter = BlurMaskFilter(blurPx, BlurMaskFilter.Blur.NORMAL)
        xfermode = PorterDuffXfermode(PorterDuff.Mode.ADD)
    }
    clipPath(outlinePath) {
        drawIntoCanvas { canvas ->
            canvas.nativeCanvas.drawPath(outlinePath.asAndroidPath(), paint)
        }
    }
}

internal fun defaultGlassShadow(kind: LiquidGlassKind): Dp = when (kind) {
    LiquidGlassKind.Dock -> 12.dp
    LiquidGlassKind.Dialog -> 28.dp
    LiquidGlassKind.Menu -> 22.dp
    LiquidGlassKind.BarButton -> 6.dp
    LiquidGlassKind.Pill, LiquidGlassKind.TintedPill -> 6.dp
}

/**
 * Draws the FlClash `LiquidGlassStyle.regular` / `tinted` rim for top-bar buttons and pills:
 * crisp top/bottom additive specular highlight (`rimFocus = 1`, zero flat side brackets) plus
 * a whisper-soft horizontal contact edge.
 */
internal fun androidx.compose.ui.graphics.drawscope.DrawScope.drawFlClashBarRim(
    outlinePath: Path,
    isDark: Boolean,
    isTinted: Boolean,
    intensity: Float,
    density: Density,
    scratch: GlassOpticsScratch? = null,
) {
    val k = intensity.coerceIn(0f, 1.3f)
    if (k <= 0.01f) return
    val shineAlpha = when {
        isTinted && isDark -> 0.22f
        isTinted -> 0.28f
        isDark -> 0.30f
        else -> 0.44f
    } * k

    val blurPx = with(density) { (if (isDark) 1.35.dp else 1.1.dp).toPx() }
    val strokePx = with(density) { 1.8.dp.toPx() }
    val peakColor = Color.White.copy(alpha = shineAlpha.coerceIn(0f, 1f)).toArgb()
    val midColor = Color.White.copy(alpha = (shineAlpha * 0.38f).coerceIn(0f, 1f)).toArgb()
    val paint = scratch?.ensureAdditiveSheen(
        top = 0f,
        bottom = size.height,
        blurPx = blurPx,
        strokePx = strokePx,
        peakColor = peakColor,
        midColor = midColor,
        fractions = BAR_STOP_FRACTIONS,
    ) ?: AndroidPaint(AndroidPaint.ANTI_ALIAS_FLAG).apply {
        style = AndroidPaint.Style.STROKE
        strokeWidth = strokePx
        shader = AndroidLinearGradient(
            0f, 0f, 0f, size.height,
            intArrayOf(
                peakColor, midColor,
                android.graphics.Color.TRANSPARENT, android.graphics.Color.TRANSPARENT,
                midColor, peakColor,
            ),
            BAR_STOP_FRACTIONS,
            AndroidShader.TileMode.CLAMP,
        )
        maskFilter = BlurMaskFilter(blurPx, BlurMaskFilter.Blur.NORMAL)
        xfermode = PorterDuffXfermode(PorterDuff.Mode.ADD)
    }
    clipPath(outlinePath) {
        drawIntoCanvas { canvas ->
            canvas.nativeCanvas.drawPath(outlinePath.asAndroidPath(), paint)
        }
    }

    // Whisper-soft uniform contact edge — zero dark left/right wireframe brackets.
    val edgeAlpha = when {
        isDark && isTinted -> 0.10f
        isDark -> 0.12f
        isTinted -> 0.06f
        else -> 0.045f
    } * k
    drawPath(
        path = outlinePath,
        color = Color.Black.copy(alpha = edgeAlpha),
        style = Stroke(width = with(density) { 0.55.dp.toPx() }),
    )
}

/**
 * Reusable scratch buffers for [drawThumbLensDroplet] so scrolling lists containing many
 * [PrismSwitch] rows incur zero per-frame allocations of [Path], [AndroidPaint], or [BlurMaskFilter].
 */
internal class ThumbLensScratch {
    val outline = Path()
    val outsidePath = Path().apply { fillType = PathFillType.EvenOdd }
    val shadowPaint = AndroidPaint(AndroidPaint.ANTI_ALIAS_FLAG)
    var lastRect = Rect.Zero
    var lastPad = -1f
    var lastBlurPx = -1f

    fun prepare(rect: Rect, pad: Float, blurPx: Float, shadowArgb: Int) {
        if (rect != lastRect || abs(pad - lastPad) > 0.5f) {
            val corner = CornerRadius(rect.height * 0.5f)
            outline.reset()
            outline.addRoundRect(RoundRect(rect, corner))
            outsidePath.reset()
            outsidePath.addRect(Rect(rect.left - pad, rect.top - pad, rect.right + pad, rect.bottom + pad))
            outsidePath.addPath(outline)
            lastRect = rect
            lastPad = pad
        }
        val safeBlur = blurPx.coerceAtLeast(1f)
        if (abs(safeBlur - lastBlurPx) > 0.25f) {
            shadowPaint.maskFilter = BlurMaskFilter(safeBlur, BlurMaskFilter.Blur.NORMAL)
            lastBlurPx = safeBlur
        }
        shadowPaint.color = shadowArgb
    }
}

/**
 * Draws a FlClash `LensGlass` droplet thumb with crisp ultra chromatic bevel: solid [fillColor]
 * fades cleanly into clear glass with shadow cast strictly OUTSIDE the perimeter (`EvenOdd` clip).
 */
internal fun DrawScope.drawThumbLensDroplet(
    rect: Rect,
    fillColor: Color,
    lift: Float,
    glassEnabled: Boolean,
    isDark: Boolean,
    density: Density,
    scratch: ThumbLensScratch? = null,
) {
    val amount = lift.coerceIn(0f, 1f)
    val corner = CornerRadius(rect.height * 0.5f)
    val shadowBlurPx = with(density) { (if (glassEnabled && amount > 0.05f) 4.dp else 2.dp).toPx() }
    val shadowOffsetYPx = with(density) { (if (glassEnabled && amount > 0.05f) 3.5.dp else 1.5.dp).toPx() }
    val pad = shadowBlurPx * 3f + shadowOffsetYPx

    val shadowAlpha = if (glassEnabled) {
        (0.14f + 0.14f * amount) * (if (isDark) 1.4f else 1f)
    } else {
        0.14f + 0.08f * amount
    }
    val shadowArgb = Color.Black.copy(alpha = shadowAlpha.coerceIn(0f, 0.48f)).toArgb()
    val outline: Path
    val outsidePath: Path
    val paint: AndroidPaint
    if (scratch != null) {
        scratch.prepare(rect, pad, shadowBlurPx, shadowArgb)
        outline = scratch.outline
        outsidePath = scratch.outsidePath
        paint = scratch.shadowPaint
    } else {
        outline = Path().apply { addRoundRect(RoundRect(rect, corner)) }
        outsidePath = Path().apply {
            fillType = PathFillType.EvenOdd
            addRect(Rect(rect.left - pad, rect.top - pad, rect.right + pad, rect.bottom + pad))
            addPath(outline)
        }
        paint = AndroidPaint(AndroidPaint.ANTI_ALIAS_FLAG).apply {
            color = shadowArgb
            maskFilter = BlurMaskFilter(shadowBlurPx.coerceAtLeast(1f), BlurMaskFilter.Blur.NORMAL)
        }
    }
    clipPath(outsidePath) {
        drawIntoCanvas { canvas ->
            canvas.nativeCanvas.save()
            canvas.nativeCanvas.translate(0f, shadowOffsetYPx)
            canvas.nativeCanvas.drawPath(outline.asAndroidPath(), paint)
            canvas.nativeCanvas.restore()
        }
    }

    val solidAlpha = if (glassEnabled) fillColor.alpha * (1f - amount * 0.88f) else fillColor.alpha
    if (solidAlpha > 0.005f) {
        drawRoundRect(
            color = fillColor.copy(alpha = solidAlpha),
            topLeft = rect.topLeft,
            size = rect.size,
            cornerRadius = corner,
        )
    }

    if (glassEnabled && amount > 0.01f) {
        clipPath(outline) {
            val veil = if (isDark) {
                Color.White.copy(alpha = 0.16f * amount)
            } else {
                Color.White.copy(alpha = 0.34f * amount)
            }
            drawRect(color = veil, topLeft = rect.topLeft, size = rect.size)

            val rimBrush = Brush.verticalGradient(
                0.00f to Color(0xFFDCEBFF).copy(alpha = 0.55f * amount),
                0.18f to Color.Transparent,
                0.82f to Color.Transparent,
                1.00f to Color(0xFFFFE6D9).copy(alpha = 0.42f * amount),
                startY = rect.top,
                endY = rect.bottom,
            )
            drawPath(
                path = outline,
                brush = rimBrush,
                style = Stroke(width = with(density) { 2.2.dp.toPx() }),
                blendMode = if (isDark) BlendMode.Plus else BlendMode.SrcOver,
            )
        }
        drawPath(
            path = outline,
            color = if (isDark) {
                Color.White.copy(alpha = 0.28f * amount)
            } else {
                Color.Black.copy(alpha = 0.12f * amount)
            },
            style = Stroke(width = with(density) { 0.67.dp.toPx() }),
        )
    }
}
