package com.example.miuixdemo

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import top.yukonga.miuix.kmp.basic.Scaffold
import top.yukonga.miuix.kmp.basic.SmallTopAppBar

/**
 * 页面容器：顶部栏 + 带切换动画的内容。
 *
 * 注意这里没有 bottomBar —— 底栏由 App() 放在录制层外面，
 * 因为它需要采样录制层的流光，不能和内容待在同一层。
 */
@Composable
internal fun PagesHost(
    selectedIndex: Int,
    title: String,
) {
    Scaffold(
        // 透明容器：让根部的流光背景透上来
        containerColor = Color.Transparent,
        topBar = {
            SmallTopAppBar(
                title = title,
                color = Color.Transparent,
            )
        },
    ) { innerPadding ->
        Box(modifier = Modifier.fillMaxSize()) {
            // ---------- 页面切换动画 ----------
            AnimatedContent(
                targetState = selectedIndex,
                transitionSpec = {
                    // 方向跟着索引走：往右切就从右边滑进来，往左切反之
                    val forward = targetState > initialState
                    val enter = slideInHorizontally(
                        animationSpec = tween(durationMillis = 320),
                        initialOffsetX = { full -> if (forward) full / 5 else -full / 5 },
                    ) + fadeIn(animationSpec = tween(durationMillis = 320))

                    val exit = slideOutHorizontally(
                        animationSpec = tween(durationMillis = 320),
                        targetOffsetX = { full -> if (forward) -full / 5 else full / 5 },
                    ) + fadeOut(animationSpec = tween(durationMillis = 320))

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
        }
    }
}
