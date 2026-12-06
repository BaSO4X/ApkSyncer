package com.example.miuixdemo.data

import android.content.Context
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.os.Build
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

/**
 * 一条已安装应用记录。
 */
data class InstalledApp(
    val packageName: String,
    val label: String,
    val versionName: String?,
    val versionCode: Long,
    /** base APK 路径 */
    val apkPath: String?,
    /** 拆分包（split APK）的全部路径；非 split 应用为空 */
    val splitApkPaths: List<String>,
    val isSystem: Boolean,
    val firstInstallTime: Long,
    val lastUpdateTime: Long,
    val ignored: Boolean = false,
) {
    /** 是否是 APKS（拆分安装） */
    val isSplit: Boolean get() = splitApkPaths.isNotEmpty()

    /** 所有需要打包的文件 */
    val allApkPaths: List<String>
        get() = listOfNotNull(apkPath) + splitApkPaths
}

/**
 * 扫描本机所有已安装应用，含 split APK 信息。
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

                // 拆分 APK：Android 的 PackageInfo.applicationInfo.splitSourceDirs
                val splits = appInfo.splitSourceDirs
                    ?.filterNotNull()
                    ?.toList()
                    ?: emptyList()

                InstalledApp(
                    packageName = pkg,
                    label = label,
                    versionName = pi.versionName,
                    versionCode = versionCode,
                    apkPath = appInfo.sourceDir,
                    splitApkPaths = splits,
                    isSystem = isSystem,
                    firstInstallTime = pi.firstInstallTime,
                    lastUpdateTime = pi.lastUpdateTime,
                    ignored = pkg in ignoredSet,
                )
            }.sortedBy { it.label.lowercase() }
        }

    /**
     * 判断某个应用能否被完整导出。
     *
     * 系统预装的 APK 通常在 /system 下，普通 App 读不到；
     * 拆分包则要求所有分片都可读。
     */
    fun canExport(app: InstalledApp): Boolean = app.allApkPaths.isNotEmpty() &&
        app.allApkPaths.all { path -> File(path).let { it.exists() && it.canRead() } }
}
