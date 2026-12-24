package com.lanhan.cilicili.ui.prism

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.scale
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.lanhan.cilicili.ui.components.CiliIcons
import com.lanhan.cilicili.ui.theme.PrismTheme
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * FlClash / iOS 26 inspired tactile toggle switch (`51×31.dp` capsule track):
 * - Smooth mid-crossing pill stretch (`sin(π * position)`),
 * - Elastic thumb swell on press (`25×25` → `34×24.dp`),
 * - Supports both taps (with a brief 180ms lens lift) and direct horizontal drags.
 */
@Composable
fun PrismSwitch(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    val scheme = PrismTheme.colors
    val haptic = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current
    val layoutDirection = LocalLayoutDirection.current
    val currentChecked by rememberUpdatedState(checked)
    val currentOnChanged by rememberUpdatedState(onCheckedChange)

    val toggleAnim = remember { Animatable(if (checked) 1f else 0f) }
    val pressAnim = remember { Animatable(0f) }
    var isDragging by remember { mutableStateOf(false) }
    var tapLiftJob by remember { mutableStateOf<kotlinx.coroutines.Job?>(null) }

    val toggleSpring = remember { spring<Float>(dampingRatio = 0.68f, stiffness = 460f) }
    val pressSpring = remember { spring<Float>(dampingRatio = 0.72f, stiffness = 700f) }

    LaunchedEffect(checked) {
        if (!isDragging) {
            val target = if (checked) 1f else 0f
            if (abs(toggleAnim.targetValue - target) > 0.001f) {
                toggleAnim.animateTo(target, toggleSpring)
            }
        }
    }

    val inactiveTrack = if (scheme.isDark) {
        Color.White.copy(alpha = 0.16f)
    } else {
        Color.Black.copy(alpha = 0.11f)
    }
    val progress = toggleAnim.value.coerceIn(0f, 1f)
    val lift = pressAnim.value.coerceIn(0f, 1f)
    val midStretch = sin(PI.toFloat() * progress)

    val trackColor = androidx.compose.ui.graphics.lerp(inactiveTrack, scheme.primary, progress)
    val knobColor = androidx.compose.ui.graphics.lerp(Color.White, scheme.onPrimary, progress)

    val trackW = 51.dp
    val trackH = 31.dp
    val restKnob = 25.dp
    val midKnobW = 33.dp
    val midKnobH = 22.dp
    val heldKnobW = 37.dp
    val heldKnobH = 25.dp

    val baseW = androidx.compose.ui.unit.lerp(restKnob, midKnobW, midStretch)
    val baseH = androidx.compose.ui.unit.lerp(restKnob, midKnobH, midStretch)
    val knobW = androidx.compose.ui.unit.lerp(baseW, heldKnobW, lift)
    val knobH = androidx.compose.ui.unit.lerp(baseH, heldKnobH, lift)
    val inset = (trackH - restKnob) / 2f
    val travelSpan = trackW - inset * 2f - restKnob
    val knobCenterX = inset + restKnob / 2f + travelSpan * toggleAnim.value
    val maxCenterX = trackW - knobW / 2f - 1.dp
    val minCenterX = knobW / 2f + 1.dp
    val clampedCenterX = knobCenterX.coerceIn(minOf(minCenterX, maxCenterX), maxOf(minCenterX, maxCenterX))

    val travelPx = with(density) { (trackW - trackH).toPx().coerceAtLeast(1f) }
    val touchSlopPx = with(density) { 6.dp.toPx() }

    Box(
        modifier = modifier
            .size(width = trackW, height = 36.dp)
            .alpha(if (enabled) 1f else 0.42f)
            .semantics {
                role = Role.Switch
                selected = checked
                onClick {
                    if (enabled) {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        currentOnChanged(!currentChecked)
                    }
                    enabled
                }
            }
            .pointerInput(enabled, layoutDirection) {
                if (!enabled) return@pointerInput
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    val startX = down.position.x
                    var dragging = false
                    tapLiftJob?.cancel()
                    scope.launch { pressAnim.animateTo(1f, pressSpring) }

                    var lastX = startX
                    var released = false
                    while (true) {
                        val event = awaitPointerEvent()
                        val change = event.changes.firstOrNull { it.id == down.id } ?: break
                        if (!change.pressed) {
                            released = true
                            break
                        }
                        val dx = change.position.x - lastX
                        lastX = change.position.x
                        if (!dragging && abs(change.position.x - startX) >= touchSlopPx) {
                            dragging = true
                            isDragging = true
                        }
                        if (dragging && dx != 0f) {
                            change.consume()
                            val dir = if (layoutDirection == LayoutDirection.Ltr) 1f else -1f
                            val next = (toggleAnim.value + (dx * dir) / travelPx).coerceIn(0f, 1f)
                            scope.launch { toggleAnim.snapTo(next) }
                        }
                    }

                    if (!dragging) {
                        if (released) {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            currentOnChanged(!currentChecked)
                            tapLiftJob?.cancel()
                            tapLiftJob = scope.launch {
                                delay(180L)
                                pressAnim.animateTo(0f, pressSpring)
                            }
                        } else {
                            scope.launch { pressAnim.animateTo(0f, pressSpring) }
                        }
                    } else {
                        isDragging = false
                        val nextChecked = toggleAnim.value >= 0.5f
                        scope.launch { pressAnim.animateTo(0f, pressSpring) }
                        if (released && nextChecked != currentChecked) {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            currentOnChanged(nextChecked)
                        } else {
                            val settle = if (currentChecked) 1f else 0f
                            scope.launch { toggleAnim.animateTo(settle, toggleSpring) }
                        }
                    }
                }
            },
        contentAlignment = Alignment.Center,
    ) {
        Box(
            modifier = Modifier
                .size(width = trackW, height = trackH)
                .clip(PrismShape.full)
                .background(trackColor),
        )
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(trackH)
                .drawWithContent {
                    val wPx = with(density) { knobW.toPx() }
                    val hPx = with(density) { knobH.toPx() }
                    val cxPx = with(density) { clampedCenterX.toPx() }
                    val leftPx = if (layoutDirection == LayoutDirection.Ltr) {
                        cxPx - wPx / 2f
                    } else {
                        size.width - cxPx - wPx / 2f
                    }
                    val topPx = (size.height - hPx) / 2f
                    val corner = CornerRadius(hPx * 0.5f)
                    // Soft elevated thumb shadow drawn cleanly behind the morphing knob.
                    drawRoundRect(
                        color = Color.Black.copy(alpha = (0.14f + 0.08f * lift)),
                        topLeft = Offset(leftPx, topPx + with(density) { 1.5.dp.toPx() }),
                        size = Size(wPx, hPx),
                        cornerRadius = corner,
                    )
                    drawRoundRect(
                        color = knobColor,
                        topLeft = Offset(leftPx, topPx),
                        size = Size(wPx, hPx),
                        cornerRadius = corner,
                    )
                },
        )
    }
}

