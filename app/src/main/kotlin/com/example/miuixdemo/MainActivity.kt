package com.example.miuixdemo

import android.annotation.SuppressLint
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.clickable
import androidx.compose.foundation.background
import androidx.compose.ui.draw.clip
import top.yukonga.miuix.kmp.icon.extended.Ok
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.width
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
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberOverscrollBounceEffect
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
import top.yukonga.miuix.kmp.icon.extended.Sort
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

    // 排序菜单的展开状态（用 OverlayDialog 自建，才能加横线分隔）
    var showSortDialog by remember { mutableStateOf(false) }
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
                                // 排序按钮：点击打开自建弹窗（能加横线）
                                top.yukonga.miuix.kmp.glass.GlassIconButton(
                                    onClick = {
                                        haptic.performHapticFeedback(
                                            androidx.compose.ui.hapticfeedback.HapticFeedbackType.SegmentTick,
                                        )
                                        showSortDialog = true
                                    },
                                    inheritTopBarMaterial = false,
                                    backdrop = renderedBackdrop,
                                ) {
                                    Icon(
                                        imageVector = MiuixIcons.Sort,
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
            // ---------- 排序弹窗 ----------
            // 用 OverlayDialog 自建，因为 DropdownEntry 不支持分隔线。
            // 四项排序 + 一条横线 + 倒序，全部带触感。
            if (showSortDialog) {
                top.yukonga.miuix.kmp.overlay.OverlayDialog(
                    show = showSortDialog,
                    onDismissRequest = { showSortDialog = false },
                    title = "排序",
                ) {
                    Column {
                        SortOrder.entries.forEach { o ->
                            val selected = vm.sortOrder == o
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(androidx.compose.foundation.shape.RoundedCornerShape(10.dp))
                                    .clickable {
                                        haptic.performHapticFeedback(
                                            androidx.compose.ui.hapticfeedback.HapticFeedbackType.SegmentTick,
                                        )
                                        vm.applySortOrder(o)
                                        showSortDialog = false
                                    }
                                    .padding(horizontal = 12.dp, vertical = 12.dp),
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(
                                        text = o.label,
                                        style = MiuixTheme.textStyles.main,
                                        color = if (selected) {
                                            MiuixTheme.colorScheme.primary
                                        } else {
                                            MiuixTheme.colorScheme.onSurface
                                        },
                                        modifier = Modifier.weight(1f),
                                    )
                                    if (selected) {
                                        Icon(
                                            imageVector = MiuixIcons.Ok,
                                            contentDescription = null,
                                            tint = MiuixTheme.colorScheme.primary,
                                            modifier = Modifier.size(20.dp),
                                        )
                                    }
                                }
                            }
                        }

                        // 横线分隔：排序项 / 倒序 之间
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 6.dp)
                                .height(1.dp)
                                .background(MiuixTheme.colorScheme.dividerLine),
                        )

                        // 倒序开关
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(androidx.compose.foundation.shape.RoundedCornerShape(10.dp))
                                .clickable {
                                    haptic.performHapticFeedback(
                                        androidx.compose.ui.hapticfeedback.HapticFeedbackType.SegmentTick,
                                    )
                                    vm.toggleSortReversed()
                                    showSortDialog = false
                                }
                                .padding(horizontal = 12.dp, vertical = 12.dp),
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    text = "倒序",
                                    style = MiuixTheme.textStyles.main,
                                    color = if (vm.sortReversed) {
                                        MiuixTheme.colorScheme.primary
                                    } else {
                                        MiuixTheme.colorScheme.onSurface
                                    },
                                    modifier = Modifier.weight(1f),
                                )
                                if (vm.sortReversed) {
                                    Icon(
                                        imageVector = MiuixIcons.Ok,
                                        contentDescription = null,
                                        tint = MiuixTheme.colorScheme.primary,
                                        modifier = Modifier.size(20.dp),
                                    )
                                }
                            }
                        }
                    }
                }
            }
            // 固定头部（快照卡片 + 筛选 Tab），下方是可左右滑动的分页列表。
            // 用 HorizontalPager 让每个分类独立一页，能横滑、也有边界回弹。
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .layerBackdrop(topBarBackdrop),
            ) {
                // ---------- 固定头部 ----------
                Column(
                    modifier = Modifier.padding(
                        start = horizontalSafeInsets.calculateStartPadding(layoutDirection),
                        end = horizontalSafeInsets.calculateEndPadding(layoutDirection),
                    ),
                ) {
                    Spacer(Modifier.height(paddingValues.calculateTopPadding()))
                    SnapshotCard(
                        deviceName = vm.deviceName,
                        sourceDeviceName = vm.diff?.remoteDevice ?: "",
                        onExport = {
                            onStartSharing()
                            vm.exportSnapshot(context)
                        },
                        onScan = { vm.scanMiShare(context) },
                    )
                    if (vm.stage == UiStage.Compared) {
                        FilterCard(
                            current = vm.filter,
                            counts = vm.countsPerFilter(),
                            onSelect = { f: DiffFilter -> vm.applyFilter(f) },
                        )
                    }
                }

                // ---------- 分页列表 ----------
                if (vm.stage == UiStage.Compared) {
                    val pagerState = rememberPagerState(
                        initialPage = DiffFilter.entries.indexOf(vm.filter).coerceAtLeast(0),
                        pageCount = { DiffFilter.entries.size },
                    )
                    // pager 与筛选状态双向同步
                    LaunchedEffect(pagerState.currentPage) {
                        val target = DiffFilter.entries.getOrNull(pagerState.currentPage)
                        if (target != null && target != vm.filter) {
                            vm.applyFilter(target)
                        }
                    }
                    LaunchedEffect(vm.filter) {
                        val target = DiffFilter.entries.indexOf(vm.filter)
                        if (target >= 0 && target != pagerState.currentPage) {
                            pagerState.animateScrollToPage(target)
                        }
                    }

                    HorizontalPager(
                        state = pagerState,
                        modifier = Modifier.fillMaxSize(),
                        // 边界处允许轻微回弹（Bounce），越界会自然弹回
                        overscrollEffect = rememberOverscrollBounceEffect(),
                        pageContent = { page ->
                            val pageFilter = DiffFilter.entries[page]
                            val itemsForPage = remember(vm.ignoreVersion, vm.diff, vm.sortOrder, vm.sortReversed, page) {
                                val d = vm.diff ?: return@remember emptyList()
                                com.example.miuixdemo.data.ManifestDiff.apply(
                                    items = d.items,
                                    filter = pageFilter,
                                    order = vm.sortOrder,
                                    reversed = vm.sortReversed,
                                    ignoredPackages = com.example.miuixdemo.data.IgnoreStore.allIgnoredPackages(),
                                )
                            }
                            val pageListState = rememberLazyListState()
                            LazyColumn(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .scrollEndHaptic()
                                    .overScrollVertical()
                                    .nestedScroll(scrollBehavior.nestedScrollConnection),
                                state = pageListState,
                                contentPadding = PaddingValues(
                                    start = horizontalSafeInsets.calculateStartPadding(layoutDirection),
                                    end = horizontalSafeInsets.calculateEndPadding(layoutDirection),
                                    top = 8.dp,
                                    bottom = paddingValues.calculateBottomPadding() + 96.dp,
                                ),
                                overscrollEffect = null,
                            ) {
                                if (itemsForPage.isEmpty()) {
                                    item(key = "empty_$page") {
                                        val msg = when {
                                            (vm.diff?.items?.isEmpty() ?: true) ->
                                                "两台设备的应用完全一致，没有差异。"
                                            pageFilter == DiffFilter.Ignored ->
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
                                        items = itemsForPage,
                                        key = { it.packageName + it.kind.name },
                                    ) { item ->
                                        val tagIsLocal = item.kind == DiffKind.OnlyLocal ||
                                            item.kind == DiffKind.LocalNewer
                                        // 只有「全部」和「忽略」显示分类标签，
                                        // 其他分类本身已按类型过滤，标签是冗余
                                        val tag = when (pageFilter) {
                                            DiffFilter.All, DiffFilter.Ignored -> when (item.kind) {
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
                                            remoteDeviceName = vm.diff?.remoteDevice,
                                            onIgnoreGlobal = {
                                                vm.ignoreGlobally(context, item.packageName)
                                            },
                                            onIgnoreDevice = {
                                                vm.ignoreForCurrentDevice(context, item.packageName)
                                            },
                                            onUnignore = {
                                                vm.unignore(context, item.packageName)
                                            },
                                        )
                                    }
                                }
                                item(key = "bottom_$page") {
                                    Spacer(
                                        Modifier
                                            .height(24.dp)
                                            .navigationBarsPadding(),
                                    )
                                }
                            }
                        },
                    )
                } else {
                    // 未对比阶段：只有快照卡片和清单文件列表
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxSize()
                            .scrollEndHaptic()
                            .overScrollVertical()
                            .nestedScroll(scrollBehavior.nestedScrollConnection),
                        state = listState,
                        contentPadding = PaddingValues(
                            start = horizontalSafeInsets.calculateStartPadding(layoutDirection),
                            end = horizontalSafeInsets.calculateEndPadding(layoutDirection),
                            bottom = paddingValues.calculateBottomPadding() + 96.dp,
                        ),
                        overscrollEffect = null,
                    ) {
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
    }
}




