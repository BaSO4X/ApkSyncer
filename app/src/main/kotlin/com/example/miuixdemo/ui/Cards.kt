package com.example.miuixdemo.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import top.yukonga.miuix.kmp.basic.Button
import top.yukonga.miuix.kmp.basic.ButtonDefaults
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.CardDefaults
import top.yukonga.miuix.kmp.basic.Checkbox
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.theme.MiuixTheme

/**
 * 通用「白色卡片容器」。
 *
 * 按需求：每一项都放进独立卡片，卡片之间留 8dp，
 * 背景是页面浅灰、卡片是白色，形成清晰的分隔感。
 */
@Composable
fun MiuixCardBox(
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    Card(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp)
            .padding(bottom = 8.dp),
        insideMargin = PaddingValues(16.dp),
        colors = CardDefaults.defaultColors(
            color = MiuixTheme.colorScheme.surface,
        ),
    ) {
        Column(content = content)
    }
}

/** 小号按钮，用于卡片内的次要操作 */
@Composable
fun MiuixSmallButton(
    text: String,
    onClick: () -> Unit,
    enabled: Boolean = true,
    primary: Boolean = true,
) {
    Button(
        onClick = onClick,
        enabled = enabled,
        cornerRadius = 18.dp,
        minHeight = 36.dp,
        minWidth = 88.dp,
        insideMargin = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
        colors = if (primary) {
            ButtonDefaults.buttonColorsPrimary()
        } else {
            ButtonDefaults.buttonColors()
        },
    ) {
        Text(
            text = text,
            style = MiuixTheme.textStyles.button,
        )
    }
}

/**
 * 快照信息卡片（页面最顶部那个大框）。
 *
 * 左侧：快照时间戳 + 来源设备
 * 右下：导出当前快照 / 扫描快照
 */
@Composable
fun SnapshotCard(
    exportedAtText: String,
    deviceName: String,
    onExport: () -> Unit,
    onScan: () -> Unit,
    exporting: Boolean = false,
    scanning: Boolean = false,
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp)
            .padding(top = 8.dp, bottom = 8.dp),
        insideMargin = PaddingValues(16.dp),
        colors = CardDefaults.defaultColors(
            color = MiuixTheme.colorScheme.surface,
        ),
    ) {
        Column {
            Text(
                text = "当前快照时间戳",
                style = MiuixTheme.textStyles.footnote1,
                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
            )
            Text(
                text = exportedAtText,
                style = MiuixTheme.textStyles.title4,
                fontWeight = FontWeight.Bold,
            )
            Spacer(Modifier.height(6.dp))
            Text(
                text = "来源设备",
                style = MiuixTheme.textStyles.footnote1,
                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
            )
            Text(
                text = deviceName,
                style = MiuixTheme.textStyles.title4,
                fontWeight = FontWeight.Bold,
            )

            Spacer(Modifier.height(14.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End,
            ) {
                MiuixSmallButton(
                    text = if (exporting) "导出中..." else "导出快照",
                    onClick = onExport,
                    enabled = !exporting,
                    primary = false,
                )
                Spacer(Modifier.width(8.dp))
                MiuixSmallButton(
                    text = if (scanning) "扫描中..." else "扫描快照",
                    onClick = onScan,
                    enabled = !scanning,
                    primary = true,
                )
            }
        }
    }
}

/**
 * 应用差异条目 —— 每个应用独立一张卡片。
 *
 * 左侧：图标 + 应用名 + 包名 + 本机/对方版本
 * 右侧：勾选按钮
 */
@Composable
fun DiffAppCard(
    label: String,
    packageName: String,
    localVersion: String,
    remoteVersion: String,
    tagText: String,
    tagIsLocal: Boolean,
    selected: Boolean,
    onToggle: () -> Unit,
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp)
            .padding(bottom = 8.dp),
        insideMargin = PaddingValues(horizontal = 14.dp, vertical = 12.dp),
        colors = CardDefaults.defaultColors(
            color = MiuixTheme.colorScheme.surface,
        ),
        onClick = onToggle,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            AppIcon(
                packageName = packageName,
                size = 40.dp,
                modifier = Modifier.padding(end = 10.dp),
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = label,
                    style = MiuixTheme.textStyles.title4,
                    fontWeight = FontWeight.Medium,
                )
                Text(
                    text = packageName,
                    style = MiuixTheme.textStyles.footnote2,
                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                )
                Spacer(Modifier.height(3.dp))
                Text(
                    text = "本机 $localVersion  ·  对方 $remoteVersion",
                    style = MiuixTheme.textStyles.footnote1,
                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    text = tagText,
                    style = MiuixTheme.textStyles.footnote2,
                    color = if (tagIsLocal) {
                        MiuixTheme.colorScheme.primary
                    } else {
                        MiuixTheme.colorScheme.error
                    },
                )
            }
            Spacer(Modifier.width(8.dp))
            Checkbox(
                state = if (selected) ToggleableState.On else ToggleableState.Off,
                onClick = onToggle,
            )
        }
    }
}

/** MiShare 里扫到的清单文件卡片：左侧信息，右侧「对比」按钮 */
@Composable
fun ManifestFileCard(
    fileName: String,
    sizeText: String,
    timeText: String,
    onCompare: () -> Unit,
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp)
            .padding(bottom = 8.dp),
        insideMargin = PaddingValues(horizontal = 14.dp, vertical = 12.dp),
        colors = CardDefaults.defaultColors(
            color = MiuixTheme.colorScheme.surface,
        ),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = fileName,
                    style = MiuixTheme.textStyles.title4,
                    fontWeight = FontWeight.Medium,
                    maxLines = 2,
                )
                Spacer(Modifier.height(3.dp))
                Text(
                    text = sizeText + "  ·  " + timeText,
                    style = MiuixTheme.textStyles.footnote1,
                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                )
            }
            Spacer(Modifier.width(10.dp))
            MiuixSmallButton(
                text = "对比",
                onClick = onCompare,
                enabled = true,
                primary = true,
            )
        }
    }
}
