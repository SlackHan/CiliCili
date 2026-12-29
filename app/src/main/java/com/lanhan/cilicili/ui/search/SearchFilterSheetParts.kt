package com.lanhan.cilicili.ui.search

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.lanhan.cilicili.domain.model.DateRangeFilter
import com.lanhan.cilicili.domain.model.MinSizeFilter
import com.lanhan.cilicili.domain.model.SavedFilterTerm
import com.lanhan.cilicili.domain.model.SavedFilterTermCodec
import com.lanhan.cilicili.domain.model.SearchFacetFilter
import com.lanhan.cilicili.domain.model.SizeUnit
import com.lanhan.cilicili.domain.parser.SizeParser
import com.lanhan.cilicili.ui.components.CiliIcons
import com.lanhan.cilicili.ui.prism.LocalSurfaceLevel
import com.lanhan.cilicili.ui.prism.PrismDropdownItem
import com.lanhan.cilicili.ui.prism.PrismDropdownMenu
import com.lanhan.cilicili.ui.prism.PrismSearchField
import com.lanhan.cilicili.ui.prism.PrismSelectionCheck
import com.lanhan.cilicili.ui.prism.PrismShape
import com.lanhan.cilicili.ui.prism.PrismTypography
import com.lanhan.cilicili.ui.prism.prismPopupAnchor
import com.lanhan.cilicili.ui.prism.rememberPrismPopupAnchor
import com.lanhan.cilicili.ui.theme.PrismTheme
import java.time.Instant
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.util.Locale

internal const val ONE_KB = 1024L
internal const val ONE_MB = 1024L * 1024L
internal const val ONE_GB = 1024L * 1024L * 1024L
internal const val END_OF_DAY_OFFSET_MS = 86_400_000L - 1L
private val DATE_LABEL_FMT = DateTimeFormatter.ISO_LOCAL_DATE

internal fun sanitizeDecimalInput(raw: String): String {
    val out = StringBuilder(raw.length)
    var seenDot = false
    for (ch in raw) {
        if (ch.isDigit()) out.append(ch)
        else if (ch == '.' && !seenDot) {
            out.append('.')
            seenDot = true
        }
    }
    return out.toString()
}

internal fun parseSizeInUnit(raw: String, unit: SizeUnit): Long? {
    val value = raw.trim().toDoubleOrNull() ?: return null
    if (value <= 0.0) return null
    return (value * unit.bytesPerUnit).toLong().takeIf { it > 0L }
}

internal fun formatUserSizeBound(bytes: Long): String {
    val tb = 1024L * ONE_GB
    return when {
        bytes % tb == 0L -> "${bytes / tb}T"
        bytes % ONE_GB == 0L -> "${bytes / ONE_GB}G"
        bytes % ONE_MB == 0L -> "${bytes / ONE_MB}M"
        bytes % ONE_KB == 0L -> "${bytes / ONE_KB}K"
        else -> SizeParser.formatBytes(bytes).replace(" ", "")
    }
}

internal fun pickUnitForBound(bytes: Long?): SizeUnit = when {
    bytes == null -> SizeUnit.GB
    bytes >= ONE_GB -> SizeUnit.GB
    bytes >= ONE_MB -> SizeUnit.MB
    else -> SizeUnit.KB
}

internal fun formatNumberForUnit(bytes: Long, unit: SizeUnit): String {
    val value = bytes.toDouble() / unit.bytesPerUnit.toDouble()
    return if (value % 1.0 == 0.0) value.toLong().toString()
    else String.format(Locale.US, "%.2f", value).trimEnd('0').trimEnd('.')
}

internal fun formatUtcDate(epochMs: Long): String =
    Instant.ofEpochMilli(epochMs).atOffset(ZoneOffset.UTC).toLocalDate().format(DATE_LABEL_FMT)

