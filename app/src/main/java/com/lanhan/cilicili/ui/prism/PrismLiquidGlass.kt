package com.lanhan.cilicili.ui.prism

import android.graphics.BlurMaskFilter
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Paint as AndroidPaint
import android.graphics.RenderEffect as AndroidRenderEffect
import android.graphics.RuntimeShader
import android.graphics.Shader
import android.os.Build
import androidx.annotation.RequiresApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.shadow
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
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.lanhan.cilicili.ui.theme.PrismTheme
import kotlin.math.abs
import kotlin.math.min

/**
 * Holds a live captured [GraphicsLayer] of the sibling content layer beneath floating glass surfaces.
 * Strictly separates source (`NavHost`) from consumers (`Dock`, `Snackbar`) to avoid recursion.
 */
@Stable
class LiquidGlassBackdropState(
    val layer: GraphicsLayer,
) {
    var sourceRootOffset by mutableStateOf(Offset.Zero)
    var sourceSize by mutableStateOf(IntSize.Zero)
}

@Composable
fun rememberLiquidGlassBackdropState(): LiquidGlassBackdropState {
    val layer = rememberGraphicsLayer()
    return remember(layer) { LiquidGlassBackdropState(layer) }
}

val LocalLiquidGlassBackdrop = staticCompositionLocalOf<LiquidGlassBackdropState?> { null }
val LocalLiquidGlassEnabled = staticCompositionLocalOf { true }

fun Modifier.liquidGlassBackdropSource(
    state: LiquidGlassBackdropState,
    enabled: Boolean,
): Modifier = this
    .onGloballyPositioned { coords ->
        state.sourceRootOffset = coords.positionInRoot()
        state.sourceSize = coords.size
    }
    .then(
        if (enabled) {
            Modifier.drawWithContent {
                state.layer.record {
                    this@drawWithContent.drawContent()
                }
                drawLayer(state.layer)
            }
        } else {
            Modifier
        },
    )

enum class LiquidGlassKind {
    Dock,
    BarButton,
    Pill,
    Menu,
    Dialog,
}

/**
 * Reports the live liquid glass capability supported on the current Android API level.
 */
fun liquidGlassTierLabel(): String = when {
    Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU -> "双段式雾化 + 实时 SDF 透镜折射 (Android 13+)"
    Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> "双段式背景雾化 + 物理边缘高光 (Android 12)"
    else -> "高通透磨砂 + 顶底定向高光 (Android 8-11)"
}

/**
 * Physically accurate AGSL rounded-capsule lens shader adapted from FlClash
 * (`prism_ui/shaders/liquid_glass.frag`):
 * - Positive `uRefractionAmount`: circular inward bevel for bars / pills.
 * - Negative `uRefractionAmount`: iOS 27 outward-bending raised lens droplet.
 * - Chromatic dispersion occurs strictly along displaced edges (`normal.yx`).
 */
private const val LIQUID_GLASS_LENS_AGSL = """
uniform shader content;
uniform float2 uSize;
uniform float uCornerRadius;
uniform float uRefractionHeight;
uniform float uRefractionAmount;
uniform float uDispersion;
uniform float uBrightness;
uniform float uContrast;

float sdRoundedBox(float2 p, float2 halfSize, float r) {
    float2 q = abs(p) - halfSize + r;
    return min(max(q.x, q.y), 0.0) + length(max(q, 0.0)) - r;
}

half4 main(float2 coord) {
    float2 halfSize = uSize * 0.5;
    float halfMinor = min(halfSize.x, halfSize.y);
    float2 p = coord - halfSize;
    float r = clamp(uCornerRadius, 1.0, halfMinor);
    float sd = sdRoundedBox(p, halfSize, r);
    float depth = max(-sd, 0.0);

    float2 eps = float2(1.0, 0.0);
    float gx = sdRoundedBox(p + eps.xy, halfSize, r) - sdRoundedBox(p - eps.xy, halfSize, r);
    float gy = sdRoundedBox(p + eps.yx, halfSize, r) - sdRoundedBox(p - eps.yx, halfSize, r);
    float2 normal = normalize(float2(gx, gy) + float2(0.0001, 0.0001));

    float bevel = max(min(uRefractionHeight, halfMinor * 0.55), 1.0);
    float2 shift = float2(0.0, 0.0);
    if (uRefractionAmount < 0.0) {
        float outerRise = smoothstep(0.0, bevel, depth);
        float innerFall = 1.0 - smoothstep(bevel, halfMinor, depth);
        shift = normal * (-uRefractionAmount * outerRise * innerFall);
    } else if (depth < bevel) {
        float rise = 1.0 - clamp(depth / bevel, 0.0, 1.0);
        float d = min(uRefractionAmount, halfMinor) * (1.0 - sqrt(max(1.0 - rise * rise, 0.0)));
        shift = -normal * d;
    }

    float2 maxCoord = max(uSize - float2(1.0, 1.0), float2(1.0, 1.0));
    float2 basePos = clamp(coord + shift, float2(0.0, 0.0), maxCoord);
    half4 baseCol = content.eval(basePos);

    if (uDispersion > 0.01 && depth < 18.0) {
        float fade = 1.0 - smoothstep(10.0, 18.0, depth);
        float2 part = normal.yx * (0.5 * uDispersion * fade);
        half4 rCol = content.eval(clamp(basePos + part, float2(0.0, 0.0), maxCoord));
        half4 bCol = content.eval(clamp(basePos - part, float2(0.0, 0.0), maxCoord));
        baseCol = half4(rCol.r, baseCol.g, bCol.b, max(baseCol.a, max(rCol.a, bCol.a)));
    }

    half3 rgb = baseCol.rgb;
    if (abs(uContrast) > 0.005) {
        half3 mid = half3(0.5 * baseCol.a);
        rgb = clamp((rgb - mid) * (1.0 + uContrast) + mid, half3(0.0), half3(baseCol.a));
    }
    return half4(clamp(rgb * uBrightness, half3(0.0), half3(baseCol.a)), baseCol.a);
}
"""

