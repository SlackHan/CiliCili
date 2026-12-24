package com.lanhan.cilicili.ui.prism

import android.graphics.BlurMaskFilter
import android.graphics.Paint as AndroidPaint
import android.os.Build
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.asAndroidPath
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.lanhan.cilicili.ui.theme.PrismTheme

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