internal fun activeFilterChipLabels(
    facets: SearchFacetFilter,
    savedTerms: List<SavedFilterTerm> = emptyList(),
): List<Triple<String, String, Boolean>> {
    val pinnedKeys = savedTerms.filter { it.pinned }.mapTo(HashSet()) { it.term.lowercase() }
    val chips = mutableListOf<Triple<String, String, Boolean>>()
    SavedFilterTermCodec.splitTokens(facets.secondaryQuery).forEach { token ->
        chips.add(Triple("inc:$token", token, token.lowercase() in pinnedKeys))
    }
    SavedFilterTermCodec.splitTokens(facets.excludeQuery).forEach { token ->
        chips.add(Triple("exc:$token", "不含 $token", token.lowercase() in pinnedKeys))
    }
    if (facets.minSizeBytes != null || facets.maxSizeBytes != null) {
        val label = when {
            facets.minSizeBytes != null && facets.maxSizeBytes != null ->
                "${formatUserSizeBound(facets.minSizeBytes)}–${formatUserSizeBound(facets.maxSizeBytes)}"
            facets.minSizeBytes != null -> "≥ ${formatUserSizeBound(facets.minSizeBytes)}"
            else -> "≤ ${formatUserSizeBound(facets.maxSizeBytes!!)}"
        }
        chips.add(Triple("size", label, false))
    } else if (facets.minSizeFilter != MinSizeFilter.ALL) {
        chips.add(Triple("size", facets.minSizeFilter.label, false))
    }
    if (facets.startDateMs != null || facets.endDateMs != null) {
        val label = when {
            facets.startDateMs != null && facets.endDateMs != null ->
                "${formatUtcDate(facets.startDateMs)} – ${formatUtcDate(facets.endDateMs)}"
            facets.startDateMs != null -> "≥ ${formatUtcDate(facets.startDateMs)}"
            else -> "≤ ${formatUtcDate(facets.endDateMs!!)}"
        }
        chips.add(Triple("date", label, false))
    } else if (facets.dateRange != DateRangeFilter.ALL) {
        chips.add(Triple("date", facets.dateRange.label, false))
    }
    if (facets.multiSourceOnly) chips.add(Triple("multi", "仅多站", false))
    if (facets.withSeedersOnly) chips.add(Triple("seed", "有做种", false))
    facets.selectedResolutions.forEach { chips.add(Triple("res:$it", it, false)) }
    facets.selectedSources.forEach { chips.add(Triple("src:$it", it, false)) }
    facets.selectedMediaTypes.forEach { chips.add(Triple("media:$it", it, false)) }
    facets.selectedCategories.forEach { chips.add(Triple("cat:$it", it, false)) }
    if (facets.chineseSubtitleOnly) chips.add(Triple("zhsub", "中字", false))
    return chips
}

internal fun removeActiveFilterChip(facets: SearchFacetFilter, key: String): SearchFacetFilter = when {
    key == "query" -> facets.copy(secondaryQuery = "")
    key == "exclude" -> facets.copy(excludeQuery = "")
    key.startsWith("inc:") -> {
        val target = key.removePrefix("inc:").lowercase()
        val kept = SavedFilterTermCodec.splitTokens(facets.secondaryQuery).filterNot { it.lowercase() == target }
        facets.copy(secondaryQuery = SavedFilterTermCodec.joinTokens(kept))
    }
    key.startsWith("exc:") -> {
        val target = key.removePrefix("exc:").lowercase()
        val kept = SavedFilterTermCodec.splitTokens(facets.excludeQuery).filterNot { it.lowercase() == target }
        facets.copy(excludeQuery = SavedFilterTermCodec.joinTokens(kept))
    }
    key == "size" -> facets.copy(minSizeBytes = null, maxSizeBytes = null, minSizeFilter = MinSizeFilter.ALL)
    key == "date" -> facets.copy(dateRange = DateRangeFilter.ALL, startDateMs = null, endDateMs = null)
    key == "multi" -> facets.copy(multiSourceOnly = false)
    key == "seed" -> facets.copy(withSeedersOnly = false)
    key.startsWith("res:") -> facets.copy(selectedResolutions = facets.selectedResolutions - key.removePrefix("res:"))
    key.startsWith("src:") -> facets.copy(selectedSources = facets.selectedSources - key.removePrefix("src:"))
    key.startsWith("media:") -> facets.copy(selectedMediaTypes = facets.selectedMediaTypes - key.removePrefix("media:"))
    key.startsWith("cat:") -> facets.copy(selectedCategories = facets.selectedCategories - key.removePrefix("cat:"))
    key == "zhsub" -> facets.copy(chineseSubtitleOnly = false)
    else -> facets
}

