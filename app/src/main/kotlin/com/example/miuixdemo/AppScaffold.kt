package com.example.miuixdemo

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import top.yukonga.miuix.kmp.basic.Scaffold
import top.yukonga.miuix.kmp.basic.SmallTopAppBar
import top.yukonga.miuix.kmp.blur.LayerBackdrop
import top.yukonga.miuix.kmp.blur.layerBackdrop
import top.yukonga.miuix.kmp.glass.GlassNavigationBar
import top.yukonga.miuix.kmp.glass.GlassNavigationItem
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.symbol.HomeButton
import top.yukonga.miuix.kmp.icon.symbol.Settings
import top.yukonga.miuix.kmp.material.isRuntimeShaderSupported
import top.yukonga.miuix.kmp.symbol.toImageVector
import top.yukonga.miuix.kmp.theme.MiuixTheme

/** tab 定义：应用列表 / 同步 */
internal object TabRegistry {
    val labels = listOf("应用", "同步")
    val icons = listOf(
        MiuixIcons.Symbol.HomeButton,
        MiuixIcons.Symbol.Settings,
    )
    val pageCount: Int get() = labels.size
}

/**
 * 主骨架 —— 结构照搬官方 example 的 CompactScreenLayout：
 *
 *   Scaffold(
 *       bottomBar = { 底栏(backdrop) },      ← 底栏在录制层外，不会自采样
 *   ) { innerPadding ->
 *       Box(Modifier.layerBackdrop(backdrop)) { 页面 }   ← 只有内容被录制
 *   }
 */
@Composable
fun AppScaffold(backdrop: LayerBackdrop?) {
    val haptic = LocalHapticFeedback.current
    val context = LocalContext.current
    val vm: SyncViewModel = viewModel()
    val tabPager = rememberTabPagerState(pageCount = TabRegistry.pageCount)

    // 首次进入自动扫一次本机应用
    LaunchedEffect(Unit) {
        if (vm.apps.isEmpty()) vm.refreshApps(context)
    }

    val glassItems = remember {
        TabRegistry.labels.mapIndexed { index, label ->
            GlassNavigationItem(
                icon = TabRegistry.icons[index].toImageVector(),
                label = label,
                contentDescription = label,
            )
        }
    }

    // 玻璃是否生效：三重门控，和官方 blurActive 一致
    val blurActive = backdrop != null && isRuntimeShaderSupported()

    Scaffold(
        modifier = Modifier.fillMaxSize(),
        // 背景交给主题：浅色纯白、深色纯黑
        containerColor = MiuixTheme.colorScheme.background,
        topBar = {
            SmallTopAppBar(title = TabRegistry.labels[tabPager.selectedPage])
        },
        bottomBar = {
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
                            haptic.performHapticFeedback(HapticFeedbackType.SegmentTick)
                        }
                        tabPager.animateToPage(index)
                    },
                    backdrop = if (blurActive) backdrop else null,
                    modifier = Modifier.fillMaxWidth(),
                    defaultWindowInsetsPadding = false,
                )
            }
        },
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .then(
                    if (backdrop != null) Modifier.layerBackdrop(backdrop) else Modifier,
                ),
        ) {
            PagesPager(
                tabPager = tabPager,
                contentPadding = innerPadding,
                pageCount = TabRegistry.pageCount,
                vm = vm,
            )
        }
    }
}
