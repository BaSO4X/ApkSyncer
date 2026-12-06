package com.example.miuixdemo.ui

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.rememberScrollState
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.miuixdemo.data.DiffFilter
import com.example.miuixdemo.data.SortOrder
import top.yukonga.miuix.kmp.basic.Button
import top.yukonga.miuix.kmp.basic.ButtonDefaults
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.CardDefaults
import top.yukonga.miuix.kmp.basic.Checkbox
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.theme.MiuixTheme
import androidx.compose.ui.state.ToggleableState

/**
 * 页面底色必须是灰的（surface = #F7F7F7），卡片是白的（surfaceContainer = White）。
 *
 * 之前写反了：页面用了 background(白)、卡片用了 surface(灰)，所以整体观感是白底灰卡。
 * 现在统一从 [PageBackground] / [CardBackground] 取色，避免再次写错。
 */
val PageBackground: Color
    @Composable get() = MiuixTheme.colorScheme.surface

val CardBackground: Color
    @Composable get() = MiuixTheme.colorScheme.surfaceContainer

/**
 * 通用白色卡片容器：左右 12dp、底部 8dp 间距。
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
        colors = CardDefaults.defaultColors(color = CardBackground),
    ) {
        Column(content = content)
    }
}

/** 小号按钮 */
@Composable
fun MiuixSmallButton(
    text: String,
    onClick: () -> Unit,
    enabled: Boolean = true,
    primary: Boolean = true,
) {
    val haptic = androidx.compose.ui.platform.LocalHapticFeedback.current
    Button(
        onClick = {
            haptic.performHapticFeedback(
                androidx.compose.ui.hapticfeedback.HapticFeedbackType.SegmentTick,
            )
            onClick()
        },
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
        Text(text = text, style = MiuixTheme.textStyles.button)
    }
}

/**
 * 顶部快照卡片。
 *
 * 左侧：快照时间戳 / 来源设备
 * 右下：导出快照 + 扫描快照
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
        colors = CardDefaults.defaultColors(color = CardBackground),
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
 * 应用差异条目 —— 每个应用独立一张白卡。
 *
 * 点击行为修好了：以前 Checkbox 的 onClick 和 Card 的 onClick 互相打架，
 * 导致状态反转两次、看起来永远选不上。现在只由 Card 的 onClick 驱动，
 * Checkbox 传 onClick = null（纯展示），避免双重触发。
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
    val haptic = androidx.compose.ui.platform.LocalHapticFeedback.current
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp)
            .padding(bottom = 8.dp),
        insideMargin = PaddingValues(horizontal = 14.dp, vertical = 12.dp),
        colors = CardDefaults.defaultColors(color = CardBackground),
        onClick = {
            haptic.performHapticFeedback(
                androidx.compose.ui.hapticfeedback.HapticFeedbackType.SegmentTick,
            )
            onToggle()
        },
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
            // onClick = null：只显示状态，点击由外层 Card 统一处理
            Checkbox(
                state = if (selected) ToggleableState.On else ToggleableState.Off,
                onClick = null,
            )
        }
    }
}

/** MiShare 清单文件卡片 */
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
        colors = CardDefaults.defaultColors(color = CardBackground),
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
            MiuixSmallButton(text = "对比", onClick = onCompare, primary = true)
        }
    }
}

/** 筛选卡片：一排小胶囊，带触感 */
@Composable
fun FilterCard(
    current: DiffFilter,
    counts: Map<DiffFilter, Int>,
    onSelect: (DiffFilter) -> Unit,
) {
    val haptic = androidx.compose.ui.platform.LocalHapticFeedback.current
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp)
            .padding(bottom = 8.dp),
        insideMargin = PaddingValues(horizontal = 14.dp, vertical = 12.dp),
        colors = CardDefaults.defaultColors(color = CardBackground),
    ) {
        Column {
            Text(
                text = "显示",
                style = MiuixTheme.textStyles.footnote1,
                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
            )
            Spacer(Modifier.height(8.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                DiffFilter.entries.forEach { f ->
                    val count = counts[f] ?: 0
                    SelectChip(
                        text = "${f.label} $count",
                        selected = current == f,
                        onClick = {
                            if (current != f) {
                                haptic.performHapticFeedback(
                                    androidx.compose.ui.hapticfeedback.HapticFeedbackType.SegmentTick,
                                )
                                onSelect(f)
                            }
                        },
                    )
                }
            }
        }
    }
}

/** 排序卡片：同样带触感 */
@Composable
fun SortCard(
    current: SortOrder,
    onSelect: (SortOrder) -> Unit,
) {
    val haptic = androidx.compose.ui.platform.LocalHapticFeedback.current
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp)
            .padding(bottom = 8.dp),
        insideMargin = PaddingValues(horizontal = 14.dp, vertical = 12.dp),
        colors = CardDefaults.defaultColors(color = CardBackground),
    ) {
        Column {
            Text(
                text = "排序",
                style = MiuixTheme.textStyles.footnote1,
                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
            )
            Spacer(Modifier.height(8.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                SortOrder.entries.forEach { o ->
                    SelectChip(
                        text = o.label,
                        selected = current == o,
                        onClick = {
                            if (current != o) {
                                haptic.performHapticFeedback(
                                    androidx.compose.ui.hapticfeedback.HapticFeedbackType.SegmentTick,
                                )
                                onSelect(o)
                            }
                        },
                    )
                }
            }
        }
    }
}

/** 可选中的小胶囊 */
@Composable
private fun SelectChip(
    text: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    Card(
        modifier = Modifier,
        insideMargin = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
        colors = CardDefaults.defaultColors(
            color = if (selected) {
                MiuixTheme.colorScheme.primary
            } else {
                MiuixTheme.colorScheme.secondaryContainer
            },
        ),
        onClick = onClick,
    ) {
        Text(
            text = text,
            style = MiuixTheme.textStyles.footnote1,
            fontWeight = if (selected) FontWeight.Medium else FontWeight.Normal,
            color = if (selected) {
                MiuixTheme.colorScheme.onPrimary
            } else {
                MiuixTheme.colorScheme.onSurface
            },
        )
    }
}




