package com.lanhan.cilicili.ui.prism

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.lanhan.cilicili.ui.theme.PrismTheme
import kotlin.math.abs
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Same-window floating Prism dropdown menu ported directly from FlClash `prism_ui/lib/popup.dart`:
 * - Renders inside [LocalPrismOverlayHost] (same Window as `NavHost` + `Dock`) so live Android 13+
 *   AGSL refraction, Gaussian blur, and contrast softening apply seamlessly over real content.
 * - Opens on `OverlaySprings.PopupOpen` (`k=400, ζ=0.754`, ~2.8% overshoot) + delayed corner
 *   relaxation (`k=324, ζ=0.75`, capsule -> `20.dp` card) and subtle vertical `riseAndFall` dip.
 * - Closes bidirectionally via `OverlaySprings.PopupDroplet` (`k=165, ζ=0.80`), fading rows
 *   quickly while shrinking and gliding the frosted droplet right back into its trigger anchor.
 */
@Composable
fun PrismDropdownMenu(
    expanded: Boolean,
    onDismissRequest: () -> Unit,
    modifier: Modifier = Modifier,
    anchor: PrismPopupAnchorState? = null,
    alignEnd: Boolean = true,
    anchorIcon: ImageVector? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    val host = LocalPrismOverlayHost.current
    val overlayId = remember { Any() }
    val density = LocalDensity.current
    val currentOnDismiss by rememberUpdatedState(onDismissRequest)
    val currentContent by rememberUpdatedState(content)
    val currentAnchor by rememberUpdatedState(anchor)

    val fallbackAnchor = remember { PrismPopupAnchorState() }
    if (anchor == null) {
        Spacer(
            modifier = Modifier
                .size(0.dp)
                .onGloballyPositioned { coords ->
                    if (coords.isAttached) {
                        val parent = coords.parentLayoutCoordinates
                        fallbackAnchor.boundsInRoot = parent?.boundsInRoot() ?: coords.boundsInRoot()
                    }
                },
        )
    }

    var isMounted by remember { mutableStateOf(expanded) }
    var isClosing by remember { mutableStateOf(false) }
    var measuredCardSize by remember { mutableStateOf(IntSize.Zero) }
    var returnStartScale by remember { mutableFloatStateOf(1f) }
    val openSpring = remember { ContinuousSpring(0f, restTolerance = 1e-3) }
    val cornerSpring = remember { ContinuousSpring(1f, restTolerance = 1e-3) }
    val returnSpring = remember { ContinuousSpring(0f, restTolerance = 1e-3) }
    var elapsedSec by remember { mutableFloatStateOf(0f) }
    var wakeSignal by remember { mutableIntStateOf(0) }
    var frameTick by remember { mutableLongStateOf(0L) }
    var isLoopRunning by remember { mutableStateOf(false) }
    var cornerStarted by remember { mutableStateOf(false) }

    androidx.compose.runtime.DisposableEffect(anchor) {
        onDispose {
            anchor?.sourceAlpha = 1f
        }
    }

    fun wake() {
        if (!isLoopRunning) wakeSignal++
    }

    LaunchedEffect(expanded) {
        if (expanded) {
            isClosing = false
            returnStartScale = 1f
            elapsedSec = 0f
            cornerStarted = false
            openSpring.jumpTo(0f)
            cornerSpring.jumpTo(1f)
            returnSpring.jumpTo(0f)
            openSpring.springTo(1f, OverlaySprings.PopupOpen)
            isMounted = true
            wake()
        } else if (isMounted && !isClosing) {
            isClosing = true
            returnStartScale = openSpring.value.coerceIn(0.20f, 1.04f)
            elapsedSec = 0f
            returnSpring.jumpTo(0f)
            returnSpring.springTo(1f, OverlaySprings.PopupDroplet)
            wake()
        }
    }

    LaunchedEffect(wakeSignal) {
        if (!openSpring.isActive && !cornerSpring.isActive && !returnSpring.isActive && !(isClosing && isMounted)) {
            return@LaunchedEffect
        }
        isLoopRunning = true
        try {
            var lastNs = 0L
            while (openSpring.isActive || cornerSpring.isActive || returnSpring.isActive || isClosing) {
                withFrameNanos { ns ->
                    if (!isClosing && measuredCardSize == IntSize.Zero) {
                        lastNs = 0L
                        return@withFrameNanos
                    }
                    val dt = if (lastNs == 0L) {
                        1.0 / 60.0
                    } else {
                        ((ns - lastNs) / 1_000_000_000.0).coerceIn(0.0, 1.0 / 30.0)
                    }
                    lastNs = ns
                    elapsedSec += dt.toFloat()
                    if (!isClosing && !cornerStarted && elapsedSec >= 0.07f) {
                        cornerStarted = true
                        cornerSpring.springTo(0f, OverlaySprings.PopupCorners)
                    }
                    if (!isClosing) {
                        openSpring.advance(dt)
                        cornerSpring.advance(dt)
                        if (anchorIcon != null) {
                            val pullU = ((elapsedSec - 0.025f) / 0.175f).coerceIn(0f, 1f)
                            val pullEase = pullU * pullU * (3f - 2f * pullU)
                            currentAnchor?.sourceAlpha = ((pullEase - 0.30f) / 0.50f).coerceIn(0f, 1f)
                        }
                    } else {
                        returnSpring.advance(dt)
                        if (anchorIcon != null) {
                            val fadeU = ((elapsedSec / 0.5f - 0.68f) / 0.32f).coerceIn(0f, 1f)
                            currentAnchor?.sourceAlpha = fadeU * fadeU * (3f - 2f * fadeU)
                        }
                    }
                    frameTick++
                }
                if (isClosing && elapsedSec * 1000f >= OverlaySprings.PopupDropletDismissMs) {
                    currentAnchor?.sourceAlpha = 1f
                    isMounted = false
                    host?.remove(overlayId)
                    measuredCardSize = IntSize.Zero
                    break
                }
            }
        } finally {
            isLoopRunning = false
            if (!isMounted) {
                currentAnchor?.sourceAlpha = 1f
                measuredCardSize = IntSize.Zero
            }
        }
    }

    if (isMounted && host != null) {
        RegisterPrismOverlay(
            id = overlayId,
            layer = PrismOverlayLayer.Menu,
            onBack = { currentOnDismiss() },
        ) {
            if (!isMounted) return@RegisterPrismOverlay
            val scheme = PrismTheme.colors
            val overlayBackdrop = LocalOverlayGlassBackdrop.current
            val screenMarginPx = with(density) { 16.dp.toPx() }
            // Exact FlClash `_anchorOverlap = 8.0` so the droplet flows directly out of its control.
            val anchorOverlapPx = with(density) { 8.dp.toPx() }
            val blendMaxPx = with(density) { 28.dp.toPx() }
            val cardRadiusPx = with(density) { 20.dp.toPx() }
            val statusTopPx = WindowInsets.statusBars.getTop(density).toFloat()
            val navBottomPx = WindowInsets.navigationBars.getBottom(density).toFloat()
            val config = LocalConfiguration.current
            val fallbackWidthPx = with(density) { config.screenWidthDp.dp.toPx() }
            val fallbackHeightPx = with(density) { config.screenHeightDp.dp.toPx() }

            var rootSize by remember { mutableStateOf(IntSize.Zero) }

            val anchorRect = (currentAnchor ?: fallbackAnchor).boundsInRoot
            val rootW = if (rootSize.width > 0) rootSize.width.toFloat() else fallbackWidthPx
            val rootH = if (rootSize.height > 0) rootSize.height.toFloat() else fallbackHeightPx
            val cardW = measuredCardSize.width.toFloat().coerceAtLeast(1f)
            val cardH = measuredCardSize.height.toFloat().coerceAtLeast(1f)

            val placedTopLeft = if (anchorRect != null && measuredCardSize != IntSize.Zero) {
                val rawX = if (alignEnd) anchorRect.right - cardW else anchorRect.left
                val x = rawX.coerceIn(screenMarginPx, (rootW - cardW - screenMarginPx).coerceAtLeast(screenMarginPx))
                val belowY = anchorRect.bottom - anchorOverlapPx
                val aboveY = anchorRect.top - cardH + anchorOverlapPx
                val maxBottom = rootH - navBottomPx - screenMarginPx
                val minTop = statusTopPx + screenMarginPx
                val y = when {
                    belowY + cardH <= maxBottom -> belowY
                    aboveY >= minTop -> aboveY
                    else -> (maxBottom - cardH).coerceAtLeast(minTop)
                }
                Offset(x, y)
            } else {
                Offset(
                    x = (rootW - cardW - screenMarginPx).coerceAtLeast(screenMarginPx),
                    y = statusTopPx + with(density) { 64.dp.toPx() },
                )
            }

            val cardRect = Rect(placedTopLeft, Size(cardW, cardH))
            val cardCenter = cardRect.center
            val anchorCenter = anchorRect?.center ?: Offset(cardCenter.x, placedTopLeft.y + 8f)
            val aW = anchorRect?.width ?: with(density) { 38.dp.toPx() }
            val aH = anchorRect?.height ?: with(density) { 38.dp.toPx() }
            val aMin = min(aW, aH)
            val beyondW = maxOf(0f, aW - aH)
            val beyondH = maxOf(0f, aH - aW)

            val currentCardRect by rememberUpdatedState(cardRect)
            val currentCardSize by rememberUpdatedState(measuredCardSize)
            val currentIsClosing by rememberUpdatedState(isClosing)

            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .onSizeChanged { rootSize = it }
                    .pointerInput(Unit) {
                        awaitEachGesture {
                            val down = awaitFirstDown(requireUnconsumed = false)
                            if (!currentIsClosing && currentCardSize != IntSize.Zero && !currentCardRect.contains(down.position)) {
                                down.consume()
                                currentOnDismiss()
                            }
                        }
                    },
            ) {
                @Suppress("UNUSED_VARIABLE")
                val frame = frameTick

                val platterRect: Rect
                val platterRadiusPx: Float
                val dropletRect: Rect?
                val gooBlendPx: Float
                val contentAlpha: Float
                val contentBlurDp: Float
                val glyphAlpha: Float
                val glyphBlurDp: Float
                val rimFactor: Float
                val glassAlpha: Float

                if (!isClosing) {
                    // Exact FlClash `p_popup.dart` `_openingOf` math.
                    val p = openSpring.value
                    val settled = p.coerceIn(0f, 1f)
                    val startScale = (0.41f * aMin / cardW).coerceIn(0.08f, 0.8f)
                    val scale = startScale + (1f - startScale) * p
                    val curH = cardW + (cardH - cardW) * p
                    val toCardY = cardCenter.y - anchorCenter.y
                    val distY = abs(toCardY)
                    val signY = if (toCardY >= 0f) 1f else -1f
                    // Halved dip when paired with a droplet so the goo neck stays continuous.
                    val dipMag = (min(1f, distY / with(density) { 30.dp.toPx() }) * with(density) { 23.dp.toPx() } +
                        0.124f * distY) * 0.5f
                    val dip = signY * dipMag * riseAndFall(elapsedSec, 0.098f, 3.3f)
                    val beyondKeep = (1f - p).coerceIn(0f, 1f)
                    val cx = anchorCenter.x + (cardCenter.x - anchorCenter.x) * p
                    val cy = anchorCenter.y + (cardCenter.y - anchorCenter.y) * p + dip
                    val pw = maxOf(1f, cardW * scale + beyondW * beyondKeep)
                    val ph = maxOf(1f, curH * scale + beyondH * beyondKeep)
                    platterRect = Rect(cx - pw * 0.5f, cy - ph * 0.5f, cx + pw * 0.5f, cy + ph * 0.5f)

                    val corners = cardRadiusPx + cardW * 0.48f * cornerSpring.value
                    platterRadiusPx = maxOf(1f, min(curH * 0.5f, corners) * scale)

                    val pullU = ((elapsedSec - 0.025f) / 0.175f).coerceIn(0f, 1f)
                    val pullEase = pullU * pullU * (3f - 2f * pullU)

                    if (anchorRect != null) {
                        val dropScale = 1f + (0.25f - 1f) * pullEase
                        val dw = maxOf(1f, aW * dropScale)
                        val dh = maxOf(1f, aH * dropScale)
                        val padIn = maxOf(aW, aH) * 0.25f * 0.5f + blendMaxPx + with(density) { 8.dp.toPx() }
                        val sunkX = anchorCenter.x + (cardCenter.x - anchorCenter.x) * 0.25f
                        val sunkY = anchorCenter.y + (cardCenter.y - anchorCenter.y) * 0.25f
                        val innerL = cardRect.left + padIn
                        val innerR = cardRect.right - padIn
                        val innerT = cardRect.top + padIn
                        val innerB = cardRect.bottom - padIn
                        val tx = if (innerL <= innerR) sunkX.coerceIn(innerL, innerR) else cardCenter.x
                        val ty = if (innerT <= innerB) sunkY.coerceIn(innerT, innerB) else cardCenter.y
                        val dcx = anchorCenter.x + (tx - anchorCenter.x) * pullEase
                        val dcy = anchorCenter.y + (ty - anchorCenter.y) * pullEase
                        dropletRect = Rect(dcx - dw * 0.5f, dcy - dh * 0.5f, dcx + dw * 0.5f, dcy + dh * 0.5f)
                    } else {
                        dropletRect = null
                    }
                    gooBlendPx = blendMaxPx
                    contentAlpha = settled
                    val blurBump = 1.9f * riseAndFall(elapsedSec, 0.069f, 2.1f)
                    contentBlurDp = kotlin.math.sqrt((4f * (1f - settled)).let { it * it } + blurBump * blurBump)
                    val under = (pullEase / 0.60f).coerceIn(0f, 1f)
                    glyphAlpha = (1f - under).coerceIn(0f, 1f)
                    glyphBlurDp = 4f * under
                    rimFactor = (0.35f + 0.65f * settled).coerceIn(0f, 1f)
                    glassAlpha = 1f
                } else {
                    // Exact FlClash `p_popup.dart` `_paintReturn` math.
                    val t = elapsedSec
                    val ringing = 1f - ((t - 0.4f) / 0.1f).coerceIn(0f, 1f).let { it * it }
                    val progress = 1f + (returnSpring.value - 1f) * ringing
                    val remaining = (1f - progress).coerceIn(0f, 1f)
                    val toCardY = cardCenter.y - anchorCenter.y
                    val away = if (toCardY >= 0f) 1f else -1f
                    val dip = min(0.21f * abs(toCardY), with(density) { 22.dp.toPx() }) *
                        riseAndFall(t, 0.072f, 2.4f)
                    val lift = min(0.25f * abs(toCardY), with(density) { 19.dp.toPx() }) *
                        riseAndFall(t, 0.176f, 4.9f)
                    val targetScale = (0.41f * aMin / maxOf(cardW, cardH)).coerceIn(0.08f, 0.8f)
                    val scale = returnStartScale + (targetScale - returnStartScale) * progress
                    val beyondKeep = progress.coerceIn(0f, 1f)
                    val cx = cardCenter.x + (anchorCenter.x - cardCenter.x) * progress
                    val cy = cardCenter.y + (anchorCenter.y - cardCenter.y) * progress + away * dip * ringing
                    val pw = maxOf(1f, cardW * scale + beyondW * beyondKeep)
                    val ph = maxOf(1f, (cardH + (cardW - cardH) * progress) * scale + beyondH * beyondKeep)
                    platterRect = Rect(cx - pw * 0.5f, cy - ph * 0.5f, cx + pw * 0.5f, cy + ph * 0.5f)
                    platterRadiusPx = maxOf(1f, (cardRadiusPx + (cardW * 0.5f - cardRadiusPx) * progress) * scale)

                    if (anchorRect != null) {
                        val fromDx = anchorCenter.x + (cardCenter.x - anchorCenter.x) * 0.25f
                        val fromDy = anchorCenter.y + (cardCenter.y - anchorCenter.y) * 0.25f
                        val fromW = aW * 0.25f
                        val fromH = aH * 0.25f
                        val dw = maxOf(1f, fromW + (aW - fromW) * progress)
                        val dh = maxOf(1f, fromH + (aH - fromH) * progress)
                        val dcx = fromDx + (anchorCenter.x - fromDx) * progress
                        val dcy = fromDy + (anchorCenter.y - fromDy) * progress - away * lift * ringing
                        dropletRect = Rect(dcx - dw * 0.5f, dcy - dh * 0.5f, dcx + dw * 0.5f, dcy + dh * 0.5f)
                    } else {
                        dropletRect = null
                    }
                    val u = ((t / 0.5f - 0.6f) / 0.3f).coerceIn(0f, 1f)
                    val absorbed = u * u * (3f - 2f * u)
                    gooBlendPx = blendMaxPx * min(1f, t / 0.05f) * (1f - absorbed)
                    val outFrac = (t / 0.10f).coerceIn(0f, 1f)
                    val reveal = 1f - (1f - (1f - outFrac) * (1f - outFrac))
                    contentAlpha = reveal
                    contentBlurDp = 8f * (1f - reveal)
                    val glyphFrac = (t / 0.42f).coerceIn(0f, 1f)
                    val glyphEase = glyphFrac * glyphFrac * (3f - 2f * glyphFrac)
                    val fadeU = ((t / 0.5f - 0.68f) / 0.32f).coerceIn(0f, 1f)
                    val fadeEase = fadeU * fadeU * (3f - 2f * fadeU)
                    glyphAlpha = (0.2f + 0.8f * glyphEase) * if (anchorIcon != null) (1f - fadeEase * 0.85f) else 1f
                    glyphBlurDp = 0f

                    // Fade out smoothly during the final absorb window so the droplet hands back
                    // seamlessly to the real trigger button with zero 1-frame pop.
                    rimFactor = remaining * (1f - absorbed)
                    glassAlpha = if (anchorRect == null) remaining else (1f - fadeEase)
                }

                val gooPath = if (measuredCardSize != IntSize.Zero) {
                    if (dropletRect != null) {
                        PrismGoo.pairOutline(
                            a = platterRect,
                            radius = platterRadiusPx,
                            b = dropletRect,
                            blend = gooBlendPx,
                            turns = 64,
                            tolerance = 0.25f,
                        )
                    } else {
                        Path().apply {
                            addRoundRect(RoundRect(platterRect, CornerRadius(platterRadiusPx)))
                        }
                    }
                } else {
                    Path()
                }
                val rawBounds = if (measuredCardSize != IntSize.Zero) gooPath.getBounds() else Rect.Zero

                if (measuredCardSize != IntSize.Zero && glassAlpha > 0.005f) {
                    PrismGooGlassCanvas(
                        gooPath = gooPath,
                        glassBounds = rawBounds,
                        cornerRadiusPx = platterRadiusPx,
                        backdropState = overlayBackdrop,
                        rimIntensity = rimFactor,
                        alpha = glassAlpha,
                        modifier = Modifier.fillMaxSize(),
                    )
                }

                // Trigger button glyph carried inside the moving droplet (fades out on open, re-forms on return).
                if (anchorIcon != null && dropletRect != null && glyphAlpha > 0.01f && measuredCardSize != IntSize.Zero) {
                    val iconDp = with(density) { (min(dropletRect.width, dropletRect.height) * 0.52f).toDp() }
                        .coerceIn(14.dp, 20.dp)
                    val gBlurPx = with(density) { glyphBlurDp.dp.toPx() }
                    Icon(
                        imageVector = anchorIcon,
                        contentDescription = null,
                        tint = scheme.onSurface.copy(alpha = glyphAlpha),
                        modifier = Modifier
                            .offset {
                                IntOffset(
                                    (dropletRect.center.x - with(density) { iconDp.toPx() } * 0.5f).roundToInt(),
                                    (dropletRect.center.y - with(density) { iconDp.toPx() } * 0.5f).roundToInt(),
                                )
                            }
                            .size(iconDp)
                            .graphicsLayer {
                                if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.S && gBlurPx >= 0.5f) {
                                    renderEffect = android.graphics.RenderEffect.createBlurEffect(
                                        gBlurPx,
                                        gBlurPx,
                                        android.graphics.Shader.TileMode.DECAL,
                                    ).asComposeRenderEffect()
                                }
                            },
                    )
                }

                val cBlurPx = with(density) { contentBlurDp.dp.toPx() }
                val contentShape = SquircleShape(
                    with(density) { platterRadiusPx.toDp() }.coerceAtLeast(4.dp),
                    cornerSmoothing = 0.62f,
                )
                Column(
                    modifier = modifier
                        .offset {
                            IntOffset(placedTopLeft.x.roundToInt(), placedTopLeft.y.roundToInt())
                        }
                        .onSizeChanged { measuredCardSize = it }
                        .widthIn(min = 148.dp, max = 264.dp)
                        .width(IntrinsicSize.Max)
                        .graphicsLayer {
                            translationX = platterRect.center.x - cardCenter.x
                            translationY = platterRect.center.y - cardCenter.y
                            scaleX = (platterRect.width / cardW).coerceAtLeast(0.10f)
                            scaleY = (platterRect.height / cardH).coerceAtLeast(0.10f)
                            alpha = if (measuredCardSize == IntSize.Zero) 0f else contentAlpha
                            shape = contentShape
                            clip = true
                            transformOrigin = TransformOrigin.Center
                            if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.S && cBlurPx >= 0.5f) {
                                renderEffect = android.graphics.RenderEffect.createBlurEffect(
                                    cBlurPx,
                                    cBlurPx,
                                    android.graphics.Shader.TileMode.DECAL,
                                ).asComposeRenderEffect()
                            }
                        }
                        .padding(vertical = 6.dp, horizontal = 6.dp),
                    content = content,
                )
            }
        }
    }
}

