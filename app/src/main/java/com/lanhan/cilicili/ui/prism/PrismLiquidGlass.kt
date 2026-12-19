package com.lanhan.cilicili.ui.prism

import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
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
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.lanhan.cilicili.ui.theme.PrismTheme
import kotlin.math.min

/**
 * Holds a live captured [GraphicsLayer] of the sibling content layer beneath floating glass surfaces.
 * Avoids recursive capture by strictly separating source (`NavHost`) from consumers (`Dock`).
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
): Modifier {
    if (!enabled) return this
    return this
        .onGloballyPositioned { coords ->
            state.sourceRootOffset = coords.positionInRoot()
            state.sourceSize = coords.size
        }
        .drawWithContent {
            state.layer.record {
                this@drawWithContent.drawContent()
            }
            drawLayer(state.layer)
        }
}

enum class LiquidGlassKind {
    Dock,
    BarButton,
    Pill,
    Dialog,
}

/**
 * Reports the live liquid glass capability supported on the current Android API level.
 */
fun liquidGlassTierLabel(): String = when {
    Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU -> "实时折射 + 毛玻璃 (Android 13+)"
    Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> "实时背景毛玻璃 (Android 12)"
    else -> "高通透磨砂降级 (Android 8-11)"
}

private const val LIQUID_GLASS_REFRACTION_AGSL = """
uniform shader content;
uniform float2 uSize;
uniform float uCornerRadius;
uniform float uRefraction;
uniform float uDispersion;

float roundedBoxSdf(float2 p, float2 halfSize, float r) {
    float2 q = abs(p) - halfSize + r;
    return min(max(q.x, q.y), 0.0) + length(max(q, 0.0)) - r;
}

half4 main(float2 coord) {
    float2 halfSize = uSize * 0.5;
    float2 centered = coord - halfSize;
    float r = clamp(uCornerRadius, 1.0, min(halfSize.x, halfSize.y));
    float dist = roundedBoxSdf(centered, halfSize, r);
    float inset = max(-dist, 0.0);

    float band = max(min(halfSize.x, halfSize.y) * 0.65, 1.0);
    float t = clamp(1.0 - inset / band, 0.0, 1.0);
    float lensProfile = t * t * t;

    float2 eps = float2(1.5, 0.0);
    float gx = roundedBoxSdf(centered + eps.xy, halfSize, r) - roundedBoxSdf(centered - eps.xy, halfSize, r);
    float gy = roundedBoxSdf(centered + eps.yx, halfSize, r) - roundedBoxSdf(centered - eps.yx, halfSize, r);
    float2 normal = normalize(float2(gx, gy) + float2(0.0001, 0.0001));

    float2 shift = -normal * (uRefraction * lensProfile);
    float2 maxCoord = max(uSize - float2(1.0, 1.0), float2(1.0, 1.0));
    float2 basePos = clamp(coord + shift, float2(0.0, 0.0), maxCoord);

    if (uDispersion > 0.01 && t > 0.08) {
        float2 part = normal.yx * (uDispersion * lensProfile);
        half4 rCol = content.eval(clamp(basePos + part, float2(0.0, 0.0), maxCoord));
        half4 gCol = content.eval(basePos);
        half4 bCol = content.eval(clamp(basePos - part, float2(0.0, 0.0), maxCoord));
        return half4(rCol.r, gCol.g, bCol.b, gCol.a);
    }
    return content.eval(basePos);
}
"""

@RequiresApi(Build.VERSION_CODES.S)
private fun buildColorFilter(isDark: Boolean): ColorMatrixColorFilter {
    val saturation = if (isDark) 1.55f else 1.72f
    val matrix = ColorMatrix().apply { setSaturation(saturation) }
    val scale = if (isDark) 1.08f else 1.03f
    val bias = if (isDark) 6f else 4f
    val toneMatrix = ColorMatrix(
        floatArrayOf(
            scale, 0f, 0f, 0f, bias,
            0f, scale, 0f, 0f, bias,
            0f, 0f, scale, 0f, bias,
            0f, 0f, 0f, 1f, 0f,
        ),
    )
    matrix.postConcat(toneMatrix)
    return ColorMatrixColorFilter(matrix)
}

