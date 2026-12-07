package com.example.miuixdemo.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.remember
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.rememberScrollState
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.layout.Box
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
import com.example.miuixdemo.data.IgnoreKind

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
 * 两行结构，每行左侧是标签+设备名，右侧按钮紧贴右边缘：
 *   第一行：当前设备  <设备名>            [导出快照]
 *   第二行：来源设备  <对方设备名>        [扫描快照]
 *
 * 不再显示时间戳。
 */
@Composable
fun SnapshotCard(
    deviceName: String,
    sourceDeviceName: String,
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
        insideMargin = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
        colors = CardDefaults.defaultColors(color = CardBackground),
    ) {
        Column {
            // ---- 第一行：当前设备 + 导出 ----
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "当前设备",
                        style = MiuixTheme.textStyles.footnote1,
                        color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                    )
                    Text(
                        text = deviceName.ifBlank { "未命名设备" },
                        style = MiuixTheme.textStyles.title4,
                        fontWeight = FontWeight.Bold,
                    )
                }
                MiuixSmallButton(
                    text = if (exporting) "导出中..." else "导出快照",
                    onClick = onExport,
                    enabled = !exporting,
                    primary = false,
                )
            }

            Spacer(Modifier.height(12.dp))

            // ---- 第二行：来源设备 + 扫描 ----
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "来源设备",
                        style = MiuixTheme.textStyles.footnote1,
                        color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                    )
                    Text(
                        text = sourceDeviceName.ifBlank { "尚未选择" },
                        style = MiuixTheme.textStyles.title4,
                        fontWeight = FontWeight.Bold,
                    )
                }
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
    // 忽略相关
    ignoreKind: IgnoreKind = IgnoreKind.None,
    ignoreDevices: List<String> = emptyList(),
    remoteDeviceName: String? = null,
    onIgnoreGlobal: () -> Unit = {},
    onIgnoreDevice: () -> Unit = {},
    onUnignore: () -> Unit = {},
    readOnlyIgnore: Boolean = false,
) {
    val haptic = androidx.compose.ui.platform.LocalHapticFeedback.current
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp)
            .padding(bottom = 8.dp),
        insideMargin = PaddingValues(horizontal = 14.dp, vertical = 12.dp),
        colors = CardDefaults.defaultColors(color = CardBackground),
        // 整行点击切换选中，并给触感反馈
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
                // 版本号分两行、左对齐。
                // 单边独有时只显示存在的那一边，不留空行。
                val showLocal = localVersion.isNotBlank() && localVersion != "—"
                val showRemote = remoteVersion.isNotBlank() && remoteVersion != "—"
                if (showLocal || showRemote) {
                    Spacer(Modifier.height(3.dp))
                    if (showLocal) {
                        VersionLine("本机", localVersion)
                    }
                    if (showRemote) {
                        VersionLine("对方", remoteVersion)
                    }
                }

                // 分类标签：为空就完全不占位
                if (tagText.isNotBlank()) {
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

                // 忽略状态
                if (ignoreKind != IgnoreKind.None) {
                    Spacer(Modifier.height(2.dp))
                    val desc = when (ignoreKind) {
                        IgnoreKind.Global -> "全局忽略"
                        IgnoreKind.PerDevice ->
                            "已忽略：" + ignoreDevices.joinToString("、")
                        IgnoreKind.None -> ""
                    }
                    Text(
                        text = desc,
                        style = MiuixTheme.textStyles.footnote2,
                        color = MiuixTheme.colorScheme.error,
                    )
                }
            }
            Spacer(Modifier.width(8.dp))
            Checkbox(
                state = if (selected) ToggleableState.On else ToggleableState.Off,
                onClick = null,
            )
        }

        // 忽略操作按钮：
        //   未忽略 -> 只显示「忽略此机型」「全部忽略」（蓝）
        //   已忽略 -> 只显示「取消忽略」（红）
        // 已忽略的条目不再显示两个忽略按钮，那个状态下它们没有意义。
        if (!readOnlyIgnore) {
            Spacer(Modifier.height(10.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                if (ignoreKind == IgnoreKind.None) {
                    IgnoreTextButton(
                        text = "忽略此机型",
                        color = MiuixTheme.colorScheme.primary,
                        enabled = remoteDeviceName != null,
                        onClick = {
                            haptic.performHapticFeedback(
                                androidx.compose.ui.hapticfeedback.HapticFeedbackType.SegmentTick,
                            )
                            onIgnoreDevice()
                        },
                    )
                    IgnoreTextButton(
                        text = "全部忽略",
                        color = MiuixTheme.colorScheme.primary,
                        enabled = true,
                        onClick = {
                            haptic.performHapticFeedback(
                                androidx.compose.ui.hapticfeedback.HapticFeedbackType.SegmentTick,
                            )
                            onIgnoreGlobal()
                        },
                    )
                } else {
                    IgnoreTextButton(
                        text = "取消忽略",
                        color = MiuixTheme.colorScheme.error,
                        enabled = true,
                        onClick = {
                            haptic.performHapticFeedback(
                                androidx.compose.ui.hapticfeedback.HapticFeedbackType.SegmentTick,
                            )
                            onUnignore()
                        },
                    )
                }
            }
        }
    }
}

