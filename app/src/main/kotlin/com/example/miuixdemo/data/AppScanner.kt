package com.example.miuixdemo.data

import android.content.Context
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.os.Build
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * 一条已安装应用记录。
 *
 * 同步的核心是「怎么判断两台手机上同一个 App 是不是同一份」，
 * 所以除了包名，还要带上 versionCode / 签名摘要。
 */
data class InstalledApp(
    val packageName: String,
    val label: String,
    val versionName: String?,
    val versionCode: Long,
    /** APK 文件绝对路径，用于后续打包导出 */
    val apkPath: String?,
    /** 是否系统应用 */
    val isSystem: Boolean,
    /** 用户是否手动忽略这个包（同步时跳过） */
    val ignored: Boolean = false,
) {
    /** 比较用的指纹：包名 + 版本码 */
    val fingerprint: String get() = "$packageName@$versionCode"
}

/**
 * 扫描本机所有已安装应用。
 *
 * 只做「读取状态」，不涉及任何 root / shell 命令，普通权限即可。
 * Android 11+ 需要 QUERY_ALL_PACKAGES（已在 manifest 声明）。
 */
object AppScanner {

    suspend fun scan(context: Context, ignoredSet: Set<String>): List<InstalledApp> =
        withContext(Dispatchers.IO) {
            val pm = context.packageManager
            val packages = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                pm.getInstalledPackages(
                    PackageManager.PackageInfoFlags.of(PackageManager.GET_META_DATA.toLong()),
                )
            } else {
                @Suppress("DEPRECATION")
                pm.getInstalledPackages(PackageManager.GET_META_DATA)
            }

            packages.mapNotNull { pi ->
                val appInfo = pi.applicationInfo ?: return@mapNotNull null
                val pkg = pi.packageName

                // 过滤掉自己
                if (pkg == context.packageName) return@mapNotNull null

                val isSystem = (appInfo.flags and ApplicationInfo.FLAG_SYSTEM) != 0 ||
                    (appInfo.flags and ApplicationInfo.FLAG_UPDATED_SYSTEM_APP) != 0

                val label = runCatching {
                    pm.getApplicationLabel(appInfo).toString()
                }.getOrElse { pkg }

                val versionCode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                    pi.longVersionCode
                } else {
                    @Suppress("DEPRECATION")
                    pi.versionCode.toLong()
                }

                InstalledApp(
                    packageName = pkg,
                    label = label,
                    versionName = pi.versionName,
                    versionCode = versionCode,
                    apkPath = appInfo.sourceDir,
                    isSystem = isSystem,
                    ignored = pkg in ignoredSet,
                )
            }.sortedBy { it.label.lowercase() }
        }
}
