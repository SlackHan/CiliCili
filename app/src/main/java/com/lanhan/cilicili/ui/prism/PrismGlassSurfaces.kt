package com.lanhan.cilicili.ui.prism

import android.graphics.BlurMaskFilter
import android.graphics.Paint as AndroidPaint
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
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
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.asAndroidPath
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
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

private class GlassSurfaceScratch {
    var outlinePath: Path? = null
    var lastOutlineSize = Size.Unspecified
    var lastOutlineDir: LayoutDirection? = null
    var lastOutlineShape: Shape? = null

    val outsidePath = Path().apply { fillType = PathFillType.EvenOdd }
    var lastShadowSize = Size.Unspecified
    var lastShadowPad = -1f
    val shadowPaint = AndroidPaint(AndroidPaint.ANTI_ALIAS_FLAG)
    var lastShadowBlurPx = -1f

    val rimScratch = GlassOpticsScratch()

    fun ensureOutline(
        shape: Shape,
        size: Size,
        layoutDirection: LayoutDirection,
        density: Density,
    ): Path {
        val existing = outlinePath
        if (existing != null &&
            size == lastOutlineSize &&
            layoutDirection == lastOutlineDir &&
            shape == lastOutlineShape
        ) {
            return existing
        }
        val built = shape.toGlassPath(size, layoutDirection, density)
        outlinePath = built
        lastOutlineSize = size
        lastOutlineDir = layoutDirection
        lastOutlineShape = shape
        lastShadowSize = Size.Unspecified
        return built
    }

    fun ensureOutsideShadowPath(outPath: Path, size: Size, pad: Float): Path {
        if (size != lastShadowSize || abs(pad - lastShadowPad) > 0.5f) {
            outsidePath.reset()
            outsidePath.addRect(Rect(-pad, -pad, size.width + pad, size.height + pad))
            outsidePath.addPath(outPath)
            lastShadowSize = size
            lastShadowPad = pad
        }
        return outsidePath
    }

    fun ensureShadowPaint(blurPx: Float, colorArgb: Int): AndroidPaint {
        val safeBlur = blurPx.coerceAtLeast(1f)
        if (abs(safeBlur - lastShadowBlurPx) > 0.25f) {
            shadowPaint.maskFilter = BlurMaskFilter(safeBlur, BlurMaskFilter.Blur.NORMAL)
            lastShadowBlurPx = safeBlur
        }
        shadowPaint.color = colorArgb
        return shadowPaint
    }
}

private class LensGlassScratch {
    val outlinePath = Path()
    val outsidePath = Path().apply { fillType = PathFillType.EvenOdd }
    val shadowPaint = AndroidPaint(AndroidPaint.ANTI_ALIAS_FLAG)
    var lastRect = Rect.Zero
    var lastPad = -1f
    var lastBlurPx = -1f

