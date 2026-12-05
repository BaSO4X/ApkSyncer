package com.example.miuixdemo

import androidx.compose.foundation.layout.Box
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
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.unit.dp
import top.yukonga.miuix.kmp.blur.Backdrop
import top.yukonga.miuix.kmp.blur.layerBackdrop
import top.yukonga.miuix.kmp.blur.rememberLayerBackdrop
import top.yukonga.miuix.kmp.glass.GlassNavigationBar
import top.yukonga.miuix.kmp.glass.GlassNavigationItem
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.symbol.HomeButton
import top.yukonga.miuix.kmp.icon.symbol.Info
import top.yukonga.miuix.kmp.symbol.toImageVector
import top.yukonga.miuix.kmp.theme.ColorSchemeMode
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.theme.ThemeController

/** tab 数据 */
private data class Tab(
    val label: String,
    val icon: androidx.compose.ui.graphics.vector.ImageVector,
)

/**
 * App 根节点。
 *
 * ⚠️ 这里有一个必须遵守的硬约束，违反会直接原生崩溃（SIGSEGV / 栈溢出）：
 *
 *   GlassNavigationBar 绝对不能放在 Modifier.layerBackdrop(...) 所修饰的那个 Box 里面。
 *
 * 因为 layerBackdrop 会把子树录进一块离屏图层，而玻璃底栏要去采样这块图层。
 * 如果底栏自己也在被录制的子树里，它就等于在采样自己 → 渲染树出现环 →
 * libhwui 的 prepareTreeImpl 无限递归 → 栈溢出崩溃。
 *
 * 所以正确的层次是：
 *
 *   Box (根)
 *   ├── Box(layerBackdrop)   ← 只放背景和页面，被录制
 *   └── GlassNavigationBar   ← 同级兄弟，在录制层外面，采样上面的录制层
 */
@Composable
fun App() {
    val controller = remember { ThemeController(ColorSchemeMode.System) }
    val haptic = LocalHapticFeedback.current

    MiuixTheme(controller = controller) {
        // 录制层。注意不要传 backgroundColor：流光背景自己会铺满，
        // 传了反而会在底下多刷一层不透明色。
        // 另外联发科机型 resume 后这里会返回新的 LayerBackdrop，
        // 所以依赖它的对象都要以 backdrop 为 key（下面 remember 已处理）。
        val backdrop = rememberLayerBackdrop()

        // 选中状态提到根部：录制层内（页面）和录制层外（底栏）都要用它
        var selectedIndex by remember { mutableIntStateOf(0) }

        val tabs = remember {
            listOf(
                Tab("首页", MiuixIcons.Symbol.HomeButton.toImageVector()),
                Tab("关于", MiuixIcons.Symbol.Info.toImageVector()),
            )
        }
        val glassItems = remember(tabs) {
            tabs.map {
                GlassNavigationItem(
                    icon = it.icon,
                    label = it.label,
                    contentDescription = it.label,
                )
            }
        }

        Box(modifier = Modifier.fillMaxSize()) {

            // ---------- 被录制的图层：流光背景 + 页面 ----------
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .layerBackdrop(backdrop),
            ) {
                FlowingAuroraBackground {
                    PagesHost(
                        selectedIndex = selectedIndex,
                        title = tabs[selectedIndex].label,
                    )
                }
            }

            // ---------- 液态玻璃悬浮底栏（在录制层外面） ----------
            GlassNavigationBar(
                items = glassItems,
                selectedIndex = selectedIndex,
                onSelect = { index ->
                    if (index != selectedIndex) {
                        // Miuix 组件不自带震动，切 tab 时手动给一次触感
                        haptic.performHapticFeedback(HapticFeedbackType.SegmentTick)
                    }
                    selectedIndex = index
                },
                backdrop = backdrop,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .navigationBarsPadding()
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 12.dp),
                // 安全区已经在上面用 navigationBarsPadding 处理了，别再加一次
                defaultWindowInsetsPadding = false,
            )
        }
    }
}
