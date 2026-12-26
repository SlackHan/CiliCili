package com.lanhan.cilicili.ui.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.lanhan.cilicili.BuildConfig
import com.lanhan.cilicili.domain.parser.MagnetNormalizer
import com.lanhan.cilicili.domain.update.ReleaseInfo
import com.lanhan.cilicili.ui.prism.PrismAlertDialog
import com.lanhan.cilicili.ui.prism.PrismCard
import com.lanhan.cilicili.ui.prism.PrismFilledTextField
import com.lanhan.cilicili.ui.prism.PrismShape
import com.lanhan.cilicili.ui.prism.PrismSwitch
import com.lanhan.cilicili.ui.prism.PrismTonalButton
import com.lanhan.cilicili.ui.prism.PrismTypography
import com.lanhan.cilicili.ui.prism.parseHexColor
import com.lanhan.cilicili.ui.prism.toHexRgbString
import com.lanhan.cilicili.ui.theme.PrismTheme

@Composable
internal fun CustomSeedColorDialog(
    initialArgb: Long,
    onDismiss: () -> Unit,
    onConfirm: (Long) -> Unit,
) {
    val scheme = PrismTheme.colors
    var hexText by remember(initialArgb) { mutableStateOf(initialArgb.toHexRgbString()) }
    val parsedColor = parseHexColor(hexText)

    PrismAlertDialog(
        onDismissRequest = onDismiss,
        title = "自定义主色",
        content = {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .clip(PrismShape.md)
                        .background(parsedColor?.let { Color(it) } ?: scheme.surfaceContainerHighest),
                )
                PrismFilledTextField(
                    value = hexText,
                    onValueChange = { hexText = it.take(9) },
                    placeholder = "#007AFF",
                    textStyle = PrismTypography.codeFootnote,
                    modifier = Modifier.weight(1f),
                )
            }
            if (hexText.isNotBlank() && parsedColor == null) {
                Text(
                    text = "色值格式无效，请输入 #RRGGBB。",
                    style = PrismTypography.caption1,
                    color = scheme.error,
                )
            }
        },
        confirmText = "应用",
        confirmEnabled = parsedColor != null,
        onConfirm = { parsedColor?.let(onConfirm) },
    )
}

@Composable
internal fun ReleaseUpdateDialog(
    release: ReleaseInfo,
    onDismiss: () -> Unit,
    onDownload: (ReleaseInfo) -> Unit,
) {
    val scheme = PrismTheme.colors
    val subtitle = buildString {
        append("当前 v${BuildConfig.VERSION_NAME} → 最新 ${release.tagName}")
        if (release.publishedAt.length >= 10) {
            append(" · ${release.publishedAt.take(10)}")
        }
    }

    PrismAlertDialog(
        onDismissRequest = onDismiss,
        title = "发现新版本 v${release.versionName}",
        message = subtitle,
        content = {
            if (release.title.isNotBlank() && release.title != release.tagName) {
                Text(
                    text = release.title,
                    style = PrismTypography.calloutMedium.copy(fontWeight = FontWeight.SemiBold),
                    color = scheme.onSurface,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            PrismCard(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 84.dp, max = 240.dp),
                shape = PrismShape.md,
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState())
                        .padding(12.dp),
                ) {
                    Text(
                        text = release.changelog,
                        style = PrismTypography.footnote,
                        color = scheme.onSurface,
                    )
                }
            }
        },
        confirmText = "下载 APK",
        dismissText = "稍后",
        onConfirm = { onDownload(release) },
    )
}

@Composable
internal fun ConfirmActionDialog(
    title: String,
    message: String,
    confirmText: String,
    isDestructive: Boolean = true,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit,
) {
    PrismAlertDialog(
        onDismissRequest = onDismiss,
        title = title,
        message = message,
        confirmText = confirmText,
        confirmDestructive = isDestructive,
        dismissText = "取消",
        onConfirm = onConfirm,
    )
}

@Composable
internal fun CustomTrackersDialog(
    initialRaw: String,
    onDismiss: () -> Unit,
    onSave: (String) -> Unit,
) {
    val scheme = PrismTheme.colors
    var text by remember(initialRaw) { mutableStateOf(initialRaw) }
    val validCount = remember(text) { MagnetNormalizer.parseTrackerList(text).size }

    PrismAlertDialog(
        onDismissRequest = onDismiss,
        title = "自定义 Tracker 列表",
        content = {
            PrismFilledTextField(
                value = text,
                onValueChange = { text = it },
                placeholder = "每行一个 udp:// / https:// / wss:// 地址",
                singleLine = false,
                minHeight = 148.dp,
                maxLines = 10,
                textStyle = PrismTypography.codeFootnote,
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = if (text.isBlank()) "留空使用内置默认" else "有效地址：$validCount 条",
                    style = PrismTypography.caption1,
                    color = scheme.onSurfaceVariant,
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    PrismTonalButton(
                        text = "填入默认",
                        onClick = { text = MagnetNormalizer.DEFAULT_PUBLIC_TRACKERS.joinToString("\n") },
                        height = 30.dp,
                    )
                    PrismTonalButton(
                        text = "清空",
                        onClick = { text = "" },
                        height = 30.dp,
                    )
                }
            }
        },
        confirmText = "保存",
        onConfirm = { onSave(text) },
    )
}

@Composable
internal fun ImportJsonRulesModal(
    onDismiss: () -> Unit,
    onConfirm: (rawText: String, replaceAll: Boolean) -> Unit,
) {
    val scheme = PrismTheme.colors
    var rawText by remember { mutableStateOf("") }
    var replaceAll by remember { mutableStateOf(false) }

    PrismAlertDialog(
        onDismissRequest = onDismiss,
        title = "粘贴导入规则 JSON",
        content = {
            PrismFilledTextField(
                value = rawText,
                onValueChange = { rawText = it },
                placeholder = "粘贴 site JSON 数组或单条对象…",
                singleLine = false,
                minHeight = 148.dp,
                maxLines = 10,
                textStyle = PrismTypography.codeFootnote,
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(PrismShape.md)
                    .clickable { replaceAll = !replaceAll }
                    .padding(vertical = 4.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "覆盖现有公开规则",
                    style = PrismTypography.footnoteMedium,
                    color = scheme.onSurface,
                )
                PrismSwitch(checked = replaceAll, onCheckedChange = { replaceAll = it })
            }
        },
        confirmText = "导入",
        confirmEnabled = rawText.isNotBlank(),
        onConfirm = { onConfirm(rawText, replaceAll) },
    )
}

@Composable
internal fun ExportBackupOptionsDialog(
    onDismiss: () -> Unit,
    onConfirm: (includeSecrets: Boolean) -> Unit,
) {
    val scheme = PrismTheme.colors
    var includeSecrets by remember { mutableStateOf(false) }

    PrismAlertDialog(
        onDismissRequest = onDismiss,
        title = "导出配置备份",
        message = "将当前全部应用设置与常用筛选词库保存为 JSON 文件。",
        content = {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(PrismShape.md)
                    .clickable { includeSecrets = !includeSecrets }
                    .padding(vertical = 4.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "包含代理账号与密码",
                    style = PrismTypography.footnoteMedium,
                    color = if (includeSecrets) scheme.warning else scheme.onSurface,
                )
                PrismSwitch(checked = includeSecrets, onCheckedChange = { includeSecrets = it })
            }
        },
        confirmText = "选择位置保存",
        dismissText = "取消",
        onConfirm = { onConfirm(includeSecrets) },
    )
}
