package com.example.miuixdemo

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.miuixdemo.data.AppScanner
import com.example.miuixdemo.data.InstalledApp
import com.example.miuixdemo.sync.ApkPacker
import com.example.miuixdemo.sync.RootFileOps
import com.example.miuixdemo.sync.SharedFile
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class SyncViewModel : ViewModel() {

    // ---------- 应用列表 ----------
    var apps by mutableStateOf<List<InstalledApp>>(emptyList())
        private set

    var scanning by mutableStateOf(false)
        private set

    private val ignoredSet = mutableSetOf<String>()

    // ---------- root 状态 ----------
    var rootAvailable by mutableStateOf(false)
        private set

    fun checkRoot() {
        viewModelScope.launch {
            rootAvailable = withContext(Dispatchers.IO) { RootFileOps.hasRoot() }
        }
    }

    // ---------- 扫描本机应用 ----------
    fun refreshApps(context: Context) {
        if (scanning) return
        viewModelScope.launch {
            scanning = true
            errorText = null
            try {
                ignoredSet.clear()
                ignoredSet.addAll(loadIgnored(context))
                apps = AppScanner.scan(context, ignoredSet)
                statusText = "已扫描 " + apps.size + " 个应用"
            } catch (t: Throwable) {
                errorText = "扫描失败：" + t.message
            } finally {
                scanning = false
            }
        }
    }

    fun toggleIgnore(context: Context, packageName: String) {
        if (!ignoredSet.add(packageName)) ignoredSet.remove(packageName)
        saveIgnored(context)
        apps = apps.map {
            if (it.packageName == packageName) it.copy(ignored = packageName in ignoredSet) else it
        }
    }

    private fun prefsName() = "apk_sync"

    private fun loadIgnored(context: Context): Set<String> {
        val sp = context.getSharedPreferences(prefsName(), Context.MODE_PRIVATE)
        return sp.getStringSet("ignored", emptySet())?.toSet() ?: emptySet()
    }

    private fun saveIgnored(context: Context) {
        context.getSharedPreferences(prefsName(), Context.MODE_PRIVATE)
            .edit().putStringSet("ignored", ignoredSet.toSet()).apply()
    }

    // ---------- 分享：打包本机独有的包 ----------

    var statusText by mutableStateOf("")
        private set

    var errorText by mutableStateOf<String?>(null)
        private set

    var progress by mutableStateOf(0f)
        private set

    /** 把指定包名的 APK 打成 zip 并调起系统分享 */
    fun sharePackages(context: Context, packageNames: List<String>) {
        if (packageNames.isEmpty()) {
            statusText = "没有选中任何应用"
            return
        }
        viewModelScope.launch {
            try {
                progress = 0f
                statusText = "正在打包 " + packageNames.size + " 个 APK ..."
                errorText = null

                val paths = packageNames.mapNotNull { pkg ->
                    apps.firstOrNull { it.packageName == pkg }?.apkPath
                }
                if (paths.isEmpty()) {
                    errorText = "找不到可读的 APK 文件"
                    return@launch
                }

                val zip = withContext(Dispatchers.IO) {
                    ApkPacker.packToZip(context, paths) { done, total ->
                        progress = done.toFloat() / total
                    }
                }
                progress = 1f
                statusText = "打包完成：" + zip.name +
                    "（" + paths.size + " 个 APK，" + formatSize(zip.length()) + "）"

                ApkPacker.shareZip(context, zip)
            } catch (t: Throwable) {
                errorText = "打包失败：" + t.message
            }
        }
    }

    // ---------- 接收：扫描 MiShare ----------

    /** MiShare 目录（小米互传落地的位置） */
    val miShareDir: String = "/storage/emulated/0/Download/MiShare"

    /** 已发现的同步包 */
    val receivedZips = mutableStateListOf<SharedFile>()

    /** 已解出的 APK */
    val receivedApks = mutableStateListOf<SharedFile>()

    /** 扫描 MiShare，找 zip / apk */
    fun scanMiShare() {
        viewModelScope.launch {
            statusText = "正在扫描 MiShare ..."
            errorText = null
            try {
                val found = withContext(Dispatchers.IO) {
                    RootFileOps.listFiles(miShareDir, listOf(".zip", ".apk"))
                }
                receivedZips.clear()
                receivedZips.addAll(found.filter { it.name.endsWith(".zip", true) })
                receivedApks.clear()
                receivedApks.addAll(found.filter { it.name.endsWith(".apk", true) })

                statusText = "MiShare 里找到 " + receivedZips.size + " 个 zip、" +
                    receivedApks.size + " 个 apk"
            } catch (t: Throwable) {
                errorText = "扫描 MiShare 失败：" + t.message
            }
        }
    }

    /** 解压一个 zip，把里面的 apk 列出来 */
    fun expandZip(context: Context, zip: SharedFile) {
        viewModelScope.launch {
            statusText = "正在解压 " + zip.name + " ..."
            errorText = null
            try {
                val outDir = context.cacheDir.absolutePath + "/unzip"
                val apkPaths = withContext(Dispatchers.IO) {
                    RootFileOps.unzipApks(zip.path, outDir)
                }
                if (apkPaths.isEmpty()) {
                    errorText = "这个 zip 里没有 apk"
                    return@launch
                }
                // 直接用 root 静默安装
                var ok = 0
                apkPaths.forEach { p ->
                    val (success, out) = withContext(Dispatchers.IO) {
                        RootFileOps.installApk(p)
                    }
                    if (success) ok++ else android.util.Log.e("SyncVM", "安装失败 $p: $out")
                }
                statusText = "已安装 " + ok + "/" + apkPaths.size + " 个 APK"
                if (ok < apkPaths.size) errorText = "部分 APK 安装失败，检查是否签名冲突或版本降级被拒"
            } catch (t: Throwable) {
                errorText = "解压或安装失败：" + t.message
            }
        }
    }

    /** 安装单个 apk */
    fun installApk(apk: SharedFile) {
        viewModelScope.launch {
            statusText = "正在安装 " + apk.name + " ..."
            val (success, out) = withContext(Dispatchers.IO) {
                RootFileOps.installApk(apk.path)
            }
            if (success) {
                statusText = "安装成功：" + apk.name
                errorText = null
            } else {
                errorText = "安装失败：" + out
            }
        }
    }

    /** 删除 MiShare 里的文件 */
    fun deleteShared(file: SharedFile) {
        viewModelScope.launch {
            val ok = withContext(Dispatchers.IO) { RootFileOps.delete(file.path) }
            if (ok) {
                receivedZips.removeAll { it.path == file.path }
                receivedApks.removeAll { it.path == file.path }
                statusText = "已删除：" + file.name
            } else {
                errorText = "删除失败：" + file.name
            }
        }
    }

    fun clearError() {
        errorText = null
    }

    private fun formatSize(bytes: Long): String = when {
        bytes > 1024L * 1024 * 1024 -> "%.2f GB".format(bytes / 1024.0 / 1024 / 1024)
        bytes > 1024L * 1024 -> "%.1f MB".format(bytes / 1024.0 / 1024)
        bytes > 1024 -> "%.0f KB".format(bytes / 1024.0)
        else -> "$bytes B"
    }
}
