package com.lanhan.cilicili.ui.prism

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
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
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.lanhan.cilicili.ui.theme.PrismTheme
import kotlinx.coroutines.launch

/**
 * iOS 27 / FlClash `UIAlertController`-style dialog rendered in the same-window [LocalPrismOverlayHost]:
 * - Samples live [LocalOverlayGlassBackdrop] (blur `16.dp` + contrast softening + `LiquidGlassRim.alert`)
 *   with zero separate-window dim flash or API 31/32 compositor inconsistencies.
 * - Enters on one critically damped spring (`235ms`, `scale: 1.18 → 1.0`, `alpha: 0 → 1`).
 * - Dismisses via fade-only (`185ms`, `scale` held at `1.0`).
 * - Supports elastic jelly press/edge-pull (`4.dp` swell, `3.dp` rubber-band pull) and FlClash
 *   button press fade-to-40% (no bouncy shrink on alert actions).
 */
@Composable
fun PrismAlertDialog(
    onDismissRequest: () -> Unit,
    title: String,
    message: String? = null,
    content: (@Composable ColumnScope.() -> Unit)? = null,
    confirmText: String,
    onConfirm: () -> Unit,
    confirmEnabled: Boolean = true,
    confirmDestructive: Boolean = false,
    dismissText: String = "取消",
    onDismiss: (() -> Unit)? = onDismissRequest,
) {
    val density = LocalDensity.current
    val scope = rememberCoroutineScope()
    val overlayId = remember { Any() }

    val entrySpring = remember { ContinuousSpring(0f, restTolerance = 1e-3) }
    val pressSpring = remember { ContinuousSpring(0f, restTolerance = 1e-3) }
    val pullXSpring = remember { ContinuousSpring(0f, restTolerance = 1e-2) }
    val pullYSpring = remember { ContinuousSpring(0f, restTolerance = 1e-2) }
    val exitAlpha = remember { Animatable(1f) }
    var isDismissing by remember { mutableStateOf(false) }
    var wakeSignal by remember { mutableIntStateOf(0) }
    var frameTick by remember { mutableLongStateOf(0L) }
    var isLoopRunning by remember { mutableStateOf(false) }

    fun wake() {
        if (!isLoopRunning) wakeSignal++
    }

    fun anySpringActive(): Boolean =
        entrySpring.isActive || pressSpring.isActive || pullXSpring.isActive || pullYSpring.isActive

    LaunchedEffect(Unit) {
        entrySpring.jumpTo(0f)
        entrySpring.springTo(1f, OverlaySprings.AlertEntry)
        wake()
    }

    LaunchedEffect(wakeSignal) {
        if (!anySpringActive()) return@LaunchedEffect
        isLoopRunning = true
        try {
            var lastNs = 0L
            while (anySpringActive()) {
                withFrameNanos { ns ->
                    val dt = frameDeltaSec(lastNs, ns)
                    lastNs = ns
                    entrySpring.advance(dt)
                    pressSpring.advance(dt)
                    pullXSpring.advance(dt)
                    pullYSpring.advance(dt)
                    frameTick++
                }
            }
        } finally {
            isLoopRunning = false
            if (anySpringActive()) wake()
        }
    }

    fun dismissSmoothly(afterDismiss: () -> Unit) {
        if (isDismissing) return
        isDismissing = true
        scope.launch {
            exitAlpha.animateTo(
                targetValue = 0f,
                animationSpec = tween(OverlaySprings.AlertDismissMs, easing = PrismMotion.FadeTabEasing),
            )
            afterDismiss()
            // Wait for parent recomposition to dispose this overlay; in the normal dismiss
            // path `scope` cancels during disposal so alpha never flashes back to 1f.
            withFrameNanos {}
            withFrameNanos {}
            isDismissing = false
            exitAlpha.snapTo(1f)
        }
    }

    val swellGrowthPx = with(density) { 4.dp.toPx() }
    val maxPullPx = with(density) { 3.dp.toPx() }
    val currentOnDismissRequest by rememberUpdatedState(onDismissRequest)
    val currentOnConfirm by rememberUpdatedState(onConfirm)
    val currentOnDismiss by rememberUpdatedState(onDismiss)

    RegisterPrismOverlay(
        id = overlayId,
        layer = PrismOverlayLayer.Alert,
        onBack = { dismissSmoothly { currentOnDismissRequest() } },
    ) {
        val scheme = PrismTheme.colors
        val overlayBackdrop = LocalOverlayGlassBackdrop.current
        val scrimColor = scheme.scrim

        Box(
            modifier = Modifier
                .fillMaxSize()
                .imePadding()
                .drawWithContent {
                    @Suppress("UNUSED_VARIABLE")
                    val tick = frameTick
                    val vis = if (isDismissing) exitAlpha.value else entrySpring.value.coerceIn(0f, 1f)
                    drawRect(color = scrimColor.copy(alpha = scrimColor.alpha * vis))
                    drawContent()
                }
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = {
                        if (shouldDismissAlertOnScrimTap(isDismissing)) {
                            dismissSmoothly { currentOnDismissRequest() }
                        }
                    },
                ),
            contentAlignment = Alignment.Center,
        ) {
            var alertRootOffset by remember { mutableStateOf<Offset?>(null) }
            Box(
                modifier = Modifier
                    .padding(horizontal = 24.dp, vertical = 16.dp)
                    .widthIn(max = 348.dp)
                    .fillMaxWidth()
                    .onGloballyPositioned { coords ->
                        if (coords.isAttached) {
                            alertRootOffset = coords.positionInRoot()
                        }
                    },
            ) {
                PrismGlassSurface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                            onClick = {},
                        )
                        .pointerInput(Unit) {
                            awaitEachGesture {
                                val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                                pressSpring.springTo(1f, OverlaySprings.AlertPress)
                                wake()
                                while (true) {
                                    val event = awaitPointerEvent(pass = PointerEventPass.Initial)
                                    val change = event.changes.firstOrNull { it.id == down.id } ?: break
                                    if (!change.pressed) break
                                    val overX = change.position.x - change.position.x.coerceIn(0f, size.width.toFloat())
                                    val overY = change.position.y - change.position.y.coerceIn(0f, size.height.toFloat())
                                    pullXSpring.springTo(
                                        if (overX != 0f) dockRubberBand(overX, maxPullPx) else 0f,
                                        DockSprings.Track,
                                    )
                                    pullYSpring.springTo(
                                        if (overY != 0f) dockRubberBand(overY, maxPullPx) else 0f,
                                        DockSprings.Track,
                                    )
                                    wake()
                                }
                                pressSpring.springTo(0f, OverlaySprings.AlertPress)
                                pullXSpring.springTo(0f, OverlaySprings.AlertPress)
                                pullYSpring.springTo(0f, OverlaySprings.AlertPress)
                                wake()
                            }
                        }
                        .graphicsLayer {
                            @Suppress("UNUSED_VARIABLE")
                            val tick = frameTick
                            val e = entrySpring.value
                            val entryScale = alertDialogScale(entryProgress = e, isDismissing = isDismissing)
                            val maxSide = maxOf(size.width, size.height, 1f)
                            val pressScale = 1f + pressSpring.value * (swellGrowthPx / maxSide)
                            scaleX = entryScale * pressScale
                            scaleY = entryScale * pressScale
                            translationX = pullXSpring.value
                            translationY = pullYSpring.value
                            alpha = if (isDismissing) exitAlpha.value else (e * 1.45f).coerceIn(0f, 1f)
                        },
                    shape = PrismShape.alert,
                    kind = LiquidGlassKind.Dialog,
                    useLiveBackdrop = true,
                    backdropOverride = overlayBackdrop,
                    rootOffsetOverride = alertRootOffset,
                ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 24.dp, end = 24.dp, top = 24.dp, bottom = 18.dp),
                ) {
                    Text(
                        text = title,
                        style = PrismTypography.title3,
                        color = scheme.onSurface,
                    )
                    if (!message.isNullOrBlank()) {
                        Spacer(Modifier.height(6.dp))
                        Text(
                            text = message,
                            style = PrismTypography.callout,
                            color = scheme.onSurfaceVariant,
                        )
                    }
                    if (content != null) {
                        Spacer(Modifier.height(14.dp))
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                            content = content,
                        )
                    }
                    Spacer(Modifier.height(22.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        if (currentOnDismiss != null) {
                            AlertActionButton(
                                text = dismissText,
                                onClick = { dismissSmoothly { currentOnDismiss?.invoke() } },
                                isDefault = false,
                                destructive = false,
                                enabled = true,
                                modifier = Modifier.weight(1f),
                            )
                        }
                        AlertActionButton(
                            text = confirmText,
                            onClick = { dismissSmoothly { currentOnConfirm() } },
                            isDefault = !confirmDestructive,
                            destructive = confirmDestructive,
                            enabled = confirmEnabled,
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
            }
            }
        }
    }
}

