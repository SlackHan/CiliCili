package com.lanhan.cilicili.ui.search

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.Crossfade
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.lanhan.cilicili.domain.model.SortOption
import com.lanhan.cilicili.ui.components.CiliIcons
import com.lanhan.cilicili.ui.prism.LocalSurfaceLevel
import com.lanhan.cilicili.ui.prism.PrismCard
import com.lanhan.cilicili.ui.prism.PrismDivider
import com.lanhan.cilicili.ui.prism.PrismGroupedSection
import com.lanhan.cilicili.ui.prism.PrismListRow
import com.lanhan.cilicili.ui.prism.PrismPillChip
import com.lanhan.cilicili.ui.prism.PrismShape
import com.lanhan.cilicili.ui.prism.PrismTypography
import com.lanhan.cilicili.ui.prism.prismPopupAnchor
import com.lanhan.cilicili.ui.prism.rememberPrismPopupAnchor
import com.lanhan.cilicili.ui.theme.PrismTheme

@Composable
internal fun SearchHomeBody(
    state: SearchUiState,
    showSortMenu: Boolean,
    dockClearance: androidx.compose.ui.unit.Dp,
    onToggleSortMenu: (Boolean) -> Unit,
    onQueryChange: (String) -> Unit,
    onSubmitSearch: () -> Unit,
    onToggleIncognito: () -> Unit,
    onSelectOrToggleSort: (SortOption) -> Unit,
    onClickHistory: (String) -> Unit,
    onDeleteHistory: (String) -> Unit,
    onClearHistory: () -> Unit,
) {
    val scheme = PrismTheme.colors
    val haptic = LocalHapticFeedback.current
    val stealth = state.incognitoMode

    val cardColor by animateColorAsState(
        targetValue = if (stealth) scheme.stealthWash else LocalSurfaceLevel.current.next.colorOf(scheme),
        animationSpec = spring(stiffness = 380f),
        label = "heroCardColor",
    )

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(top = 18.dp, bottom = dockClearance),
        verticalArrangement = Arrangement.spacedBy(22.dp),
    ) {
        // Minimal Hero Search Command Stage (zero layout shift on stealth toggle)
        item(key = "home_hero_card") {
            // Strict iOS 26 separation: content cards remain pure matte borderless surfaces.
            PrismCard(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp),
                shape = PrismShape.xxl,
                colorOverride = cardColor,
                shadowElevation = 8.dp,
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    val hasQuery = state.query.isNotEmpty()
                    val submitInteraction = remember { MutableInteractionSource() }
                    val submitPressed by submitInteraction.collectIsPressedAsState()
                    val submitScale by animateFloatAsState(
                        targetValue = if (submitPressed) 0.89f else 1f,
                        animationSpec = spring(dampingRatio = 0.62f, stiffness = 560f),
                        label = "heroSubmitScale",
                    )

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(52.dp)
                            .clip(PrismShape.full)
                            .background(LocalSurfaceLevel.current.next.colorOf(scheme))
                            .padding(start = 18.dp, end = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        SearchLeadingGlyph(incognitoMode = stealth)

                        BasicTextField(
                            value = state.query,
                            onValueChange = onQueryChange,
                            modifier = Modifier.weight(1f),
                            singleLine = true,
                            textStyle = PrismTypography.bodyMedium.copy(color = scheme.onSurface),
                            cursorBrush = SolidColor(if (stealth) scheme.stealthInk else scheme.primary),
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                            keyboardActions = KeyboardActions(onSearch = { onSubmitSearch() }),
                            decorationBox = { inner ->
                                Box(contentAlignment = Alignment.CenterStart) {
                                    if (state.query.isEmpty()) {
                                        Crossfade(
                                            targetState = stealth,
                                            animationSpec = tween(200),
                                            label = "homePlaceholder",
                                        ) { isStealth ->
                                            Text(
                                                text = if (isStealth) "无痕搜索…" else "搜索…",
                                                style = PrismTypography.body,
                                                color = if (isStealth) {
                                                    scheme.stealthInk.copy(alpha = 0.78f)
                                                } else {
                                                    scheme.onSurfaceVariant
                                                },
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                            )
                                        }
                                    }
                                    inner()
                                }
                            },
                        )

                        AnimatedVisibility(
                            visible = hasQuery,
                            enter = fadeIn(tween(120)) + scaleIn(initialScale = 0.65f, animationSpec = spring(dampingRatio = 0.7f)),
                            exit = fadeOut(tween(100)) + scaleOut(targetScale = 0.65f),
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(22.dp)
                                    .clip(CircleShape)
                                    .background(scheme.onSurfaceVariant.copy(alpha = 0.22f))
                                    .clickable { onQueryChange("") },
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

                        Box(
                            modifier = Modifier
                                .size(40.dp)
                                .scale(submitScale)
                                .clip(CircleShape)
                                .background(
                                    if (stealth) scheme.stealthInk else scheme.primary,
                                )
                                .clickable(
                                    interactionSource = submitInteraction,
                                    indication = null,
                                    onClick = onSubmitSearch,
                                ),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = CiliIcons.Search,
                                contentDescription = "搜索",
                                tint = if (stealth) {
                                    if (scheme.isDark) Color(0xFF101322) else Color.White
                                } else {
                                    scheme.onPrimary
                                },
                                modifier = Modifier.size(18.dp),
                            )
                        }
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 2.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        val stealthInteraction = remember { MutableInteractionSource() }
                        val stealthPressed by stealthInteraction.collectIsPressedAsState()
                        val stealthScale by animateFloatAsState(
                            targetValue = if (stealthPressed) 0.90f else 1f,
                            animationSpec = spring(dampingRatio = 0.62f, stiffness = 560f),
                            label = "stealthToggleScale",
                        )
                        val stealthBg by animateColorAsState(
                            targetValue = if (stealth) {
                                scheme.stealthInk
                            } else {
                                LocalSurfaceLevel.current.next.colorOf(scheme)
                            },
                            animationSpec = spring(stiffness = 440f),
                            label = "stealthToggleBg",
                        )
                        Box(
                            modifier = Modifier
                                .size(36.dp)
                                .scale(stealthScale)
                                .clip(CircleShape)
                                .background(stealthBg)
                                .clickable(
                                    interactionSource = stealthInteraction,
                                    indication = null,
                                    onClick = {
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        onToggleIncognito()
                                    },
                                ),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = CiliIcons.Incognito,
                                contentDescription = "无痕模式",
                                tint = if (stealth) {
                                    if (scheme.isDark) Color(0xFF101322) else Color.White
                                } else {
                                    scheme.onSurfaceVariant
                                },
                                modifier = Modifier.size(18.dp),
                            )
                        }

                        Box {
                            val sortAnchor = rememberPrismPopupAnchor()
                            PrismPillChip(
                                text = state.sortOption.displayLabel(state.sortAscending),
                                selected = false,
                                onClick = { onToggleSortMenu(true) },
                                leadingIcon = CiliIcons.Sort,
                                height = 36.dp,
                                modifier = Modifier.prismPopupAnchor(sortAnchor),
                            )
                            SortDropdownMenu(
                                expanded = showSortMenu,
                                selected = state.sortOption,
                                ascending = state.sortAscending,
                                onDismiss = { onToggleSortMenu(false) },
                                onSelectOrToggle = onSelectOrToggleSort,
                                anchor = sortAnchor,
                                alignEnd = false,
                            )
                        }

                        Spacer(Modifier.weight(1f))

                        if (state.signalBars.isNotEmpty()) {
                            NodeSignalBars(
                                bars = state.signalBars,
                                modifier = Modifier.padding(end = 4.dp),
                            )
                        }
                    }
                }
            }
        }

        // Recent Search History (Inset Grouped Section)
        if (state.history.isNotEmpty()) {
            item(key = "home_history_section") {
                PrismGroupedSection(
                    title = "近期",
                    trailing = {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            StealthModeBadge(visible = stealth)
                            Text(
                                text = "清空",
                                style = PrismTypography.footnoteMedium.copy(fontWeight = FontWeight.SemiBold),
                                color = scheme.primary,
                                modifier = Modifier
                                    .clip(PrismShape.full)
                                    .clickable(onClick = onClearHistory)
                                    .padding(horizontal = 8.dp, vertical = 2.dp),
                            )
                        }
                    },
                ) {
                    state.history.forEachIndexed { idx, kw ->
                        if (idx > 0) {
                            PrismDivider(insetStart = 52.dp, insetEnd = 16.dp)
                        }
                        PrismListRow(
                            title = kw,
                            leading = {
                                Box(
                                    modifier = Modifier.size(24.dp),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Icon(
                                        imageVector = CiliIcons.History,
                                        contentDescription = null,
                                        tint = scheme.onSurfaceVariant,
                                        modifier = Modifier.size(18.dp),
                                    )
                                }
                            },
                            trailing = {
                                Box(
                                    modifier = Modifier
                                        .size(30.dp)
                                        .clip(CircleShape)
                                        .clickable { onDeleteHistory(kw) },
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Icon(
                                        imageVector = CiliIcons.Close,
                                        contentDescription = "删除",
                                        tint = scheme.onSurfaceVariant.copy(alpha = 0.72f),
                                        modifier = Modifier.size(14.dp),
                                    )
                                }
                            },
                            onClick = { onClickHistory(kw) },
                        )
                    }
                }
            }
        }
    }
}
