package com.example.miuixdemo

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.unit.dp
import top.yukonga.miuix.kmp.basic.Scaffold
import top.yukonga.miuix.kmp.basic.SmallTopAppBar
import top.yukonga.miuix.kmp.blur.LayerBackdrop
import top.yukonga.miuix.kmp.blur.layerBackdrop
import top.yukonga.miuix.kmp.glass.GlassNavigationBar
import top.yukonga.miuix.kmp.glass.GlassNavigationItem
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.symbol.HomeButton
import top.yukonga.miuix.kmp.icon.symbol.Info
import top.yukonga.miuix.kmp.material.isRuntimeShaderSupported
import top.yukonga.miuix.kmp.symbol.toImageVector
import top.yukonga.miuix.kmp.theme.MiuixTheme

/** tab 定义 */
internal object TabRegistry {
    val labels = listOf("首页", "关于")
    val icons = listOf(
        MiuixIcons.Symbol.HomeButton,
        MiuixIcons.Symbol.Info,
    )
    val pageCount get() = labels.size
}

/**
 * 主骨架 —— 结构严格照搬官方 example 的 CompactScreenLayout：
 *
 *   Scaffold(
 *       bottomBar = { 底栏(backdrop) },          ← 底栏天然在录制层外
 *       floatingActionButton = { ...(backdrop) },
 *   ) { innerPadding ->
 *       Box(Modifier.fillMaxSize().layerBackdrop(backdrop)) {
 *           流光背景 + pager                    ← 只有这里被录制
 *       }
 *   }
 *
 * 关键点：底栏写在 bottomBar 槽里，就不可能采样到自己。
 * 上一版把它和内容一起塞进 layerBackdrop 的 Box，才炸出 RenderThread 栈溢出。
 */
@Composable
fun AppScaffold(backdrop: LayerBackdrop?) {
    val haptic = LocalHapticFeedback.current
    val tabPager = rememberTabPagerState(pageCount = TabRegistry.pageCount)

    // 图标转 ImageVector 有成本，remember 缓存
    val glassItems = remember {
        TabRegistry.labels.mapIndexed { index, label ->
            GlassNavigationItem(
                icon = TabRegistry.icons[index].toImageVector(),
                label = label,
                contentDescription = label,
            )
        }
    }

    // 玻璃是否真的生效：三重门控，和官方 blurActive 判断一致
    val blurActive = backdrop != null && isRuntimeShaderSupported()

    Scaffold(
        modifier = Modifier.fillMaxSize(),
        // 透明容器：让录制层里的流光透上来
        containerColor = Color.Transparent,
        topBar = {
            SmallTopAppBar(
                title = TabRegistry.labels[tabPager.selectedPage],
                // 顶栏也半透明，跟流光融合
                color = Color.Transparent,
            )
        },
        bottomBar = {
            // ---------- 液态玻璃悬浮底栏 ----------
            // 官方在 bottomBar 里放底栏，这样它不在 layerBackdrop 的子树内
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 12.dp),
            ) {
                GlassNavigationBar(
                    items = glassItems,
                    selectedIndex = tabPager.selectedPage,
                    onSelect = { index ->
                        if (index != tabPager.selectedPage) {
                            // Miuix 组件不带震动，切 tab 时手动补一次
                            haptic.performHapticFeedback(HapticFeedbackType.SegmentTick)
                        }
                        tabPager.animateToPage(index)
                    },
                    backdrop = if (blurActive) backdrop else null,
                    modifier = Modifier.fillMaxWidth(),
                    // 安全区上面用 navigationBarsPadding 处理了，别再加一次
                    defaultWindowInsetsPadding = false,
                )
            }
        },
    ) { innerPadding ->
        // ---------- 被录制的内容层 ----------
        Box(
            modifier = Modifier
                .fillMaxSize()
                .then(
                    // 和官方一致：只有 backdrop 存在时才挂 layerBackdrop
                    if (backdrop != null) Modifier.layerBackdrop(backdrop) else Modifier,
                ),
        ) {
            FlowingAuroraBackground {
                PagesPager(
                    tabPager = tabPager,
                    contentPadding = innerPadding,
                    pageCount = TabRegistry.pageCount,
                )
            }
        }
    }
}
