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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.foundation.layout.offset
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
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import kotlinx.coroutines.launch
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
import androidx.compose.ui.geometry.Rect
import top.yukonga.miuix.kmp.glass.GlassFloatingActionButton
import top.yukonga.miuix.kmp.glass.GlassIconButton
import top.yukonga.miuix.kmp.glass.GlassIconDropdownMenu
import top.yukonga.miuix.kmp.glass.GlassPopupAnchor
import top.yukonga.miuix.kmp.glass.GlassTopAppBar
import top.yukonga.miuix.kmp.glass.GlassTopAppBarDefaults
import top.yukonga.miuix.kmp.glass.glassPopupAnchor
import top.yukonga.miuix.kmp.glass.glassPopupAnchorContent
import top.yukonga.miuix.kmp.glass.rememberGlassPopupAnchor
import top.yukonga.miuix.kmp.icon.MiuixIcons
// rc05 删掉了 MiuixIcons.Regular / Glass 命名空间，extended 粗图标整体退役，
// 图标统一走 top.yukonga.miuix.kmp.icon.symbol 下的 MiuixIcons.Symbol.*（VariableSymbol），
// 在 Icon(imageVector = ...) 场景用 .toImageVector() 转成 ImageVector。
import top.yukonga.miuix.kmp.icon.symbol.SelectAll
import top.yukonga.miuix.kmp.icon.symbol.Share
import top.yukonga.miuix.kmp.icon.symbol.Sort1
import top.yukonga.miuix.kmp.symbol.Symbol
import top.yukonga.miuix.kmp.symbol.toImageVector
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
 * 顶栏两个按钮的菜单状态 + 锚点。
 *
 * 结构与官方 example 里的 MainPageMenuState 一致：锚点和展开状态放一起，
 * 由 remember 一次性创建，顶栏按钮和页面根部的 GlassIconDropdownMenu 共用同一份。
 *
 * 注意锚点必须在同一处创建：glassPopupAnchor 把按钮位置写进 anchor，
 * GlassIconDropdownMenu 再读它做定位与缩放起点，两边必须是同一个实例。
 */
@Stable
private class TopBarMenuState(
    val sortAnchor: GlassPopupAnchor,
    val selectAllAnchor: GlassPopupAnchor,
) {
    var showSortMenu by mutableStateOf(false)
}