/**
 * Caches [RuntimeShader], neutral vibrancy [ColorMatrixColorFilter], and [RenderEffect] chains
 * so scrolling at 120 Hz incurs zero shader recompilation or per-frame allocations.
 */
@RequiresApi(Build.VERSION_CODES.S)
private class BackdropEffectCache {
    private val runtimeShader: Any? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        runCatching { RuntimeShader(LIQUID_GLASS_LENS_AGSL) }.getOrNull()
    } else {
        null
    }

    private var lastSat = -1f
    private var lastBright = -1f
    private var cachedColorFilter: ColorMatrixColorFilter? = null

    private var lastW = -1f
    private var lastH = -1f
    private var lastCorner = -1f
    private var lastBlur = -1f
    private var lastRefractionH = -1f
    private var lastRefractionA = -1f
    private var lastDispersion = -1f
    private var lastEffectSat = -1f
    private var lastEffectBright = -1f
    private var lastEffectContrast = -99f
    private var cachedMain: AndroidRenderEffect? = null

    private var lastHazeBlur = -1f
    private var lastHazeSat = -1f
    private var cachedHaze: AndroidRenderEffect? = null

    private fun obtainColorFilter(saturation: Float, brightness: Float): ColorMatrixColorFilter {
        val existing = cachedColorFilter
        if (existing != null && abs(saturation - lastSat) < 0.01f && abs(brightness - lastBright) < 0.01f) {
            return existing
        }
        val matrix = ColorMatrix().apply { setSaturation(saturation) }
        if (abs(brightness - 1f) > 0.01f) {
            matrix.postConcat(
                ColorMatrix(
                    floatArrayOf(
                        brightness, 0f, 0f, 0f, 0f,
                        0f, brightness, 0f, 0f, 0f,
                        0f, 0f, brightness, 0f, 0f,
                        0f, 0f, 0f, 1f, 0f,
                    ),
                ),
            )
        }
        val filter = ColorMatrixColorFilter(matrix)
        lastSat = saturation
        lastBright = brightness
        cachedColorFilter = filter
        return filter
    }

    fun obtainMain(
        size: Size,
        cornerRadiusPx: Float,
        blurPx: Float,
        refractionHeightPx: Float,
        refractionAmountPx: Float,
        dispersionPx: Float,
        saturation: Float = 1.48f,
        brightness: Float = 1f,
        contrast: Float = 0f,
    ): AndroidRenderEffect {
        val existing = cachedMain
        if (existing != null &&
            abs(size.width - lastW) < 0.5f &&
            abs(size.height - lastH) < 0.5f &&
            abs(cornerRadiusPx - lastCorner) < 0.5f &&
            abs(blurPx - lastBlur) < 0.5f &&
            abs(refractionHeightPx - lastRefractionH) < 0.5f &&
            abs(refractionAmountPx - lastRefractionA) < 0.5f &&
            abs(dispersionPx - lastDispersion) < 0.2f &&
            abs(saturation - lastEffectSat) < 0.01f &&
            abs(brightness - lastEffectBright) < 0.01f &&
            abs(contrast - lastEffectContrast) < 0.01f
        ) {
            return existing
        }

        val colorFilter = obtainColorFilter(saturation, if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) 1f else brightness)
        val baseEffect: AndroidRenderEffect = if (blurPx >= 1f) {
            val blur = AndroidRenderEffect.createBlurEffect(blurPx, blurPx, Shader.TileMode.CLAMP)
            AndroidRenderEffect.createColorFilterEffect(colorFilter, blur)
        } else {
            AndroidRenderEffect.createColorFilterEffect(colorFilter)
        }

        val shader = runtimeShader
        val needsShader = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            shader != null &&
            size.width > 4f &&
            size.height > 4f &&
            ((refractionHeightPx > 1f && abs(refractionAmountPx) > 0.5f) ||
                abs(contrast) > 0.005f ||
                abs(brightness - 1f) > 0.01f ||
                dispersionPx > 0.01f)
        val result = if (needsShader) {
            runCatching {
                val agsl = shader as RuntimeShader
                agsl.setFloatUniform("uSize", size.width, size.height)
                agsl.setFloatUniform("uCornerRadius", cornerRadiusPx)
                agsl.setFloatUniform("uRefractionHeight", refractionHeightPx)
                agsl.setFloatUniform("uRefractionAmount", refractionAmountPx)
                agsl.setFloatUniform("uDispersion", dispersionPx)
                agsl.setFloatUniform("uBrightness", brightness)
                agsl.setFloatUniform("uContrast", contrast)
                val lens = AndroidRenderEffect.createRuntimeShaderEffect(agsl, "content")
                AndroidRenderEffect.createChainEffect(lens, baseEffect)
            }.getOrDefault(baseEffect)
        } else {
            baseEffect
        }

        lastW = size.width
        lastH = size.height
        lastCorner = cornerRadiusPx
        lastBlur = blurPx
        lastRefractionH = refractionHeightPx
        lastRefractionA = refractionAmountPx
        lastDispersion = dispersionPx
        lastEffectSat = saturation
        lastEffectBright = brightness
        lastEffectContrast = contrast
        cachedMain = result
        return result
    }

    fun obtainHaze(blurPx: Float, saturation: Float): AndroidRenderEffect {
        val existing = cachedHaze
        if (existing != null && abs(blurPx - lastHazeBlur) < 0.5f && abs(saturation - lastHazeSat) < 0.01f) {
            return existing
        }
        val blur = AndroidRenderEffect.createBlurEffect(
            blurPx.coerceAtLeast(1f),
            blurPx.coerceAtLeast(1f),
            Shader.TileMode.CLAMP,
        )
        val vibrant = AndroidRenderEffect.createColorFilterEffect(
            obtainColorFilter(saturation, 1f),
            blur,
        )
        lastHazeBlur = blurPx
        lastHazeSat = saturation
        cachedHaze = vibrant
        return vibrant
    }
}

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
    val side = (if (isDark) (if (isAlert) 0.75f else 0.27f) else (if (isAlert) 0.35f else 0.25f)) * k * 0.65f
    val corner = (if (isDark) (if (isAlert) 0.10f else 0.10f) else (if (isAlert) 0.22f else 0.15f)) * k * 0.65f
    val flat = (if (isDark) (if (isAlert) 0.03f else 0.02f) else (if (isAlert) 0.12f else 0.09f)) * k * 0.65f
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

    // Top/bottom-centered added-light highlight decaying down the sides (`BlendMode.Plus`).
    val blurPx = with(density) { (if (isDark) 1.4.dp else 1.1.dp).toPx() }
    val strokePx = with(density) { 1.8.dp.toPx() }
    val sheenBrush = Brush.verticalGradient(
        0.00f to Color.White.copy(alpha = shine),
        0.12f to Color.White.copy(alpha = shine * 0.55f),
        0.30f to Color.Transparent,
        0.70f to Color.Transparent,
        0.88f to Color.White.copy(alpha = shine * 0.55f),
        1.00f to Color.White.copy(alpha = shine),
        startY = bounds.top,
        endY = bounds.bottom,
    )
    clipPath(outlinePath) {
        drawIntoCanvas { canvas ->
            val paint = AndroidPaint(AndroidPaint.ANTI_ALIAS_FLAG).apply {
                style = AndroidPaint.Style.STROKE
                strokeWidth = strokePx
                shader = (sheenBrush as androidx.compose.ui.graphics.ShaderBrush).createShader(bounds.size)
                maskFilter = BlurMaskFilter(blurPx, BlurMaskFilter.Blur.NORMAL)
            }
            canvas.nativeCanvas.drawPath(outlinePath.asAndroidPath(), paint)
        }
    }
}

