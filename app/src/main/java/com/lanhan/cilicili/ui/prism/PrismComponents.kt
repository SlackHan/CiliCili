package com.lanhan.cilicili.ui.prism

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.lanhan.cilicili.ui.components.CiliIcons
import com.lanhan.cilicili.ui.theme.PrismTheme
import kotlin.math.roundToInt

/**
 * Navigation item model for [PrismNavigationDock].
 */
data class PrismDockItem(
    val route: String,
    val label: String,
    val icon: ImageVector,
    val selectedIcon: ImageVector = icon,
)

/**
 * Floating iOS 27 / FlClash style navigation dock with live Liquid Glass backdrop sampling
 * and spring-animated sliding selection platter supporting both taps and horizontal drags.
 */
@Composable
fun PrismNavigationDock(
    items: List<PrismDockItem>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    if (items.isEmpty()) return
    val scheme = PrismTheme.colors
    val glassEnabled = LocalLiquidGlassEnabled.current
    val haptic = LocalHapticFeedback.current
    val density = LocalDensity.current
    val currentOnSelect by rememberUpdatedState(onSelect)

    var draggingIndex by remember { mutableStateOf<Int?>(null) }
    var dragFraction by remember { mutableFloatStateOf(selectedIndex.toFloat()) }
    val activeIndex = (draggingIndex ?: selectedIndex).coerceIn(0, items.lastIndex)

    val platterColor = when {
        glassEnabled && scheme.isDark -> Color.Black.copy(alpha = 0.28f)
        glassEnabled && !scheme.isDark -> scheme.onSurface.copy(alpha = 0.08f)
        scheme.isDark -> scheme.surfaceContainerHighest
        else -> scheme.surfaceContainer
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(horizontal = 20.dp, vertical = 12.dp),
        contentAlignment = Alignment.Center,
    ) {
        PrismGlassSurface(
            modifier = Modifier
                .widthIn(max = 398.dp)
                .fillMaxWidth()
                .height(62.dp),
            shape = PrismShape.full,
            kind = LiquidGlassKind.Dock,
            useLiveBackdrop = true,
        ) {
            BoxWithConstraints(
                modifier = Modifier
                    .fillMaxWidth()
                    .fillMaxHeight()
                    .padding(4.dp)
                    .pointerInput(items.size) {
                        var startX = 0f
                        val slotW = size.width / items.size.toFloat()
                        detectHorizontalDragGestures(
                            onDragStart = { offset ->
                                startX = offset.x
                                val idx = (offset.x / slotW).toInt().coerceIn(0, items.lastIndex)
                                draggingIndex = idx
                                dragFraction = idx.toFloat()
                            },
                            onHorizontalDrag = { change, dragAmount ->
                                change.consume()
                                startX += dragAmount
                                val raw = ((startX / slotW) - 0.5f).coerceIn(0f, items.lastIndex.toFloat())
                                dragFraction = raw
                                val idx = raw.roundToInt().coerceIn(0, items.lastIndex)
                                if (idx != draggingIndex) {
                                    draggingIndex = idx
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                }
                            },
                            onDragEnd = {
                                val target = draggingIndex ?: selectedIndex
                                draggingIndex = null
                                currentOnSelect(target)
                            },
                            onDragCancel = {
                                draggingIndex = null
                            },
                        )
                    },
            ) {
                val slotWidthDp = maxWidth / items.size
                val targetSlot = if (draggingIndex != null) dragFraction else selectedIndex.toFloat()
                val animatedSlot by animateFloatAsState(
                    targetValue = targetSlot,
                    animationSpec = spring(
                        dampingRatio = 0.80f,
                        stiffness = if (draggingIndex != null) 700f else 380f,
                    ),
                    label = "dockPlatter",
                )
                val platterOffsetX = slotWidthDp * animatedSlot

                // Sliding selection platter
                Box(
                    modifier = Modifier
                        .offset(x = platterOffsetX)
                        .width(slotWidthDp)
                        .fillMaxHeight()
                        .clip(PrismShape.full)
                        .background(platterColor),
                )

                Row(modifier = Modifier.fillMaxWidth().fillMaxHeight()) {
                    items.forEachIndexed { index, item ->
                        val isSelected = index == activeIndex
                        val tint by animateColorAsState(
                            targetValue = if (isSelected) scheme.primary else scheme.onSurfaceVariant,
                            animationSpec = spring(stiffness = 420f),
                            label = "dockTint_$index",
                        )
                        val iconScale by animateFloatAsState(
                            targetValue = if (isSelected) 1.04f else 1f,
                            animationSpec = spring(dampingRatio = 0.65f, stiffness = 450f),
                            label = "dockScale_$index",
                        )
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight()
                                .clip(PrismShape.full)
                                .clickable(
                                    interactionSource = remember { MutableInteractionSource() },
                                    indication = null,
                                    role = Role.Tab,
                                    onClick = {
                                        if (index != selectedIndex) {
                                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        }
                                        currentOnSelect(index)
                                    },
                                ),
                            contentAlignment = Alignment.Center,
                        ) {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(2.dp),
                            ) {
                                Icon(
                                    imageVector = if (isSelected) item.selectedIcon else item.icon,
                                    contentDescription = item.label,
                                    tint = tint,
                                    modifier = Modifier
                                        .size(22.dp)
                                        .scale(iconScale),
                                )
                                Text(
                                    text = item.label,
                                    style = PrismTypography.caption2.copy(
                                        fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
                                    ),
                                    color = tint,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

/**
 * Clean borderless top app bar with status bar safe-area insets.
 */
@Composable
fun PrismTopBar(
    modifier: Modifier = Modifier,
    navigationIcon: (@Composable () -> Unit)? = null,
    title: @Composable () -> Unit,
    actions: @Composable RowScope.() -> Unit = {},
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .statusBarsPadding()
            .height(56.dp)
            .padding(horizontal = 20.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.weight(1f),
        ) {
            navigationIcon?.invoke()
            title()
        }
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            content = actions,
        )
    }
}

/**
 * Circular action button using subtle fill or Liquid Glass sheen.
 */
@Composable
fun PrismIconButton(
    icon: ImageVector,
    contentDescription: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    size: Dp = 40.dp,
    iconSize: Dp = 20.dp,
    tint: Color = PrismTheme.colors.onSurface,
    containerColor: Color? = null,
    useGlass: Boolean = true,
) {
    val scheme = PrismTheme.colors
    if (useGlass) {
        PrismGlassSurface(
            modifier = modifier.size(size),
            shape = PrismShape.circle,
            kind = LiquidGlassKind.BarButton,
            useLiveBackdrop = false,
            shadowElevation = if (scheme.isDark) 4.dp else 3.dp,
            onClick = onClick,
        ) {
            Box(modifier = Modifier.size(size), contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = icon,
                    contentDescription = contentDescription,
                    tint = tint,
                    modifier = Modifier.size(iconSize),
                )
            }
        }
    } else {
        val bg = containerColor ?: LocalSurfaceLevel.current.next.colorOf(scheme)
        Box(
            modifier = modifier
                .size(size)
                .clip(PrismShape.circle)
                .background(bg)
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = ripple(color = scheme.onSurface.copy(alpha = 0.14f)),
                    onClick = onClick,
                ),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = icon,
                contentDescription = contentDescription,
                tint = tint,
                modifier = Modifier.size(iconSize),
            )
        }
    }
}

/**
 * iOS-inspired spring toggle switch (`50×30.dp` capsule track with `24.dp` knob).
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
    val trackColor by animateColorAsState(
        targetValue = if (checked) scheme.primary else scheme.surfaceContainerHighest,
        animationSpec = spring(stiffness = 460f),
        label = "prismSwitchTrack",
    )
    val knobOffset by animateDpAsState(
        targetValue = if (checked) 20.dp else 0.dp,
        animationSpec = spring(dampingRatio = 0.78f, stiffness = 500f),
        label = "prismSwitchKnob",
    )

    Box(
        modifier = modifier
            .size(width = 50.dp, height = 36.dp)
            .alpha(if (enabled) 1f else 0.45f)
            .clickable(
                enabled = enabled,
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                role = Role.Switch,
                onClick = {
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    onCheckedChange(!checked)
                },
            ),
        contentAlignment = Alignment.CenterEnd,
    ) {
        Box(
            modifier = Modifier
                .size(width = 50.dp, height = 30.dp)
                .clip(PrismShape.full)
                .background(trackColor)
                .padding(3.dp),
            contentAlignment = Alignment.CenterStart,
        ) {
            Box(
                modifier = Modifier
                    .offset(x = knobOffset)
                    .size(24.dp)
                    .shadow(
                        elevation = 2.dp,
                        shape = CircleShape,
                        ambientColor = Color.Black.copy(alpha = 0.18f),
                        spotColor = Color.Black.copy(alpha = 0.18f),
                    )
                    .clip(CircleShape)
                    .background(
                        if (scheme.style == com.lanhan.cilicili.domain.model.ColorStyle.MONOCHROME && scheme.isDark && checked) {
                            Color(0xFF121214)
                        } else {
                            Color.White
                        },
                    ),
            )
        }
    }
}

/**
 * Spring-animated segmented control with solid `primary` selected pill thumb.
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
    val trackLevel = LocalSurfaceLevel.current.next
    val selectedIndex = options.indexOfFirst { it.first == selected }.coerceAtLeast(0)

    BoxWithConstraints(
        modifier = modifier
            .fillMaxWidth()
            .height(42.dp)
            .clip(PrismShape.full)
            .background(trackLevel.colorOf(scheme))
            .padding(3.dp),
    ) {
        val segmentWidth = maxWidth / options.size
        val thumbOffset by animateDpAsState(
            targetValue = segmentWidth * selectedIndex,
            animationSpec = spring(dampingRatio = 0.82f, stiffness = 380f),
            label = "segmentedThumb",
        )

        Box(
            modifier = Modifier
                .offset(x = thumbOffset)
                .width(segmentWidth)
                .fillMaxHeight()
                .clip(PrismShape.full)
                .background(scheme.primary),
        )

        Row(modifier = Modifier.fillMaxWidth().fillMaxHeight()) {
            options.forEachIndexed { idx, (value, label) ->
                val isSelected = idx == selectedIndex
                val textColor by animateColorAsState(
                    targetValue = if (isSelected) scheme.onPrimary else scheme.onSurface,
                    animationSpec = spring(stiffness = 420f),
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
                                    onSelect(value)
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
 * Modern capsule slider with soft white thumb and haptic integer detents.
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
    val fraction = ((value - valueRange.first).toFloat() / span.toFloat()).coerceIn(0f, 1f)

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
                style = PrismTypography.tabularSubheadline,
                color = scheme.primary,
            )
        }

        BoxWithConstraints(
            modifier = Modifier
                .fillMaxWidth()
                .height(28.dp)
                .pointerInput(valueRange) {
                    detectHorizontalDragGestures(
                        onDragStart = { offset ->
                            val usable = (size.width - 24.dp.toPx()).coerceAtLeast(1f)
                            val f = ((offset.x - 12.dp.toPx()) / usable).coerceIn(0f, 1f)
                            val mapped = (valueRange.first + f * span).roundToInt().coerceIn(valueRange.first, valueRange.last)
                            if (mapped != currentValue) {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                currentCallback(mapped)
                            }
                        },
                        onHorizontalDrag = { change, _ ->
                            change.consume()
                            val usable = (size.width - 24.dp.toPx()).coerceAtLeast(1f)
                            val f = ((change.position.x - 12.dp.toPx()) / usable).coerceIn(0f, 1f)
                            val mapped = (valueRange.first + f * span).roundToInt().coerceIn(valueRange.first, valueRange.last)
                            if (mapped != currentValue) {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                currentCallback(mapped)
                            }
                        },
                    )
                },
            contentAlignment = Alignment.CenterStart,
        ) {
            val thumbSize = 24.dp
            val usableWidth = (maxWidth - thumbSize).coerceAtLeast(1.dp)
            val thumbOffsetX = usableWidth * fraction

            // Track background
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(6.dp)
                    .clip(PrismShape.full)
                    .background(scheme.surfaceContainerHighest),
            ) {
                // Active track
                Box(
                    modifier = Modifier
                        .width(thumbOffsetX + thumbSize / 2)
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
                        elevation = 3.dp,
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
 * iOS 27 / FlClash inset grouped section (`listGroup = 26.dp` superellipse card).
 */
@Composable
fun PrismGroupedSection(
    modifier: Modifier = Modifier,
    title: String? = null,
    trailing: (@Composable () -> Unit)? = null,
    footer: String? = null,
    shadowElevation: Dp = 0.dp,
    content: @Composable ColumnScope.() -> Unit,
) {
    val scheme = PrismTheme.colors
    Column(modifier = modifier.fillMaxWidth()) {
        if (title != null || trailing != null) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 28.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (title != null) {
                    Text(
                        text = title,
                        style = PrismTypography.footnoteMedium,
                        color = scheme.onSurfaceVariant,
                    )
                } else {
                    Spacer(Modifier.width(1.dp))
                }
                trailing?.invoke()
            }
        }

        PrismCard(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp),
            shape = PrismShape.listGroup,
            shadowElevation = shadowElevation,
        ) {
            Column(modifier = Modifier.fillMaxWidth(), content = content)
        }

        if (!footer.isNullOrBlank()) {
            Text(
                text = footer,
                style = PrismTypography.footnote,
                color = scheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 28.dp, vertical = 6.dp),
            )
        }
    }
}

