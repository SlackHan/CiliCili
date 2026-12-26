package com.lanhan.cilicili.ui.prism

import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.RenderEffect as AndroidRenderEffect
import android.graphics.RuntimeShader
import android.graphics.Shader
import android.os.Build
import androidx.annotation.RequiresApi
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.RenderEffect as ComposeRenderEffect
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.sqrt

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
val LocalBarGlassBackdrop = staticCompositionLocalOf<LiquidGlassBackdropState?> { null }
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
    TintedPill,
    Menu,
    Dialog,
}

/**
 * Resolved optical parameters for a [LiquidGlassKind] using full ultra-tier dual-stage haze
 * and chromatic dispersion unconditionally when Liquid Glass is enabled.
 */
internal data class ResolvedGlassOptics(
    val blurDp: Dp,
    val hazeBlurDp: Dp,
    val hazeShare: Float,
    val saturation: Float,
    val brightness: Float,
    val contrast: Float,
    val refractionHeightDp: Dp,
    val refractionAmountDp: Dp,
    val dispersionDp: Dp,
)

internal fun resolveGlassOptics(
    kind: LiquidGlassKind,
    isDark: Boolean,
): ResolvedGlassOptics {
    val isDock = kind == LiquidGlassKind.Dock
    val isOverlay = kind == LiquidGlassKind.Menu || kind == LiquidGlassKind.Dialog
    val isTinted = kind == LiquidGlassKind.TintedPill

    val rawBlur = when (kind) {
        LiquidGlassKind.Dock -> 1.0.dp
        LiquidGlassKind.Dialog -> 16.dp
        LiquidGlassKind.Menu -> 16.dp
        LiquidGlassKind.BarButton, LiquidGlassKind.Pill -> 2.2.dp
        LiquidGlassKind.TintedPill -> 2.5.dp
    }
    val hazeBlur = when {
        isDock -> 15.6.dp
        kind == LiquidGlassKind.BarButton || kind == LiquidGlassKind.Pill || isTinted -> 11.dp
        else -> 0.dp
    }
    val hazeShare = when {
        isDock -> if (isDark) 0.80f else 0.74f
        kind == LiquidGlassKind.BarButton || kind == LiquidGlassKind.Pill -> if (isDark) 0.62f else 0.54f
        isTinted -> 0.48f
        else -> 0f
    }
    val saturation = when {
        isTinted -> 1.25f
        isDock && isDark -> 1.925f
        isDock -> 2.10f
        isOverlay && isDark -> 1.75f
        isOverlay -> 1.95f
        isDark -> 2.30f
        else -> 2.08f
    }
    val brightness = when {
        isOverlay && isDark -> 1.18f
        isOverlay -> 1.04f
        isDark -> 1.06f
        else -> 1.01f
    }
    val contrast = when {
        isTinted -> 0f
        isOverlay && isDark -> -0.34f
        isOverlay -> 0.08f
        isDark -> -0.22f
        else -> 0.14f
    }
    val refractionH = when (kind) {
        LiquidGlassKind.Dock -> 14.dp
        LiquidGlassKind.Menu -> 13.dp
        LiquidGlassKind.Dialog -> 15.dp
        LiquidGlassKind.BarButton -> 14.dp
        LiquidGlassKind.Pill, LiquidGlassKind.TintedPill -> 12.dp
    }
    val refractionA = when (kind) {
        LiquidGlassKind.Dock -> 14.dp
        LiquidGlassKind.Menu -> 9.dp
        LiquidGlassKind.Dialog -> 11.dp
        LiquidGlassKind.BarButton -> 14.dp
        LiquidGlassKind.Pill, LiquidGlassKind.TintedPill -> 11.dp
    }
    val dispersion = when (kind) {
        LiquidGlassKind.Dock -> 1.3.dp
        LiquidGlassKind.BarButton, LiquidGlassKind.Pill -> 1.1.dp
        LiquidGlassKind.TintedPill -> 0.7.dp
        LiquidGlassKind.Menu -> 1.5.dp
        LiquidGlassKind.Dialog -> 1.8.dp
    }
    return ResolvedGlassOptics(
        blurDp = rawBlur,
        hazeBlurDp = hazeBlur,
        hazeShare = hazeShare,
        saturation = saturation,
        brightness = brightness,
        contrast = contrast,
        refractionHeightDp = refractionH,
        refractionAmountDp = refractionA,
        dispersionDp = dispersion,
    )
}

/**
 * Downscale factor for heavily blurred glass captures (adapted from FlClash `_captureFrost`).
 * Cuts Gaussian fill-rate by `divisor^2` (9x-16x) while keeping smooth linear haze.
 */
internal fun computeCaptureDivisor(blurPx: Float, maxDivisor: Int = 4): Int {
    if (blurPx < 10f) return 1
    return (blurPx / 6f).toInt().coerceIn(2, maxDivisor)
}

/**
 * Compensates for bilinear upscaling softness (~0.5 texels) when blurring a downscaled capture.
 */
