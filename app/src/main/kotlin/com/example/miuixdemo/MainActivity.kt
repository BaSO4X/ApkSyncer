package com.example.miuixdemo

import android.annotation.SuppressLint
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.miuixdemo.data.DiffFilter
import com.example.miuixdemo.data.DiffKind
import com.example.miuixdemo.data.SortOrder
import com.example.miuixdemo.ui.DiffAppCard
import com.example.miuixdemo.ui.FilterCard
import com.example.miuixdemo.ui.ManifestFileCard
import com.example.miuixdemo.ui.SnapshotCard
import com.example.miuixdemo.util.MiuixProgressiveAppBarSurface
import com.example.miuixdemo.util.rememberMiuixBlurBackdrop
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.CardDefaults
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.MiuixScrollBehavior
import top.yukonga.miuix.kmp.basic.Scaffold
import top.yukonga.miuix.kmp.basic.SmallTitle
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.blur.layerBackdrop
import top.yukonga.miuix.kmp.glass.glassPopupAnchor
import androidx.compose.ui.geometry.Rect
import top.yukonga.miuix.kmp.glass.rememberGlassPopupAnchor
import top.yukonga.miuix.kmp.glass.glassPopupAnchorContent
import top.yukonga.miuix.kmp.glass.GlassFloatingActionButton
import top.yukonga.miuix.kmp.glass.GlassTopAppBar
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.extended.Sort1
import top.yukonga.miuix.kmp.icon.extended.SelectAll
import top.yukonga.miuix.kmp.icon.extended.Share
import top.yukonga.miuix.kmp.material.GlassDefaults
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.theme.darkColorScheme
import top.yukonga.miuix.kmp.theme.lightColorScheme
import top.yukonga.miuix.kmp.utils.overScrollVertical
import top.yukonga.miuix.kmp.utils.scrollEndHaptic

class MainActivity : ComponentActivity() {

    /**
     * 是否刚从分享面板回来。
     *
     * 逻辑：调起分享时把 sharing 置 true；回到 onResume 时如果 sharing 为 true，
     * 说明用户已经处理完分享，这时才清理旧的打包产物（保留最新一个，
     * 因为分享可能还在后台读取）。
     */
    private var sharing = false

    fun markSharing() {
        sharing = true
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            val colors = if (isSystemInDarkTheme()) darkColorScheme() else lightColorScheme()
            MiuixTheme(colors = colors) {
                SyncScreen(onStartSharing = { markSharing() })
            }
        }
    }

    override fun onResume() {
        super.onResume()
        if (sharing) {
            sharing = false
            // 延后一点，确保分享目标已经把文件读完
            window.decorView.postDelayed({
                com.example.miuixdemo.sync.ApkPacker.clearOldZips(
                    java.io.File(cacheDir, "exports"),
                    keepLatest = true,
                )
            }, 3_000)
        }
    }
}

/**
 * 主界面。
 *
 * 从上到下：
 *   1. GlassTopAppBar + 渐进式模糊（用原仓库的实现）
 *   2. 快照卡片：时间戳 / 来源设备 / 导出 / 扫描
 *   3. 阶段切换：
 *        Idle/Scanned -> 清单文件列表，每份一张卡片，右侧「对比」
 *        Compared    -> 筛选卡片 + 排序卡片 + 应用差异列表
 *   4. 右下角圆形悬浮按钮：发送 APK
 *
 * 没有底栏。
 */
