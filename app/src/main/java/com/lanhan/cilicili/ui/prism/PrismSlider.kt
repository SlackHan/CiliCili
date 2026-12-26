package com.lanhan.cilicili.ui.prism

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.lanhan.cilicili.ui.components.CiliIcons
import com.lanhan.cilicili.ui.theme.PrismTheme
import kotlin.math.roundToInt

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