@RequiresApi(Build.VERSION_CODES.S)
private fun buildGlassRenderEffect(
    size: Size,
    cornerRadiusPx: Float,
    blurPx: Float,
    refractionPx: Float,
    dispersionPx: Float,
    isDark: Boolean,
): AndroidRenderEffect {
    val blur = AndroidRenderEffect.createBlurEffect(
        blurPx.coerceAtLeast(1f),
        blurPx.coerceAtLeast(1f),
        Shader.TileMode.CLAMP,
    )
    val toned = AndroidRenderEffect.createColorFilterEffect(buildColorFilter(isDark), blur)

    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && size.width > 4f && size.height > 4f) {
        val shaderEffect = runCatching {
            val shader = RuntimeShader(LIQUID_GLASS_REFRACTION_AGSL).apply {
                setFloatUniform("uSize", size.width, size.height)
                setFloatUniform("uCornerRadius", cornerRadiusPx)
                setFloatUniform("uRefraction", refractionPx)
                setFloatUniform("uDispersion", dispersionPx)
            }
            AndroidRenderEffect.createRuntimeShaderEffect(shader, "content")
        }.getOrNull()

        if (shaderEffect != null) {
            return AndroidRenderEffect.createChainEffect(shaderEffect, toned)
        }
    }
    return toned
}

/**
 * FlClash-inspired Liquid Glass surface.
 * - API 33+: Live backdrop blur + saturation lift + AGSL edge refraction/dispersion + specular rim.
 * - API 31-32: Live backdrop blur + saturation lift + specular rim.
 * - API 26-30: High-translucency frosted fallback + vertical thickness sheen + specular rim.
 * - When disabled in settings: Solid [SurfaceLevel.floatingOf] surface with soft shadow.
 */
