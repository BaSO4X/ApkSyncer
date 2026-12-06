package com.example.miuixdemo.ui

import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.Alignment
import androidx.core.graphics.drawable.toBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.miuixdemo.util.AppIconCache
import top.yukonga.miuix.kmp.squircle.squircleBackground
import top.yukonga.miuix.kmp.theme.MiuixTheme

/**
 * 应用图标，照搬 Mishka 的 AppIcon。
 *
 * 两个细节值得注意：
 *   1. 缓存命中就直接画，不做淡入；未命中才用 Crossfade 淡入，避免列表滚动时一堆交叉淡入卡顿
 *   2. asImageBitmap() 每次都返回新的包装对象，直接传给 Image 会让参数永远「变了」，
 *      所以必须 remember(bitmap) 包一层
 */
@Composable
fun AppIcon(
    packageName: String,
    modifier: Modifier = Modifier,
    size: Dp = 40.dp,
) {
    val context = LocalContext.current
    val sizePx = with(LocalDensity.current) { size.roundToPx() }

    val cached = remember(packageName) { AppIconCache.getFromCache(packageName) }
    var bitmap by remember(packageName) { mutableStateOf(cached) }

    if (cached == null) {
        LaunchedEffect(packageName) {
            try {
                bitmap = AppIconCache.loadIcon(context, packageName, sizePx)
            } catch (_: Exception) {
                // 加载失败就保持 null，显示占位方块
            }
        }
    }

    // asImageBitmap 每次调用新分配包装对象，裸调会让 Image 的 bitmap 参数恒判为变了
    val image = remember(bitmap) { bitmap?.asImageBitmap() }

    Box(modifier = modifier.size(size)) {
        if (cached != null) {
            IconOrPlaceholder(image, size)
        } else {
            Crossfade(
                targetState = image,
                animationSpec = tween(durationMillis = 150),
                label = "AppIconFade",
            ) { icon -> IconOrPlaceholder(icon, size) }
        }
    }
}

/**
 * 图标或占位。
 *
 * 拿不到图标时显示系统默认的应用图标（那个绿色安卓小机器人），
 * 而不是空白方块 —— 直接问 PackageManager 要，这样能自动跟随当前 Android 版本。
 */
@Composable
private fun IconOrPlaceholder(image: ImageBitmap?, size: Dp) {
    if (image != null) {
        Image(
            bitmap = image,
            contentDescription = null,
            modifier = Modifier.size(size),
        )
    } else {
        val context = LocalContext.current
        // applicationInfo.icon = 0 时系统会返回默认图标
        val fallback = remember(size) {
            runCatching {
                val pm = context.packageManager
                val d = pm.getApplicationIcon(android.content.pm.ApplicationInfo().apply {
                    icon = android.R.mipmap.sym_def_app_icon
                })
                d.toBitmap(
                    width = size.value.toInt().coerceAtLeast(1),
                    height = size.value.toInt().coerceAtLeast(1),
                )
            }.getOrNull()
        }
        val fbImage = remember(fallback) { fallback?.asImageBitmap() }
        Box(
            modifier = Modifier.size(size),
            contentAlignment = Alignment.Center,
        ) {
            if (fbImage != null) {
                Image(
                    bitmap = fbImage,
                    contentDescription = null,
                    modifier = Modifier.size(size),
                )
            } else {
                Box(
                    modifier = Modifier
                        .size(size)
                        .squircleBackground(MiuixTheme.colorScheme.secondaryContainer, 8.dp),
                )
            }
        }
    }
}