@OptIn(ExperimentalLayoutApi::class, ExperimentalFoundationApi::class)
@Composable
internal fun FilterTermBuilderSection(
    title: String,
    placeholder: String,
    isExclude: Boolean,
    inputValue: String,
    onInputChange: (String) -> Unit,
    activeTokens: List<String>,
    savedTerms: List<SavedFilterTerm>,
    onAddInput: () -> Unit,
    onToggleToken: (String) -> Unit,
    onTogglePin: (String) -> Unit,
    onFlipPolarity: (SavedFilterTerm) -> Unit,
    onDeleteSaved: (String) -> Unit,
) {
    val scheme = PrismTheme.colors
    val haptic = LocalHapticFeedback.current
    val activeKeys = remember(activeTokens) { activeTokens.mapTo(HashSet()) { it.lowercase() } }
    val savedKeys = remember(savedTerms) { savedTerms.mapTo(HashSet()) { it.term.lowercase() } }
    val displayItems = remember(savedTerms, activeTokens, isExclude) {
        val extras = activeTokens
            .filter { it.lowercase() !in savedKeys }
            .map { SavedFilterTerm(term = it, isExclude = isExclude, pinned = false) }
        savedTerms + extras
    }
    val hasInput = inputValue.trim().isNotEmpty()
    val addBg by animateColorAsState(
        targetValue = if (hasInput) scheme.primary else LocalSurfaceLevel.current.next.colorOf(scheme),
        animationSpec = spring(stiffness = 440f),
        label = "termAddBg",
    )
    val addFg by animateColorAsState(
        targetValue = if (hasInput) scheme.onPrimary else scheme.onSurfaceVariant,
        animationSpec = spring(stiffness = 440f),
        label = "termAddFg",
    )

    FilterSection(
        title = title,
        hint = if (displayItems.isNotEmpty()) "长按管理" else null,
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                PrismSearchField(
                    value = inputValue,
                    onValueChange = onInputChange,
                    placeholder = placeholder,
                    modifier = Modifier.weight(1f),
                    height = 38.dp,
                    containerColor = LocalSurfaceLevel.current.next.colorOf(scheme),
                    showLeadingIcon = false,
                    imeAction = ImeAction.Done,
                    onImeAction = onAddInput,
                )
                Box(
                    modifier = Modifier
                        .size(38.dp)
                        .clip(CircleShape)
                        .background(addBg)
                        .clickable(enabled = hasInput, onClick = onAddInput),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = CiliIcons.Plus,
                        contentDescription = "添加",
                        tint = addFg,
                        modifier = Modifier.size(17.dp),
                    )
                }
            }

            if (displayItems.isNotEmpty()) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    displayItems.forEach { item ->
                        val selected = item.term.lowercase() in activeKeys
                        val saved = item.term.lowercase() in savedKeys
                        var menuOpen by remember(item.term) { mutableStateOf(false) }
                        val anchor = rememberPrismPopupAnchor()
                        val chipBg by animateColorAsState(
                            targetValue = if (selected) scheme.primary else LocalSurfaceLevel.current.next.colorOf(scheme),
                            animationSpec = spring(stiffness = 440f),
                            label = "termChipBg",
                        )
                        val chipFg by animateColorAsState(
                            targetValue = if (selected) scheme.onPrimary else scheme.onSurface,
                            animationSpec = spring(stiffness = 440f),
                            label = "termChipFg",
                        )

                        Box {
                            Row(
                                modifier = Modifier
                                    .prismPopupAnchor(anchor)
                                    .height(32.dp)
                                    .clip(PrismShape.full)
                                    .background(chipBg)
                                    .combinedClickable(
                                        onClick = { onToggleToken(item.term) },
                                        onLongClick = {
                                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                            menuOpen = true
                                        },
                                    )
                                    .padding(horizontal = 12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp),
                            ) {
                                if (item.pinned) {
                                    Box(
                                        modifier = Modifier
                                            .size(6.dp)
                                            .clip(CircleShape)
                                            .background(if (selected) scheme.onPrimary else scheme.primary),
                                    )
                                }
                                Text(
                                    text = item.term,
                                    style = PrismTypography.footnoteMedium.copy(
                                        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                                    ),
                                    color = chipFg,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }

                            PrismDropdownMenu(
                                expanded = menuOpen,
                                onDismissRequest = { menuOpen = false },
                                anchor = anchor,
                                alignEnd = false,
                            ) {
                                PrismDropdownItem(
                                    text = if (item.pinned) "取消常驻" else "设为常驻",
                                    leadingIcon = CiliIcons.Sparkle,
                                    selected = item.pinned,
                                    onClick = {
                                        onTogglePin(item.term)
                                        menuOpen = false
                                    },
                                )
                                PrismDropdownItem(
                                    text = if (isExclude) "改为包含" else "改为排除",
                                    leadingIcon = CiliIcons.Sort,
                                    onClick = {
                                        onFlipPolarity(item)
                                        menuOpen = false
                                    },
                                )
                                PrismDropdownItem(
                                    text = if (saved) "删除" else "移除",
                                    leadingIcon = CiliIcons.Trash,
                                    textColor = scheme.destructive,
                                    onClick = {
                                        if (saved) onDeleteSaved(item.term)
                                        if (selected) onToggleToken(item.term)
                                        menuOpen = false
                                    },
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun SizeBoundInputPill(
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    unit: SizeUnit,
    onSelectUnit: (SizeUnit) -> Unit,
    imeAction: ImeAction,
    modifier: Modifier = Modifier,
) {
    val scheme = PrismTheme.colors
    var unitMenuOpen by remember { mutableStateOf(false) }
    val unitAnchor = rememberPrismPopupAnchor()
    val bg = LocalSurfaceLevel.current.next.colorOf(scheme)
    val chipBg = LocalSurfaceLevel.current.next.next.colorOf(scheme)

    Row(
        modifier = modifier
            .height(40.dp)
            .clip(PrismShape.full)
            .background(bg)
            .padding(start = 14.dp, end = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        BasicTextField(
            value = value,
            onValueChange = onValueChange,
            modifier = Modifier.weight(1f),
            singleLine = true,
            textStyle = PrismTypography.tabularFootnote.copy(
                color = scheme.onSurface,
                fontWeight = FontWeight.Medium,
            ),
            cursorBrush = SolidColor(scheme.primary),
            keyboardOptions = KeyboardOptions(
                keyboardType = KeyboardType.Decimal,
                imeAction = imeAction,
            ),
            decorationBox = { inner ->
                Box(contentAlignment = Alignment.CenterStart) {
                    if (value.isEmpty()) {
                        Text(
                            text = placeholder,
                            style = PrismTypography.callout,
                            color = scheme.onSurfaceVariant,
                            maxLines = 1,
                        )
                    }
                    inner()
                }
            },
        )
        Box {
            Box(
                modifier = Modifier
                    .prismPopupAnchor(unitAnchor)
                    .height(30.dp)
                    .clip(PrismShape.full)
                    .background(chipBg)
                    .clickable { unitMenuOpen = true }
                    .padding(horizontal = 10.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = unit.label,
                    style = PrismTypography.caption2.copy(fontWeight = FontWeight.SemiBold),
                    color = scheme.onSurface,
                    maxLines = 1,
                )
            }
            PrismDropdownMenu(
                expanded = unitMenuOpen,
                onDismissRequest = { unitMenuOpen = false },
                anchor = unitAnchor,
                alignEnd = true,
            ) {
                SizeUnit.entries.forEach { option ->
                    PrismDropdownItem(
                        text = option.label,
                        selected = option == unit,
                        trailing = { PrismSelectionCheck(selected = option == unit) },
                        onClick = {
                            onSelectUnit(option)
                            unitMenuOpen = false
                        },
                    )
                }
            }
        }
    }
}

@Composable
internal fun DateBoundPill(
    label: String,
    isSet: Boolean,
    onClick: () -> Unit,
    onClear: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val scheme = PrismTheme.colors
    Row(
        modifier = modifier
            .height(38.dp)
            .clip(PrismShape.full)
            .background(LocalSurfaceLevel.current.next.colorOf(scheme))
            .clickable(onClick = onClick)
            .padding(start = 14.dp, end = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(
            text = label,
            style = PrismTypography.tabularFootnote.copy(
                fontWeight = if (isSet) FontWeight.SemiBold else FontWeight.Normal,
            ),
            color = if (isSet) scheme.onSurface else scheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        if (isSet) {
            Box(
                modifier = Modifier
                    .size(18.dp)
                    .clip(CircleShape)
                    .background(scheme.onSurfaceVariant.copy(alpha = 0.22f))
                    .clickable(onClick = onClear),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = CiliIcons.Close,
                    contentDescription = "清除",
                    tint = scheme.onSurface,
                    modifier = Modifier.size(10.dp),
                )
            }
        }
    }
}

@Composable
internal fun ApplyCountButton(
    liveCount: Int,
    isSearching: Boolean,
    enabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val scheme = PrismTheme.colors
    val bg = if (enabled) scheme.primary else LocalSurfaceLevel.current.next.colorOf(scheme)
    val fg = if (enabled) scheme.onPrimary else scheme.onSurfaceVariant.copy(alpha = 0.65f)
    Box(
        modifier = modifier
            .height(46.dp)
            .clip(PrismShape.full)
            .background(bg)
            .clickable(enabled = enabled, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            if (isSearching) {
                CircularProgressIndicator(
                    modifier = Modifier.size(14.dp),
                    strokeWidth = 2.dp,
                    color = fg,
                )
            }
            AnimatedContent(
                targetState = liveCount,
                transitionSpec = {
                    (fadeIn(tween(150)) + slideInVertically { it / 3 }) togetherWith
                        (fadeOut(tween(110)) + slideOutVertically { -it / 3 })
                },
                label = "applyLiveCount",
            ) { count ->
                Text(
                    text = if (count > 0) "查看 $count 条" else "无结果 (0)",
                    style = PrismTypography.calloutMedium.copy(fontWeight = FontWeight.SemiBold),
                    color = fg,
                    maxLines = 1,
                )
            }
        }
    }
}

@Composable
internal fun FilterSection(
    title: String,
    hint: String? = null,
    hintIsError: Boolean = false,
    content: @Composable () -> Unit,
) {
    val scheme = PrismTheme.colors
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = title,
                style = PrismTypography.footnoteMedium.copy(fontWeight = FontWeight.SemiBold),
                color = scheme.onSurfaceVariant,
            )
            if (hint != null) {
                Text(
                    text = hint,
                    style = PrismTypography.caption1,
                    color = if (hintIsError) scheme.error else scheme.onSurfaceVariant.copy(alpha = 0.72f),
                )
            }
        }
        content()
    }
}