@SuppressLint("UnusedBoxWithConstraintsScope")
@Composable
private fun SyncScreen(onStartSharing: () -> Unit = {}) {
    val context = LocalContext.current
    val vm: SyncViewModel = viewModel()

    val haptic = androidx.compose.ui.platform.LocalHapticFeedback.current
    val scrollBehavior = MiuixScrollBehavior()

    // 排序菜单：四项排序 + 倒序，全部带触感
    val sortEntry = remember(vm.sortOrder, vm.sortReversed) {
        top.yukonga.miuix.kmp.basic.DropdownEntry(
            items = buildList {
                SortOrder.entries.forEach { o ->
                    add(
                        top.yukonga.miuix.kmp.basic.DropdownItem(
                            text = o.label,
                            selected = vm.sortOrder == o,
                            onClick = { vm.applySortOrder(o) },
                        ),
                    )
                }
                // 分隔后单独一项：倒序开关
                add(
                    top.yukonga.miuix.kmp.basic.DropdownItem(
                        text = if (vm.sortReversed) "倒序 ✓" else "倒序",
                        selected = vm.sortReversed,
                        onClick = { vm.toggleSortReversed() },
                    ),
                )
            },
        )
    }
    val listState = rememberLazyListState()
    val topBarBackdrop = rememberMiuixBlurBackdrop()
    val dark = isSystemInDarkTheme()
    val glassStyle = GlassDefaults.style(dark)

    val horizontalSafeInsets = WindowInsets.safeDrawing
        .only(WindowInsetsSides.Horizontal)
        .asPaddingValues()
    val layoutDirection = LayoutDirection.Ltr

    val isContentScrolled by remember {
        derivedStateOf { listState.canScrollBackward }
    }

    LaunchedEffect(Unit) {
        vm.loadDeviceName(context)
        vm.loadIgnoreRules(context)
        if (vm.apps.isEmpty()) vm.refreshApps(context)
    }

    Box(modifier = Modifier.fillMaxSize()) {
        Scaffold(
            modifier = Modifier.fillMaxSize(),
            containerColor = com.example.miuixdemo.ui.PageBackground,
            topBar = {
                MiuixProgressiveAppBarSurface(backdrop = topBarBackdrop) { renderedBackdrop ->
                    GlassTopAppBar(
                        title = "APK 同步器",
                        // 完全对齐原仓库：backdrop 传 topBarBackdrop，backgroundAlpha 归零
                        backdrop = topBarBackdrop,
                        isContentScrolled = isContentScrolled,
                        backgroundAlpha = { 0f },
                        scrollBehavior = scrollBehavior,
                        style = glassStyle,
                        actions = {
                            // 只在对比阶段显示排序与全选，应用列表消失时按钮一起消失
                            if (vm.stage == UiStage.Compared) {
                                // 排序按钮（放在全选左边）。
                                // 用 OverlayIconDropdownMenu：Scaffold 托管、自带触感、
                                // 自带展开状态，不用手动管 popup 生命周期。
                                top.yukonga.miuix.kmp.menu.OverlayIconDropdownMenu(
                                    entry = sortEntry,
                                    collapseOnSelection = true,
                                ) {
                                    Icon(
                                        imageVector = MiuixIcons.Sort1,
                                        contentDescription = "排序",
                                        tint = MiuixTheme.colorScheme.onSurface,
                                        modifier = Modifier.size(24.dp),
                                    )
                                }
                                // 全选
                                top.yukonga.miuix.kmp.glass.GlassIconButton(
                                    onClick = {
                                        haptic.performHapticFeedback(
                                            androidx.compose.ui.hapticfeedback.HapticFeedbackType.SegmentTick,
                                        )
                                        vm.toggleSelectAllVisible()
                                    },
                                    inheritTopBarMaterial = false,
                                    backdrop = renderedBackdrop,
                                ) {
                                    Icon(
                                        imageVector = if (vm.allVisibleSelected) {
                                            MiuixIcons.SelectAll
                                        } else {
                                            MiuixIcons.SelectAll
                                        },
                                        contentDescription = if (vm.allVisibleSelected) "取消全选" else "全选",
                                        tint = MiuixTheme.colorScheme.onSurface,
                                        modifier = Modifier.size(24.dp),
                                    )
                                }
                            }
                        },
                    )
                }
            },
            floatingActionButton = {
                GlassFloatingActionButton(
                    modifier = Modifier
                        .padding(end = 8.dp)
                        .padding(bottom = 8.dp),
                    onClick = {
                        if (!vm.packing) {
                            onStartSharing()
                            haptic.performHapticFeedback(
                                androidx.compose.ui.hapticfeedback.HapticFeedbackType.SegmentTick,
                            )
                            vm.shareDiffApks(context)
                        }
                    },
                    backdrop = topBarBackdrop,
                    style = glassStyle,
                ) {
                    // 用 Box 显式居中：GlassFloatingActionButton 的 content 槽
                    // 不做垂直居中，直接放 Icon 会偏下
                    Box(
                        modifier = Modifier.fillMaxSize(),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = MiuixIcons.Share,
                            contentDescription = "发送 APK",
                            tint = MiuixTheme.colorScheme.onPrimary,
                            modifier = Modifier.size(24.dp),
                        )
                    }
                }
            },
        ) { paddingValues ->
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .layerBackdrop(topBarBackdrop)
                    .scrollEndHaptic()
                    .overScrollVertical()
                    .nestedScroll(scrollBehavior.nestedScrollConnection),
                state = listState,
                contentPadding = PaddingValues(
                    start = horizontalSafeInsets.calculateStartPadding(layoutDirection),
                    top = paddingValues.calculateTopPadding(),
                    end = horizontalSafeInsets.calculateEndPadding(layoutDirection),
                    bottom = paddingValues.calculateBottomPadding() + 96.dp,
                ),
                overscrollEffect = null,
            ) {
                item(key = "snapshot") {
                    SnapshotCard(
                        deviceName = vm.deviceName,
                        sourceDeviceName = vm.diff?.remoteDevice ?: "",
                        onExport = {
                            onStartSharing()
                            vm.exportSnapshot(context)
                        },
                        onScan = { vm.scanMiShare(context) },
                    )
                }

                if (vm.statusText.isNotBlank() || vm.errorText != null) {
                    item(key = "status") {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp)
                                .padding(bottom = 8.dp),
                        ) {
                            if (vm.statusText.isNotBlank()) {
                                Text(
                                    text = vm.statusText,
                                    style = MiuixTheme.textStyles.footnote1,
                                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                                )
                            }
                            vm.errorText?.let { e ->
                                Spacer(Modifier.height(4.dp))
                                Text(
                                    text = e,
                                    style = MiuixTheme.textStyles.footnote1,
                                    color = MiuixTheme.colorScheme.error,
                                )
                            }
                        }
                    }
                }

                when (vm.stage) {
                    UiStage.Idle, UiStage.Scanned -> {
                        if (vm.manifests.isNotEmpty()) {
                            item(key = "manifest_title") {
                                SmallTitle(text = "扫描到的快照（${vm.manifests.size}）")
                            }
                            items(vm.manifests, key = { it.path }) { f ->
                                ManifestFileCard(
                                    fileName = f.name,
                                    sizeText = f.sizeText,
                                    timeText = f.modifiedTime,
                                    onCompare = { vm.compareWith(context, f) },
                                )
                            }
                        } else if (vm.stage == UiStage.Scanned) {
                            item(key = "manifest_empty") {
                                Card(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 12.dp),
                                    insideMargin = PaddingValues(16.dp),
                                    colors = CardDefaults.defaultColors(
                                        color = com.example.miuixdemo.ui.CardBackground,
                                    ),
                                ) {
                                    Text(
                                        text = "MiShare 里还没有快照文件。\n\n" +
                                            "让对方在另一台手机上点「导出快照」，" +
                                            "用互传发过来后，再点一次「扫描快照」。",
                                        style = MiuixTheme.textStyles.body2,
                                        color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                                    )
                                }
                            }
                        }
                    }

                    UiStage.Compared -> {
                        val d = vm.diff
                        if (d != null) {
                            item(key = "filter") {
                                FilterCard(
                                    current = vm.filter,
                                    counts = vm.countsPerFilter(),
                                    onSelect = { f: DiffFilter -> vm.applyFilter(f) },
                                )
                            }

                            if (vm.visibleItems.isEmpty()) {
                                item(key = "diff_empty") {
                                    val msg = when {
                                        // 整个对比一条差异都没有
                                        d.items.isEmpty() -> "两台设备的应用完全一致，没有差异。"
                                        // 有差异，但当前分类下没有（含被忽略的情况）
                                        vm.filter == DiffFilter.Ignored ->
                                            "还没有忽略任何应用。\n在应用卡片下方点「忽略此机型」或「全部忽略」。"
                                        else -> "这一分类下没有应用。"
                                    }
                                    Text(
                                        text = msg,
                                        style = MiuixTheme.textStyles.body2,
                                        color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 16.dp, vertical = 24.dp),
                                    )
                                }
                            } else {
                                items(
                                    items = vm.visibleItems,
                                    key = { it.packageName + it.kind.name },
                                ) { item ->
                                    val tagIsLocal = item.kind == DiffKind.OnlyLocal ||
                                        item.kind == DiffKind.LocalNewer
                                    // 只有在「全部」分类下才显示版本高低标签。
                                    // 其他分类本身就是按类型过滤的（比如「本机更新」里
                                    // 每条必然都是本机更新），再打一次标签是冗余。
                                    // 「忽略」分类例外：那里需要标明这条原本属于哪类。
                                    val tag = when {
                                        vm.filter == DiffFilter.All -> when (item.kind) {
                                            DiffKind.OnlyLocal -> "本机独有"
                                            DiffKind.OnlyRemote -> "对方独有"
                                            DiffKind.LocalNewer -> "本机版本更高"
                                            DiffKind.RemoteNewer -> "对方版本更高"
                                        }
                                        vm.filter == DiffFilter.Ignored -> when (item.kind) {
                                            DiffKind.OnlyLocal -> "本机独有"
                                            DiffKind.OnlyRemote -> "对方独有"
                                            DiffKind.LocalNewer -> "本机版本更高"
                                            DiffKind.RemoteNewer -> "对方版本更高"
                                        }
                                        else -> ""
                                    }
                                    val kind = vm.ignoreKindOf(item.packageName)
                                    DiffAppCard(
                                        label = item.label,
                                        packageName = item.packageName,
                                        localVersion = item.localVersionText,
                                        remoteVersion = item.remoteVersionText,
                                        tagText = tag,
                                        tagIsLocal = tagIsLocal,
                                        selected = vm.isSelected(item),
                                        onToggle = { vm.toggleSelect(item) },
                                        ignoreKind = kind,
                                        ignoreDevices = vm.ignoreDevicesOf(item.packageName),
                                        remoteDeviceName = d.remoteDevice,
                                        onIgnoreGlobal = {
                                            vm.ignoreGlobally(context, item.packageName)
                                        },
                                        onIgnoreDevice = {
                                            vm.ignoreForCurrentDevice(context, item.packageName)
                                        },
                                        onUnignore = {
                                            vm.unignore(context, item.packageName)
                                        },
                                        // 在「忽略」分类里不显示勾选框的选中交互意义，
                                        // 但仍允许取消忽略
                                        readOnlyIgnore = false,
                                    )
                                }
                            }
                        }
                    }
                }

                item(key = "bottom_spacer") {
                    Spacer(
                        Modifier
                            .height(24.dp)
                            .navigationBarsPadding(),
                    )
                }
            }
        }
    }
}

























