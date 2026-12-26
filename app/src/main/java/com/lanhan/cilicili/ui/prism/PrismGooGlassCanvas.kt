package com.lanhan.cilicili.ui.prism

import android.graphics.BlurMaskFilter
import android.graphics.Paint as AndroidPaint
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.asAndroidPath
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.lerp as lerpColor
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.lanhan.cilicili.ui.theme.PrismTheme
import kotlin.math.ceil
import kotlin.math.floor

private class GooCanvasScratch {
    val outsidePath = Path().apply { fillType = PathFillType.EvenOdd }
    val shadowPaint = AndroidPaint(AndroidPaint.ANTI_ALIAS_FLAG)
    val rimScratch = GlassOpticsScratch()
    private var lastShadowBlurPx = -1f

    fun updateShadowBlur(blurPx: Float) {
        val safe = blurPx.coerceAtLeast(1f)
        if (kotlin.math.abs(safe - lastShadowBlurPx) > 0.25f) {
            shadowPaint.maskFilter = BlurMaskFilter(safe, BlurMaskFilter.Blur.NORMAL)
            lastShadowBlurPx = safe
        }
    }
}

/**
 * Full-screen liquid metaball glass surface rendered in 1:1 root coordinates using
 * [PrismGoo.pairResult], dual-pill `smoothMin` AGSL refraction (`LIQUID_GLASS_GOO_AGSL`),
 * and FlClash `menuShadows` / `LiquidGlassStyle.lerp(regular, menu)` / `LiquidGlassRim.menu`.
 */