    fun prepare(rect: Rect, pad: Float, blurPx: Float, shadowArgb: Int) {
        if (rect != lastRect || abs(pad - lastPad) > 0.5f) {
            outlinePath.reset()
            val corner = androidx.compose.ui.geometry.CornerRadius(rect.height * 0.5f)
            outlinePath.addRoundRect(androidx.compose.ui.geometry.RoundRect(rect, corner))
            outsidePath.reset()
            outsidePath.addRect(Rect(rect.left - pad, rect.top - pad, rect.right + pad, rect.bottom + pad))
            outsidePath.addPath(outlinePath)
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
    tintOverride: Color? = null,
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
    val backdropState = backdropOverride ?: when (kind) {
        LiquidGlassKind.BarButton, LiquidGlassKind.Pill, LiquidGlassKind.TintedPill ->
            LocalBarGlassBackdrop.current ?: LocalLiquidGlassBackdrop.current
        else -> LocalLiquidGlassBackdrop.current
    }
    val density = LocalDensity.current

    val canSampleLive = canSampleLiveBackdrop(
        glassEnabled = glassEnabled,
        useLiveBackdrop = useLiveBackdrop,
        hasBackdrop = backdropState != null,
    )

    // Never place a hardware drop shadow under translucent BarButton/Pill glass:
    // the shadow shows straight through the glass interior as muddy gray noise (FlClash rule).
    val isBarChrome = kind == LiquidGlassKind.BarButton ||
        kind == LiquidGlassKind.Pill ||
        kind == LiquidGlassKind.TintedPill
    val effectiveShadowElevation = if (glassEnabled && (kind == LiquidGlassKind.Dock || isBarChrome)) {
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
        val solidColor = tintOverride ?: SurfaceLevel.floatingOf(scheme).colorOf(scheme)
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
    val isTinted = kind == LiquidGlassKind.TintedPill
    val optics = resolveGlassOptics(kind = kind, isDark = scheme.isDark)
    val blurDp = optics.blurDp
    val hazeBlurDp = optics.hazeBlurDp
    val hazeShare = optics.hazeShare
    val saturation = optics.saturation
    val brightness = optics.brightness
    val contrast = optics.contrast
    val refractionHeightDp = optics.refractionHeightDp
    val refractionAmountDp = optics.refractionAmountDp
    val dispersionDp = optics.dispersionDp

    // Exact FlClash LiquidGlassStyle tints when live backdrop is active,
    // and safe high-opacity fallback only when live backdrop cannot be sampled (API 26-30).
    val containerTint = if (isTinted && tintOverride != null) {
        tintOverride.copy(alpha = if (canSampleLive) 0.86f else 0.94f)
    } else if (scheme.isDark) {
        when {
            isDock && canSampleLive -> darkGlassTint(scheme).copy(alpha = 0.50f)
            isDock -> darkGlassTint(scheme).copy(alpha = 0.80f)
            kind == LiquidGlassKind.Menu && canSampleLive -> darkGlassTint(scheme).copy(alpha = 0.66f)
            kind == LiquidGlassKind.Dialog && canSampleLive -> darkGlassTint(scheme).copy(alpha = 0.64f)
            canSampleLive -> darkGlassTint(scheme).copy(alpha = 0.54f)
            kind == LiquidGlassKind.Dialog -> darkGlassTint(scheme).copy(alpha = 0.96f)
            kind == LiquidGlassKind.Menu -> darkGlassTint(scheme).copy(alpha = 0.94f)
            else -> darkGlassTint(scheme).copy(alpha = 0.84f)
        }
    } else {
        when {
            isDock && canSampleLive -> Color(0x90F4F4F4)
            isDock -> Color(0xD8F4F4F4)
            kind == LiquidGlassKind.Menu && canSampleLive -> scheme.surfaceBright.copy(alpha = 0.56f)
            kind == LiquidGlassKind.Dialog && canSampleLive -> scheme.surfaceBright.copy(alpha = 0.60f)
            canSampleLive -> Color(0x62F8F9FA)
            kind == LiquidGlassKind.Dialog -> Color(0xFAFFFFFF)
            kind == LiquidGlassKind.Menu -> Color(0xF6FFFFFF)
            else -> Color(0xE0FCFCFE)
        }
    }

    var myRootOffset by remember { mutableStateOf(Offset.Zero) }
    val localBackdropLayer = rememberGraphicsLayer()
    val hazeBackdropLayer = rememberGraphicsLayer()
    val scratch = remember { GlassSurfaceScratch() }
    val effectCache = remember {
        if (supportsRenderEffectBlur()) {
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
            .drawWithContent {
                // Cast bar-chrome soft shadow strictly OUTSIDE the glass outline so zero gray haze bleeds inside.
                if (isBarChrome && shadowElevation > 0.dp) {
                    val outPath = scratch.ensureOutline(shape, size, layoutDirection, density)
                    val sBlurPx = with(density) { (shadowElevation * 1.4f).toPx().coerceAtLeast(1f) }
                    val offsetYPx = with(density) { 2.5.dp.toPx() }
                    val pad = sBlurPx * 3f + offsetYPx
                    val outside = scratch.ensureOutsideShadowPath(outPath, size, pad)
                    val paint = scratch.ensureShadowPaint(
                        blurPx = sBlurPx,
                        colorArgb = Color.Black.copy(alpha = if (scheme.isDark) 0.28f else 0.065f).toArgb(),
                    )
                    clipPath(outside) {
                        drawIntoCanvas { canvas ->
                            canvas.nativeCanvas.save()
                            canvas.nativeCanvas.translate(0f, offsetYPx)
                            canvas.nativeCanvas.drawPath(outPath.asAndroidPath(), paint)
                            canvas.nativeCanvas.restore()
                        }
                    }
                }
                drawContent()
            }
            .clip(shape)
            .onGloballyPositioned { coords ->
                myRootOffset = coords.positionInRoot()
            }
            .drawWithContent {
                val outlinePath = scratch.ensureOutline(shape, size, layoutDirection, density)

                // 1) Live sibling backdrop: dual-stage haze (sharp refraction + downscaled Gaussian haze)
                //    for Dock/BarButton/Pill; downscaled 2x blur+AGSL for Dialog/Menu.
                if (canSampleLive &&
                    backdropState != null &&
                    backdropState.sourceSize != IntSize.Zero &&
                    supportsRenderEffectBlur() &&
                    effectCache != null
                ) {
                    val cornerPx = when (shape) {
                        is SquircleShape -> with(density) { shape.topStart.toPx() }
                        else -> min(size.width, size.height) * 0.5f
                    }
                    val effectiveRootOffset = rootOffsetOverride ?: myRootOffset
                    val dx = effectiveRootOffset.x - backdropState.sourceRootOffset.x
                    val dy = effectiveRootOffset.y - backdropState.sourceRootOffset.y

                    val mainDivisor = if (isOverlayMenuOrDialog) 2 else 1
                    val mainInvD = 1f / mainDivisor.toFloat()
                    val mainEffect = effectCache.obtainMain(
                        size = Size(size.width * mainInvD, size.height * mainInvD),
                        cornerRadiusPx = cornerPx * mainInvD,
                        blurPx = adjustedDownscaledBlurPx(blurPx, mainDivisor),
                        refractionHeightPx = refractionHPx * mainInvD,
                        refractionAmountPx = refractionAPx * mainInvD,
                        dispersionPx = dispersionPx * mainInvD,
                        saturation = saturation,
                        brightness = brightness,
                        contrast = contrast,
                    )
                    if (localBackdropLayer.renderEffect !== mainEffect.compose) {
                        localBackdropLayer.renderEffect = mainEffect.compose
                    }
                    localBackdropLayer.alpha = 1f
                    if (mainDivisor > 1) {
                        val mainLayerSize = quantizeLayerSize(
                            size.width * mainInvD,
                            size.height * mainInvD,
                            stepPx = 16,
                        )
                        localBackdropLayer.record(size = mainLayerSize) {
                            scale(scaleX = mainInvD, scaleY = mainInvD, pivot = Offset.Zero) {
                                translate(left = -dx, top = -dy) {
                                    drawLayer(backdropState.layer)
                                }
                            }
                        }
                        scale(scaleX = mainDivisor.toFloat(), scaleY = mainDivisor.toFloat(), pivot = Offset.Zero) {
                            drawLayer(localBackdropLayer)
                        }
                    } else {
                        localBackdropLayer.record {
                            translate(left = -dx, top = -dy) {
                                drawLayer(backdropState.layer)
                            }
                        }
                        drawLayer(localBackdropLayer)
                    }

                    if (hazeShare > 0.01f && hazeBlurPx >= 1f) {
                        val hazeDivisor = computeCaptureDivisor(hazeBlurPx)
                        val hazeInvD = 1f / hazeDivisor.toFloat()
                        val hazeEffect = effectCache.obtainHaze(
                            blurPx = adjustedDownscaledBlurPx(hazeBlurPx, hazeDivisor),
                            saturation = saturation,
                        )
                        if (hazeBackdropLayer.renderEffect !== hazeEffect.compose) {
                            hazeBackdropLayer.renderEffect = hazeEffect.compose
                        }
                        hazeBackdropLayer.alpha = hazeShare
                        val hazeLayerSize = quantizeLayerSize(
                            size.width * hazeInvD,
                            size.height * hazeInvD,
                            stepPx = (32 / hazeDivisor).coerceAtLeast(8),
                        )
                        hazeBackdropLayer.record(size = hazeLayerSize) {
                            scale(scaleX = hazeInvD, scaleY = hazeInvD, pivot = Offset.Zero) {
                                translate(left = -dx, top = -dy) {
                                    drawLayer(backdropState.layer)
                                }
                            }
                        }
                        scale(scaleX = hazeDivisor.toFloat(), scaleY = hazeDivisor.toFloat(), pivot = Offset.Zero) {
                            drawLayer(hazeBackdropLayer)
                        }
                    }
                }

                // 2) FlClash tint fill
                drawRect(color = containerTint)

                // 3) Subtle pointer touch glow (FlClash LiquidGlassGlow: peak 0.06 Dock / 0.14 BarButton, wash 0.7)
                if (touchGlowStrength > 0.001f && touchGlowCenter != null && touchGlowReachPx > 1f) {
                    val washAlpha = touchGlowStrength * (if (isDock) 0.7f else 0.45f)
                    drawRect(color = Color.White.copy(alpha = washAlpha))
                    drawRect(
                        brush = Brush.radialGradient(
                            0.0f to Color.White.copy(alpha = touchGlowStrength * 0.7f),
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
                        scratch = scratch.rimScratch,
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
                        scratch = scratch.rimScratch,
                    )
                    else -> drawFlClashBarRim(
                        outlinePath = outlinePath,
                        isDark = scheme.isDark,
                        isTinted = isTinted,
                        intensity = rimIntensity,
                        density = density,
                        scratch = scratch.rimScratch,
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
    val canSampleLive = canSampleLiveLensBackdrop(hasBackdrop = backdropState != null)

    var myRootOffset by remember { mutableStateOf(Offset.Zero) }
    val lensLayer = rememberGraphicsLayer()
    val scratch = remember { LensGlassScratch() }
    val effectCache = remember {
        if (supportsRenderEffectBlur()) BackdropEffectCache() else null
    }

    val shadowStrength = if (scheme.isDark) 3.0f else 1.0f
    val shadowAlpha = 0.055f * shadowStrength * amount
    val shadowBlurPx = with(density) { 5.dp.toPx() }
    val shadowOffsetYPx = with(density) { 8.dp.toPx() }
    val lensBlurPx = with(density) { 5.5.dp.toPx() }
    val bevelPx = with(density) { 5.5.dp.toPx() }
    val refractionPx = with(density) { (-4.3f * amount).dp.toPx() }
    val dispersionPx = with(density) { (6.2f * amount).dp.toPx() }
    val brightness = 1f + (if (scheme.isDark) 0.30f else 0f) * amount

    Box(
        modifier = modifier
            .onGloballyPositioned { coords ->
                myRootOffset = coords.positionInRoot()
            }
            .drawWithContent {
                val pad = shadowBlurPx * 3f + shadowOffsetYPx + lensRect.height
                scratch.prepare(
                    rect = lensRect,
                    pad = pad,
                    blurPx = shadowBlurPx,
                    shadowArgb = Color.Black.copy(alpha = shadowAlpha.coerceIn(0f, 0.55f)).toArgb(),
                )
                val outlinePath = scratch.outlinePath

                // 1) Cast drop shadow strictly OUTSIDE the lens so transparent glass stays crystal clear.
                clipPath(scratch.outsidePath) {
                    drawIntoCanvas { canvas ->
                        canvas.nativeCanvas.save()
                        canvas.nativeCanvas.translate(0f, shadowOffsetYPx)
                        canvas.nativeCanvas.drawPath(outlinePath.asAndroidPath(), scratch.shadowPaint)
                        canvas.nativeCanvas.restore()
                    }
                }

                // 2) Clean translucent droplet interior:
                //    API 33+ samples a blurred backdrop with outward AGSL rim refraction;
                //    API 26-32 keeps the frosted dock clean beneath an optical brightening veil.
                clipPath(outlinePath) {
                    if (canSampleLive &&
                        backdropState != null &&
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
                        if (lensLayer.renderEffect !== effect.compose) {
                            lensLayer.renderEffect = effect.compose
                        }
                        lensLayer.alpha = 0.56f * amount
                        lensLayer.record(size = quantizeLayerSize(lensRect.width, lensRect.height, stepPx = 32)) {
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
