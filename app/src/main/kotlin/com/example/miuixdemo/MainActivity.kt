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
                // ⚠️ pager 与 filter 只能单向同步，不能双向互相驱动。
                //
                // 之前的写法是两段 LaunchedEffect 互相触发：
                //   currentPage 变了 -> applyFilter -> filter 变了 -> animateScrollToPage
                // 点一下筛选栏，onSelect 先改 filter，B 启动滚动动画；
                // 动画途 currentPage 逐帧变化，又反复触发 A 改 filter，
                // B 于是被反复打断重启，动画永远走不完 ——
                // 表现就是页面卡在两页中间，左右内容同时露出来，
                // 但选中态停在目标那页。log 里没有任何异常，只有正常的
                // SCROLL_EVENT 和两次 VIBRATE，印证了这只是状态死锁而非崩溃。
                //
                // 现在改成单向：pager 是唯一事实来源。
                //   - 手指拖动 / 点击筛选栏 -> 只让 pager 动；
                //   - 滚动停下来（settledPage 变化）后，才回写一次 filter。
                // settledPage 只在落定时变，动画过程中不触发，不会互相打架。
                LaunchedEffect(pagerState.settledPage) {
                    val target = DiffFilter.entries.getOrNull(pagerState.settledPage)
                    if (target != null && target != vm.filter) vm.applyFilter(target)
                }

                // 切换分类时，新列表继承上一个列表的纵向滚动位置。
                //
                // 点筛选栏那条路径已经在 onSelect 里「点击瞬间」搬好了位置，
                // 这里只负责兜底另一种情况：手指左右滑动切页。
                // 滑动没有点击事件，只能等落定后再搬。
                //
                // 用 lastSyncedPage 判断是否重复搬运，避免和 onSelect 打架。
                LaunchedEffect(pagerState.settledPage) {
                    val to = pagerState.settledPage.coerceIn(0, pageListStates.lastIndex)
                    val from = lastSyncedPage.intValue
                    if (to == from) return@LaunchedEffect
                    val src = pageListStates[from.coerceIn(0, pageListStates.lastIndex)]
                    val dst = pageListStates[to]
                    val idx = src.firstVisibleItemIndex
                    val off = src.firstVisibleItemScrollOffset
                    lastSyncedPage.intValue = to
                    // from < 0 表示还没落定过任何页；源页在顶部也无需搬运。
                    if (from < 0 || (idx == 0 && off == 0)) return@LaunchedEffect
                    dst.scrollToItem(index = idx, scrollOffset = off)
                }

                // 每页独立列表状态已提升到 pager 外（函数开头）。
                // 头部（快照卡片 + 筛选 Tab）覆盖在 pager 之上：
                //   - 横向切页时它不动（不随 page 变化）
                //   - 纵向滚动时按当前页的滚动量上移，最终滚出屏幕
                val density = androidx.compose.ui.platform.LocalDensity.current
                val headHeightPx = remember { mutableStateOf(0f) }
                val headHeightDp = with(density) { (headHeightPx.value / this.density).dp }

                val curList = pageListStates[
                    pagerState.currentPage.coerceIn(0, pageListStates.lastIndex)
                ]
                val headOffsetPx by remember(curList, headHeightPx.value) {
                    derivedStateOf {
                        val scrolled =
                            if (curList.firstVisibleItemIndex > 0) headHeightPx.value
                            else curList.firstVisibleItemScrollOffset.toFloat()
                        scrolled.coerceIn(0f, headHeightPx.value)
                    }
                }

                // 第二块 backdrop：只录列表，专供玻璃筛选栏采样。
                //
                // 为什么必须有两块：
                //   - topBarBackdrop 录的是「列表 + 头部」，顶栏采样它才拿得到完整画面；
                //   - 但筛选栏自己也在这块里，它再采样 topBarBackdrop 就是采自己 →
                //     渲染树成环 → RenderThread 栈溢出闪退。
                // 所以筛选栏改用这块只含列表的 listBackdrop：它不在其中，不成环。
                val listBackdrop = rememberMiuixBlurBackdrop()
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .layerBackdrop(topBarBackdrop),
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .layerBackdrop(listBackdrop),
                    ) {
                    HorizontalPager(
                        state = pagerState,
                        modifier = Modifier.fillMaxSize(),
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
                                    // headHeightPx 是在下面那个头部 Column 上量的，
                                    // 那个 Column 自己已经带了 padding(top = 顶栏高度)，
                                    // 所以这里只能加 headHeightDp。
                                    // 之前写成「顶栏高度 + headHeightDp」，顶栏高度被算了两次，
                                    // 列表整体被顶下去一大截，就是截图里那块大空白。
                                    top = headHeightDp,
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
                    }
                    // ↑ 内层 Box（只录列表）到此结束。
                    // 下面的头部留在外层 Box：它属于 topBarBackdrop，不属于 listBackdrop，
                    // 所以筛选栏采样 listBackdrop 时不会采到自己。

                    // 头部：横向固定，纵向跟随列表上移
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .offset { androidx.compose.ui.unit.IntOffset(0, -headOffsetPx.toInt()) }
                            .onSizeChanged { headHeightPx.value = it.height.toFloat() }
                            .background(MiuixTheme.colorScheme.surface)
                            .padding(
                                start = horizontalSafeInsets.calculateStartPadding(layoutDirection),
                                end = horizontalSafeInsets.calculateEndPadding(layoutDirection),
                            )
                            .padding(top = paddingValues.calculateTopPadding()),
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
                            // 选中态直接跟随 pager 的当前页，而不是 vm.filter。
                            //
                            // vm.filter 要等 settledPage（落定）才回写，而选中态如果读它，
                            // 手指横滑的过程中胶囊高亮会「停一下才跳过去」，点按钮切页也会
                            // 有同样的滞后感。currentPage 在拖动/动画过程中逐帧更新，
                            // 高亮因此能实时跟上。
                            //
                            // 这里只做「读」，不产生任何回写，所以不会和 pager 形成
                            // 之前那种双向驱动死锁。
                            current = DiffFilter.entries.getOrNull(pagerState.currentPage)
                                ?: vm.filter,
                            counts = vm.countsPerFilter(),
                            onSelect = { f: DiffFilter ->
                                // 点筛选栏：先把目标页的纵向位置搬到和当前页一致，
                                // 再启动横向切页动画。
                                //
                                // ⚠️ 这两步不能串在同一个 launch 里 await。
                                // scrollToItem 会先让目标页完成一次布局（项目多时可能
                                // 花掉几百毫秒），如果等它返回再 animateScrollToPage，
                                // 点击响应就会明显发迟，看起来像「点不进去」。
                                // 现在用两个独立 launch：
                                //   一个只负责搬位置，
                                //   一个立刻开始横向动画，
                                // 横向动画不被列表布局阻塞，点下去马上有反馈。
                                vm.applyFilter(f)
                                val target = DiffFilter.entries.indexOf(f)
                                // 不再用 `target != settledPage` 做守卫。
                                // 动画进行中 settledPage 还停在旧页，导致「点回原来那页」
                                // 或「动画途中改点别的页」被静默吞掉，表现就是点了没反应。
                                // 这里只在目标确实不同于当前落定页时才搬位置，
                                // 横向滚动本身交给 animateScrollToPage 自己判断，
                                // 它内部对「已经在目标页」是安全的 no-op。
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
                            // 采 listBackdrop（只含列表），不是 topBarBackdrop。
                            // 筛选栏自己不在 listBackdrop 里，所以不会自采样成环闪退。
                            backdrop = listBackdrop,
                            style = glassStyle,
                            // 头部还完整露在顶栏下方时给 0：玻璃轨道不画材质，
                            // 只留静止态的胶囊；滚进顶栏下面之后才真正上材质。
                            surfaceAlpha = if (isContentScrolled) 1f else 0f,
                        )
                    }
                }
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
}