/**
 * Calm iOS `UISegmentedControl`-inspired segmented picker with elevated neutral thumb lens,
 * spring physics, and horizontal drag scrubbing.
 */
@Composable
fun <T> PrismSegmentedControl(
    options: List<Pair<T, String>>,
    selected: T,
    onSelect: (T) -> Unit,
    modifier: Modifier = Modifier,
) {
    if (options.isEmpty()) return
    val scheme = PrismTheme.colors
    val haptic = LocalHapticFeedback.current
    val currentOnSelect by rememberUpdatedState(onSelect)
    val trackColor = if (LocalSurfaceLevel.current == SurfaceLevel.Page) {
        scheme.onSurface.copy(alpha = if (scheme.isDark) 0.11f else 0.07f)
    } else {
        LocalSurfaceLevel.current.next.colorOf(scheme)
    }
    val selectedIndex = options.indexOfFirst { it.first == selected }.coerceAtLeast(0)

    var draggingIdx by remember { mutableStateOf<Int?>(null) }
    var dragFraction by remember { mutableFloatStateOf(selectedIndex.toFloat()) }
    val isDragging = draggingIdx != null
    val activeIdx = (draggingIdx ?: selectedIndex).coerceIn(0, options.lastIndex)

    val thumbColor = if (scheme.isDark) {
        Color.White.copy(alpha = if (isDragging) 0.22f else 0.16f)
    } else {
        scheme.surfaceBright
    }

    BoxWithConstraints(
        modifier = modifier
            .fillMaxWidth()
            .height(40.dp)
            .clip(PrismShape.full)
            .background(trackColor)
            .padding(3.dp)
            .pointerInput(options.size) {
                var startX = 0f
                val slotW = size.width / options.size.toFloat()
                detectHorizontalDragGestures(
                    onDragStart = { offset ->
                        startX = offset.x
                        val idx = (offset.x / slotW).toInt().coerceIn(0, options.lastIndex)
                        draggingIdx = idx
                        dragFraction = idx.toFloat()
                    },
                    onHorizontalDrag = { change, dragAmount ->
                        change.consume()
                        startX += dragAmount
                        val raw = ((startX / slotW) - 0.5f).coerceIn(0f, options.lastIndex.toFloat())
                        dragFraction = raw
                        val idx = raw.roundToInt().coerceIn(0, options.lastIndex)
                        if (idx != draggingIdx) {
                            draggingIdx = idx
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        }
                    },
                    onDragEnd = {
                        val target = draggingIdx ?: selectedIndex
                        draggingIdx = null
                        currentOnSelect(options[target].first)
                    },
                    onDragCancel = {
                        draggingIdx = null
                    },
                )
            },
    ) {
        val segmentWidth = maxWidth / options.size
        val targetSlot = if (isDragging) dragFraction else selectedIndex.toFloat()
        val animatedSlot by animateFloatAsState(
            targetValue = targetSlot,
            animationSpec = spring(
                dampingRatio = if (isDragging) 0.85f else 0.80f,
                stiffness = if (isDragging) 780f else 420f,
            ),
            label = "segmentedThumb",
        )
        val thumbScale by animateFloatAsState(
            targetValue = if (isDragging) 1.03f else 1f,
            animationSpec = spring(dampingRatio = 0.72f, stiffness = 500f),
            label = "segmentedThumbScale",
        )

        Box(
            modifier = Modifier
                .offset(x = segmentWidth * animatedSlot)
                .width(segmentWidth)
                .fillMaxHeight()
                .scale(thumbScale)
                .prismSoftShadow(
                    elevation = 2.5.dp,
                    shape = PrismShape.full,
                    isDark = scheme.isDark,
                    ambientAlpha = 0.06f,
                    spotAlpha = 0.09f,
                )
                .clip(PrismShape.full)
                .background(thumbColor),
        )

        Row(modifier = Modifier.fillMaxWidth().fillMaxHeight()) {
            options.forEachIndexed { idx, (value, label) ->
                val isSelected = idx == activeIdx
                val textColor by animateColorAsState(
                    targetValue = if (isSelected) scheme.onSurface else scheme.onSurfaceVariant,
                    animationSpec = spring(stiffness = 440f),
                    label = "segText_$idx",
                )
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .clip(PrismShape.full)
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                            onClick = {
                                if (!isSelected) {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    currentOnSelect(value)
                                }
                            },
                        ),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = label,
                        style = PrismTypography.subheadlineMedium.copy(
                            fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
                        ),
                        color = textColor,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

/**
 * Modern capsule slider supporting both tap-to-seek and drag scrubbing, with active thumb pop
 * and haptic integer detents.
 */
@Composable
fun PrismSlider(
    label: String,
    valueText: String,
    value: Int,
    valueRange: IntRange,
    onValueChange: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val scheme = PrismTheme.colors
    val haptic = LocalHapticFeedback.current
    val currentValue by rememberUpdatedState(value)
    val currentCallback by rememberUpdatedState(onValueChange)
    val span = (valueRange.last - valueRange.first).coerceAtLeast(1)
    val targetFraction = ((value - valueRange.first).toFloat() / span.toFloat()).coerceIn(0f, 1f)
    val fraction by animateFloatAsState(
        targetValue = targetFraction,
        animationSpec = spring(dampingRatio = 0.85f, stiffness = 600f),
        label = "sliderFraction",
    )
    var isDragging by remember { mutableStateOf(false) }
    val thumbSize by animateDpAsState(
        targetValue = if (isDragging) 27.dp else 23.dp,
        animationSpec = spring(dampingRatio = 0.65f, stiffness = 520f),
        label = "sliderThumbSize",
    )

    fun mapOffsetToValue(xPx: Float, widthPx: Int, thumbPadPx: Float): Int {
        val usable = (widthPx - thumbPadPx).coerceAtLeast(1f)
        val f = ((xPx - thumbPadPx * 0.5f) / usable).coerceIn(0f, 1f)
        return (valueRange.first + f * span).roundToInt().coerceIn(valueRange.first, valueRange.last)
    }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = label,
                style = PrismTypography.bodyMedium,
                color = scheme.onSurface,
            )
            Text(
                text = valueText,
                style = PrismTypography.tabularSubheadline.copy(fontWeight = FontWeight.SemiBold),
                color = scheme.primary,
            )
        }

        BoxWithConstraints(
            modifier = Modifier
                .fillMaxWidth()
                .height(32.dp)
                .pointerInput(valueRange) {
                    detectTapGestures { offset ->
                        val mapped = mapOffsetToValue(offset.x, size.width, 24.dp.toPx())
                        if (mapped != currentValue) {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            currentCallback(mapped)
                        }
                    }
                }
                .pointerInput(valueRange) {
                    detectHorizontalDragGestures(
                        onDragStart = { offset ->
                            isDragging = true
                            val mapped = mapOffsetToValue(offset.x, size.width, 24.dp.toPx())
                            if (mapped != currentValue) {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                currentCallback(mapped)
                            }
                        },
                        onHorizontalDrag = { change, _ ->
                            change.consume()
                            val mapped = mapOffsetToValue(change.position.x, size.width, 24.dp.toPx())
                            if (mapped != currentValue) {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                currentCallback(mapped)
                            }
                        },
                        onDragEnd = { isDragging = false },
                        onDragCancel = { isDragging = false },
                    )
                },
            contentAlignment = Alignment.CenterStart,
        ) {
            val baseThumb = 23.dp
            val usableWidth = (maxWidth - baseThumb).coerceAtLeast(1.dp)
            val thumbCenterX = usableWidth * fraction + baseThumb / 2
            val thumbOffsetX = (thumbCenterX - thumbSize / 2).coerceIn(0.dp, (maxWidth - thumbSize).coerceAtLeast(0.dp))

            // Track background
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(6.dp)
                    .clip(PrismShape.full)
                    .background(scheme.surfaceContainerHighest),
            ) {
                Box(
                    modifier = Modifier
                        .width(thumbCenterX)
                        .fillMaxHeight()
                        .clip(PrismShape.full)
                        .background(scheme.primary),
                )
            }

            // Thumb
            Box(
                modifier = Modifier
                    .offset(x = thumbOffsetX)
                    .size(thumbSize)
                    .shadow(
                        elevation = if (isDragging) 5.dp else 3.dp,
                        shape = CircleShape,
                        ambientColor = Color.Black.copy(alpha = 0.22f),
                        spotColor = Color.Black.copy(alpha = 0.22f),
                    )
                    .clip(CircleShape)
                    .background(Color.White),
            )
        }
    }
}

/**
 * Trailing checkmark for selected rows inside a grouped list (no heavy tinted row fill).
 */
@Composable
fun PrismSelectionCheck(
    selected: Boolean,
    modifier: Modifier = Modifier,
) {
    if (!selected) return
    Icon(
        imageVector = CiliIcons.Check,
        contentDescription = "已选择",
        tint = PrismTheme.colors.primary,
        modifier = modifier.size(20.dp),
    )
}

/**
 * Filled circular badge checkmark for selected standalone cards or color swatches.
 */
@Composable
fun PrismSelectionBadge(
    selected: Boolean,
    modifier: Modifier = Modifier,
    size: Dp = 20.dp,
    badgeColor: Color = PrismTheme.colors.primary,
    checkColor: Color = PrismTheme.colors.onPrimary,
) {
    if (!selected) return
    Box(
        modifier = modifier
            .size(size)
            .clip(CircleShape)
            .background(badgeColor),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = CiliIcons.Check,
            contentDescription = "已选择",
            tint = checkColor,
            modifier = Modifier.size(size * 0.65f),
        )
    }
}
