package com.lanhan.cilicili.ui.prism

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.lanhan.cilicili.ui.components.CiliIcons
import com.lanhan.cilicili.ui.theme.PrismTheme
import kotlin.math.min

/**
 * Borderless filled capsule search input matching iOS / FlClash search bars,
 * with subtle focus tint shift and animated clear button.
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
    showLeadingIcon: Boolean = true,
    keyboardType: KeyboardType = KeyboardType.Text,
    imeAction: ImeAction = ImeAction.Search,
    onImeAction: () -> Unit = {},
    useGlass: Boolean = false,
) {
    val scheme = PrismTheme.colors
    val glassEnabled = LocalLiquidGlassEnabled.current
    var focused by remember { mutableStateOf(false) }
    val baseBg = containerColor ?: LocalSurfaceLevel.current.next.colorOf(scheme)
    val animatedBg by animateColorAsState(
        targetValue = if (focused && !scheme.isDark) {
            scheme.surfaceBright
        } else {
            baseBg
        },
        animationSpec = spring(stiffness = 460f),
        label = "searchFieldBg",
    )

    val innerRow: @Composable () -> Unit = {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(height)
                .padding(start = 14.dp, end = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            if (leading != null) {
                leading()
            } else if (showLeadingIcon) {
                Icon(
                    imageVector = CiliIcons.Search,
                    contentDescription = null,
                    tint = if (focused) scheme.primary else scheme.onSurfaceVariant,
                    modifier = Modifier.size(17.dp),
                )
            }

            BasicTextField(
                value = value,
                onValueChange = onValueChange,
                modifier = Modifier
                    .weight(1f)
                    .onFocusChanged { focused = it.isFocused },
                singleLine = true,
                textStyle = PrismTypography.callout.copy(color = scheme.onSurface),
                cursorBrush = SolidColor(scheme.primary),
                keyboardOptions = KeyboardOptions(
                    keyboardType = keyboardType,
                    imeAction = imeAction,
                ),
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

            AnimatedVisibility(
                visible = value.isNotEmpty(),
                enter = fadeIn(tween(120)) + scaleIn(initialScale = 0.65f, animationSpec = spring(dampingRatio = 0.7f)),
                exit = fadeOut(tween(100)) + scaleOut(targetScale = 0.65f),
            ) {
                Box(
                    modifier = Modifier
                        .size(20.dp)
                        .clip(CircleShape)
                        .background(scheme.onSurfaceVariant.copy(alpha = 0.22f))
                        .clickable { onValueChange("") },
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = CiliIcons.Close,
                        contentDescription = "清除",
                        tint = scheme.onSurface,
                        modifier = Modifier.size(11.dp),
                    )
                }
            }
        }
    }

    if (useGlass && glassEnabled) {
        PrismGlassSurface(
            modifier = modifier.height(height),
            shape = PrismShape.full,
            kind = LiquidGlassKind.Pill,
            useLiveBackdrop = true,
            shadowElevation = if (scheme.isDark) 5.dp else 4.dp,
        ) {
            innerRow()
        }
    } else {
        Box(
            modifier = modifier
                .height(height)
                .prismSoftShadow(
                    elevation = if (focused) 2.dp else 0.dp,
                    shape = PrismShape.full,
                    isDark = scheme.isDark,
                    ambientAlpha = 0.05f,
                    spotAlpha = 0.06f,
                )
                .clip(PrismShape.full)
                .background(animatedBg),
        ) {
            innerRow()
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
    visualTransformation: VisualTransformation = VisualTransformation.None,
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
            visualTransformation = visualTransformation,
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
 * Smooth shimmer placeholder brush calibrated for light & dark surface ladders.
 */
@Composable
fun rememberPrismShimmerBrush(): Brush {
    val scheme = PrismTheme.colors
    val base = if (scheme.isDark) {
        Color.White.copy(alpha = 0.06f)
    } else {
        Color.Black.copy(alpha = 0.055f)
    }
    val highlight = if (scheme.isDark) {
        Color.White.copy(alpha = 0.14f)
    } else {
        Color.Black.copy(alpha = 0.11f)
    }
    val transition = rememberInfiniteTransition(label = "prismShimmer")
    val progress by transition.animateFloat(
        initialValue = -0.5f,
        targetValue = 1.5f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1250, easing = LinearEasing),
            repeatMode = RepeatMode.Restart,
        ),
        label = "shimmerOffset",
    )
    return Brush.linearGradient(
        colors = listOf(base, highlight, base),
        start = Offset(progress * 600f, 0f),
        end = Offset(progress * 600f + 360f, 180f),
    )
}
