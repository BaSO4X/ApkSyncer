package com.example.miuixdemo.data

import android.content.Context
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.os.Build
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * 一条已安装应用记录。
 */
data class InstalledApp(
    val packageName: String,
    val label: String,
    val versionName: String?,
    val versionCode: Long,
    /** APK 文件绝对路径，用于打包导出 */
    val apkPath: String?,
    val isSystem: Boolean,
    /** 首次安装时间（毫秒） */
    val firstInstallTime: Long,
    /** 最后更新时间（毫秒） */
    val lastUpdateTime: Long,
    /** 用户手动忽略 */
    val ignored: Boolean = false,
)

/**
 * 扫描本机所有已安装应用。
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
                    firstInstallTime = pi.firstInstallTime,
                    lastUpdateTime = pi.lastUpdateTime,
                    ignored = pkg in ignoredSet,
                )
            }.sortedBy { it.label.lowercase() }
        }
}
