package com.lanhan.cilicili.ui.settings

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.lanhan.cilicili.domain.model.SavedFilterTerm
import com.lanhan.cilicili.ui.components.CiliIcons
import com.lanhan.cilicili.ui.prism.LocalSurfaceLevel
import com.lanhan.cilicili.ui.prism.PrismBottomSheet
import com.lanhan.cilicili.ui.prism.PrismCard
import com.lanhan.cilicili.ui.prism.PrismDivider
import com.lanhan.cilicili.ui.prism.PrismEmptyState
import com.lanhan.cilicili.ui.prism.PrismFilledButton
import com.lanhan.cilicili.ui.prism.PrismFilledTextField
import com.lanhan.cilicili.ui.prism.PrismSegmentedControl
import com.lanhan.cilicili.ui.prism.PrismSelectionCheck
import com.lanhan.cilicili.ui.prism.PrismShape
import com.lanhan.cilicili.ui.prism.PrismTonalButton
import com.lanhan.cilicili.ui.prism.PrismTypography
import com.lanhan.cilicili.ui.theme.PrismTheme

private data class InstalledDownloader(
    val packageName: String,
    val label: String,
)

private fun queryMagnetDownloaders(context: Context): List<InstalledDownloader> {
    val pm = context.packageManager
    val probe = Intent(Intent.ACTION_VIEW, Uri.parse("magnet:?xt=urn:btih:0000000000000000000000000000000000000000"))
    val resolved = runCatching {
        pm.queryIntentActivities(probe, 0)
    }.getOrDefault(emptyList())
    return resolved
        .mapNotNull { info ->
            val pkg = info.activityInfo?.packageName?.trim()?.takeIf { it.isNotEmpty() } ?: return@mapNotNull null
            val label = runCatching { info.loadLabel(pm).toString() }.getOrDefault(pkg).ifBlank { pkg }
            InstalledDownloader(packageName = pkg, label = label)
        }
        .distinctBy { it.packageName }
        .sortedBy { it.label.lowercase() }
}

internal fun resolveDownloaderLabel(context: Context, packageName: String): String {
    val pkg = packageName.trim()
    if (pkg.isEmpty()) return "系统默认"
    return queryMagnetDownloaders(context).firstOrNull { it.packageName == pkg }?.label ?: pkg
}

