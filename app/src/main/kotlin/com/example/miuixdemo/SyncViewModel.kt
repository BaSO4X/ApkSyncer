package com.example.miuixdemo

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.miuixdemo.data.AppManifest
import com.example.miuixdemo.data.AppScanner
import com.example.miuixdemo.data.DiffResult
import com.example.miuixdemo.data.InstalledApp
import com.example.miuixdemo.data.ManifestDiff
import com.example.miuixdemo.data.ManifestFile
import com.example.miuixdemo.sync.ApkPacker
import com.example.miuixdemo.sync.RootFileOps
import com.example.miuixdemo.sync.SharedFile
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class SyncViewModel : ViewModel() {

    // ================= 设备名 =================

    /** 用户给这台手机起的名字，用于在对方设备上识别清单归属 */
    var deviceName by mutableStateOf("")
        private set

    fun loadDeviceName(context: Context) {
        val sp = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        deviceName = sp.getString(KEY_DEVICE_NAME, null)
            ?: (android.os.Build.MODEL ?: "Android")
    }

    fun setDeviceName(context: Context, name: String) {
        val clean = name.trim().take(24)
        if (clean.isBlank()) return
        deviceName = clean
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit().putString(KEY_DEVICE_NAME, clean).apply()
    }

    // ================= 应用列表 =================

    var apps by mutableStateOf<List<InstalledApp>>(emptyList())
        private set

    var scanning by mutableStateOf(false)
        private set

    private val ignoredSet = mutableSetOf<String>()

    fun refreshApps(context: Context) {
        if (scanning) return
        viewModelScope.launch {
            scanning = true
            errorText = null
            try {
                ignoredSet.clear()
                ignoredSet.addAll(loadIgnored(context))
                apps = AppScanner.scan(context, ignoredSet)
                statusText = "已扫描 ${apps.size} 个应用"
            } catch (t: Throwable) {
                errorText = "扫描失败：${t.message}"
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

    // ================= root =================

    var rootAvailable by mutableStateOf(false)
        private set

    fun checkRoot() {
        viewModelScope.launch {
            rootAvailable = withContext(Dispatchers.IO) { RootFileOps.hasRoot() }
        }
    }

    // ================= 导出清单 =================

    var statusText by mutableStateOf("")
        private set

    var errorText by mutableStateOf<String?>(null)
        private set

    var progress by mutableStateOf(0f)
        private set

    /** 导出本机清单并分享出去 */
    fun exportManifest(context: Context) {
        if (apps.isEmpty()) {
            errorText = "还没有扫描到应用，先刷新列表"
            return
        }
        viewModelScope.launch {
            try {
                errorText = null
                statusText = "正在生成清单 ..."
                val manifest = AppManifest.fromApps(deviceName, apps)
                val file = withContext(Dispatchers.IO) {
                    ManifestFile.write(context, manifest)
                }
                statusText = "清单已生成：${file.name}（${manifest.entries.size} 个应用，" +
                    "${formatSize(file.length())}）"
                ManifestFile.share(context, file, deviceName)
            } catch (t: Throwable) {
                errorText = "导出失败：${t.message}"
            }
        }
    }

    // ================= 接收清单并对比 =================

    val miShareDir: String = "/storage/emulated/0/Download/MiShare"

    /** MiShare 里发现的清单文件 */
    val receivedManifests = mutableStateListOf<SharedFile>()

    /** MiShare 里发现的 zip / apk（保留，给以后的 APK 传输用） */
    val receivedZips = mutableStateListOf<SharedFile>()
    val receivedApks = mutableStateListOf<SharedFile>()

    /** 对比结果 */
    var diff by mutableStateOf<DiffResult?>(null)
        private set

    /** 已载入的对方设备名，界面上显示「正在对比 XXX 的清单」 */
    var comparedDeviceName by mutableStateOf<String?>(null)
        private set

    fun scanMiShare() {
        viewModelScope.launch {
            statusText = "正在扫描 MiShare ..."
            errorText = null
            try {
                val all = withContext(Dispatchers.IO) {
                    RootFileOps.listFiles(
                        miShareDir,
                        listOf(AppManifest.FILE_SUFFIX, ".zip", ".apk"),
                    )
                }
                receivedManifests.clear()
                receivedManifests.addAll(all.filter { it.name.endsWith(AppManifest.FILE_SUFFIX, true) })
                receivedZips.clear()
                receivedZips.addAll(all.filter { it.name.endsWith(".zip", true) })
                receivedApks.clear()
                receivedApks.addAll(all.filter { it.name.endsWith(".apk", true) })

                statusText = "找到 ${receivedManifests.size} 份清单、" +
                    "${receivedZips.size} 个 zip、${receivedApks.size} 个 apk"
            } catch (t: Throwable) {
                errorText = "扫描 MiShare 失败：${t.message}"
            }
        }
    }

    /** 读取一份清单并和本机对比 */
    fun compareWith(context: Context, file: SharedFile) {
        viewModelScope.launch {
            statusText = "正在读取 ${file.name} ..."
            errorText = null
            try {
                // 清单在 MiShare 里，普通 App 读不到，先 root 拷到可访问位置
                val localCopy = withContext(Dispatchers.IO) {
                    RootFileOps.copyToAccessible(file.path, context.cacheDir.absolutePath + "/inbox")
                }
                if (localCopy == null) {
                    errorText = "拷贝清单失败（root 可能被拒）"
                    return@launch
                }

                val remote = withContext(Dispatchers.IO) { ManifestFile.read(localCopy) }

                if (apps.isEmpty()) {
                    apps = withContext(Dispatchers.IO) { AppScanner.scan(context, ignoredSet) }
                }

                val result = ManifestDiff.compare(apps, remote)
                comparedDeviceName = remote.deviceName
                diff = result

                statusText = "对比完成：与「${remote.deviceName}」有 ${result.items.size} 处差异"
            } catch (t: Throwable) {
                errorText = "对比失败：${t.message}"
            }
        }
    }

    fun clearDiff() {
        diff = null
        comparedDeviceName = null
    }

    // ================= APK 打包（保留功能） =================

    /** 把指定包打成 zip 分享（给以后的 APK 传输用） */
    fun shareApkZip(context: Context, packageNames: List<String>) {
        if (packageNames.isEmpty()) {
            statusText = "没有选中任何应用"
            return
        }
        viewModelScope.launch {
            try {
                progress = 0f
                statusText = "正在打包 ${packageNames.size} 个 APK ..."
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
                statusText = "打包完成：${zip.name}（${paths.size} 个 APK，" +
                    "${formatSize(zip.length())}）"
                ApkPacker.shareZip(context, zip)
            } catch (t: Throwable) {
                errorText = "打包失败：${t.message}"
            }
        }
    }

    // ================= 接收 APK 并安装（保留功能） =================

    fun expandZipAndInstall(context: Context, zip: SharedFile) {
        viewModelScope.launch {
            statusText = "正在解压 ${zip.name} ..."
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
                var ok = 0
                apkPaths.forEach { p ->
                    val (success, out) = withContext(Dispatchers.IO) {
                        RootFileOps.installApk(p)
                    }
                    if (success) ok++ else android.util.Log.e("SyncVM", "安装失败 $p: $out")
                }
                statusText = "已安装 $ok/${apkPaths.size} 个 APK"
                if (ok < apkPaths.size) errorText = "部分安装失败，检查签名冲突或降级限制"
            } catch (t: Throwable) {
                errorText = "解压或安装失败：${t.message}"
            }
        }
    }

    fun installApk(apk: SharedFile) {
        viewModelScope.launch {
            statusText = "正在安装 ${apk.name} ..."
            val (success, out) = withContext(Dispatchers.IO) {
                RootFileOps.installApk(apk.path)
            }
            if (success) {
                statusText = "安装成功：${apk.name}"
                errorText = null
            } else {
                errorText = "安装失败：$out"
            }
        }
    }

    fun deleteShared(file: SharedFile) {
        viewModelScope.launch {
            val ok = withContext(Dispatchers.IO) { RootFileOps.delete(file.path) }
            if (ok) {
                receivedManifests.removeAll { it.path == file.path }
                receivedZips.removeAll { it.path == file.path }
                receivedApks.removeAll { it.path == file.path }
                statusText = "已删除：${file.name}"
            } else {
                errorText = "删除失败：${file.name}"
            }
        }
    }

    fun clearError() {
        errorText = null
    }

    // ================= 内部 =================

    private fun prefsName() = PREFS

    private fun loadIgnored(context: Context): Set<String> {
        val sp = context.getSharedPreferences(prefsName(), Context.MODE_PRIVATE)
        return sp.getStringSet("ignored", emptySet())?.toSet() ?: emptySet()
    }

    private fun saveIgnored(context: Context) {
        context.getSharedPreferences(prefsName(), Context.MODE_PRIVATE)
            .edit().putStringSet("ignored", ignoredSet.toSet()).apply()
    }

    private fun formatSize(bytes: Long): String = when {
        bytes > 1024L * 1024 * 1024 -> "%.2f GB".format(bytes / 1024.0 / 1024 / 1024)
        bytes > 1024L * 1024 -> "%.1f MB".format(bytes / 1024.0 / 1024)
        bytes > 1024 -> "%.0f KB".format(bytes / 1024.0)
        else -> "$bytes B"
    }

    companion object {
        private const val PREFS = "apk_sync"
        private const val KEY_DEVICE_NAME = "device_name"
    }
}
