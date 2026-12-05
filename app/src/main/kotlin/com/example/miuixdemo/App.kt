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
import androidx.compose.ui.unit.dp
import top.yukonga.miuix.kmp.basic.Button
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.NavigationBar
import top.yukonga.miuix.kmp.basic.NavigationBarItem
import top.yukonga.miuix.kmp.basic.Scaffold
import top.yukonga.miuix.kmp.basic.SmallTitle
import top.yukonga.miuix.kmp.basic.SmallTopAppBar
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.symbol.HomeButton
import top.yukonga.miuix.kmp.icon.symbol.Info
import top.yukonga.miuix.kmp.symbol.toImageVector
import top.yukonga.miuix.kmp.theme.ColorSchemeMode
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.theme.ThemeController

/**
 * App 根节点：一个 MiuixTheme（跟随系统明暗）+ 一个 Scaffold。
 * 页面切换只用 selectedIndex 一个整数，不引入导航库，最容易看懂。
 */
@Composable
fun App() {
    // ThemeController 要在根部 remember 一次，不能每个页面各建一个
    val controller = remember { ThemeController(ColorSchemeMode.System) }

    MiuixTheme(controller = controller) {
        var selectedIndex by remember { mutableIntStateOf(0) }
        val pages = listOf("首页", "关于")

        // NavigationBarItem 只接受 ImageVector，Symbol 要转换一次；
        // remember 缓存，避免每次重组都重建图标路径
        val homeIcon = remember { MiuixIcons.Symbol.HomeButton.toImageVector() }
        val infoIcon = remember { MiuixIcons.Symbol.Info.toImageVector() }
        val icons = listOf(homeIcon, infoIcon)

        Scaffold(
            topBar = {
                SmallTopAppBar(title = pages[selectedIndex])
            },
            bottomBar = {
                NavigationBar {
                    pages.forEachIndexed { index, label ->
                        NavigationBarItem(
                            selected = selectedIndex == index,
                            onClick = { selectedIndex = index },
                            icon = icons[index],
                            label = label,
                        )
                    }
                }
            },
        ) { innerPadding ->
            when (selectedIndex) {
                0 -> HomePage(innerPadding)
                else -> AboutPage(innerPadding)
            }
        }
    }
}

/** 首页：分组标题 + 卡片 + 按钮 */
@Composable
private fun HomePage(innerPadding: PaddingValues) {
    var clickCount by remember { mutableIntStateOf(0) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            // 先 padding 再 verticalScroll：内边距作用在滚动内容的子节点上
            .padding(innerPadding)
            .verticalScroll(rememberScrollState()),
    ) {
        SmallTitle(text = "示例分组")

        Card(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp),
            insideMargin = PaddingValues(16.dp),
        ) {
            Text(
                text = "这是一个 Miuix Card",
                style = MiuixTheme.textStyles.title4,
            )
            Spacer(Modifier.height(6.dp))
            Text(
                text = "Card 用 cornerRadius 和 insideMargin 控制外观，没有 shape / elevation 参数。",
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
        ) {
            Text(
                text = "按钮点了 $clickCount 次",
                style = MiuixTheme.textStyles.main,
            )
            Spacer(Modifier.height(12.dp))
            Button(
                onClick = { clickCount++ },
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(text = "点我 +1")
            }
        }

        Spacer(Modifier.height(24.dp))
    }
}

/** 关于页：纯文本，说明这个 demo 的构成 */
@Composable
private fun AboutPage(innerPadding: PaddingValues) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(innerPadding)
            .verticalScroll(rememberScrollState()),
    ) {
        SmallTitle(text = "关于")

        Card(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp),
            insideMargin = PaddingValues(16.dp),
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
            Spacer(Modifier.height(12.dp))
            Text(
                text = "整个 APK 由 GitHub Actions 云端构建，本地不需要安装 Android SDK。",
                style = MiuixTheme.textStyles.body1,
            )
        }

        Spacer(Modifier.height(24.dp))
    }
}