/**
 * Matches FlClash `prism_ui/lib/dialog.dart` `_AlertAction`:
 * calm fill fade-to-40% (light) / 50% (dark default) on press with zero shrink jitter.
 */
@Composable
private fun AlertActionButton(
    text: String,
    onClick: () -> Unit,
    isDefault: Boolean,
    destructive: Boolean,
    enabled: Boolean,
    modifier: Modifier = Modifier,
) {
    val scheme = PrismTheme.colors
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val plainFill = if (scheme.isDark) Color.White.copy(alpha = 0.12f) else Color.Black.copy(alpha = 0.06f)
    val baseFill = if (isDefault) scheme.primary else plainFill
    val pressedShare = when {
        isDefault && scheme.isDark -> 0.5f
        !isDefault && scheme.isDark -> 1.0f
        else -> 0.4f
    }
    val targetFill = when {
        !enabled -> plainFill
        pressed -> if (!isDefault && scheme.isDark) Color.White.copy(alpha = 0.20f) else baseFill.copy(alpha = baseFill.alpha * pressedShare)
        else -> baseFill
    }
    val animatedFill by animateColorAsState(
        targetValue = targetFill,
        animationSpec = tween(durationMillis = if (pressed) 55 else 150),
        label = "alertActionFill",
    )
    val fg = when {
        !enabled -> scheme.onSurface.copy(alpha = 0.38f)
        isDefault -> scheme.onPrimary
        destructive -> scheme.destructive
        else -> scheme.onSurface
    }
    Box(
        modifier = modifier
            .height(48.dp)
            .clip(PrismShape.full)
            .background(animatedFill)
            .clickable(
                enabled = enabled,
                interactionSource = interactionSource,
                indication = null,
                role = Role.Button,
                onClick = onClick,
            )
            .padding(horizontal = 16.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = text,
            style = PrismTypography.subheadlineMedium.copy(
                fontWeight = if (isDefault) FontWeight.SemiBold else FontWeight.Medium,
            ),
            color = fg,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

internal fun shouldDismissAlertOnScrimTap(isDismissing: Boolean): Boolean = !isDismissing

/** Entry scales `1.18 → 1.0`; dismiss holds scale at `1.0` and fades only. */
internal fun alertDialogScale(entryProgress: Float, isDismissing: Boolean): Float =
    if (isDismissing) {
        1f
    } else {
        OverlaySprings.AlertEntryScale + (1f - OverlaySprings.AlertEntryScale) * entryProgress
    }
