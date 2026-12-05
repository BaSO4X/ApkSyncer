package com.example.miuixdemo

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.unit.dp
import top.yukonga.miuix.kmp.basic.Button
import top.yukonga.miuix.kmp.basic.ButtonDefaults
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.CardDefaults
import top.yukonga.miuix.kmp.basic.SmallTitle
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.theme.MiuixTheme

/** 首页：分组标题 + 卡片 + 带触感的按钮 */
@Composable
internal fun HomePage(innerPadding: PaddingValues) {
    val haptic = LocalHapticFeedback.current
    var clickCount by remember { mutableIntStateOf(0) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(innerPadding)
            .padding(bottom = 96.dp)
            .verticalScroll(rememberScrollState()),
    ) {
        SmallTitle(text = "示例分组")

        Card(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp),
            insideMargin = PaddingValues(16.dp),
            // 半透明卡片，让底下流光透上来一点，层次更明显
            colors = CardDefaults.defaultColors(
                color = MiuixTheme.colorScheme.surfaceContainer.copy(alpha = 0.72f),
            ),
        ) {
            Text(
                text = "液态玻璃悬浮底栏",
                style = MiuixTheme.textStyles.title4,
            )
            Spacer(Modifier.height(6.dp))
            Text(
                text = "底栏是 GlassNavigationBar，实时采样背后录制层的流光做模糊。" +
                    "点图标有触感反馈，切换页面有滑动过渡。",
                style = MiuixTheme.textStyles.body2,
                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
            )
        }

        Spacer(Modifier.height(12.dp))

        SmallTitle(text = "交互")

        Card(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp),
            insideMargin = PaddingValues(16.dp),
            colors = CardDefaults.defaultColors(
                color = MiuixTheme.colorScheme.surfaceContainer.copy(alpha = 0.72f),
            ),
        ) {
            Text(
                text = "按钮点了 $clickCount 次",
                style = MiuixTheme.textStyles.main,
            )
            Spacer(Modifier.height(12.dp))
            Button(
                onClick = {
                    clickCount++
                    // Miuix 的 Button 不自带震动，手动补一次
                    haptic.performHapticFeedback(HapticFeedbackType.SegmentTick)
                },
                modifier = Modifier.fillMaxWidth(),
                colors = ButtonDefaults.buttonColorsPrimary(),
            ) {
                Text(text = "点我 +1（有触感）")
            }
        }

        Spacer(Modifier.height(24.dp))
    }
}

/** 关于页：纯说明卡片，背景就是那层流动的光 */
@Composable
internal fun AboutPage(innerPadding: PaddingValues) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(innerPadding)
            .padding(bottom = 96.dp)
            .verticalScroll(rememberScrollState()),
    ) {
        SmallTitle(text = "关于")

        Card(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp),
            insideMargin = PaddingValues(16.dp),
            colors = CardDefaults.defaultColors(
                color = MiuixTheme.colorScheme.surfaceContainer.copy(alpha = 0.72f),
            ),
        ) {
            Text(text = "Miuix Demo", style = MiuixTheme.textStyles.title3)
            Spacer(Modifier.height(8.dp))
            Text(
                text = "Miuix 0.9.5-rc04 · Compose Multiplatform 1.13.0 · Kotlin 2.5.0",
                style = MiuixTheme.textStyles.body2,
                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
            )
            Spacer(Modifier.height(4.dp))
            Text(
                text = "AGP 9.5.3 · compileSdk 37.2 · minSdk 24",
                style = MiuixTheme.textStyles.body2,
                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
            )
        }

        Spacer(Modifier.height(12.dp))

        Card(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp),
            insideMargin = PaddingValues(16.dp),
            colors = CardDefaults.defaultColors(
                color = MiuixTheme.colorScheme.surfaceContainer.copy(alpha = 0.72f),
            ),
        ) {
            Text(text = "流光背景怎么做的", style = MiuixTheme.textStyles.subtitle)
            Spacer(Modifier.height(6.dp))
            Text(
                text = "6 个径向渐变光斑，位置由两条周期不同的正弦波驱动（40 秒 + 27 秒），" +
                    "所以互不同步地缓慢游动，形成流动光感。纯 Compose 绘制，不依赖 shader。",
                style = MiuixTheme.textStyles.body2,
            )
            Spacer(Modifier.height(10.dp))
            Text(text = "液态玻璃怎么做的", style = MiuixTheme.textStyles.subtitle)
            Spacer(Modifier.height(6.dp))
            Text(
                text = "根部用 rememberLayerBackdrop() 把流光录进一个图层，" +
                    "GlassNavigationBar 拿这个图层做实时模糊采样。" +
                    "流光从底栏下方经过时会被折射模糊，这就是玻璃感的来源。",
                style = MiuixTheme.textStyles.body2,
            )
        }

        Spacer(Modifier.height(24.dp))
    }
}