/**
 * Restrained Apple iOS 26 / `Kyant0/AndroidLiquidGlass` inspired Liquid Glass surface.
 *
 * Strictly reserved for the floating navigation & control layer (`Dock`, `BarButton`,
 * `Pill`, `Menu`, `Dialog`). Zero rainbow RGB strokes, zero milky white fog, zero neon halos.
 */
@Composable
fun PrismGlassSurface(
    modifier: Modifier = Modifier,
    shape: Shape = PrismShape.full,
    kind: LiquidGlassKind = LiquidGlassKind.Pill,
    useLiveBackdrop: Boolean = false,
    backdropOverride: LiquidGlassBackdropState? = null,
    rootOffsetOverride: Offset? = null,
    shadowElevation: Dp = defaultGlassShadow(kind),
    rimIntensity: Float = 1f,
    touchGlowCenter: Offset? = null,
    touchGlowStrength: Float = 0f,
    touchGlowReachPx: Float = 0f,
    onClick: (() -> Unit)? = null,
    enabled: Boolean = true,
    content: @Composable BoxScope.() -> Unit,
) {
    val scheme = PrismTheme.colors
    val glassEnabled = LocalLiquidGlassEnabled.current
    val backdropState = backdropOverride ?: LocalLiquidGlassBackdrop.current
    val density = LocalDensity.current

    val canSampleLive = glassEnabled &&
        useLiveBackdrop &&
        backdropState != null &&
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.S

    val effectiveShadowElevation = if (glassEnabled && kind == LiquidGlassKind.Dock) {
        0.dp
    } else {
        shadowElevation
    }

    val shadowColor = Color.Black.copy(
        alpha = when {
            scheme.isDark -> when (kind) {
                LiquidGlassKind.Dialog -> 0.55f
                LiquidGlassKind.Menu -> 0.48f
                LiquidGlassKind.Dock -> 0.28f
                else -> 0.34f
            }
            else -> when (kind) {
                LiquidGlassKind.Dialog -> 0.14f
                LiquidGlassKind.Menu -> 0.13f
                LiquidGlassKind.Dock -> 0.10f
                else -> 0.07f
            }
        },
    )

    val clickMod = if (onClick != null) {
        Modifier.clickable(
            enabled = enabled,
            interactionSource = remember { MutableInteractionSource() },
            indication = ripple(color = scheme.onSurface.copy(alpha = 0.10f)),
            onClick = onClick,
        )
    } else {
        Modifier
    }

    if (!glassEnabled) {
        val solidColor = SurfaceLevel.floatingOf(scheme).colorOf(scheme)
        Box(
            modifier = modifier
                .then(
                    if (effectiveShadowElevation > 0.dp) {
                        Modifier.shadow(
                            elevation = effectiveShadowElevation,
                            shape = shape,
                            ambientColor = shadowColor,
                            spotColor = shadowColor,
                        )
                    } else {
                        Modifier
                    },
                )
                .clip(shape)
                .background(solidColor)
                .then(clickMod),
        ) {
            SurfaceScope(level = SurfaceLevel.floatingOf(scheme)) {
                content()
            }
        }
        return
    }

    val isDock = kind == LiquidGlassKind.Dock
    val isOverlayMenuOrDialog = kind == LiquidGlassKind.Menu || kind == LiquidGlassKind.Dialog
    // FlClash LiquidGlassStyle.pill / .menu / .alert calibrated for Android 12-15.
    // A whisper 1.8dp base blur on Dock prevents jagged sharp glyph bends inside curved corners.
    val blurDp = when (kind) {
        LiquidGlassKind.Dock -> 1.8.dp
        LiquidGlassKind.Dialog -> 16.dp
        LiquidGlassKind.Menu -> 16.dp
        LiquidGlassKind.BarButton -> 10.dp
        LiquidGlassKind.Pill -> 10.dp
    }
    val hazeBlurDp = if (isDock) 16.dp else 0.dp
    val hazeShare = when {
        !isDock -> 0f
        scheme.isDark -> 0.86f
        else -> 0.82f
    }
    val saturation = when {
        isDock && scheme.isDark -> 1.925f
        isDock -> 2.1f
        isOverlayMenuOrDialog && scheme.isDark -> 1.75f
        isOverlayMenuOrDialog -> 1.95f
        else -> 1.48f
    }
    val brightness = when {
        isOverlayMenuOrDialog && scheme.isDark -> 1.18f
        isOverlayMenuOrDialog -> 1.03f
        else -> 1f
    }
    val contrast = when {
        isOverlayMenuOrDialog && scheme.isDark -> -0.32f
        else -> 0f
    }
    val refractionHeightDp = when (kind) {
        LiquidGlassKind.Dock -> 14.dp
        LiquidGlassKind.Menu -> 13.dp
        LiquidGlassKind.Dialog -> 15.dp
        LiquidGlassKind.BarButton -> 12.dp
        LiquidGlassKind.Pill -> 10.dp
    }
    val refractionAmountDp = when (kind) {
        LiquidGlassKind.Dock -> 14.dp
        LiquidGlassKind.Menu -> 9.dp
        LiquidGlassKind.Dialog -> 11.dp
        LiquidGlassKind.BarButton -> 12.dp
        LiquidGlassKind.Pill -> 10.dp
    }
    val dispersionDp = when {
        kind == LiquidGlassKind.Menu -> 1.3.dp
        kind == LiquidGlassKind.Dialog -> 1.6.dp
        kind == LiquidGlassKind.Dock -> 0.9.dp
        else -> 0.dp
    }

    // Exact FlClash LiquidGlassStyle tints when live backdrop is active (same-window OverlayHost),
    // and safe high-opacity fallback only when live backdrop cannot be sampled (API 26-30).
    val containerTint = if (scheme.isDark) {
        when {
            isDock && canSampleLive -> darkGlassTint(scheme).copy(alpha = 0.56f)
            isDock -> darkGlassTint(scheme).copy(alpha = 0.80f)
            kind == LiquidGlassKind.Menu && canSampleLive -> darkGlassTint(scheme).copy(alpha = 0.70f)
            kind == LiquidGlassKind.Dialog && canSampleLive -> darkGlassTint(scheme).copy(alpha = 0.66f)
            canSampleLive -> darkGlassTint(scheme).copy(alpha = 0.62f)
            kind == LiquidGlassKind.Dialog -> darkGlassTint(scheme).copy(alpha = 0.96f)
            kind == LiquidGlassKind.Menu -> darkGlassTint(scheme).copy(alpha = 0.94f)
            else -> darkGlassTint(scheme).copy(alpha = 0.84f)
        }
    } else {
        when {
            isDock && canSampleLive -> Color(0x93F4F4F4)
            isDock -> Color(0xD8F4F4F4)
            kind == LiquidGlassKind.Menu && canSampleLive -> scheme.surfaceBright.copy(alpha = 0.58f)
            kind == LiquidGlassKind.Dialog && canSampleLive -> scheme.surfaceBright.copy(alpha = 0.62f)
            canSampleLive -> Color(0x8AFDFDFD)
            kind == LiquidGlassKind.Dialog -> Color(0xFAFFFFFF)
            kind == LiquidGlassKind.Menu -> Color(0xF6FFFFFF)
            else -> Color(0xE0FCFCFE)
        }
    }

    var myRootOffset by remember { mutableStateOf(Offset.Zero) }
    val localBackdropLayer = rememberGraphicsLayer()
    val hazeBackdropLayer = rememberGraphicsLayer()
    val effectCache = remember {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            BackdropEffectCache()
        } else {
            null
        }
    }

    val blurPx = with(density) { blurDp.toPx() }
    val hazeBlurPx = with(density) { hazeBlurDp.toPx() }
    val refractionHPx = with(density) { refractionHeightDp.toPx() }
    val refractionAPx = with(density) { refractionAmountDp.toPx() }
    val dispersionPx = with(density) { dispersionDp.toPx() }

    Box(
        modifier = modifier
            .then(
                if (effectiveShadowElevation > 0.dp) {
                    Modifier.shadow(
                        elevation = effectiveShadowElevation,
                        shape = shape,
                        ambientColor = shadowColor,
                        spotColor = shadowColor,
                    )
                } else {
                    Modifier
                },
            )
            .clip(shape)
            .onGloballyPositioned { coords ->
                myRootOffset = coords.positionInRoot()
            }
            .drawWithContent {
                val outlinePath = shape.toGlassPath(size, layoutDirection, density)

                // 1) Live sibling backdrop: two-part haze (28% sharp + 72% 15.6dp blur) for Dock,
                //    standard Gaussian + vibrancy for BarButton / Pill / Dialog.
                if (canSampleLive &&
                    backdropState.sourceSize != IntSize.Zero &&
                    Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
                    effectCache != null
                ) {
                    val cornerPx = when (shape) {
                        is SquircleShape -> with(density) { shape.topStart.toPx() }
                        else -> min(size.width, size.height) * 0.5f
                    }
                    val effectiveRootOffset = rootOffsetOverride ?: myRootOffset
                    val dx = effectiveRootOffset.x - backdropState.sourceRootOffset.x
                    val dy = effectiveRootOffset.y - backdropState.sourceRootOffset.y

                    val mainEffect = effectCache.obtainMain(
                        size = size,
                        cornerRadiusPx = cornerPx,
                        blurPx = blurPx,
                        refractionHeightPx = refractionHPx,
                        refractionAmountPx = refractionAPx,
                        dispersionPx = dispersionPx,
                        saturation = saturation,
                        brightness = brightness,
                        contrast = contrast,
                    )
                    localBackdropLayer.renderEffect = mainEffect.asComposeRenderEffect()
                    localBackdropLayer.alpha = 1f
                    localBackdropLayer.record {
                        translate(left = -dx, top = -dy) {
                            drawLayer(backdropState.layer)
                        }
                    }
                    drawLayer(localBackdropLayer)

                    if (hazeShare > 0.01f && hazeBlurPx >= 1f) {
                        val hazeEffect = effectCache.obtainHaze(
                            blurPx = hazeBlurPx,
                            saturation = saturation,
                        )
                        hazeBackdropLayer.renderEffect = hazeEffect.asComposeRenderEffect()
                        hazeBackdropLayer.alpha = hazeShare
                        hazeBackdropLayer.record {
                            translate(left = -dx, top = -dy) {
                                drawLayer(backdropState.layer)
                            }
                        }
                        drawLayer(hazeBackdropLayer)
                    }
                }

                // 2) FlClash tint fill
                drawRect(color = containerTint)

                // 3) Subtle pointer touch glow (FlClash LiquidGlassGlow: peak 0.06, wash 0.7)
                if (touchGlowStrength > 0.001f && touchGlowCenter != null && touchGlowReachPx > 1f) {
                    val washAlpha = touchGlowStrength * 0.7f
                    drawRect(color = Color.White.copy(alpha = washAlpha))
                    drawRect(
                        brush = Brush.radialGradient(
                            0.0f to Color.White.copy(alpha = touchGlowStrength * 0.6f),
                            1.0f to Color.Transparent,
                            center = touchGlowCenter,
                            radius = touchGlowReachPx,
                        ),
                    )
                }

                // 4) Foreground content
                drawContent()

                // 5) Rim optics: FlClash normal.y^4 top/bottom highlight for Dock,
                //    FlClash rim optics for Menu / Dialog, bevel for BarButton / Pill.
                when {
                    isDock -> drawFlClashPillRim(
                        outlinePath = outlinePath,
                        isDark = scheme.isDark,
                        density = density,
                    )
                    isOverlayMenuOrDialog -> drawFlClashOverlayRim(
                        outlinePath = outlinePath,
                        isDark = scheme.isDark,
                        isAlert = kind == LiquidGlassKind.Dialog,
                        intensity = rimIntensity,
                        density = density,
                        bounds = Rect(Offset.Zero, size),
                        cornerRadiusPx = when (shape) {
                            is SquircleShape -> with(density) { shape.topStart.toPx() }
                            else -> min(size.width, size.height) * 0.5f
                        },
                    )
                    else -> drawOpticalGlassBevel(
                        outlinePath = outlinePath,
                        isDark = scheme.isDark,
                        intensity = when (kind) {
                            LiquidGlassKind.BarButton -> 0.85f
                            LiquidGlassKind.Pill -> 0.78f
                            else -> 0f
                        } * rimIntensity,
                        density = density,
                    )
                }
            }
            .then(clickMod),
    ) {
        SurfaceScope(level = SurfaceLevel.floatingOf(scheme)) {
            content()
        }
    }
}

