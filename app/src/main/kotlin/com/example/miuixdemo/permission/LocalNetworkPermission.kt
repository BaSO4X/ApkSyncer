package com.example.miuixdemo.permission

import android.app.Activity
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.content.ContextCompat

/**
 * 局域网权限管理。
 *
 * Android 17 (API 37) 起，targetSdk >= 37 的 App 默认被封锁局域网访问：
 * 起 ServerSocket 监听、连别人的 IP，全部会被拦。
 * 必须声明并【运行时申请】ACCESS_LOCAL_NETWORK（属于 NEARBY_DEVICES 组）。
 *
 * Android 16 及以下没有这个权限，直接视为已授予。
 */
object LocalNetworkPermission {

    /**
     * 用字面量而不是 Manifest.permission.ACCESS_LOCAL_NETWORK：
     * 这个常量在 API 37 才加入，用字面量可以避免 compileSdk 之外的意外依赖。
     */
    const val NAME: String = "android.permission.ACCESS_LOCAL_NETWORK"

    /** 该权限在 API 37 才存在 */
    val isRequired: Boolean
        get() = Build.VERSION.SDK_INT >= 37

    /** 用于 requestPermissions 的数组；不需要时返回空数组 */
    fun permissionArray(): Array<String> =
        if (isRequired) arrayOf(NAME) else emptyArray()

    /** 是否已经拿到权限 */
    fun isGranted(context: Context): Boolean {
        if (!isRequired) return true
        return ContextCompat.checkSelfPermission(context, NAME) ==
            PackageManager.PERMISSION_GRANTED
    }

    /**
     * 权限被拒后是否还能再次弹窗。
     * 返回 false 表示用户勾了「不再询问」，只能引导去系统设置手动开。
     */
    fun canAskAgain(activity: Activity): Boolean {
        if (!isRequired) return false
        return activity.shouldShowRequestPermissionRationale(NAME)
    }

    /** 描述当前状态，用于界面提示 */
    fun describe(context: Context): String = when {
        !isRequired -> "当前系统无需此权限（Android 16 及以下）"
        isGranted(context) -> "已获得局域网访问权限"
        else -> "未获得局域网访问权限，无法同步"
    }
}
