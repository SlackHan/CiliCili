package com.lanhan.cilicili.ui.prism

import android.graphics.RenderEffect as AndroidRenderEffect
import android.graphics.Shader
import android.os.Build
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
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.lanhan.cilicili.ui.theme.PrismTheme
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Same-window floating Prism dropdown menu ported faithfully from FlClash `prism_ui/lib/popup.dart`:
 * - Places `overAnchor` (`anchor.top - 8.dp`) so the menu grows directly out of and replaces its control.
 * - Hides the real anchor for the entire open/return lifecycle and carries a pristine [GraphicsLayer]
 *   snapshot of the full button (background, icon, and label) inside the morphing droplet.
 * - Drives both platter and droplet from one synchronized spring (`OverlaySprings.PopupOpen`),
 *   scales content uniformly with root-space squircle clipping, handles mid-flight interruptions via
 *   [PopupClosingSnapshot], and refracts with a dual-pill `smoothMin` AGSL shader.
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
    var rootSize by remember { mutableStateOf(IntSize.Zero) }
    var closingSnapshot by remember { mutableStateOf<PopupClosingSnapshot?>(null) }

    val openSpring = remember { ContinuousSpring(0f, restTolerance = 1e-3) }
    val cornerSpring = remember { ContinuousSpring(1f, restTolerance = 1e-3) }
    val returnSpring = remember { ContinuousSpring(0f, restTolerance = 1e-3) }
    var elapsedSec by remember { mutableFloatStateOf(0f) }
    var frameTick by remember { mutableLongStateOf(0L) }
    var cornerStarted by remember { mutableStateOf(false) }

    val statusTopPx = WindowInsets.statusBars.getTop(density).toFloat()
    val navBottomPx = WindowInsets.navigationBars.getBottom(density).toFloat()
    val config = LocalConfiguration.current
    val fallbackWidthPx = with(density) { config.screenWidthDp.dp.toPx() }
    val fallbackHeightPx = with(density) { config.screenHeightDp.dp.toPx() }
    val rimDepthPx = with(density) { PrismPopupMotion.RimDepthDp.dp.toPx() }

    fun releaseAnchor() {
        val target = currentAnchor
        if (target != null) {
            target.freezeSnapshot = false
            target.sourceAlpha = 1f
        }
    }

    fun hideAnchorIfReady() {
        val target = currentAnchor ?: return
        if (
            PrismPopupMotion.shouldHideDropdownAnchor(
                measuredCardSize = measuredCardSize,
                hasSnapshot = target.hasSnapshot,
                hasAnchorIcon = anchorIcon != null,
            )
        ) {
            target.freezeSnapshot = true
            target.sourceAlpha = 0f
        }
    }

    fun currentPlacementRects(): Pair<Rect?, Rect> {
        val aRect = (currentAnchor ?: fallbackAnchor).boundsInRoot
        val rSize = Size(
            width = if (rootSize.width > 0) rootSize.width.toFloat() else fallbackWidthPx,
            height = if (rootSize.height > 0) rootSize.height.toFloat() else fallbackHeightPx,
        )
        val cSize = Size(
            width = measuredCardSize.width.toFloat().coerceAtLeast(1f),
            height = measuredCardSize.height.toFloat().coerceAtLeast(1f),
        )
        val topLeft = PrismPopupMotion.resolvePopupTopLeft(
            anchorRect = aRect,
            cardSize = cSize,
            rootSize = rSize,
            statusTopPx = statusTopPx,
            navBottomPx = navBottomPx,
            alignEnd = alignEnd,
            placement = PopupPlacement.OverAnchor,
            density = density,
        )
        return aRect to Rect(topLeft, cSize)
    }

    DisposableEffect(anchor) {
        onDispose {
            anchor?.freezeSnapshot = false
            anchor?.sourceAlpha = 1f
        }
    }

    // Drive open/close directly inside one coroutine per transition (zero extra wakeSignal hop).
    LaunchedEffect(expanded) {
        if (expanded) {
            if (isClosing && isMounted) {
                // Seamless mid-close reopen from the current return fraction.
                val resumeP = (1f - returnSpring.value).coerceIn(0.05f, 0.90f)
                isClosing = false
                closingSnapshot = null
                elapsedSec = resumeP * 0.14f
                cornerStarted = elapsedSec >= PrismPopupMotion.CornersDelay
                openSpring.jumpTo(resumeP)
                openSpring.springTo(1f, OverlaySprings.PopupOpen)
                cornerSpring.jumpTo((1f - resumeP).coerceIn(0f, 1f))
                if (cornerStarted) {
                    cornerSpring.springTo(0f, OverlaySprings.PopupCorners)
                }
            } else {
                isClosing = false
                closingSnapshot = null
                elapsedSec = 0f
                cornerStarted = false
                openSpring.jumpTo(0f)
                cornerSpring.jumpTo(1f)
                returnSpring.jumpTo(0f)
                openSpring.springTo(1f, OverlaySprings.PopupOpen)
            }
            isMounted = true
            // Keep the real anchor visible until measuredCardSize != Zero and the overlay
            // takes over on the same frame — eliminates any blank gap during measure / shader warm-up.
            if (measuredCardSize != IntSize.Zero) {
                hideAnchorIfReady()
            }

            var lastNs = 0L
            while (openSpring.isActive || cornerSpring.isActive) {
                withFrameNanos { ns ->
                    if (measuredCardSize == IntSize.Zero) {
                        lastNs = 0L
                        return@withFrameNanos
                    }
                    hideAnchorIfReady()
                    val dt = frameDeltaSec(lastNs, ns)
                    lastNs = ns
                    elapsedSec += dt.toFloat()
                    if (!cornerStarted && elapsedSec >= PrismPopupMotion.CornersDelay) {
                        cornerStarted = true
                        cornerSpring.springTo(0f, OverlaySprings.PopupCorners)
                    }
                    openSpring.advance(dt)
                    cornerSpring.advance(dt)
                    frameTick++
                }
            }
            frameTick++
        } else if (isMounted && !isClosing) {
            val (aRect, cRect) = currentPlacementRects()
            val openSnap = PrismPopupMotion.computeOpeningFrame(
                elapsedSec = elapsedSec,
                openProgress = openSpring.value,
                cornerProgress = cornerSpring.value,
                anchorRect = aRect,
                cardRect = cRect,
                density = density,
                placement = PopupPlacement.OverAnchor,
            )
            closingSnapshot = PopupClosingSnapshot(
                platter = openSnap.platterRect,
                radiusPx = openSnap.platterRadiusPx,
                droplet = openSnap.dropletRect,
                progress = openSpring.value.coerceIn(0f, 1f),
                openTimeSec = elapsedSec,
            )
            isClosing = true
            elapsedSec = 0f
            returnSpring.jumpTo(0f)
            returnSpring.springTo(1f, OverlaySprings.PopupDroplet)
            hideAnchorIfReady()

            var lastNs = 0L
            while (isClosing && elapsedSec * 1000f < OverlaySprings.PopupDropletDismissMs) {
                withFrameNanos { ns ->
                    val dt = frameDeltaSec(lastNs, ns)
                    lastNs = ns
                    elapsedSec += dt.toFloat()
                    returnSpring.advance(dt)
                    frameTick++
                }
            }
            releaseAnchor()
            isClosing = false
            isMounted = false
            closingSnapshot = null
            measuredCardSize = IntSize.Zero
            host?.remove(overlayId)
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

            val (anchorRect, cardRect) = currentPlacementRects()
            val placedTopLeft = cardRect.topLeft
            val cardW = cardRect.width
            val cardH = cardRect.height
            val cardCenter = cardRect.center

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
                            if (
                                PrismPopupMotion.shouldDismissDropdownOnOutsideTap(
                                    isClosing = currentIsClosing,
                                    measuredCardSize = currentCardSize,
                                    cardRect = currentCardRect,
                                    tapPosition = down.position,
                                )
                            ) {
                                down.consume()
                                currentOnDismiss()
                            }
                        }
                    },
            ) {
                @Suppress("UNUSED_VARIABLE")
                val frame = frameTick

                val geom = if (!isClosing) {
                    PrismPopupMotion.computeOpeningFrame(
                        elapsedSec = elapsedSec,
                        openProgress = openSpring.value,
                        cornerProgress = cornerSpring.value,
                        anchorRect = anchorRect,
                        cardRect = cardRect,
                        density = density,
                        placement = PopupPlacement.OverAnchor,
                    )
                } else {
                    val snap = closingSnapshot ?: PopupClosingSnapshot(
                        platter = cardRect,
                        radiusPx = with(density) { PrismPopupMotion.CardRadiusDp.dp.toPx() },
                        droplet = null,
                        progress = 1f,
                        openTimeSec = 0f,
                    )
                    PrismPopupMotion.computeReturnFrame(
                        elapsedSec = elapsedSec,
                        returnProgress = returnSpring.value,
                        start = snap,
                        anchorRect = anchorRect,
                        cardRect = cardRect,
                        density = density,
                    )
                }

                val gooResult = if (measuredCardSize != IntSize.Zero) {
                    PrismGoo.pairResult(
                        a = geom.platterRect,
                        radius = geom.platterRadiusPx,
                        b = geom.dropletRect,
                        blend = geom.gooBlendPx,
                    )
                } else {
                    null
                }
                val rawBounds = if (gooResult != null) gooResult.path.getBounds() else Rect.Zero
                val rimIntensity = if (gooResult != null && gooResult.merged && geom.allowRim) {
                    geom.rimStrengthBase * (gooResult.depth / rimDepthPx).coerceIn(0f, 1f)
                } else {
                    0f
                }

                if (gooResult != null && geom.glassAlpha > 0.005f) {
                    PrismGooGlassCanvas(
                        gooPath = gooResult.path,
                        platterPath = gooResult.platterPath,
                        platterRect = geom.platterRect,
                        dropletRect = if (gooResult.merged) null else geom.dropletRect,
                        blendPx = if (gooResult.merged) 0f else geom.gooBlendPx,
                        glassBounds = rawBounds,
                        cornerRadiusPx = geom.platterRadiusPx,
                        backdropState = overlayBackdrop,
                        glassMix = geom.glassMix,
                        shadowStrength = geom.shadowStrength,
                        rimIntensity = rimIntensity,
                        showRim = gooResult.merged && geom.allowRim,
                        alpha = geom.glassAlpha,
                        modifier = Modifier.fillMaxSize(),
                    )
                }

                // Carry pristine full button snapshot (preferred) or fallback icon inside droplet.
                val dropRect = geom.dropletRect
                val snapAnchor = currentAnchor
                val snapLayer = snapAnchor?.snapshotLayer
                if (measuredCardSize != IntSize.Zero && dropRect != null && geom.glyphAlpha > 0.01f) {
                    val gBlurPx = with(density) { geom.glyphBlurDp.dp.toPx() }
                    if (snapLayer != null && snapAnchor.hasSnapshot && anchorRect != null && !anchorRect.isEmpty) {
                        val aW = anchorRect.width.coerceAtLeast(1f)
                        val aH = anchorRect.height.coerceAtLeast(1f)
                        val aWDp = with(density) { aW.toDp() }
                        val aHDp = with(density) { aH.toDp() }
                        Box(
                            modifier = Modifier
                                .offset {
                                    IntOffset(
                                        (dropRect.center.x - aW * 0.5f).roundToInt(),
                                        (dropRect.center.y - aH * 0.5f).roundToInt(),
                                    )
                                }
                                .size(width = aWDp, height = aHDp)
                                .graphicsLayer {
                                    scaleX = dropRect.width / aW
                                    scaleY = dropRect.height / aH
                                    alpha = geom.glyphAlpha
                                    transformOrigin = TransformOrigin.Center
                                    renderEffect = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && gBlurPx >= 0.5f) {
                                        AndroidRenderEffect.createBlurEffect(
                                            gBlurPx,
                                            gBlurPx,
                                            Shader.TileMode.DECAL,
                                        ).asComposeRenderEffect()
                                    } else {
                                        null
                                    }
                                }
                                .drawBehind {
                                    drawLayer(snapLayer)
                                },
                        )
                    } else if (anchorIcon != null) {
                        val iconDp = with(density) { (min(dropRect.width, dropRect.height) * 0.52f).toDp() }
                            .coerceIn(14.dp, 20.dp)
                        val iconPx = with(density) { iconDp.toPx() }
                        Icon(
                            imageVector = anchorIcon,
                            contentDescription = null,
                            tint = scheme.onSurface.copy(alpha = geom.glyphAlpha),
                            modifier = Modifier
                                .offset {
                                    IntOffset(
                                        (dropRect.center.x - iconPx * 0.5f).roundToInt(),
                                        (dropRect.center.y - iconPx * 0.5f).roundToInt(),
                                    )
                                }
                                .size(iconDp)
                                .graphicsLayer {
                                    renderEffect = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && gBlurPx >= 0.5f) {
                                        AndroidRenderEffect.createBlurEffect(
                                            gBlurPx,
                                            gBlurPx,
                                            Shader.TileMode.DECAL,
                                        ).asComposeRenderEffect()
                                    } else {
                                        null
                                    }
                                },
                        )
                    }
                }

                // Screen-space platter clip + uniform content scaling (zero text squish or double-scaled corners).
                val cBlurPx = with(density) { geom.contentBlurDp.dp.toPx() }
                val clipPlatterPath: Path? = gooResult?.platterPath
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .drawWithContent {
                            if (clipPlatterPath != null && measuredCardSize != IntSize.Zero) {
                                clipPath(clipPlatterPath) {
                                    this@drawWithContent.drawContent()
                                }
                            } else {
                                drawContent()
                            }
                        },
                ) {
                    Column(
                        modifier = modifier
                            .offset {
                                IntOffset(placedTopLeft.x.roundToInt(), placedTopLeft.y.roundToInt())
                            }
                            .onSizeChanged { measuredCardSize = it }
                            .widthIn(min = 148.dp, max = 264.dp)
                            .width(IntrinsicSize.Max)
                            .graphicsLayer {
                                translationX = geom.platterRect.center.x - cardCenter.x
                                translationY = geom.platterRect.center.y - cardCenter.y
                                scaleX = geom.contentScale
                                scaleY = geom.contentScale
                                alpha = if (measuredCardSize == IntSize.Zero) 0f else geom.contentAlpha
                                transformOrigin = TransformOrigin.Center
                                renderEffect = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && cBlurPx >= 0.5f) {
                                    AndroidRenderEffect.createBlurEffect(
                                        cBlurPx,
                                        cBlurPx,
                                        Shader.TileMode.DECAL,
                                    ).asComposeRenderEffect()
                                } else {
                                    null
                                }
                            }
                            .padding(vertical = 6.dp, horizontal = 6.dp)
                            .then(
                                if (isClosing) {
                                    Modifier.pointerInput(isClosing) {
                                        awaitEachGesture {
                                            val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                                            down.consume()
                                            do {
                                                val event = awaitPointerEvent(PointerEventPass.Initial)
                                                event.changes.forEach { it.consume() }
                                            } while (event.changes.any { it.pressed })
                                        }
                                    }
                                } else {
                                    Modifier
                                },
                            ),
                        content = content,
                    )
                }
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
