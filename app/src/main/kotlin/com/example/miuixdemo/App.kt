package com.example.miuixdemo

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import top.yukonga.miuix.kmp.blur.Backdrop
import top.yukonga.miuix.kmp.blur.layerBackdrop
import top.yukonga.miuix.kmp.blur.rememberLayerBackdrop
import top.yukonga.miuix.kmp.theme.ColorSchemeMode
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.theme.ThemeController

/**
 * 录制层通过 CompositionLocal 往下传，这样页面内部不用层层手写参数。
 * 用 staticCompositionLocalOf：backdrop 只在根部创建一次，生命周期内不变化。
 */
val LocalBackdrop = staticCompositionLocalOf<Backdrop?> { null }

/**
 * App 根节点。
 *
 * 整个「液态玻璃」成立的关键是录制层和玻璃层的分工：
 *
 *   1. rememberLayerBackdrop() 建一块离屏图层
 *   2. 流光背景 + 页面内容用 Modifier.layerBackdrop(backdrop) 标记 → 被录进这块图层
 *   3. 玻璃底栏画在录制层「外面」，拿 backdrop 去采样那块图层 → 才有折射模糊
 *
 * 如果底栏也被录进同一块图层，它就是在采样自己，玻璃效果会直接消失。
 */
@Composable
fun App() {
    val controller = remember { ThemeController(ColorSchemeMode.System) }

    MiuixTheme(controller = controller) {
        // 注意：部分机型（如联发科）resume 后这里会返回新的 LayerBackdrop，
        // 所以任何依赖 backdrop 的派生对象都要以它作为 key
        val backdrop = rememberLayerBackdrop(
            backgroundColor = MiuixTheme.colorScheme.surface,
        )

        CompositionLocalProvider(LocalBackdrop provides backdrop) {
            Box(modifier = Modifier.fillMaxSize()) {
                // ---------- 被录制的内容层 ----------
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .layerBackdrop(backdrop),
                ) {
                    FlowingAuroraBackground {
                        AppContent()
                    }
                }
            }
        }
    }
}