/**
 * Draws the lifted clear droplet lens of [PrismNavigationDock] directly using [lensRect]
 * in the dock's inner coordinate space so it can never be clamped by parent `Box` constraints
 * or drift out of sync with the dual-layer `_LensTint` clip path.
 *
 * - Drop shadow is cast strictly OUTSIDE [lensRect] via an `EvenOdd` clip.
 * - Interior stays optically clean without re-drawing sharp `blur = 0` background text over
 *   the frosted dock (eliminates the sharp ghost text observed over scrolling lists).
 */
@Composable
internal fun PrismLensGlass(
    lensRect: Rect,
    lift: Float,
    modifier: Modifier = Modifier,
) {
    val amount = lift.coerceIn(0f, 1f)
    if (amount <= 1f / 255f || lensRect.width <= 1f || lensRect.height <= 1f) return

    val scheme = PrismTheme.colors
    val backdropState = LocalLiquidGlassBackdrop.current
    val density = LocalDensity.current
    val canSampleLive = backdropState != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU

    var myRootOffset by remember { mutableStateOf(Offset.Zero) }
    val lensLayer = rememberGraphicsLayer()
    val effectCache = remember {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) BackdropEffectCache() else null
    }

    val shadowStrength = if (scheme.isDark) 3.0f else 1.0f
    val shadowAlpha = 0.055f * shadowStrength * amount
    val shadowBlurPx = with(density) { 5.dp.toPx() }
    val shadowOffsetYPx = with(density) { 8.dp.toPx() }
    val lensBlurPx = with(density) { 9.dp.toPx() }
    val bevelPx = with(density) { 5.5.dp.toPx() }
    val refractionPx = with(density) { (-4.3f * amount).dp.toPx() }
    val dispersionPx = with(density) { (5.8f * amount).dp.toPx() }
    val brightness = 1f + (if (scheme.isDark) 0.28f else 0f) * amount

    Box(
        modifier = modifier
            .onGloballyPositioned { coords ->
                myRootOffset = coords.positionInRoot()
            }
            .drawWithContent {
                val corner = androidx.compose.ui.geometry.CornerRadius(lensRect.height * 0.5f)
                val outlinePath = Path().apply {
                    addRoundRect(androidx.compose.ui.geometry.RoundRect(lensRect, corner))
                }

                // 1) Cast drop shadow strictly OUTSIDE the lens so transparent glass stays crystal clear.
                val pad = shadowBlurPx * 3f + shadowOffsetYPx + lensRect.height
                val outsidePath = Path().apply {
                    fillType = PathFillType.EvenOdd
                    addRect(
                        Rect(
                            left = lensRect.left - pad,
                            top = lensRect.top - pad,
                            right = lensRect.right + pad,
                            bottom = lensRect.bottom + pad,
                        ),
                    )
                    addPath(outlinePath)
                }
                clipPath(outsidePath) {
                    drawIntoCanvas { canvas ->
                        val paint = AndroidPaint(AndroidPaint.ANTI_ALIAS_FLAG).apply {
                            color = Color.Black.copy(alpha = shadowAlpha.coerceIn(0f, 0.55f)).toArgb()
                            maskFilter = BlurMaskFilter(shadowBlurPx.coerceAtLeast(1f), BlurMaskFilter.Blur.NORMAL)
                        }
                        canvas.nativeCanvas.save()
                        canvas.nativeCanvas.translate(0f, shadowOffsetYPx)
                        canvas.nativeCanvas.drawPath(outlinePath.asAndroidPath(), paint)
                        canvas.nativeCanvas.restore()
                    }
                }

                // 2) Clean translucent droplet interior:
                //    API 33+ samples a blurred backdrop with outward AGSL rim refraction;
                //    API 26-32 keeps the frosted dock clean beneath an optical brightening veil
                //    (never paints sharp unblurred list text over dock labels).
                clipPath(outlinePath) {
                    if (canSampleLive &&
                        backdropState.sourceSize != IntSize.Zero &&
                        effectCache != null
                    ) {
                        val dx = myRootOffset.x - backdropState.sourceRootOffset.x + lensRect.left
                        val dy = myRootOffset.y - backdropState.sourceRootOffset.y + lensRect.top
                        val effect = effectCache.obtainMain(
                            size = lensRect.size,
                            cornerRadiusPx = lensRect.height * 0.5f,
                            blurPx = lensBlurPx,
                            refractionHeightPx = bevelPx,
                            refractionAmountPx = refractionPx,
                            dispersionPx = dispersionPx,
                            saturation = 1.25f,
                            brightness = brightness,
                        )
                        lensLayer.renderEffect = effect.asComposeRenderEffect()
                        lensLayer.alpha = 0.44f * amount
                        lensLayer.record(
                            size = IntSize(
                                width = lensRect.width.toInt().coerceAtLeast(1),
                                height = lensRect.height.toInt().coerceAtLeast(1),
                            ),
                        ) {
                            translate(left = -dx, top = -dy) {
                                drawLayer(backdropState.layer)
                            }
                        }
                        translate(left = lensRect.left, top = lensRect.top) {
                            drawLayer(lensLayer)
                        }
                    }
                    // Pure optical lift brightening veil (never darkens or muddies the dock below).
                    val liftVeil = if (scheme.isDark) {
                        Color.White.copy(alpha = 0.09f * amount)
                    } else {
                        Color.White.copy(alpha = 0.28f * amount)
                    }
                    drawRect(
                        color = liftVeil,
                        topLeft = lensRect.topLeft,
                        size = lensRect.size,
                    )

                    // Subtle top/bottom cap highlight inside lensRect.
                    val peak = (if (scheme.isDark) 0.34f else 0.60f) * amount
                    val lensHighlight = Brush.verticalGradient(
                        0.00f to Color.White.copy(alpha = peak),
                        0.10f to Color.White.copy(alpha = peak * 0.44f),
                        0.22f to Color.Transparent,
                        0.78f to Color.Transparent,
                        0.90f to Color.White.copy(alpha = peak * 0.44f),
                        1.00f to Color.White.copy(alpha = peak),
                        startY = lensRect.top,
                        endY = lensRect.bottom,
                    )
                    drawPath(
                        path = outlinePath,
                        brush = lensHighlight,
                        style = Stroke(width = with(density) { 2.0.dp.toPx() }),
                        blendMode = if (scheme.isDark) BlendMode.Plus else BlendMode.SrcOver,
                    )
                }

                // 3) Crisp outer droplet hairline aligned identically with lensRect.
                drawPath(
                    path = outlinePath,
                    color = if (scheme.isDark) {
                        Color.White.copy(alpha = 0.16f * amount)
                    } else {
                        Color.Black.copy(alpha = 0.09f * amount)
                    },
                    style = Stroke(width = with(density) { 0.67.dp.toPx() }),
                )
            },
    )
}