/**
 * 一行版本信息：左侧固定宽度的标签 + 版本号。
 *
 * 用固定宽度而不是「本机 / 对方」自然宽度，这样两行能严格左对齐。
 */
@Composable
private fun VersionLine(label: String, version: String) {
    Row {
        Text(
            text = label,
            style = MiuixTheme.textStyles.footnote1,
            color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
            modifier = Modifier.width(34.dp),
        )
        Text(
            text = version,
            style = MiuixTheme.textStyles.footnote1,
            color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
        )
    }
}

/**
 * 纯文字按钮，用于卡片底部的忽略操作。
 *
 * 用 Box + clickable 自己实现，而不是套 Button：
 * 三个按钮并排，Button 的最小宽度和内边距会把这一行撑得很难看。
 */
@Composable
private fun IgnoreTextButton(
    text: String,
    color: androidx.compose.ui.graphics.Color,
    enabled: Boolean,
    onClick: () -> Unit,
) {
    Box(
        modifier = Modifier
            .clip(androidx.compose.foundation.shape.RoundedCornerShape(8.dp))
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 6.dp),
    ) {
        Text(
            text = text,
            style = MiuixTheme.textStyles.footnote1,
            color = if (enabled) color else MiuixTheme.colorScheme.disabledOnSurface,
        )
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

/**
 * 筛选栏 —— OS4 Glass 版。
 *
 * 之前是 OS3 样式：白卡片 + TabRowWithContour（带轮廓的胶囊条，选中块白底）。
 * 现在换成 GlassSegmentedTabRow：玻璃材质轨道 + 可拖拽的指示器，
 * 所以外层不再套 Card（玻璃要直接采样页面背景，套一层白卡会把采样挡死）。
 *
 * 关键点：
 *   - backdrop 必须传列表所用的同一个 backdrop，玻璃才能采到列表内容；
 *   - 只有内容滚到顶栏下面时才把 surfaceAlpha 拉到 1，否则在静止态给 0，
 *     这是迁移指南第 3 节 TabRow 那一行的要求，避免顶栏下方凭空多一块毛玻璃。
 *   - GlassSegmentedTabRow 的 backdrop 是非空类型，没有模糊时不能传 null，
 *     只能靠在调用处整体不渲染来处理降级。
 */
@Composable
fun FilterCard(
    current: DiffFilter,
    counts: Map<DiffFilter, Int>,
    onSelect: (DiffFilter) -> Unit,
    backdrop: top.yukonga.miuix.kmp.blur.Backdrop,
    surfaceAlpha: Float = 1f,
    style: top.yukonga.miuix.kmp.material.GlassStyle =
        top.yukonga.miuix.kmp.material.GlassDefaults.Style,
) {
    val haptic = androidx.compose.ui.platform.LocalHapticFeedback.current
    val tabs = remember { DiffFilter.entries.map { it.label } }

    top.yukonga.miuix.kmp.glass.GlassScrollableTabRow(
        tabs = tabs,
        selectedIndex = DiffFilter.entries.indexOf(current).coerceAtLeast(0),
        onSelect = { index ->
            DiffFilter.entries.getOrNull(index)?.let { target ->
                if (target != current) {
                    haptic.performHapticFeedback(
                        androidx.compose.ui.hapticfeedback.HapticFeedbackType.SegmentTick,
                    )
                    onSelect(target)
                }
            }
        },
        backdrop = backdrop,
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp)
            .padding(bottom = 8.dp),
        contentPadding = PaddingValues(horizontal = 4.dp),
        style = style,
        surfaceAlpha = surfaceAlpha,
    )
}
/**
 * 排序卡片 —— 严格按图片样式。
 *
 * 用 OverlayDropdownPreference：点击整行弹出四个选项，
 * 选中的项右侧打勾，这个组件自带触感反馈。
 * 底部再加一条分隔线和「倒序」开关。
 *
 * 四个类别：应用名 / 包名 / 安装时间 / 更新时间
 */
@Composable
fun SortCard(
    current: SortOrder,
    reversed: Boolean,
    onSelect: (SortOrder) -> Unit,
    onToggleReversed: () -> Unit,
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp)
            .padding(bottom = 8.dp),
        insideMargin = PaddingValues(0.dp),
        colors = CardDefaults.defaultColors(color = CardBackground),
    ) {
        Column {
            top.yukonga.miuix.kmp.preference.OverlayDropdownPreference(
                items = SortOrder.entries.map { it.label },
                selectedIndex = SortOrder.entries.indexOf(current),
                title = "排序",
                insideMargin = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
                onSelectedIndexChange = { index ->
                    SortOrder.entries.getOrNull(index)?.let(onSelect)
                },
            )

            // 分隔线
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp)
                    .height(1.dp)
                    .background(MiuixTheme.colorScheme.dividerLine),
            )

            // 倒序开关（SwitchPreference 自带触感）
            top.yukonga.miuix.kmp.preference.SwitchPreference(
                title = "倒序",
                checked = reversed,
                insideMargin = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
                onCheckedChange = { onToggleReversed() },
            )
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


