@Composable
internal fun PrismGooGlassCanvas(
    gooPath: Path,
    platterPath: Path,
    platterRect: Rect,
    dropletRect: Rect?,
    blendPx: Float,
    glassBounds: Rect,
    cornerRadiusPx: Float,
    backdropState: LiquidGlassBackdropState?,
    glassMix: Float,
    shadowStrength: Float,
    rimIntensity: Float,
    showRim: Boolean,
    alpha: Float,
    modifier: Modifier = Modifier,
) {
    val clampedAlpha = alpha.coerceIn(0f, 1f)
    if (clampedAlpha <= 0.005f || glassBounds.width <= 1f || glassBounds.height <= 1f) return
    val scheme = PrismTheme.colors
    val glassEnabled = LocalLiquidGlassEnabled.current
    val density = LocalDensity.current
    val canSampleLive = canSampleLiveBackdrop(
        glassEnabled = glassEnabled,
        useLiveBackdrop = true,
        hasBackdrop = backdropState != null,
    )

    val localLayer = rememberGraphicsLayer()
    val scratch = remember { GooCanvasScratch() }
    val effectCache = remember {
        if (supportsRenderEffectBlur()) BackdropEffectCache() else null
    }

    val mix = glassMix.coerceIn(0f, 1f)
    val blurPx = with(density) { 11.dp.toPx() }
    val refractionHPx = with(density) { 12.dp.toPx() }
    val refractionAPx = with(density) { 9.dp.toPx() }
    val dispersionPx = with(density) { 1.4.dp.toPx() }

    // Exact FlClash `menuShadows`: blurRadius 29 (~sigma 14.5dp), offset (0, 8dp), alpha 0.118 * 1.5 dark.
    val shadowBlurPx = with(density) { 14.5.dp.toPx() }
    val shadowOffsetY = with(density) { 8.dp.toPx() }
    val effectiveShadowAlpha = 0.118f *
        (if (scheme.isDark) 1.5f else 1.0f) *
        shadowStrength.coerceIn(0f, 1f) *
        clampedAlpha

    // Smoothly interpolate `LiquidGlassStyle.regular` -> `LiquidGlassStyle.menu`.
    val saturation = if (scheme.isDark) {
        2.15f + (1.75f - 2.15f) * mix
    } else {
        2.08f + (2.00f - 2.08f) * mix
    }
    val brightness = if (scheme.isDark) {
        1.08f + (1.28f - 1.08f) * mix
    } else {
        1.00f + (1.10f - 1.00f) * mix
    }
    val contrast = if (scheme.isDark) {
        -0.30f + (-0.40f - (-0.30f)) * mix
    } else {
        0f
    }

    val fillTint = if (!glassEnabled) {
        SurfaceLevel.floatingOf(scheme).colorOf(scheme)
    } else if (scheme.isDark) {
        val baseTint = darkGlassTint(scheme)
        if (canSampleLive) baseTint.copy(alpha = 0.62f + 0.01f * mix)
        else baseTint.copy(alpha = 0.94f)
    } else {
        if (canSampleLive) lerpColor(Color(0x8AFDFDFD), scheme.surfaceBright.copy(alpha = 0.55f), mix)
        else Color(0xF6FFFFFF)
    }

    Box(
        modifier = modifier.drawWithContent {
            // 1) Cast `menuShadows` strictly outside `platterPath`, scaled by `shadowStrength`.
            if (effectiveShadowAlpha > 0.002f) {
                val pad = shadowBlurPx * 2.5f + shadowOffsetY
                val outside = scratch.outsidePath
                outside.reset()
                outside.addRect(
                    Rect(
                        left = platterRect.left - pad,
                        top = platterRect.top - pad,
                        right = platterRect.right + pad,
                        bottom = platterRect.bottom + pad,
                    ),
                )
                outside.addPath(platterPath)
                scratch.updateShadowBlur(shadowBlurPx)
                scratch.shadowPaint.color = Color.Black.copy(alpha = effectiveShadowAlpha).toArgb()
                clipPath(outside) {
                    drawIntoCanvas { canvas ->
                        canvas.nativeCanvas.save()
                        canvas.nativeCanvas.translate(0f, shadowOffsetY)
                        canvas.nativeCanvas.drawPath(platterPath.asAndroidPath(), scratch.shadowPaint)
                        canvas.nativeCanvas.restore()
                    }
                }
            }

            // 2) Live 1:1 root-pixel dual-pill SDF AGSL refraction + blur clipped to `gooPath`.
            clipPath(gooPath) {
                if (canSampleLive &&
                    backdropState != null &&
                    backdropState.sourceSize != IntSize.Zero &&
                    supportsRenderEffectBlur() &&
                    effectCache != null
                ) {
                    val capL = floor(glassBounds.left)
                    val capT = floor(glassBounds.top)
                    val capW = (ceil(glassBounds.right) - capL).toInt().coerceAtLeast(1)
                    val capH = (ceil(glassBounds.bottom) - capT).toInt().coerceAtLeast(1)
                    val captureRect = Rect(capL, capT, capL + capW, capT + capH)

                    val dx = capL - backdropState.sourceRootOffset.x
                    val dy = capT - backdropState.sourceRootOffset.y
                    val gooDivisor = 2
                    val gooInvD = 1f / gooDivisor.toFloat()
                    val gooEffect = effectCache.obtainGoo(
                        bounds = captureRect,
                        platter = platterRect,
                        platterRadiusPx = cornerRadiusPx,
                        droplet = dropletRect,
                        blendPx = blendPx,
                        blurPx = adjustedDownscaledBlurPx(blurPx, gooDivisor),
                        refractionHeightPx = refractionHPx,
                        refractionAmountPx = refractionAPx,
                        dispersionPx = dispersionPx,
                        saturation = saturation,
                        brightness = brightness,
                        contrast = contrast,
                        scale = gooInvD,
                    )
                    if (localLayer.renderEffect !== gooEffect.compose) {
                        localLayer.renderEffect = gooEffect.compose
                    }
                    localLayer.alpha = clampedAlpha
                    val gooLayerSize = quantizeLayerSize(
                        capW * gooInvD,
                        capH * gooInvD,
                        stepPx = 16,
                    )
                    localLayer.record(size = gooLayerSize) {
                        scale(scaleX = gooInvD, scaleY = gooInvD, pivot = Offset.Zero) {
                            translate(left = -dx, top = -dy) {
                                drawLayer(backdropState.layer)
                            }
                        }
                    }
                    translate(left = capL, top = capT) {
                        scale(scaleX = gooDivisor.toFloat(), scaleY = gooDivisor.toFloat(), pivot = Offset.Zero) {
                            drawLayer(localLayer)
                        }
                    }
                }
                drawRect(
                    color = fillTint.copy(alpha = fillTint.alpha * clampedAlpha),
                    topLeft = glassBounds.topLeft,
                    size = glassBounds.size,
                )
            }

            // 3) FlClash `LiquidGlassRim.menu` drawn strictly once the droplet is absorbed inside
            //    the platter (never on the stretched goo neck or during return).
            if (glassEnabled && showRim && rimIntensity > 0.01f) {
                drawFlClashOverlayRim(
                    outlinePath = platterPath,
                    isDark = scheme.isDark,
                    isAlert = false,
                    intensity = rimIntensity * clampedAlpha,
                    density = density,
                    bounds = platterRect,
                    cornerRadiusPx = cornerRadiusPx,
                    scratch = scratch.rimScratch,
                )
            }
        },
    )
}
