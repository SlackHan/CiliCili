package com.lanhan.cilicili.ui.search

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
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
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import com.lanhan.cilicili.domain.model.AggregatedMagnetItem
import com.lanhan.cilicili.domain.model.DateRangeFilter
import com.lanhan.cilicili.domain.model.MinSizeFilter
import com.lanhan.cilicili.domain.model.SavedFilterTerm
import com.lanhan.cilicili.domain.model.SavedFilterTermCodec
import com.lanhan.cilicili.domain.model.SearchFacetFilter
import com.lanhan.cilicili.domain.search.SearchResultProcessor
import com.lanhan.cilicili.ui.prism.PrismBottomSheet
import com.lanhan.cilicili.ui.prism.PrismDivider
import com.lanhan.cilicili.ui.prism.PrismPillChip
import com.lanhan.cilicili.ui.prism.PrismTonalButton
import com.lanhan.cilicili.ui.prism.PrismTypography
import com.lanhan.cilicili.ui.theme.PrismTheme

private enum class DatePickerTarget { START, END }

private fun Set<String>.toggleValue(value: String): Set<String> =
    if (value in this) this - value else this + value

@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)
@Composable
internal fun SearchFilterBottomSheet(
    initialFacets: SearchFacetFilter,
    savedTerms: List<SavedFilterTerm>,
    relevantItems: List<AggregatedMagnetItem>,
    isSearching: Boolean,
    hasAnyMultiSource: Boolean,
    hasAnySeeders: Boolean,
    missingDateCount: Int,
    onAddSavedTerm: (String, Boolean) -> Unit,
    onTogglePinTerm: (String) -> Unit,
    onFlipTermPolarity: (String) -> Unit,
    onDeleteSavedTerm: (String) -> Unit,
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
        var includeInput by remember { mutableStateOf("") }
        var excludeInput by remember { mutableStateOf("") }
        var minUnit by remember { mutableStateOf(initMinUnit) }
        var maxUnit by remember { mutableStateOf(initMaxUnit) }
        var minInput by remember {
            mutableStateOf(initMinBytes?.let { formatNumberForUnit(it, initMinUnit) }.orEmpty())
        }
        var maxInput by remember {
            mutableStateOf(initMaxBytes?.let { formatNumberForUnit(it, initMaxUnit) }.orEmpty())
        }
        var activeDatePicker by remember { mutableStateOf<DatePickerTarget?>(null) }

        val activeIncludes = remember(draft.secondaryQuery) {
            SavedFilterTermCodec.splitTokens(draft.secondaryQuery)
        }
        val activeExcludes = remember(draft.excludeQuery) {
            SavedFilterTermCodec.splitTokens(draft.excludeQuery)
        }
        val effectiveIncludes = remember(activeIncludes, includeInput) {
            SavedFilterTermCodec.splitTokens(
                SavedFilterTermCodec.joinTokens(activeIncludes) + " " + includeInput,
            )
        }
        val effectiveExcludes = remember(activeExcludes, excludeInput) {
            SavedFilterTermCodec.splitTokens(
                SavedFilterTermCodec.joinTokens(activeExcludes) + " " + excludeInput,
            )
        }

        val effectiveDraft = remember(draft, effectiveIncludes, effectiveExcludes, minInput, maxInput, minUnit, maxUnit) {
            draft.copy(
                secondaryQuery = SavedFilterTermCodec.joinTokens(effectiveIncludes),
                excludeQuery = SavedFilterTermCodec.joinTokens(effectiveExcludes),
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

        fun toggleToken(token: String, isExclude: Boolean) {
            val key = token.lowercase()
            if (isExclude) {
                val next = if (activeExcludes.any { it.lowercase() == key }) {
                    activeExcludes.filterNot { it.lowercase() == key }
                } else {
                    activeExcludes + token
                }
                draft = draft.copy(excludeQuery = SavedFilterTermCodec.joinTokens(next))
            } else {
                val next = if (activeIncludes.any { it.lowercase() == key }) {
                    activeIncludes.filterNot { it.lowercase() == key }
                } else {
                    activeIncludes + token
                }
                draft = draft.copy(secondaryQuery = SavedFilterTermCodec.joinTokens(next))
            }
        }

        fun commitInput(isExclude: Boolean) {
            val raw = if (isExclude) excludeInput else includeInput
            val tokens = SavedFilterTermCodec.splitTokens(raw)
            if (tokens.isEmpty()) return
            onAddSavedTerm(raw, isExclude)
            if (isExclude) {
                val merged = SavedFilterTermCodec.splitTokens(draft.excludeQuery + " " + raw)
                draft = draft.copy(excludeQuery = SavedFilterTermCodec.joinTokens(merged))
                excludeInput = ""
            } else {
                val merged = SavedFilterTermCodec.splitTokens(draft.secondaryQuery + " " + raw)
                draft = draft.copy(secondaryQuery = SavedFilterTermCodec.joinTokens(merged))
                includeInput = ""
            }
        }

        fun flipPolarityAndSyncDraft(term: SavedFilterTerm) {
            val key = term.term.lowercase()
            val wasActive = if (term.isExclude) {
                activeExcludes.any { it.lowercase() == key }
            } else {
                activeIncludes.any { it.lowercase() == key }
            }
            onFlipTermPolarity(term.term)
            if (wasActive) {
                val nextInc = if (term.isExclude) activeIncludes + term.term else activeIncludes.filterNot { it.lowercase() == key }
                val nextExc = if (term.isExclude) activeExcludes.filterNot { it.lowercase() == key } else activeExcludes + term.term
                draft = draft.copy(
                    secondaryQuery = SavedFilterTermCodec.joinTokens(nextInc),
                    excludeQuery = SavedFilterTermCodec.joinTokens(nextExc),
                )
            }
        }

        fun resetDraftOnly() {
            draft = SearchFacetFilter(selectedSiteNames = draft.selectedSiteNames)
            includeInput = ""
            excludeInput = ""
            minInput = ""
            maxInput = ""
        }

        val savedIncludes = remember(savedTerms) { savedTerms.filter { !it.isExclude } }
        val savedExcludes = remember(savedTerms) { savedTerms.filter { it.isExclude } }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 22.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Text(text = "筛选", style = PrismTypography.title3, color = scheme.onSurface)

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 460.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                FilterTermBuilderSection(
                    title = "包含",
                    placeholder = "添加包含词",
                    isExclude = false,
                    inputValue = includeInput,
                    onInputChange = { includeInput = it },
                    activeTokens = activeIncludes,
                    savedTerms = savedIncludes,
                    onAddInput = { commitInput(isExclude = false) },
                    onToggleToken = { toggleToken(it, isExclude = false) },
                    onTogglePin = onTogglePinTerm,
                    onFlipPolarity = ::flipPolarityAndSyncDraft,
                    onDeleteSaved = onDeleteSavedTerm,
                )

                FilterTermBuilderSection(
                    title = "排除",
                    placeholder = "添加排除词",
                    isExclude = true,
                    inputValue = excludeInput,
                    onInputChange = { excludeInput = it },
                    activeTokens = activeExcludes,
                    savedTerms = savedExcludes,
                    onAddInput = { commitInput(isExclude = true) },
                    onToggleToken = { toggleToken(it, isExclude = true) },
                    onTogglePin = onTogglePinTerm,
                    onFlipPolarity = ::flipPolarityAndSyncDraft,
                    onDeleteSaved = onDeleteSavedTerm,
                )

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

                FilterSection(title = "规格") {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        listOf("4K", "1080p", "720p").forEach { res ->
                            PrismPillChip(
                                text = res,
                                selected = res in draft.selectedResolutions,
                                onClick = {
                                    draft = draft.copy(
                                        selectedResolutions = draft.selectedResolutions.toggleValue(res),
                                    )
                                },
                                height = 33.dp,
                            )
                        }
                        listOf("BluRay", "WEB-DL", "HDR").forEach { src ->
                            PrismPillChip(
                                text = src,
                                selected = src in draft.selectedSources,
                                onClick = {
                                    draft = draft.copy(selectedSources = draft.selectedSources.toggleValue(src))
                                },
                                height = 33.dp,
                            )
                        }
                        PrismPillChip(
                            text = "中字",
                            selected = draft.chineseSubtitleOnly,
                            onClick = { draft = draft.copy(chineseSubtitleOnly = !draft.chineseSubtitleOnly) },
                            height = 33.dp,
                        )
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