@Composable
fun PrismDropdownItem(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    textColor: Color = PrismTheme.colors.onSurface,
    selected: Boolean = false,
    leadingIcon: ImageVector? = null,
    trailing: (@Composable () -> Unit)? = null,
) {
    val scheme = PrismTheme.colors
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val rowBg by animateColorAsState(
        targetValue = if (pressed) {
            scheme.onSurface.copy(alpha = if (scheme.isDark) 0.11f else 0.07f)
        } else {
            Color.Transparent
        },
        animationSpec = tween(durationMillis = if (pressed) 55 else 150),
        label = "menuRowPress",
    )
    val resolvedInk = if (selected) scheme.primary else textColor

    Row(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 42.dp)
            .clip(SquircleShape(13.dp, cornerSmoothing = 0.6f))
            .background(rowBg)
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                onClick = onClick,
            )
            .padding(horizontal = 12.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        if (leadingIcon != null) {
            Icon(
                imageVector = leadingIcon,
                contentDescription = null,
                tint = if (selected) scheme.primary else textColor.copy(alpha = 0.88f),
                modifier = Modifier.size(18.dp),
            )
        }
        Text(
            text = text,
            style = PrismTypography.calloutMedium.copy(
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
            ),
            color = resolvedInk,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f, fill = false),
        )
        if (trailing != null) {
            Spacer(Modifier.width(20.dp))
            Spacer(Modifier.weight(1f))
            trailing()
        }
    }
}
