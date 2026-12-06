package com.example.miuixdemo.permission

import android.content.Context
import android.content.pm.PackageManager
import android.os.Build

/**
 * 应用列表可见性诊断。
 *
 * QUERY_ALL_PACKAGES 是 normal 权限：
 *   - 声明即生效，系统不会弹窗，也无法用 requestPermissions 申请
 *   - 所以「获取应用列表」这个动作本身不需要任何运行时授权
 *
 * 真正的坑在于：如果 App 不是通过正常安装器装上（比如某些侧载渠道），
 * 或者系统对 QUERY_ALL_PACKAGES 做了额外限制，PackageManager 会静默地
 * 只返回自己 —— 没有任何报错，列表看起来就是空的或者只有一条。
 *
 * 这个类的作用就是主动探测这种「静默失败」，给出明确提示，
 * 而不是让用户看到空白列表却不知道为什么。
 */
object PackageVisibility {

    /**
     * 探测当前能看到多少个包。
     *
     * @return 能看到的第三方包数量（不含自己）
     */
    fun countVisibleThirdParty(context: Context): Int {
        val pm = context.packageManager
        val all = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            pm.getInstalledPackages(PackageManager.PackageInfoFlags.of(0))
        } else {
            @Suppress("DEPRECATION")
            pm.getInstalledPackages(0)
        }
        return all.count {
            it.packageName != context.packageName &&
                (it.applicationInfo?.flags ?: 0).let { f ->
                    (f and android.content.pm.ApplicationInfo.FLAG_SYSTEM) == 0
                }
        }
    }

    /**
     * 判断应用列表权限是否「看起来有问题」。
     *
     * 如果一个第三方包都看不到，几乎可以肯定是被限制了 ——
     * 任何正常使用的 Android 设备都不可能连一个第三方 App 都没有。
     */
    fun looksBlocked(context: Context): Boolean = countVisibleThirdParty(context) == 0

    /** 给用户看的状态描述 */
    fun describe(context: Context): String {
        val n = countVisibleThirdParty(context)
        return when {
            n == 0 -> "看不到任何第三方应用，应用列表权限可能被系统限制"
            else -> "可枚举 $n 个第三方应用"
        }
    }
}