@Composable
private fun rememberTopBarMenuState(): TopBarMenuState {
    val sortAnchor = rememberGlassPopupAnchor()
    val selectAllAnchor = rememberGlassPopupAnchor()
    return remember(sortAnchor, selectAllAnchor) {
        TopBarMenuState(sortAnchor = sortAnchor, selectAllAnchor = selectAllAnchor)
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

    // 排序菜单：两个 DropdownEntry（组），组件会在组之间自动画 HorizontalDivider。
    //   第 1 组：应用名 / 包名 / 安装时间 / 更新时间（单选，选中打勾）
    //   第 2 组：倒序（开关）
    // 选项内容完全照官方 MainPage 的写法组织，只是把「排序字段」换成本项目的 SortOrder。
    val sortEntries = remember(vm.sortOrder, vm.sortReversed) {
        listOf(
            top.yukonga.miuix.kmp.basic.DropdownEntry(
                items = SortOrder.entries.map { o ->
                    top.yukonga.miuix.kmp.basic.DropdownItem(
                        text = o.label,
                        selected = vm.sortOrder == o,
                        onClick = {
                            haptic.performHapticFeedback(
                                androidx.compose.ui.hapticfeedback.HapticFeedbackType.SegmentTick,
                            )
                            vm.applySortOrder(context, o)
                        },
                    )
                },
            ),
            top.yukonga.miuix.kmp.basic.DropdownEntry(
                items = listOf(
                    top.yukonga.miuix.kmp.basic.DropdownItem(
                        text = "倒序",
                        selected = vm.sortReversed,
                        onClick = {
                            haptic.performHapticFeedback(
                                androidx.compose.ui.hapticfeedback.HapticFeedbackType.SegmentTick,
                            )
                            vm.toggleSortReversed(context)
                        },
                    ),
                ),
            ),
        )
    }
    val topBarBackdrop = rememberMiuixBlurBackdrop()
    val dark = isSystemInDarkTheme()
    val glassStyle = GlassDefaults.style(dark)

    // 顶栏两个按钮的菜单状态 + 锚点，集中在一个对象里，
    // 结构和官方 MainPageMenuState 一致。
    val menuState = rememberTopBarMenuState()

    // ---- 列表状态必须提到这里 ----
    // 之前这里是一个孤立、从未绑定到任何 LazyColumn 的 rememberLazyListState()，
    // 而真正在滚的是下面 pager 里的 pageListStates / 非对比态的 plainListState。
    // 结果 isContentScrolled 恒为 false，而 GlassTopAppBar 内部是
    // floating = contentScrolled，顶栏按钮永远进不了悬浮态 —— 这就是按钮不悬浮的根因。
    val pagerState = rememberPagerState(
        initialPage = DiffFilter.entries.indexOf(vm.filter).coerceAtLeast(0),
        pageCount = { DiffFilter.entries.size },
    )
    val pageListStates = remember {
        List(DiffFilter.entries.size) { LazyListState() }
    }
    val plainListState = rememberLazyListState()

    val activeListState = if (vm.stage == UiStage.Compared) {
        pageListStates[pagerState.currentPage.coerceIn(0, pageListStates.lastIndex)]
    } else {
        plainListState
    }

    val horizontalSafeInsets = WindowInsets.safeDrawing
        .only(WindowInsetsSides.Horizontal)
        .asPaddingValues()
    val layoutDirection = LayoutDirection.Ltr

    val isContentScrolled by remember(activeListState) {
        derivedStateOf { activeListState.canScrollBackward }
    }

    LaunchedEffect(Unit) {
        vm.loadDeviceName(context)
        vm.loadIgnoreRules(context)
        // 还原上次选的排序字段和倒序开关
        vm.loadSort(context)
        if (vm.apps.isEmpty()) vm.refreshApps(context)
    }

    Box(modifier = Modifier.fillMaxSize()) {
        Scaffold(
            modifier = Modifier.fillMaxSize(),
            containerColor = com.example.miuixdemo.ui.PageBackground,
            topBar = {
                MiuixProgressiveAppBarSurface(backdrop = topBarBackdrop) { _ ->
                    // 顶栏里的 GlassIconButton 不传 backdrop：
                    // 官方 MainPage 也是这么写的，按钮靠 inheritTopBarMaterial 默认从
                    // GlassTopAppBar 的 header context 拿 backdrop 和材质，手动传反而会
                    // 覆盖掉顶栏的按钮几何，这也是之前按钮不悬浮的原因之一。
                    GlassTopAppBar(
                        title = "APK 同步器",
                        // 完全对齐原仓库：backdrop 传 topBarBackdrop，backgroundAlpha 归零
                        backdrop = topBarBackdrop,
                        isContentScrolled = isContentScrolled,
                        backgroundAlpha = { 0f },
                        scrollBehavior = scrollBehavior,
                        style = glassStyle,
                        actions = {
                            // 完全照官方 MainPage 的 actions 结构：
                            //   两个 GlassIconButton，各自用 glassPopupAnchor(floating = true) 锚定，
                            //   图标 28dp 并挂 glassPopupAnchorContent。
                            //   floating = true 是「按钮悬浮」的关键，之前漏了这个参数，
                            //   所以按钮画的是 OS3 贴边样式。
                            //   菜单本身不在这里，统一放到外层 BoxScope（见下方 menuState 那段）。
                            if (vm.stage == UiStage.Compared) {
                                // 排序
                                GlassIconButton(
                                    onClick = {
                                        haptic.performHapticFeedback(
                                            androidx.compose.ui.hapticfeedback.HapticFeedbackType.SegmentTick,
                                        )
                                        menuState.showSortMenu = !menuState.showSortMenu
                                    },
                                    modifier = Modifier.glassPopupAnchor(
                                        anchor = menuState.sortAnchor,
                                        cornerRadius = GlassTopAppBarDefaults.ButtonSize / 2,
                                        floating = true,
                                    ),
                                ) {
                                    Icon(
                                        imageVector = MiuixIcons.Symbol.Sort1.toImageVector(),
                                        contentDescription = "排序",
                                        modifier = Modifier
                                            .size(28.dp)
                                            .glassPopupAnchorContent(menuState.sortAnchor),
                                    )
                                }
                                Spacer(Modifier.width(8.dp))
                                // 全选：图标始终是 SelectAll，选中时把 tint 换成主色（蓝）。
                                // OS4 的标准做法是「图标本身变主题色」而不是换成一个对号，
                                // 之前会跳成 Ok 图标，是因为把状态表达成了换图标。
                                GlassIconButton(
                                    onClick = {
                                        haptic.performHapticFeedback(
                                            androidx.compose.ui.hapticfeedback.HapticFeedbackType.SegmentTick,
                                        )
                                        vm.toggleSelectAllVisible()
                                    },
                                    modifier = Modifier.glassPopupAnchor(
                                        anchor = menuState.selectAllAnchor,
                                        cornerRadius = GlassTopAppBarDefaults.ButtonSize / 2,
                                        floating = true,
                                    ),
                                ) {
                                    Icon(
                                        imageVector = MiuixIcons.Symbol.SelectAll.toImageVector(),
                                        contentDescription = if (vm.allVisibleSelected) "取消全选" else "全选",
                                        tint = if (vm.allVisibleSelected) {
                                            MiuixTheme.colorScheme.primary
                                        } else {
                                            MiuixTheme.colorScheme.onSurface
                                        },
                                        modifier = Modifier
                                            .size(28.dp)
                                            .glassPopupAnchorContent(menuState.selectAllAnchor),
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
                                Symbol(
                                    symbol = MiuixIcons.Symbol.Share,
                                    contentDescription = "发送 APK",
                                    tint = MiuixTheme.colorScheme.onPrimary,
                                    modifier = Modifier.size(24.dp),
                                )
                    }
                }
            },
        ) { paddingValues ->
            // 结构：顶层 HorizontalPager，每一页是一个独立 LazyColumn，
            // 每个 LazyColumn 的第一个 item 都是「快照卡片 + 筛选 Tab」。
            //
            // 这样做的原因：头部必须跟着列表一起滚出屏幕。
            // 如果把头部放在 pager 外面固定住，往下滑时它会一直卡在顶部。
            if (vm.stage == UiStage.Compared) {
                // pagerState / pageListStates 已在函数开头创建（顶栏要用它们算 isContentScrolled），
                // 这里不能再 remember 一次，否则会拿到两个互不相干的实例。
                val pagerScope = androidx.compose.runtime.rememberCoroutineScope()
                // 记录上一次落定的页面，用来把滚动位置从旧页搬到新页。
                // 初始 -1 表示还没有落定过任何页。
                val lastSyncedPage = remember { mutableIntStateOf(-1) }

                // pager 与 filter 单向同步：pager 是唯一事实来源。
                // 回写只在 settledPage（落定）时做一次，动画过程中不触发，
                // 避免「currentPage 变 -> applyFilter -> filter 变 -> animateScrollToPage」
                // 这种互相打断的死锁。
                LaunchedEffect(pagerState.settledPage) {
                    val target = DiffFilter.entries.getOrNull(pagerState.settledPage)
                    if (target != null && target != vm.filter) vm.applyFilter(target)
                }

                // 滑动切页时（没有点击事件）在落定后继承上一个列表的纵向位置。
                // 点筛选栏那条路径已经在 HeaderBlock 的 onSelect 里于点击瞬间搬好了。
                LaunchedEffect(pagerState.settledPage) {
                    val to = pagerState.settledPage.coerceIn(0, pageListStates.lastIndex)
                    val from = lastSyncedPage.intValue
                    if (to == from) return@LaunchedEffect
                    val src = pageListStates[from.coerceIn(0, pageListStates.lastIndex)]
                    val dst = pageListStates[to]
                    val idx = src.firstVisibleItemIndex
                    val off = src.firstVisibleItemScrollOffset
                    lastSyncedPage.intValue = to
                    if (from < 0 || (idx == 0 && off == 0)) return@LaunchedEffect
                    dst.scrollToItem(index = idx, scrollOffset = off)
                }

                // 结构与 97e0c8e（行为正常）保持一致：
                // 只有一层录制，layerBackdrop 直接挂在 HorizontalPager 上；
                // 头部（快照卡 + 筛选栏）作为 LazyColumn 的第一个 item，
                // 和列表共用同一次滚动，纵向天然同步，不会出现空隙、也不会越界。
                //
                // 之前是「外层 Box 录 topBarBackdrop + 内层 Box 录 listBackdrop +
                // 头部做成覆盖层用负 offset 手动上移」：头部脱离列表等于两套独立的
                // 纵向位移系统，越界后就从录制范围里消失，顶栏模糊带下边缘采不到内容；
                // 而内层再套一层 backdrop 又正是闪退版本的形状。两件事现在一起去掉。
                HorizontalPager(
                    state = pagerState,
                    modifier = Modifier
                        .fillMaxSize()
                        .layerBackdrop(topBarBackdrop),
                    pageContent = { page ->
                        val pageFilter = DiffFilter.entries.getOrNull(page) ?: DiffFilter.All
                        // 直接读 ViewModel 预算结果，避免点忽略时打断卡片动画
                        val itemsForPage = vm.allFilterItems[pageFilter].orEmpty()
                        LazyColumn(
                            modifier = Modifier
                                .fillMaxSize()
                                .scrollEndHaptic()
                                .overScrollVertical()
                                .nestedScroll(scrollBehavior.nestedScrollConnection),
                            state = pageListStates[page],
                            contentPadding = PaddingValues(
                                start = horizontalSafeInsets.calculateStartPadding(layoutDirection),
                                end = horizontalSafeInsets.calculateEndPadding(layoutDirection),
                                // 头部已在列表内部作为第一个 item，这里只留顶栏高度。
                                top = paddingValues.calculateTopPadding(),
                                bottom = paddingValues.calculateBottomPadding() + 96.dp,
                            ),
                            overscrollEffect = null,
                        ) {
                            item(key = "header_$page") {
                                HeaderBlock(
                                    vm = vm,
                                    context = context,
                                    onStartSharing = onStartSharing,
                                    filter = DiffFilter.entries.getOrNull(pagerState.currentPage)
                                        ?: vm.filter,
                                    pagerState = pagerState,
                                    pageListStates = pageListStates,
                                    pagerScope = pagerScope,
                                    glassStyle = glassStyle,
                                    topBarBackdrop = topBarBackdrop,
                                    isContentScrolled = isContentScrolled,
                                    horizontalSafeInsets = horizontalSafeInsets,
                                    layoutDirection = layoutDirection,
                                    topInset = paddingValues.calculateTopPadding(),
                                )
                            }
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
                // 未对比阶段：只显示快照卡片 + MiShare 清单文件列表
                // plainListState 已在函数开头创建，顶栏靠它算 isContentScrolled。
                LazyColumn(
                    modifier = Modifier
                        .fillMaxSize()
                        .layerBackdrop(topBarBackdrop)
                        .scrollEndHaptic()
                        .overScrollVertical()
                        .nestedScroll(scrollBehavior.nestedScrollConnection),
                    state = plainListState,
                    contentPadding = PaddingValues(
                        start = horizontalSafeInsets.calculateStartPadding(layoutDirection),
                        end = horizontalSafeInsets.calculateEndPadding(layoutDirection),
                        top = paddingValues.calculateTopPadding(),
                        bottom = paddingValues.calculateBottomPadding() + 96.dp,
                    ),
                    overscrollEffect = null,
                ) {
                    item(key = "snapshot_plain") {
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
                    item(key = "bottom_plain") {
                        Spacer(
                            Modifier
                                .height(24.dp)
                                .navigationBarsPadding(),
                        )
                    }
                }
            }
        }

        // 玻璃菜单必须放在页面根 BoxScope 里，而不是顶栏内部。
        // 官方 MainPage 就是这么放的：菜单用窗口坐标定位、要压在页面之上，
        // 塞进 topBar 的 Row 里会被裁切、也会丢掉锚点缩放动效。
        if (vm.stage == UiStage.Compared) {
            GlassIconDropdownMenu(
                show = menuState.showSortMenu,
                onDismissRequest = { menuState.showSortMenu = false },
                anchor = menuState.sortAnchor,
                anchorContent = {
                    Icon(
                        imageVector = MiuixIcons.Symbol.Sort1.toImageVector(),
                        contentDescription = null,
                        modifier = Modifier.size(28.dp),
                    )
                },
                entries = sortEntries,
                backdrop = topBarBackdrop,
                collapseOnSelection = true,
            )
        }
    }
}\n
/**
 * 头部区块：快照卡 + 筛选栏。
 *
 * 它被放进 LazyColumn 内部当第一个 item，而不是覆盖在列表之上、用负 offset 手动上移。
 * 这样头部与列表共用同一次滚动，纵向位移天然同步：
 *   - 头部滑出屏幕时，列表内容连续接替它的位置，中间不会出现空隙；
 *   - 头部始终在父容器范围内，不会从 topBarBackdrop 的录制范围里消失，
 *     顶栏模糊带任何时候都能采到真实内容。
 * 覆盖层那套做法等于两套独立的纵向位移系统，正是「头部越界后模糊带下边缘图像消失」的根源。
 *
 * 筛选栏的 surfaceAlpha 固定为 0f：只画轨道和选中胶囊这些静止样式，不做背景采样。
 * 因为它现在就在录制层内部，一旦采样 topBarBackdrop 就会采到自己，
 * 绘制闭环会导致 RenderThread 栈溢出闪退；固定 0f 就绕开了这个约束，
 * 也就不需要再为它单独开第二块 backdrop。
 */
@Composable
private fun HeaderBlock(
    vm: SyncViewModel,
    context: android.content.Context,
    onStartSharing: () -> Unit,
    filter: DiffFilter,
    pagerState: androidx.compose.foundation.pager.PagerState,
    pageListStates: List<LazyListState>,
    pagerScope: kotlinx.coroutines.CoroutineScope,
    topBarBackdrop: top.yukonga.miuix.kmp.blur.LayerBackdrop,
    glassStyle: top.yukonga.miuix.kmp.material.GlassStyle,
    isContentScrolled: Boolean,
    horizontalSafeInsets: PaddingValues,
    layoutDirection: LayoutDirection,
    topInset: androidx.compose.ui.unit.Dp,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(MiuixTheme.colorScheme.surface)
            .padding(
                start = horizontalSafeInsets.calculateStartPadding(layoutDirection),
                end = horizontalSafeInsets.calculateEndPadding(layoutDirection),
            )
            .padding(top = topInset),
    ) {
        SnapshotCard(
            deviceName = vm.deviceName,
            sourceDeviceName = vm.diff?.remoteDevice ?: "",
            onExport = {
                onStartSharing()
                vm.exportSnapshot(context)
            },
            onScan = { vm.scanMiShare(context) },
        )
        FilterCard(
            current = filter,
            counts = vm.countsPerFilter(),
            onSelect = { f: DiffFilter ->
                // 点筛选栏：先把目标页的纵向位置搬到和当前页一致，再启动横向切页动画。
                // 两步拆成独立 launch —— scrollToItem 会让目标页先完成一次布局，
                // 串行 await 会把横向动画一起拖住，点下去要等一下才有反应。
                vm.applyFilter(f)
                val target = DiffFilter.entries.indexOf(f)
                if (target >= 0) {
                    val src = pageListStates[
                        pagerState.settledPage.coerceIn(0, pageListStates.lastIndex)
                    ]
                    val dst = pageListStates[target.coerceIn(0, pageListStates.lastIndex)]
                    val idx = src.firstVisibleItemIndex
                    val off = src.firstVisibleItemScrollOffset
                    if (target != pagerState.settledPage && (idx > 0 || off > 0)) {
                        pagerScope.launch {
                            dst.scrollToItem(index = idx, scrollOffset = off)
                        }
                    }
                    pagerScope.launch {
                        pagerState.animateScrollToPage(target)
                    }
                }
            },
            style = glassStyle,
            // surfaceAlpha 恒为 0f 时不会真正采样，这里传进去只为满足类型；
            // 用 Pager 上那块录制层，保持语义一致。
            backdrop = topBarBackdrop,
            // 固定 0f：不采样背景，避免在录制层内部自采样成环闪退。
            surfaceAlpha = 0f,
        )
    }
}