@Composable
internal fun SavedFilterTermsSheet(
    terms: List<SavedFilterTerm>,
    onAddTerm: (String, Boolean) -> Unit,
    onTogglePin: (String) -> Unit,
    onFlipPolarity: (String) -> Unit,
    onDeleteTerm: (String) -> Unit,
    onClearAll: () -> Unit,
    onDismiss: () -> Unit,
) {
    val scheme = PrismTheme.colors
    var input by remember { mutableStateOf("") }
    var isExclude by remember { mutableStateOf(false) }

    PrismBottomSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "常用筛选词库 (${terms.size})",
                    style = PrismTypography.title3,
                    color = scheme.onSurface,
                )
                if (terms.isNotEmpty()) {
                    PrismTonalButton(
                        text = "清空",
                        onClick = onClearAll,
                        height = 30.dp,
                        contentColor = scheme.destructive,
                    )
                }
            }

            PrismSegmentedControl(
                options = listOf(false to "包含词", true to "排除词"),
                selected = isExclude,
                onSelect = { isExclude = it },
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                PrismFilledTextField(
                    value = input,
                    onValueChange = { input = it },
                    placeholder = if (isExclude) "如 camrip 抢先版" else "如 2160p 4K",
                    modifier = Modifier.weight(1f),
                )
                PrismFilledButton(
                    text = "添加",
                    onClick = {
                        if (input.isNotBlank()) {
                            onAddTerm(input, isExclude)
                            input = ""
                        }
                    },
                    enabled = input.isNotBlank(),
                    height = 40.dp,
                )
            }

            if (terms.isEmpty()) {
                PrismEmptyState(
                    icon = CiliIcons.Filter,
                    title = "暂无常用词",
                    subtitle = "添加后可在每次搜索时快速筛选，或设为常驻自动生效",
                )
            } else {
                PrismCard(shape = PrismShape.listGroup) {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 360.dp),
                    ) {
                        itemsIndexed(terms, key = { _, item -> item.term.lowercase() }) { idx, item ->
                            if (idx > 0) PrismDivider(insetStart = 14.dp, insetEnd = 14.dp)
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 14.dp, vertical = 10.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = item.term,
                                        style = PrismTypography.bodyMedium,
                                        color = scheme.onSurface,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    Text(
                                        text = buildString {
                                            append(if (item.isExclude) "排除" else "包含")
                                            if (item.pinned) append(" · 常驻")
                                        },
                                        style = PrismTypography.caption1,
                                        color = if (item.pinned) scheme.primary else scheme.onSurfaceVariant,
                                    )
                                }
                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    PrismTonalButton(
                                        text = if (item.pinned) "取消常驻" else "常驻",
                                        onClick = { onTogglePin(item.term) },
                                        height = 28.dp,
                                    )
                                    PrismTonalButton(
                                        text = if (item.isExclude) "改包含" else "改排除",
                                        onClick = { onFlipPolarity(item.term) },
                                        height = 28.dp,
                                    )
                                    Box(
                                        modifier = Modifier
                                            .size(28.dp)
                                            .clip(CircleShape)
                                            .background(LocalSurfaceLevel.current.next.colorOf(scheme))
                                            .clickable { onDeleteTerm(item.term) },
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Icon(
                                            imageVector = CiliIcons.Trash,
                                            contentDescription = "删除",
                                            tint = scheme.destructive,
                                            modifier = Modifier.size(14.dp),
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun DownloaderPickerSheet(
    currentPackage: String,
    onSelect: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    val scheme = PrismTheme.colors
    val context = LocalContext.current
    val apps = remember(context) { queryMagnetDownloaders(context) }
    var customPkg by remember(currentPackage) { mutableStateOf(currentPackage) }

    PrismBottomSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                text = "选择目标下载器",
                style = PrismTypography.title3,
                color = scheme.onSurface,
            )

            PrismCard(shape = PrismShape.listGroup) {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 300.dp),
                ) {
                    item(key = "default_system") {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onSelect("") }
                                .padding(horizontal = 16.dp, vertical = 13.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column {
                                Text("系统默认", style = PrismTypography.bodyMedium, color = scheme.onSurface)
                                Text("交由系统弹窗选择磁力应用", style = PrismTypography.caption1, color = scheme.onSurfaceVariant)
                            }
                            PrismSelectionCheck(selected = currentPackage.isBlank())
                        }
                    }
                    itemsIndexed(apps, key = { _, app -> app.packageName }) { _, app ->
                        PrismDivider(insetStart = 16.dp, insetEnd = 16.dp)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onSelect(app.packageName) }
                                .padding(horizontal = 16.dp, vertical = 12.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(app.label, style = PrismTypography.bodyMedium, color = scheme.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(app.packageName, style = PrismTypography.codeFootnote, color = scheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                            PrismSelectionCheck(selected = currentPackage == app.packageName)
                        }
                    }
                }
            }

            if (apps.isEmpty()) {
                Text(
                    text = "未检测到已注册 magnet 协议的下载器，也可手动指定包名。",
                    style = PrismTypography.caption1,
                    color = scheme.onSurfaceVariant,
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                PrismFilledTextField(
                    value = customPkg,
                    onValueChange = { customPkg = it },
                    placeholder = "自定义包名（可选）",
                    textStyle = PrismTypography.codeFootnote,
                    modifier = Modifier.weight(1f),
                )
                PrismTonalButton(
                    text = "指定",
                    onClick = { onSelect(customPkg.trim()) },
                    height = 38.dp,
                )
            }
        }
    }
}

@Composable
internal fun CfSessionsSheet(
    hosts: List<String>,
    onRemoveHost: (String) -> Unit,
    onClearAll: () -> Unit,
    onDismiss: () -> Unit,
) {
    val scheme = PrismTheme.colors
    PrismBottomSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "过盾 Cookie 缓存 (${hosts.size})",
                    style = PrismTypography.title3,
                    color = scheme.onSurface,
                )
                if (hosts.isNotEmpty()) {
                    PrismTonalButton(
                        text = "全部清除",
                        onClick = onClearAll,
                        height = 30.dp,
                        contentColor = scheme.destructive,
                    )
                }
            }

            if (hosts.isEmpty()) {
                PrismEmptyState(
                    icon = CiliIcons.Key,
                    title = "暂无缓存站点",
                )
            } else {
                PrismCard(shape = PrismShape.listGroup) {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 360.dp),
                    ) {
                        itemsIndexed(hosts, key = { _, host -> host }) { idx, host ->
                            if (idx > 0) PrismDivider(insetStart = 16.dp, insetEnd = 16.dp)
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp, vertical = 11.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    text = host,
                                    style = PrismTypography.codeFootnote.copy(fontWeight = FontWeight.Medium),
                                    color = scheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f),
                                )
                                PrismTonalButton(
                                    text = "移除",
                                    onClick = { onRemoveHost(host) },
                                    height = 28.dp,
                                    contentColor = scheme.destructive,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
