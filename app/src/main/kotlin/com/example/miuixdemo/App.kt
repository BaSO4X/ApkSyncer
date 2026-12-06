package com.example.miuixdemo

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import top.yukonga.miuix.kmp.blur.rememberLayerBackdrop
import top.yukonga.miuix.kmp.material.isRuntimeShaderSupported
import top.yukonga.miuix.kmp.theme.ColorSchemeMode
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.theme.ThemeController

/**
 * App 根节点 —— 结构照搬官方 example 的 rememberBlurBackdrop()。
 *
 * 录制层与玻璃层的分工：
 *   1. rememberLayerBackdrop() 建离屏录制层
 *   2. Scaffold.bottomBar 里放玻璃底栏      ← 在录制层外
 *   3. Scaffold content 里挂 layerBackdrop  ← 只有内容被录制
 *
 * 底栏永远不可能采样到自己，所以不会出现渲染树成环导致的
 * RenderThread 栈溢出（历史崩溃就是这么来的）。
 */
@Composable
fun App() {
    val controller = remember { ThemeController(ColorSchemeMode.System) }

    MiuixTheme(controller = controller) {
        // 与官方一致：只有 runtime shader 可用（Android API 33+）才建录制层，
        // 否则返回 null，底栏自动退化成不透明填充。
        // isRuntimeShaderSupported() 是设备级常量，分支稳定，不会打乱 Compose 的 slot 表。
        val backdrop = if (isRuntimeShaderSupported()) {
            rememberLayerBackdrop(backgroundColor = MiuixTheme.colorScheme.surface)
        } else {
            null
        }

        AppScaffold(backdrop = backdrop)
    }
}