internal fun adjustedDownscaledBlurPx(blurPx: Float, divisor: Int): Float {
    if (divisor <= 1) return blurPx
    val scaled = blurPx / divisor.toFloat()
    val softness = 0.5f
    return if (scaled > softness) sqrt(scaled * scaled - softness * softness) else 0f
}

/**
 * Snaps capture dimensions up to multiples of [stepPx] (FlClash `_atlasStep = 32`) so spring
 * animations reuse pooled Skia scratch `RenderTarget`s instead of allocating a new FBO per frame.
 */
internal fun quantizeLayerSize(widthPx: Float, heightPx: Float, stepPx: Int = 32): IntSize {
    val safeStep = stepPx.coerceAtLeast(1)
    val w = max(1, ceil(widthPx.coerceAtLeast(1f) / safeStep).toInt() * safeStep)
    val h = max(1, ceil(heightPx.coerceAtLeast(1f) / safeStep).toInt() * safeStep)
    return IntSize(w, h)
}

internal class CachedRenderEffect(
    val compose: ComposeRenderEffect,
)

/**
 * Reports the live liquid glass capability supported on the current Android API level.
 */
fun liquidGlassTierLabel(): String = when (resolveLiquidGlassTier(Build.VERSION.SDK_INT)) {
    LiquidGlassTier.AgslRefraction -> "双段式雾化 + 实时 SDF 透镜折射 (Android 13+)"
    LiquidGlassTier.RenderEffectBlur -> "双段式背景雾化 + 物理边缘高光 (Android 12)"
    LiquidGlassTier.FrostedFallback -> "高通透磨砂 + 顶底定向高光 (Android 8-11)"
}

/**
 * The three liquid glass degradation tiers, resolved purely from an Android API level:
 * API 33+ AGSL `RuntimeShader` refraction, API 31-32 `RenderEffect` blur + `ColorMatrix`,
 * API 26-30 high-opacity frosted fallback.
 */
internal enum class LiquidGlassTier {
    FrostedFallback,
    RenderEffectBlur,
    AgslRefraction,
}

internal fun resolveLiquidGlassTier(sdkInt: Int): LiquidGlassTier = when {
    sdkInt >= Build.VERSION_CODES.TIRAMISU -> LiquidGlassTier.AgslRefraction
    sdkInt >= Build.VERSION_CODES.S -> LiquidGlassTier.RenderEffectBlur
    else -> LiquidGlassTier.FrostedFallback
}

/** API 31+: `RenderEffect` blur chains (and therefore live backdrop sampling) are available. */
internal fun supportsRenderEffectBlur(sdkInt: Int = Build.VERSION.SDK_INT): Boolean =
    resolveLiquidGlassTier(sdkInt) != LiquidGlassTier.FrostedFallback

/** API 33+: AGSL `RuntimeShader` refraction, dispersion, and contrast softening are available. */
internal fun supportsAgslRefraction(sdkInt: Int = Build.VERSION.SDK_INT): Boolean =
    resolveLiquidGlassTier(sdkInt) == LiquidGlassTier.AgslRefraction

/**
 * Whether a glass surface may sample its live sibling backdrop.
 * Requires the user setting, the caller's opt-in, a recorded backdrop, and API 31+.
 */
internal fun canSampleLiveBackdrop(
    glassEnabled: Boolean,
    useLiveBackdrop: Boolean,
    hasBackdrop: Boolean,
    sdkInt: Int = Build.VERSION.SDK_INT,
): Boolean = glassEnabled && useLiveBackdrop && hasBackdrop && supportsRenderEffectBlur(sdkInt)

/**
 * Whether the lifted Dock lens droplet may sample the live backdrop.
 * Unlike other glass surfaces, the lens only samples on the AGSL tier (API 33+).
 */
internal fun canSampleLiveLensBackdrop(
    hasBackdrop: Boolean,
    sdkInt: Int = Build.VERSION.SDK_INT,
): Boolean = hasBackdrop && supportsAgslRefraction(sdkInt)

/**
 * Caches [RuntimeShader], neutral vibrancy [ColorMatrixColorFilter], and [RenderEffect] chains
 * so scrolling at 120 Hz incurs zero shader recompilation or per-frame allocations.
 */
@RequiresApi(Build.VERSION_CODES.S)
internal class BackdropEffectCache {
    private val runtimeShader: Any? = if (supportsAgslRefraction()) {
        runCatching { RuntimeShader(LIQUID_GLASS_LENS_AGSL) }.getOrNull()
    } else {
        null
    }

    private val gooRuntimeShader: Any? = if (supportsAgslRefraction()) {
        runCatching { RuntimeShader(LIQUID_GLASS_GOO_AGSL) }.getOrNull()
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
    private var cachedMain: CachedRenderEffect? = null

    private var lastHazeBlur = -1f
    private var lastHazeSat = -1f
    private var cachedHaze: CachedRenderEffect? = null

    private var lastGooBright = -1f
    private var lastGooSat = -1f
    private var lastGooBlur = -1f
    private var cachedGooFallback: CachedRenderEffect? = null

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
    ): CachedRenderEffect {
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

        val colorFilter = obtainColorFilter(saturation, if (supportsAgslRefraction()) 1f else brightness)
        val baseEffect: AndroidRenderEffect = if (blurPx >= 1f) {
            val blur = AndroidRenderEffect.createBlurEffect(blurPx, blurPx, Shader.TileMode.CLAMP)
            AndroidRenderEffect.createColorFilterEffect(colorFilter, blur)
        } else {
            AndroidRenderEffect.createColorFilterEffect(colorFilter)
        }

        val shader = runtimeShader
        val needsShader = supportsAgslRefraction() &&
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

        val wrapped = CachedRenderEffect(result.asComposeRenderEffect())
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
        cachedMain = wrapped
        return wrapped
    }

