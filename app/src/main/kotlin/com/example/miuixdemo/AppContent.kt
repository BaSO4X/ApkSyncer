package com.example.miuixdemo

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.unit.dp
import top.yukonga.miuix.kmp.basic.Scaffold
import top.yukonga.miuix.kmp.basic.SmallTopAppBar
import top.yukonga.miuix.kmp.glass.GlassNavigationBar
import top.yukonga.miuix.kmp.glass.GlassNavigationItem
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.symbol.HomeButton
import top.yukonga.miuix.kmp.icon.symbol.Info
import top.yukonga.miuix.kmp.symbol.toImageVector
import top.yukonga.miuix.kmp.theme.MiuixTheme

private data class Tab(
    val label: String,
    val icon: androidx.compose.ui.graphics.vector.ImageVector,
)

/**
 * 页面主体。
 *
 * 三层结构，顺序很重要：
 *   1. Scaffold —— 透明的，只负责 topBar 和安全区
 *   2. AnimatedContent —— 页面切换动画
 *   3. GlassNavigationBar —— 悬浮在最上面，采样背后的录制层做液态玻璃
 *
 * 底栏放在 Box 的最外层（而不是 Scaffold.bottomBar），
 * 因为它要浮在内容上方，还要能采样内容层的流光。
 */
@Composable
fun AppContent() {
    val haptic = LocalHapticFeedback.current
    var selectedIndex by remember { mutableIntStateOf(0) }

    val tabs = remember {
        listOf(
            Tab("首页", MiuixIcons.Symbol.HomeButton.toImageVector()),
            Tab("关于", MiuixIcons.Symbol.Info.toImageVector()),
        )
    }
    val glassItems = remember(tabs) {
        tabs.map { GlassNavigationItem(icon = it.icon, label = it.label, contentDescription = it.label) }
    }

    // 从 CompositionLocal 拿到根部的录制层；底栏靠它采样流光
    val backdrop = LocalBackdrop.current

    Scaffold(
        // 透明：让根部录制层的流光透上来
        containerColor = Color.Transparent,
        topBar = {
            SmallTopAppBar(
                title = tabs[selectedIndex].label,
                color = Color.Transparent,
            )
        },
    ) { innerPadding ->
        Box(modifier = Modifier.fillMaxSize()) {

            // ---------- 页面切换动画 ----------
            // 用 AnimatedContent 让两个页面滑动 + 淡入淡出，方向跟着 tab 索引走
            AnimatedContent(
                targetState = selectedIndex,
                transitionSpec = {
                    val forward = targetState > initialState
                    val enter = slideInHorizontally(
                        animationSpec = tween(320),
                        initialOffsetX = { full -> if (forward) full / 6 else -full / 6 },
                    ) + fadeIn(animationSpec = tween(320))
                    val exit = slideOutHorizontally(
                        animationSpec = tween(320),
                        targetOffsetX = { full -> if (forward) -full / 6 else full / 6 },
                    ) + fadeOut(animationSpec = tween(320))
                    enter togetherWith exit
                },
                modifier = Modifier.fillMaxSize(),
                label = "page",
            ) { index ->
                when (index) {
                    0 -> HomePage(innerPadding)
                    else -> AboutPage(innerPadding)
                }
            }

            // ---------- 液态玻璃悬浮底栏 ----------
            GlassNavigationBar(
                items = glassItems,
                selectedIndex = selectedIndex,
                onSelect = { index ->
                    if (index != selectedIndex) {
                        // 切换 tab 时给触感
                        haptic.performHapticFeedback(HapticFeedbackType.SegmentTick)
                    }
                    selectedIndex = index
                },
                // 关键：传录制层，玻璃才能采样背后的流光
                backdrop = backdrop,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .navigationBarsPadding()
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 12.dp),
                // 自己处理安全区了，别让组件再加一次
                defaultWindowInsetsPadding = false,
            )
        }
    }
}

/** 内容区底部要留出悬浮底栏的高度（约 54dp 底栏 + 24dp 间距） */
internal val BottomBarClearance = PaddingValues(bottom = 96.dp)

internal val ContentSurfaceColor = Color.Transparent
