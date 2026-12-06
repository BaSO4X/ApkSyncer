package com.example.miuixdemo

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import top.yukonga.miuix.kmp.blur.rememberLayerBackdrop
import top.yukonga.miuix.kmp.material.isRuntimeShaderSupported
import top.yukonga.miuix.kmp.theme.ColorSchemeMode
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.theme.ThemeController

/**
 * App 根节点。
 *
 * 背景用默认主题色（浅色纯白 / 深色纯黑），不再铺自定义流光。
 * 玻璃底栏仍然采样 layerBackdrop，所以白底上会呈现出磨砂玻璃的层次。
 */
@Composable
fun App() {
    val controller = remember { ThemeController(ColorSchemeMode.System) }

    MiuixTheme(controller = controller) {
        // 只有 runtime shader 可用（Android API 33+）才建录制层，否则玻璃退化为不透明填充
        val backdrop = if (isRuntimeShaderSupported()) {
            rememberLayerBackdrop(backgroundColor = MiuixTheme.colorScheme.background)
        } else {
            null
        }

        AppScaffold(backdrop = backdrop)
    }
}
