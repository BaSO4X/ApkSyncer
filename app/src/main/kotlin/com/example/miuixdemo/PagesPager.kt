package com.example.miuixdemo

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerDefaults
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import top.yukonga.miuix.kmp.utils.PagerNavigationSpringSpec
import top.yukonga.miuix.kmp.utils.springAnimateToPage

/**
 * 「选中页」与「pager 动画」之间的协调器，思路照搬官方 MainPagerState 的意图锁：
 *
 *   - 点击时同步设置 selectedPage 并上锁 isNavigating = true
 *   - 动画期间选中态不跟随 currentPage，避免指示器来回跳
 *   - 动画结束后（或旧任务被取消）解锁，并用真实 currentPage 校正
 *   - 用户手滑时立即解锁并同步
 *
 * 没有这把锁，快速连点会让底栏指示器往回跳。
 */
@Stable
class TabPagerState(
    val pagerState: PagerState,
    private val scope: CoroutineScope,
) {
    var selectedPage by mutableIntStateOf(pagerState.currentPage)
        private set

    var isNavigating by mutableStateOf(false)
        private set

    private var navJob: Job? = null

    fun animateToPage(target: Int) {
        if (target == selectedPage) return
        if (target !in 0 until pagerState.pageCount) return

        navJob?.cancel()
        selectedPage = target
        isNavigating = true

        navJob = scope.launch {
            val myJob = coroutineContext[Job]
            try {
                pagerState.springAnimateToPage(target)
            } finally {
                // 只有最新任务能解锁，旧任务不得清掉新请求的锁
                if (navJob == myJob) {
                    isNavigating = false
                    if (pagerState.currentPage != target) {
                        selectedPage = pagerState.currentPage
                    }
                }
            }
        }
    }

    /** 用户手滑之后调用，把选中态同步回真实页码 */
    fun syncPage() {
        if (!isNavigating && selectedPage != pagerState.currentPage) {
            selectedPage = pagerState.currentPage
        }
    }
}

@Composable
fun rememberTabPagerState(
    pageCount: Int,
    scope: CoroutineScope = rememberCoroutineScope(),
): TabPagerState {
    val pagerState = rememberPagerState(pageCount = { pageCount })
    return remember(pagerState, scope) { TabPagerState(pagerState, scope) }
}

/**
 * 页面容器：HorizontalPager 承载页面，弹簧吸附 + 支持手指横滑。
 *
 * 用 pager 而不是 AnimatedContent 的原因：
 *   1. PagerNavigationSpringSpec 是官方调过的手感参数，和 HyperOS 一致
 *   2. 手指能左右滑，AnimatedContent 做不到
 *   3. 每页各自保留滚动位置，切回来还在原处
 */
@Composable
fun PagesPager(
    tabPager: TabPagerState,
    contentPadding: PaddingValues,
    pageCount: Int,
    modifier: Modifier = Modifier,
) {
    // 手滑导致页码变化时，把选中态同步回去（意图锁锁定期间 syncPage 自己会跳过）
    LaunchedEffect(tabPager) {
        snapshotFlow { tabPager.pagerState.currentPage }.collect { tabPager.syncPage() }
    }

    HorizontalPager(
        state = tabPager.pagerState,
        modifier = modifier.fillMaxSize(),
        // 弹簧吸附：和底栏点击动画共用同一条曲线
        flingBehavior = PagerDefaults.flingBehavior(
            state = tabPager.pagerState,
            snapAnimationSpec = PagerNavigationSpringSpec,
        ),
        // 预载相邻页，切换不闪白
        beyondViewportPageCount = 1,
        verticalAlignment = Alignment.Top,
        pageContent = { page ->
            Box(modifier = Modifier.fillMaxSize()) {
                when (page % pageCount) {
                    0 -> HomePage(contentPadding)
                    else -> AboutPage(contentPadding)
                }
            }
        },
    )
}