@Composable
fun PrismGlassSurface(
    modifier: Modifier = Modifier,
    shape: Shape = PrismShape.full,
    kind: LiquidGlassKind = LiquidGlassKind.Pill,
    useLiveBackdrop: Boolean = false,
    shadowElevation: Dp = defaultGlassShadow(kind),
    onClick: (() -> Unit)? = null,
    enabled: Boolean = true,
    content: @Composable BoxScope.() -> Unit,
) {
    val scheme = PrismTheme.colors
    val glassEnabled = LocalLiquidGlassEnabled.current
    val backdropState = LocalLiquidGlassBackdrop.current
    val density = LocalDensity.current

    val canSampleLive = glassEnabled &&
        useLiveBackdrop &&
        backdropState != null &&
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.S

    val shadowColor = Color.Black.copy(
        alpha = when {
            scheme.isDark -> when (kind) {
                LiquidGlassKind.Dialog -> 0.45f
                LiquidGlassKind.Dock -> 0.36f
                else -> 0.28f
            }
            else -> when (kind) {
                LiquidGlassKind.Dialog -> 0.16f
                LiquidGlassKind.Dock -> 0.12f
                else -> 0.08f
            }
        },
    )

    val clickMod = if (onClick != null) {
        Modifier.clickable(
            enabled = enabled,
            interactionSource = remember { MutableInteractionSource() },
            indication = ripple(color = scheme.onSurface.copy(alpha = 0.14f)),
            onClick = onClick,
        )
    } else {
        Modifier
    }

    if (!glassEnabled) {
        val solidColor = SurfaceLevel.floatingOf(scheme).colorOf(scheme)
        Box(
            modifier = modifier
                .shadow(
                    elevation = shadowElevation,
                    shape = shape,
                    ambientColor = shadowColor,
                    spotColor = shadowColor,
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

    // Glass parameters derived from FlClash `.agents/ios-measurements.md`
    val blurDp = when (kind) {
        LiquidGlassKind.Dock -> 18.dp
        LiquidGlassKind.Dialog -> 20.dp
        LiquidGlassKind.BarButton -> 14.dp
        LiquidGlassKind.Pill -> 14.dp
    }
    val refractionDp = when (kind) {
        LiquidGlassKind.Dock -> 10.dp
        LiquidGlassKind.BarButton -> 8.dp
        LiquidGlassKind.Pill -> 6.dp
        LiquidGlassKind.Dialog -> 4.dp
    }
    val dispersionDp = when (kind) {
        LiquidGlassKind.Dock -> 1.8.dp
        LiquidGlassKind.BarButton -> 1.2.dp
        else -> 0.dp
    }

    val tintColor = if (scheme.isDark) {
        val base = scheme.surfaceContainerHighest
        val alpha = when {
            canSampleLive && kind == LiquidGlassKind.Dock -> 0.56f
            canSampleLive -> 0.60f
            kind == LiquidGlassKind.Dialog -> 0.90f
            else -> 0.80f
        }
        base.copy(alpha = alpha)
    } else {
        val alpha = when {
            canSampleLive && kind == LiquidGlassKind.Dock -> 0.58f
            canSampleLive -> 0.62f
            kind == LiquidGlassKind.Dialog -> 0.94f
            else -> 0.84f
        }
        Color.White.copy(alpha = alpha)
    }

    val shineStrength = if (scheme.isDark) 0.24f else 0.55f
    val bottomShineStrength = if (scheme.isDark) 0.10f else 0.26f
    val outerHairlineAlpha = if (scheme.isDark) 0.35f else 0.09f

    var myRootOffset by remember { mutableStateOf(Offset.Zero) }
    var mySize by remember { mutableStateOf(IntSize.Zero) }
    val localBackdropLayer = rememberGraphicsLayer()

    val blurPx = with(density) { blurDp.toPx() }
    val refractionPx = with(density) { refractionDp.toPx() }
    val dispersionPx = with(density) { dispersionDp.toPx() }
    val rimWidthPx = with(density) { 1.1.dp.toPx() }
    val outerStrokePx = with(density) { 0.5.dp.toPx() }

    Box(
        modifier = modifier
            .shadow(
                elevation = shadowElevation,
                shape = shape,
                ambientColor = shadowColor,
                spotColor = shadowColor,
            )
            .clip(shape)
            .onGloballyPositioned { coords ->
                myRootOffset = coords.positionInRoot()
                mySize = coords.size
            }
            .drawWithContent {
                // 1) Live sibling backdrop blur + AGSL edge refraction (API 31+/33+)
                if (canSampleLive &&
                    backdropState.sourceSize != IntSize.Zero &&
                    Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
                ) {
                    val cornerPx = when (shape) {
                        is SquircleShape -> with(density) { shape.topStart.toPx() }
                        else -> min(size.width, size.height) * 0.5f
                    }
                    val effect = buildGlassRenderEffect(
                        size = size,
                        cornerRadiusPx = cornerPx,
                        blurPx = blurPx,
                        refractionPx = refractionPx,
                        dispersionPx = dispersionPx,
                        isDark = scheme.isDark,
                    )
                    val dx = myRootOffset.x - backdropState.sourceRootOffset.x
                    val dy = myRootOffset.y - backdropState.sourceRootOffset.y

                    localBackdropLayer.renderEffect = effect.asComposeRenderEffect()
                    localBackdropLayer.record {
                        translate(left = -dx, top = -dy) {
                            drawLayer(backdropState.layer)
                        }
                    }
                    drawLayer(localBackdropLayer)
                }

                // 2) Translucent glass body tint + subtle vertical thickness sheen
                drawRect(color = tintColor)
                drawRect(
                    brush = Brush.verticalGradient(
                        0f to Color.White.copy(alpha = if (scheme.isDark) 0.08f else 0.30f),
                        0.45f to Color.Transparent,
                        1f to Color.Black.copy(alpha = if (scheme.isDark) 0.14f else 0.04f),
                    ),
                )

                // 3) Foreground content
                drawContent()

                // 4) Superellipse optical specular rim (strongest at top & bottom, softer at sides)
                val outlinePath = when (val outline = shape.createOutline(size, layoutDirection, density)) {
                    is Outline.Generic -> outline.path
                    is Outline.Rounded -> Path().apply { addRoundRect(outline.roundRect) }
                    is Outline.Rectangle -> Path().apply { addRect(outline.rect) }
                }
                drawPath(
                    path = outlinePath,
                    brush = Brush.verticalGradient(
                        0f to Color.White.copy(alpha = shineStrength),
                        0.32f to Color.White.copy(alpha = shineStrength * 0.18f),
                        0.68f to Color.White.copy(alpha = bottomShineStrength * 0.16f),
                        1f to Color.White.copy(alpha = bottomShineStrength),
                    ),
                    style = Stroke(width = rimWidthPx),
                    blendMode = if (scheme.isDark) BlendMode.Plus else BlendMode.SrcOver,
                )
                drawPath(
                    path = outlinePath,
                    color = Color.Black.copy(alpha = outerHairlineAlpha),
                    style = Stroke(width = outerStrokePx),
                )
            }
            .then(clickMod),
    ) {
        SurfaceScope(level = SurfaceLevel.floatingOf(scheme)) {
            content()
        }
    }
}

private fun defaultGlassShadow(kind: LiquidGlassKind): Dp = when (kind) {
    LiquidGlassKind.Dock -> 14.dp
    LiquidGlassKind.Dialog -> 24.dp
    LiquidGlassKind.BarButton -> 6.dp
    LiquidGlassKind.Pill -> 6.dp
}
