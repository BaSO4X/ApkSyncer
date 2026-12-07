package com.example.miuixdemo.util

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.statusBars
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import top.yukonga.miuix.kmp.basic.TopAppBarDefaults
import top.yukonga.miuix.kmp.blur.BlendColorEntry
import top.yukonga.miuix.kmp.blur.BlurColors
import top.yukonga.miuix.kmp.blur.LayerBackdrop
import top.yukonga.miuix.kmp.blur.ProgressiveBlur
import top.yukonga.miuix.kmp.blur.layerBackdrop
import top.yukonga.miuix.kmp.blur.progressiveTextureBlur
import top.yukonga.miuix.kmp.blur.rememberLayerBackdrop
import top.yukonga.miuix.kmp.glass.GlassTopAppBarDefaults
import top.yukonga.miuix.kmp.theme.MiuixTheme

/**
 * 顶栏模糊带上叠加的那层底色不透明度。
 *
 * 这是「顶栏透不透」的唯一总开关，调它一个就够：
 *   1.00f -> 完全不透明，等于一块纯白条，什么都透不出来
 *   0.30f -> 原来的值，磨砂白，下面的列表几乎见不到
 *   0.10f -> 现在这版，只留一点点底色压住过亮内容，模糊仍在，能看见下面在滚
 *   0.00f -> 只剩模糊，不加底色；浅色主题下滚动文字发糊、可读性差
 *
 * 注意：这只影响「颜色叠加」，不影响模糊本身。
 * 模糊半径是 progressiveTextureBlur 的 blurRadius，改它才是改「糊不糊」。
 */
private const val TopBarBlendAlpha = 0.10f

/**
 * 创建顶栏用的 backdrop。
 *
 * 这里先铺一层 surface 再画内容，保证采样底色不透明、不会出现透明穿透。
 */
@Composable
fun rememberMiuixBlurBackdrop(): LayerBackdrop {
    val surfaceColor = MiuixTheme.colorScheme.surface
    return rememberLayerBackdrop {
        drawRect(surfaceColor)
        drawContent()
    }
}

/**
 * 渐进式模糊顶栏背景 —— 从 MiuiBackGestureHook 搬过来的实现。
 *
 * 和 GlassTopAppBar 自带的 band 不同的是：
 * 这个 band 在列表无法滚动时也不会淡出，所以过度滚动的列表内容
 * 在顶栏下方依然保持模糊，视觉上更连贯。
 */
@Composable
fun MiuixProgressiveAppBarSurface(
    backdrop: LayerBackdrop,
    modifier: Modifier = Modifier,
    content: @Composable (renderedBackdrop: LayerBackdrop) -> Unit,
) {
    val renderedBackdrop = rememberLayerBackdrop()
    val topInset = WindowInsets.statusBars.getTop(LocalDensity.current)
    val blurColors = BlurColors(
        blendColors = listOf(
            BlendColorEntry(MiuixTheme.colorScheme.surface.copy(alpha = TopBarBlendAlpha)),
        ),
    )
    Box(modifier = modifier) {
        Box(
            modifier = Modifier
                .matchParentSize()
                .layout { measurable, constraints ->
                    // 模糊带要比顶栏高度再高一点，这样内容滑到下方仍是渐变过渡
                    val bandHeight = (
                        topInset + TopAppBarDefaults.CollapsedHeight.toPx() + 20.dp.toPx()
                        ) * 1.2f
                    val placeable = measurable.measure(
                        constraints.copy(
                            minHeight = bandHeight.toInt(),
                            maxHeight = bandHeight.toInt(),
                        ),
                    )
                    layout(constraints.maxWidth, constraints.maxHeight) {
                        placeable.placeRelative(0, 0)
                    }
                }
                .layerBackdrop(renderedBackdrop)
                .progressiveTextureBlur(
                    backdrop = backdrop,
                    shape = RectangleShape,
                    gradient = ProgressiveBlur.Top.copy(curve = 0.5f),
                    blurRadius = GlassTopAppBarDefaults.ProgressiveBlurRadius.value,
                    colors = blurColors,
                ),
        )
        content(renderedBackdrop)
    }
}