/**
 * Rounded-square colored icon badge matching FlClash `GlyphBadge`.
 */
@Composable
fun PrismGlyphBadge(
    icon: ImageVector,
    tone: GlyphTone,
    modifier: Modifier = Modifier,
    size: Dp = 30.dp,
    iconSize: Dp = 17.dp,
) {
    val (plate, ink) = PrismTheme.colors.glyphFills.of(tone)
    Box(
        modifier = modifier
            .size(size)
            .clip(PrismShape.sm)
            .background(plate),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = ink,
            modifier = Modifier.size(iconSize),
        )
    }
}

/**
 * Standard grouped list row with optional leading badge/icon, title, subtitle, and trailing widget.
 */
@Composable
fun PrismListRow(
    title: String,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    titleColor: Color = PrismTheme.colors.onSurface,
    leading: (@Composable () -> Unit)? = null,
    trailing: (@Composable () -> Unit)? = null,
    onClick: (() -> Unit)? = null,
    enabled: Boolean = true,
) {
    val scheme = PrismTheme.colors
    val clickMod = if (onClick != null) {
        Modifier.clickable(
            enabled = enabled,
            interactionSource = remember { MutableInteractionSource() },
            indication = ripple(color = scheme.onSurface.copy(alpha = 0.12f)),
            onClick = onClick,
        )
    } else {
        Modifier
    }

    Row(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 52.dp)
            .then(clickMod)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        leading?.invoke()
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(
                text = title,
                style = PrismTypography.bodyMedium,
                color = if (enabled) titleColor else scheme.onSurfaceVariant,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            if (!subtitle.isNullOrBlank()) {
                Text(
                    text = subtitle,
                    style = PrismTypography.footnote,
                    color = scheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        trailing?.invoke()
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

/**
 * Capsule primary filled action button with subtle iOS-like press fade.
 */
@Composable
fun PrismFilledButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    containerColor: Color = PrismTheme.colors.primary,
    contentColor: Color = PrismTheme.colors.onPrimary,
    height: Dp = 44.dp,
    leadingIcon: ImageVector? = null,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val alpha by animateFloatAsState(
        targetValue = when {
            !enabled -> 0.45f
            pressed -> 0.78f
            else -> 1f
        },
        animationSpec = spring(stiffness = 600f),
        label = "filledBtnAlpha",
    )

    Box(
        modifier = modifier
            .height(height)
            .alpha(alpha)
            .clip(PrismShape.full)
            .background(containerColor)
            .clickable(
                enabled = enabled,
                interactionSource = interactionSource,
                indication = null,
                role = Role.Button,
                onClick = onClick,
            )
            .padding(horizontal = 18.dp),
        contentAlignment = Alignment.Center,
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            if (leadingIcon != null) {
                Icon(
                    imageVector = leadingIcon,
                    contentDescription = null,
                    tint = contentColor,
                    modifier = Modifier.size(16.dp),
                )
            }
            Text(
                text = text,
                style = PrismTypography.subheadlineMedium.copy(fontWeight = FontWeight.SemiBold),
                color = contentColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

/**
 * Capsule neutral secondary button automatically stepping one level above its parent surface.
 */
@Composable
fun PrismTonalButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    contentColor: Color = PrismTheme.colors.onSurface,
    containerColor: Color? = null,
    height: Dp = 44.dp,
    leadingIcon: ImageVector? = null,
) {
    val scheme = PrismTheme.colors
    val bg = containerColor ?: LocalSurfaceLevel.current.next.colorOf(scheme)
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val alpha by animateFloatAsState(
        targetValue = when {
            !enabled -> 0.45f
            pressed -> 0.76f
            else -> 1f
        },
        animationSpec = spring(stiffness = 600f),
        label = "tonalBtnAlpha",
    )

    Box(
        modifier = modifier
            .height(height)
            .alpha(alpha)
            .clip(PrismShape.full)
            .background(bg)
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
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            if (leadingIcon != null) {
                Icon(
                    imageVector = leadingIcon,
                    contentDescription = null,
                    tint = contentColor,
                    modifier = Modifier.size(16.dp),
                )
            }
            Text(
                text = text,
                style = PrismTypography.subheadlineMedium.copy(fontWeight = FontWeight.SemiBold),
                color = contentColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

/**
 * Borderless capsule pill chip. Selected chips fill with solid `primary` and `onPrimary` text.
 */
@Composable
fun PrismPillChip(
    text: String,
    selected: Boolean = false,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    leadingDotColor: Color? = null,
    leadingIcon: ImageVector? = null,
    selectedContainerColor: Color = PrismTheme.colors.primary,
    selectedContentColor: Color = PrismTheme.colors.onPrimary,
    unselectedContainerColor: Color? = null,
    unselectedContentColor: Color = PrismTheme.colors.onSurface,
    height: Dp = 32.dp,
) {
    val scheme = PrismTheme.colors
    val bg = if (selected) {
        selectedContainerColor
    } else {
        unselectedContainerColor ?: LocalSurfaceLevel.current.next.colorOf(scheme)
    }
    val fg = if (selected) selectedContentColor else unselectedContentColor

    Box(
        modifier = modifier
            .height(height)
            .clip(PrismShape.full)
            .background(bg)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = ripple(color = fg.copy(alpha = 0.14f)),
                onClick = onClick,
            )
            .padding(horizontal = 12.dp),
        contentAlignment = Alignment.Center,
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp),
        ) {
            if (leadingDotColor != null) {
                Box(
                    modifier = Modifier
                        .size(7.dp)
                        .clip(CircleShape)
                        .background(leadingDotColor),
                )
            }
            if (leadingIcon != null) {
                Icon(
                    imageVector = leadingIcon,
                    contentDescription = null,
                    tint = fg,
                    modifier = Modifier.size(14.dp),
                )
            }
            Text(
                text = text,
                style = PrismTypography.footnoteMedium.copy(
                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                ),
                color = fg,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

/**
 * Borderless filled capsule search input matching iOS / FlClash search bars.
 */
@Composable
fun PrismSearchField(
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    modifier: Modifier = Modifier,
    height: Dp = 40.dp,
    containerColor: Color? = null,
    leading: (@Composable () -> Unit)? = null,
    imeAction: ImeAction = ImeAction.Search,
    onImeAction: () -> Unit = {},
) {
    val scheme = PrismTheme.colors
    val bg = containerColor ?: LocalSurfaceLevel.current.next.colorOf(scheme)

    Row(
        modifier = modifier
            .height(height)
            .clip(PrismShape.full)
            .background(bg)
            .padding(horizontal = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        if (leading != null) {
            leading()
        } else {
            Icon(
                imageVector = CiliIcons.Search,
                contentDescription = null,
                tint = scheme.onSurfaceVariant,
                modifier = Modifier.size(17.dp),
            )
        }

        BasicTextField(
            value = value,
            onValueChange = onValueChange,
            modifier = Modifier.weight(1f),
            singleLine = true,
            textStyle = PrismTypography.callout.copy(color = scheme.onSurface),
            cursorBrush = SolidColor(scheme.primary),
            keyboardOptions = KeyboardOptions(imeAction = imeAction),
            keyboardActions = KeyboardActions(onAny = { onImeAction() }),
            decorationBox = { inner ->
                Box(contentAlignment = Alignment.CenterStart) {
                    if (value.isEmpty()) {
                        Text(
                            text = placeholder,
                            style = PrismTypography.callout,
                            color = scheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    inner()
                }
            },
        )

        if (value.isNotEmpty()) {
            Box(
                modifier = Modifier
                    .size(20.dp)
                    .clip(CircleShape)
                    .background(scheme.onSurfaceVariant.copy(alpha = 0.24f))
                    .clickable { onValueChange("") },
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = CiliIcons.Close,
                    contentDescription = "清除",
                    tint = scheme.onSurface,
                    modifier = Modifier.size(12.dp),
                )
            }
        }
    }
}

/**
 * Borderless filled text field for dialogs and sheets.
 */
@Composable
fun PrismFilledTextField(
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    modifier: Modifier = Modifier,
    singleLine: Boolean = true,
    minHeight: Dp = 46.dp,
    maxLines: Int = if (singleLine) 1 else 6,
    textStyle: androidx.compose.ui.text.TextStyle = PrismTypography.body,
) {
    val scheme = PrismTheme.colors
    val bg = LocalSurfaceLevel.current.next.colorOf(scheme)
    val shape = if (singleLine) PrismShape.full else PrismShape.md

    Box(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = minHeight)
            .clip(shape)
            .background(bg)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        contentAlignment = if (singleLine) Alignment.CenterStart else Alignment.TopStart,
    ) {
        BasicTextField(
            value = value,
            onValueChange = onValueChange,
            modifier = Modifier.fillMaxWidth(),
            singleLine = singleLine,
            maxLines = maxLines,
            textStyle = textStyle.copy(color = scheme.onSurface),
            cursorBrush = SolidColor(scheme.primary),
            decorationBox = { inner ->
                if (value.isEmpty()) {
                    Text(
                        text = placeholder,
                        style = textStyle,
                        color = scheme.onSurfaceVariant,
                        maxLines = if (singleLine) 1 else 3,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                inner()
            },
        )
    }
}

/**
 * iOS 27 / FlClash UIAlertController-style dialog (`34.dp` continuous corner radius,
 * glass surface, pill action buttons).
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
    val scheme = PrismTheme.colors
    Dialog(
        onDismissRequest = onDismissRequest,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        PrismGlassSurface(
            modifier = Modifier
                .padding(horizontal = 24.dp)
                .widthIn(max = 348.dp)
                .fillMaxWidth(),
            shape = PrismShape.alert,
            kind = LiquidGlassKind.Dialog,
            useLiveBackdrop = false,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 24.dp, end = 24.dp, top = 22.dp, bottom = 18.dp),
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
                Spacer(Modifier.height(20.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    if (onDismiss != null) {
                        PrismTonalButton(
                            text = dismissText,
                            onClick = onDismiss,
                            modifier = Modifier.weight(1f),
                            height = 46.dp,
                            containerColor = if (scheme.isDark) {
                                Color.White.copy(alpha = 0.12f)
                            } else {
                                Color.Black.copy(alpha = 0.06f)
                            },
                        )
                    }
                    PrismFilledButton(
                        text = confirmText,
                        onClick = onConfirm,
                        enabled = confirmEnabled,
                        modifier = Modifier.weight(1f),
                        height = 46.dp,
                        containerColor = if (confirmDestructive) scheme.destructive else scheme.primary,
                        contentColor = if (confirmDestructive) Color.White else scheme.onPrimary,
                    )
                }
            }
        }
    }
}

/**
 * Elevated modal bottom sheet (`28.dp` continuous top corners, dark-mode surface lift).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PrismBottomSheet(
    onDismissRequest: () -> Unit,
    skipPartiallyExpanded: Boolean = true,
    content: @Composable ColumnScope.() -> Unit,
) {
    val baseScheme = PrismTheme.colors
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = skipPartiallyExpanded)

    ElevatedSurfaceScope {
        val elevated = PrismTheme.colors
        ModalBottomSheet(
            onDismissRequest = onDismissRequest,
            sheetState = sheetState,
            shape = PrismShape.top(PrismCorner.Xxl),
            containerColor = elevated.pageBackground,
            contentColor = elevated.onSurface,
            scrimColor = baseScheme.scrim,
            dragHandle = {
                Box(
                    modifier = Modifier
                        .padding(top = 10.dp, bottom = 6.dp)
                        .size(width = 38.dp, height = 4.5.dp)
                        .clip(PrismShape.full)
                        .background(elevated.onSurfaceVariant.copy(alpha = 0.35f)),
                )
            },
            content = content,
        )
    }
}

/**
 * Centered empty state block following clean spacing without boxed borders.
 */
@Composable
fun PrismEmptyState(
    title: String,
    subtitle: String? = null,
    icon: ImageVector? = null,
    modifier: Modifier = Modifier,
    action: (@Composable () -> Unit)? = null,
) {
    val scheme = PrismTheme.colors
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 32.dp, vertical = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        if (icon != null) {
            Box(
                modifier = Modifier
                    .size(56.dp)
                    .clip(PrismShape.lg)
                    .background(LocalSurfaceLevel.current.next.colorOf(scheme)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = scheme.onSurfaceVariant,
                    modifier = Modifier.size(26.dp),
                )
            }
        }
        Text(
            text = title,
            style = PrismTypography.headline,
            color = scheme.onSurface,
            textAlign = TextAlign.Center,
        )
        if (!subtitle.isNullOrBlank()) {
            Text(
                text = subtitle,
                style = PrismTypography.subheadline,
                color = scheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
        }
        action?.let {
            Spacer(Modifier.height(4.dp))
            it()
        }
    }
}
