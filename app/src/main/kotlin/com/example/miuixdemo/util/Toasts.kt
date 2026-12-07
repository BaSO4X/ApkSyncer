package com.example.miuixdemo.util

import android.content.Context
import android.widget.Toast

/**
 * 轻量 Toast 封装。
 *
 * 之前用 statusText 在界面上显示「快照已生成」「打包完成 6 兆」这类信息，
 * 那些文字一直挂在页面上很碍眼，而且占地方。统一改成 Toast：
 * 只在该提示的时候冒一下，然后自动消失。
 */
object Toasts {

    private var current: Toast? = null

    fun show(context: Context, message: String) {
        if (message.isBlank()) return
        runCatching {
            // 连续弹时先取消上一个，避免排队积压
            current?.cancel()
            current = Toast.makeText(context.applicationContext, message, Toast.LENGTH_SHORT)
                .also { it.show() }
        }
    }
}