    /**
     * Builds a dual-pill `smoothMin` metaball refraction effect chained over the cached
     * blur+saturation layer so animating menus avoid re-creating blur/color-filter chains.
     * Supports downscaled recording via [scale] (`1f / divisor`).
     */
    fun obtainGoo(
        bounds: Rect,
        platter: Rect,
        platterRadiusPx: Float,
        droplet: Rect?,
        blendPx: Float,
        blurPx: Float,
        refractionHeightPx: Float,
        refractionAmountPx: Float,
        dispersionPx: Float,
        saturation: Float,
        brightness: Float,
        contrast: Float,
        scale: Float = 1f,
    ): CachedRenderEffect {
        val baseHaze = obtainHazeAndroid(blurPx = blurPx, saturation = saturation)
        val shader = gooRuntimeShader
        val scaledW = bounds.width * scale
        val scaledH = bounds.height * scale
        val needsShader = supportsAgslRefraction() &&
            shader != null &&
            scaledW > 4f &&
            scaledH > 4f
        if (!needsShader) {
            return if (abs(brightness - 1f) > 0.01f) {
                val existing = cachedGooFallback
                if (existing != null &&
                    abs(brightness - lastGooBright) < 0.01f &&
                    abs(saturation - lastGooSat) < 0.01f &&
                    abs(blurPx - lastGooBlur) < 0.5f
                ) {
                    existing
                } else {
                    val filter = obtainColorFilter(saturation, brightness)
                    val blur = AndroidRenderEffect.createBlurEffect(
                        blurPx.coerceAtLeast(1f),
                        blurPx.coerceAtLeast(1f),
                        Shader.TileMode.CLAMP,
                    )
                    val wrapped = CachedRenderEffect(
                        AndroidRenderEffect.createColorFilterEffect(filter, blur).asComposeRenderEffect(),
                    )
                    lastGooBright = brightness
                    lastGooSat = saturation
                    lastGooBlur = blurPx
                    cachedGooFallback = wrapped
                    wrapped
                }
            } else {
                obtainHaze(blurPx = blurPx, saturation = saturation)
            }
        }
        val androidEffect = runCatching {
            val agsl = shader as RuntimeShader
            agsl.setFloatUniform("uSize", scaledW, scaledH)
            agsl.setFloatUniform(
                "uPlatter",
                (platter.center.x - bounds.left) * scale,
                (platter.center.y - bounds.top) * scale,
                platter.width * 0.5f * scale,
                platter.height * 0.5f * scale,
            )
            agsl.setFloatUniform("uPlatterRadius", platterRadiusPx * scale)
            if (droplet != null && !droplet.isEmpty) {
                agsl.setFloatUniform(
                    "uDroplet",
                    (droplet.center.x - bounds.left) * scale,
                    (droplet.center.y - bounds.top) * scale,
                    droplet.width * 0.5f * scale,
                    droplet.height * 0.5f * scale,
                )
                agsl.setFloatUniform("uDropletRadius", droplet.minDimension * 0.5f * scale)
            } else {
                agsl.setFloatUniform("uDroplet", 0f, 0f, 0f, 0f)
                agsl.setFloatUniform("uDropletRadius", 0f)
            }
            agsl.setFloatUniform("uBlend", blendPx.coerceAtLeast(0f) * scale)
            agsl.setFloatUniform("uRefractionHeight", refractionHeightPx * scale)
            agsl.setFloatUniform("uRefractionAmount", refractionAmountPx * scale)
            agsl.setFloatUniform("uDispersion", dispersionPx * scale)
            agsl.setFloatUniform("uBrightness", brightness)
            agsl.setFloatUniform("uContrast", contrast)
            val lens = AndroidRenderEffect.createRuntimeShaderEffect(agsl, "content")
            AndroidRenderEffect.createChainEffect(lens, baseHaze)
        }.getOrDefault(baseHaze)
        return CachedRenderEffect(androidEffect.asComposeRenderEffect())
    }

    private var cachedHazeAndroid: AndroidRenderEffect? = null

    private fun obtainHazeAndroid(blurPx: Float, saturation: Float): AndroidRenderEffect {
        val existing = cachedHazeAndroid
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
        cachedHazeAndroid = vibrant
        cachedHaze = CachedRenderEffect(vibrant.asComposeRenderEffect())
        return vibrant
    }

    fun obtainHaze(blurPx: Float, saturation: Float): CachedRenderEffect {
        obtainHazeAndroid(blurPx, saturation)
        return cachedHaze!!
    }
}