/**
 * Full-screen liquid metaball glass surface rendered in 1:1 root coordinates using
 * [PrismGoo.pairOutline] and FlClash `menuShadows` / `LiquidGlassStyle.menu` / `LiquidGlassRim.menu`.
 */
@Composable
internal fun PrismGooGlassCanvas(
    gooPath: Path,
    glassBounds: Rect,
    cornerRadiusPx: Float,
    backdropState: LiquidGlassBackdropState?,
    rimIntensity: Float,
    alpha: Float,
    modifier: Modifier = Modifier,
) {
    if (alpha <= 0.005f || glassBounds.width <= 1f || glassBounds.height <= 1f) return
    val scheme = PrismTheme.colors
    val glassEnabled = LocalLiquidGlassEnabled.current
    val density = LocalDensity.current
    val canSampleLive = glassEnabled &&
        backdropState != null &&
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.S

    val localLayer = rememberGraphicsLayer()
    val effectCache = remember {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) BackdropEffectCache() else null
    }

    val blurPx = with(density) { 12.dp.toPx() }
    val refractionHPx = with(density) { 12.dp.toPx() }
    val refractionAPx = with(density) { 8.dp.toPx() }
    val dispersionPx = with(density) { 1.1.dp.toPx() }
    // Exact FlClash `menuShadows`: blurRadius 29 (~sigma 14.5dp), offset (0, 8dp), alpha 0.118 * 1.5 dark.
    val shadowBlurPx = with(density) { 14.5.dp.toPx() }
    val shadowOffsetY = with(density) { 8.dp.toPx() }
    val shadowAlpha = 0.118f * (if (scheme.isDark) 1.5f else 1.0f) * alpha.coerceIn(0f, 1f)

    // Exact FlClash `LiquidGlassStyle.menu` tints (light: white @ 0.55; dark: darkGlassTint @ 0.63).
    val fillTint = if (!glassEnabled) {
        SurfaceLevel.floatingOf(scheme).colorOf(scheme)
    } else if (scheme.isDark) {
        if (canSampleLive) darkGlassTint(scheme).copy(alpha = 0.63f)
        else darkGlassTint(scheme).copy(alpha = 0.94f)
    } else {
        if (canSampleLive) Color.White.copy(alpha = 0.55f)
        else Color(0xF6FFFFFF)
    }

    Box(
        modifier = modifier.drawWithContent {
            // 1) Cast single wide `menuShadows` shadow strictly OUTSIDE the fused droplet silhouette.
            val pad = shadowBlurPx * 2.5f + shadowOffsetY
            val outsidePath = Path().apply {
                fillType = PathFillType.EvenOdd
                addRect(
                    Rect(
                        left = glassBounds.left - pad,
                        top = glassBounds.top - pad,
                        right = glassBounds.right + pad,
                        bottom = glassBounds.bottom + pad,
                    ),
                )
                addPath(gooPath)
            }
            clipPath(outsidePath) {
                drawIntoCanvas { canvas ->
                    val paint = AndroidPaint(AndroidPaint.ANTI_ALIAS_FLAG).apply {
                        color = Color.Black.copy(alpha = shadowAlpha).toArgb()
                        maskFilter = BlurMaskFilter(shadowBlurPx.coerceAtLeast(1f), BlurMaskFilter.Blur.NORMAL)
                    }
                    canvas.nativeCanvas.save()
                    canvas.nativeCanvas.translate(0f, shadowOffsetY)
                    canvas.nativeCanvas.drawPath(gooPath.asAndroidPath(), paint)
                    canvas.nativeCanvas.restore()
                }
            }

            // 2) Live 1:1 root-pixel AGSL blur + saturation + contrast softening clipped through `gooPath`.
            clipPath(gooPath) {
                if (canSampleLive &&
                    backdropState.sourceSize != IntSize.Zero &&
                    Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
                    effectCache != null
                ) {
                    val dx = glassBounds.left - backdropState.sourceRootOffset.x
                    val dy = glassBounds.top - backdropState.sourceRootOffset.y
                    val mainEffect = effectCache.obtainMain(
                        size = glassBounds.size,
                        cornerRadiusPx = cornerRadiusPx,
                        blurPx = blurPx,
                        refractionHeightPx = refractionHPx,
                        refractionAmountPx = refractionAPx,
                        dispersionPx = dispersionPx,
                        saturation = if (scheme.isDark) 1.75f else 2.0f,
                        brightness = if (scheme.isDark) 1.30f else 1.10f,
                        contrast = if (scheme.isDark) -0.38f else 0f,
                    )
                    localLayer.renderEffect = mainEffect.asComposeRenderEffect()
                    localLayer.alpha = alpha.coerceIn(0f, 1f)
                    localLayer.record(
                        size = IntSize(
                            width = glassBounds.width.toInt().coerceAtLeast(1),
                            height = glassBounds.height.toInt().coerceAtLeast(1),
                        ),
                    ) {
                        translate(left = -dx, top = -dy) {
                            drawLayer(backdropState.layer)
                        }
                    }
                    translate(left = glassBounds.left, top = glassBounds.top) {
                        drawLayer(localLayer)
                    }
                }
                drawRect(
                    color = fillTint.copy(alpha = fillTint.alpha * alpha.coerceIn(0f, 1f)),
                    topLeft = glassBounds.topLeft,
                    size = glassBounds.size,
                )
            }

            // 3) Unified continuous FlClash `LiquidGlassRim.menu` around button, smoothMin neck, and menu.
            if (glassEnabled && rimIntensity > 0.01f) {
                drawFlClashOverlayRim(
                    outlinePath = gooPath,
                    isDark = scheme.isDark,
                    isAlert = false,
                    intensity = rimIntensity * alpha.coerceIn(0f, 1f),
                    density = density,
                    bounds = glassBounds,
                    cornerRadiusPx = cornerRadiusPx,
                )
            }
        },
    )
}

private fun defaultGlassShadow(kind: LiquidGlassKind): Dp = when (kind) {
    LiquidGlassKind.Dock -> 12.dp
    LiquidGlassKind.Dialog -> 28.dp
    LiquidGlassKind.Menu -> 22.dp
    LiquidGlassKind.BarButton -> 5.dp
    LiquidGlassKind.Pill -> 5.dp
}
