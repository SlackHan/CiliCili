package com.lanhan.cilicili.ui.search

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.lanhan.cilicili.domain.model.AggregatedMagnetItem
import com.lanhan.cilicili.domain.model.DateRangeFilter
import com.lanhan.cilicili.domain.model.MinSizeFilter
import com.lanhan.cilicili.domain.model.SearchFacetFilter
import com.lanhan.cilicili.domain.model.SizeUnit
import com.lanhan.cilicili.domain.parser.SizeParser
import com.lanhan.cilicili.domain.search.SearchResultProcessor
import com.lanhan.cilicili.ui.components.CiliIcons
import com.lanhan.cilicili.ui.prism.LocalSurfaceLevel
import com.lanhan.cilicili.ui.prism.PrismBottomSheet
import com.lanhan.cilicili.ui.prism.PrismDivider
import com.lanhan.cilicili.ui.prism.PrismDropdownItem
import com.lanhan.cilicili.ui.prism.PrismDropdownMenu
import com.lanhan.cilicili.ui.prism.PrismPillChip
import com.lanhan.cilicili.ui.prism.PrismSearchField
import com.lanhan.cilicili.ui.prism.PrismSelectionCheck
import com.lanhan.cilicili.ui.prism.PrismShape
import com.lanhan.cilicili.ui.prism.PrismTonalButton
import com.lanhan.cilicili.ui.prism.PrismTypography
import com.lanhan.cilicili.ui.prism.prismPopupAnchor
import com.lanhan.cilicili.ui.prism.rememberPrismPopupAnchor
import com.lanhan.cilicili.ui.theme.PrismTheme
import java.time.Instant
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.util.Locale

private const val ONE_KB = 1024L
private const val ONE_MB = 1024L * 1024L
private const val ONE_GB = 1024L * 1024L * 1024L
private const val END_OF_DAY_OFFSET_MS = 86_400_000L - 1L
private val DATE_LABEL_FMT = DateTimeFormatter.ISO_LOCAL_DATE

