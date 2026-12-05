package com.example.miuixdemo

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import kotlin.math.min
import kotlin.math.sin

/** 一个光斑的固定参数 */
private data class Blob(
    val color: Color,
    /** 基准角度（弧度） */
    val angle: Float,
    /** 绕中心的轨道半径占画布比例 */
    val orbit: Float,
    /** 轨道半径的呼吸幅度 */
    val amp: Float,
    /** 相位差，让各光斑不同步 */
    val phase: Float,
    /** 光斑半径占短边比例 */
    val radius: Float,
)

/**
 * 流动的极光背景。
 *
 * 原理很简单：放 6 个径向渐变的光斑在画布上，每个光斑的位置由
 * 两条周期不同的正弦波驱动（40 秒主时间轴 + 27 秒副时间轴），
 * 所以它们永远不会同步、一直在缓慢游动，看起来就是流动的光。
 *
 * 纯 Compose 绘制，不用 shader，API 24 也能跑。
 */
@Composable
fun FlowingAuroraBackground(
    modifier: Modifier = Modifier,
    content: @Composable BoxScope.() -> Unit = {},
) {
    val dark = isSystemInDarkTheme()

    val transition = rememberInfiniteTransition(label = "aurora")

    // 主时间轴：40 秒一圈，匀速（流光要慢，不能有顿挫）
    val t by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 40_000, easing = LinearEasing),
            repeatMode = RepeatMode.Restart,
        ),
        label = "t",
    )

    // 副时间轴：27 秒往返，用来给光斑加扰动
    val t2 by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 27_000, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "t2",
    )

    val baseColors = remember(dark) {
        if (dark) {
            listOf(Color(0xFF151029), Color(0xFF0C1626), Color(0xFF1E1024))
        } else {
            listOf(Color(0xFFF4F1FF), Color(0xFFEAF4FF), Color(0xFFFDEEF6))
        }
    }

    val blobs = remember(dark) {
        if (dark) {
            listOf(
                Blob(Color(0xFF7B5CFF), 0.35f, 0.30f, 0.10f, 0.00f, 0.55f),
                Blob(Color(0xFF3FA5FF), 2.10f, 0.34f, 0.12f, 0.35f, 0.50f),
                Blob(Color(0xFFFF6FB5), 3.90f, 0.28f, 0.09f, 0.62f, 0.46f),
                Blob(Color(0xFF41E0D0), 5.30f, 0.32f, 0.11f, 0.18f, 0.40f),
                Blob(Color(0xFF9D6BFF), 1.20f, 0.26f, 0.08f, 0.83f, 0.44f),
                Blob(Color(0xFFFF9A6B), 4.60f, 0.24f, 0.07f, 0.47f, 0.34f),
            )
        } else {
            listOf(
                Blob(Color(0xFFB9A6FF), 0.35f, 0.30f, 0.10f, 0.00f, 0.55f),
                Blob(Color(0xFFA6D4FF), 2.10f, 0.34f, 0.12f, 0.35f, 0.50f),
                Blob(Color(0xFFFFB6D9), 3.90f, 0.28f, 0.09f, 0.62f, 0.46f),
                Blob(Color(0xFFA6F0E8), 5.30f, 0.32f, 0.11f, 0.18f, 0.40f),
                Blob(Color(0xFFD2BDFF), 1.20f, 0.26f, 0.08f, 0.83f, 0.44f),
                Blob(Color(0xFFFFD2B0), 4.60f, 0.24f, 0.07f, 0.47f, 0.34f),
            )
        }
    }

    val baseBrush = remember(baseColors) {
        Brush.linearGradient(colors = baseColors, start = Offset.Zero)
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(baseBrush),
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height
            val tau = 6.2831853f

            blobs.forEachIndexed { index, b ->
                // 主时间轴推进角度；偶数位和奇数位扰动方向相反，轨迹更自然
                val angle = b.angle + t * tau +
                    if (index % 2 == 0) t2 * 0.8f else -t2 * 0.6f

                // 轨道半径呼吸
                val orbitR = b.orbit + b.amp * sin(t2 * tau + b.phase * tau)

                val cx = w * (0.5f + orbitR * kotlin.math.cos(angle))
                val cy = h * (0.5f + orbitR * sin(angle) * 1.15f)

                // 半径呼吸，避免死板
                val breathe = 1f + 0.12f * sin(t * tau * 2f + b.phase * tau)
                val r = min(w, h) * b.radius * breathe

                // 中心半透明 → 边缘全透明，形成柔和光团
                val center = b.color.copy(alpha = if (dark) 0.55f else 0.62f)
                val mid = b.color.copy(alpha = if (dark) 0.28f else 0.34f)

                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(center, mid, b.color.copy(alpha = 0f), Color.Transparent),
                        center = Offset(cx, cy),
                        radius = r,
                    ),
                    radius = r,
                    center = Offset(cx, cy),
                )
            }
        }

        content()
    }
}