internal fun sanitizeDecimalInput(raw: String): String {
    val out = StringBuilder(raw.length)
    var seenDot = false
    for (ch in raw) {
        if (ch.isDigit()) {
            out.append(ch)
        } else if (ch == '.' && !seenDot) {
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

private fun pickUnitForBound(bytes: Long?): SizeUnit = when {
    bytes == null -> SizeUnit.GB
    bytes >= ONE_GB -> SizeUnit.GB
    bytes >= ONE_MB -> SizeUnit.MB
    else -> SizeUnit.KB
}

private fun formatNumberForUnit(bytes: Long, unit: SizeUnit): String {
    val value = bytes.toDouble() / unit.bytesPerUnit.toDouble()
    return if (value % 1.0 == 0.0) {
        value.toLong().toString()
    } else {
        String.format(Locale.US, "%.2f", value).trimEnd('0').trimEnd('.')
    }
}

private fun formatUtcDate(epochMs: Long): String =
    Instant.ofEpochMilli(epochMs).atOffset(ZoneOffset.UTC).toLocalDate().format(DATE_LABEL_FMT)

internal fun activeFilterChipLabels(facets: SearchFacetFilter): List<Pair<String, String>> {
    val chips = mutableListOf<Pair<String, String>>()
    if (facets.secondaryQuery.isNotBlank()) chips.add("query" to facets.secondaryQuery.trim())
    if (facets.excludeQuery.isNotBlank()) chips.add("exclude" to "不含 ${facets.excludeQuery.trim()}")
    if (facets.minSizeBytes != null || facets.maxSizeBytes != null) {
        val label = when {
            facets.minSizeBytes != null && facets.maxSizeBytes != null ->
                "${formatUserSizeBound(facets.minSizeBytes)}–${formatUserSizeBound(facets.maxSizeBytes)}"
            facets.minSizeBytes != null -> "≥ ${formatUserSizeBound(facets.minSizeBytes)}"
            else -> "≤ ${formatUserSizeBound(facets.maxSizeBytes!!)}"
        }
        chips.add("size" to label)
    } else if (facets.minSizeFilter != MinSizeFilter.ALL) {
        chips.add("size" to facets.minSizeFilter.label)
    }
    if (facets.startDateMs != null || facets.endDateMs != null) {
        val label = when {
            facets.startDateMs != null && facets.endDateMs != null ->
                "${formatUtcDate(facets.startDateMs)} – ${formatUtcDate(facets.endDateMs)}"
            facets.startDateMs != null -> "≥ ${formatUtcDate(facets.startDateMs)}"
            else -> "≤ ${formatUtcDate(facets.endDateMs!!)}"
        }
        chips.add("date" to label)
    } else if (facets.dateRange != DateRangeFilter.ALL) {
        chips.add("date" to facets.dateRange.label)
    }
    if (facets.multiSourceOnly) chips.add("multi" to "仅多站")
    if (facets.withSeedersOnly) chips.add("seed" to "有做种")
    return chips
}

internal fun removeActiveFilterChip(facets: SearchFacetFilter, key: String): SearchFacetFilter = when (key) {
    "query" -> facets.copy(secondaryQuery = "")
    "exclude" -> facets.copy(excludeQuery = "")
    "size" -> facets.copy(minSizeBytes = null, maxSizeBytes = null, minSizeFilter = MinSizeFilter.ALL)
    "date" -> facets.copy(dateRange = DateRangeFilter.ALL, startDateMs = null, endDateMs = null)
    "multi" -> facets.copy(multiSourceOnly = false)
    "seed" -> facets.copy(withSeedersOnly = false)
    else -> facets
}

private enum class DatePickerTarget { START, END }

@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)
@Composable
internal fun SearchFilterBottomSheet(
    initialFacets: SearchFacetFilter,
    relevantItems: List<AggregatedMagnetItem>,
    isSearching: Boolean,
    hasAnyMultiSource: Boolean,
    hasAnySeeders: Boolean,
    missingDateCount: Int,
    onApply: (SearchFacetFilter) -> Unit,
    onDismiss: () -> Unit,
) {
    PrismBottomSheet(onDismissRequest = onDismiss) {
        val scheme = PrismTheme.colors
        val initMinBytes = initialFacets.minSizeBytes
            ?: initialFacets.minSizeFilter.takeIf { it != MinSizeFilter.ALL }?.minBytes
        val initMaxBytes = initialFacets.maxSizeBytes
        val initMinUnit = remember { pickUnitForBound(initMinBytes) }
        val initMaxUnit = remember { pickUnitForBound(initMaxBytes) }

        var draft by remember { mutableStateOf(initialFacets) }
        var minUnit by remember { mutableStateOf(initMinUnit) }
        var maxUnit by remember { mutableStateOf(initMaxUnit) }
        var minInput by remember {
            mutableStateOf(initMinBytes?.let { formatNumberForUnit(it, initMinUnit) }.orEmpty())
        }
        var maxInput by remember {
            mutableStateOf(initMaxBytes?.let { formatNumberForUnit(it, initMaxUnit) }.orEmpty())
        }
        var activeDatePicker by remember { mutableStateOf<DatePickerTarget?>(null) }

        val effectiveDraft = remember(draft, minInput, maxInput, minUnit, maxUnit) {
            draft.copy(
                minSizeFilter = MinSizeFilter.ALL,
                minSizeBytes = parseSizeInUnit(minInput, minUnit),
                maxSizeBytes = parseSizeInUnit(maxInput, maxUnit),
            )
        }
        val invalidSizeRange = effectiveDraft.minSizeBytes != null &&
            effectiveDraft.maxSizeBytes != null &&
            effectiveDraft.minSizeBytes > effectiveDraft.maxSizeBytes
        val invalidDateRange = effectiveDraft.startDateMs != null &&
            effectiveDraft.endDateMs != null &&
            effectiveDraft.startDateMs > effectiveDraft.endDateMs
        val hasRangeError = invalidSizeRange || invalidDateRange
        val liveCount = remember(relevantItems, effectiveDraft) {
            SearchResultProcessor.countMatchingFacets(relevantItems, effectiveDraft)
        }
        val hasDateFilter = effectiveDraft.dateRange != DateRangeFilter.ALL ||
            effectiveDraft.startDateMs != null ||
            effectiveDraft.endDateMs != null
        val hasTrustToggles = hasAnyMultiSource || draft.multiSourceOnly || hasAnySeeders || draft.withSeedersOnly

        fun resetDraftOnly() {
            draft = SearchFacetFilter(selectedSiteNames = draft.selectedSiteNames)
            minInput = ""
            maxInput = ""
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 22.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Text(text = "筛选", style = PrismTypography.title3, color = scheme.onSurface)

            FilterSection(title = "关键词") {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    PrismSearchField(
                        value = draft.secondaryQuery,
                        onValueChange = { draft = draft.copy(secondaryQuery = it) },
                        placeholder = "包含词",
                        modifier = Modifier.weight(1f),
                        height = 40.dp,
                        containerColor = LocalSurfaceLevel.current.next.colorOf(scheme),
                        showLeadingIcon = false,
                        imeAction = ImeAction.Next,
                    )
                    PrismSearchField(
                        value = draft.excludeQuery,
                        onValueChange = { draft = draft.copy(excludeQuery = it) },
                        placeholder = "排除词",
                        modifier = Modifier.weight(1f),
                        height = 40.dp,
                        containerColor = LocalSurfaceLevel.current.next.colorOf(scheme),
                        showLeadingIcon = false,
                        imeAction = ImeAction.Done,
                    )
                }
            }

            FilterSection(
                title = "体积",
                hint = if (invalidSizeRange) "最小 > 最大" else null,
                hintIsError = invalidSizeRange,
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    SizeBoundInputPill(
                        value = minInput,
                        onValueChange = { minInput = sanitizeDecimalInput(it) },
                        placeholder = "最小",
                        unit = minUnit,
                        onSelectUnit = { minUnit = it },
                        imeAction = ImeAction.Next,
                        modifier = Modifier.weight(1f),
                    )
                    Text(text = "–", style = PrismTypography.bodyMedium, color = scheme.onSurfaceVariant)
                    SizeBoundInputPill(
                        value = maxInput,
                        onValueChange = { maxInput = sanitizeDecimalInput(it) },
                        placeholder = "最大",
                        unit = maxUnit,
                        onSelectUnit = { maxUnit = it },
                        imeAction = ImeAction.Done,
                        modifier = Modifier.weight(1f),
                    )
                }
            }

            FilterSection(
                title = "时间",
                hint = when {
                    invalidDateRange -> "开始 > 结束"
                    hasDateFilter && missingDateCount > 0 -> "不含 $missingDateCount 条无日期"
                    else -> null
                },
                hintIsError = invalidDateRange,
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        val hasCustom = draft.startDateMs != null || draft.endDateMs != null
                        DateRangeFilter.entries.forEach { range ->
                            PrismPillChip(
                                text = range.label,
                                selected = !hasCustom && draft.dateRange == range,
                                onClick = {
                                    draft = draft.copy(dateRange = range, startDateMs = null, endDateMs = null)
                                },
                                height = 33.dp,
                            )
                        }
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        DateBoundPill(
                            label = draft.startDateMs?.let(::formatUtcDate) ?: "开始",
                            isSet = draft.startDateMs != null,
                            modifier = Modifier.weight(1f),
                            onClick = { activeDatePicker = DatePickerTarget.START },
                            onClear = { draft = draft.copy(startDateMs = null) },
                        )
                        Text(text = "–", style = PrismTypography.bodyMedium, color = scheme.onSurfaceVariant)
                        DateBoundPill(
                            label = draft.endDateMs?.let(::formatUtcDate) ?: "结束",
                            isSet = draft.endDateMs != null,
                            modifier = Modifier.weight(1f),
                            onClick = { activeDatePicker = DatePickerTarget.END },
                            onClear = { draft = draft.copy(endDateMs = null) },
                        )
                    }
                }
            }

            if (hasTrustToggles) {
                FilterSection(title = "可信度") {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        if (hasAnyMultiSource || draft.multiSourceOnly) {
                            PrismPillChip(
                                text = "仅多站",
                                selected = draft.multiSourceOnly,
                                onClick = { draft = draft.copy(multiSourceOnly = !draft.multiSourceOnly) },
                                height = 33.dp,
                            )
                        }
                        if (hasAnySeeders || draft.withSeedersOnly) {
                            PrismPillChip(
                                text = "有做种",
                                selected = draft.withSeedersOnly,
                                onClick = { draft = draft.copy(withSeedersOnly = !draft.withSeedersOnly) },
                                height = 33.dp,
                            )
                        }
                    }
                }
            }

            PrismDivider(insetStart = 0.dp, insetEnd = 0.dp)

            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                PrismTonalButton(
                    text = "重置",
                    onClick = ::resetDraftOnly,
                    enabled = effectiveDraft.activeFacetCount > 0,
                    height = 46.dp,
                )
                ApplyCountButton(
                    liveCount = liveCount,
                    isSearching = isSearching,
                    enabled = !hasRangeError && (liveCount > 0 || effectiveDraft.activeFacetCount == 0),
                    modifier = Modifier.weight(1f),
                    onClick = {
                        onApply(effectiveDraft)
                        onDismiss()
                    },
                )
            }
        }

        activeDatePicker?.let { target ->
            val initialMs = if (target == DatePickerTarget.START) draft.startDateMs else draft.endDateMs
            val pickerState = rememberDatePickerState(initialSelectedDateMillis = initialMs)
            DatePickerDialog(
                onDismissRequest = { activeDatePicker = null },
                confirmButton = {
                    TextButton(
                        onClick = {
                            pickerState.selectedDateMillis?.let { utcDayMs ->
                                draft = if (target == DatePickerTarget.START) {
                                    draft.copy(dateRange = DateRangeFilter.ALL, startDateMs = utcDayMs)
                                } else {
                                    draft.copy(
                                        dateRange = DateRangeFilter.ALL,
                                        endDateMs = utcDayMs + END_OF_DAY_OFFSET_MS,
                                    )
                                }
                            }
                            activeDatePicker = null
                        },
                    ) { Text("确定") }
                },
                dismissButton = {
                    TextButton(onClick = { activeDatePicker = null }) { Text("取消") }
                },
            ) {
                DatePicker(state = pickerState)
            }
        }
    }
}

@Composable
private fun SizeBoundInputPill(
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
private fun DateBoundPill(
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
private fun ApplyCountButton(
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
private fun FilterSection(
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
