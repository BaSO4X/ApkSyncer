package com.example.miuixdemo

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.miuixdemo.data.AppManifest
import com.example.miuixdemo.data.AppScanner
import com.example.miuixdemo.data.DiffFilter
import com.example.miuixdemo.data.DiffItem
import com.example.miuixdemo.data.DiffResult
import com.example.miuixdemo.data.InstalledApp
import com.example.miuixdemo.data.ManifestDiff
import com.example.miuixdemo.data.ManifestFile
import com.example.miuixdemo.data.SortOrder
import com.example.miuixdemo.sync.ApkPacker
import com.example.miuixdemo.sync.RootFileOps
import com.example.miuixdemo.sync.SharedFile
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** 主界面当前处在哪个阶段 */
enum class UiStage {
    /** 初始：顶部框显示快照信息 + 扫描按钮 */
    Idle,

    /** 已扫描：下方列出 MiShare 中的清单文件 */
    Scanned,

    /** 已对比：顶部框保留，下方换成应用差异列表 */
    Compared,
}

class SyncViewModel : ViewModel() {

    // ================= 设备名 =================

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

    // ================= 本机应用 =================

    var apps by mutableStateOf<List<InstalledApp>>(emptyList())
        private set

    var scanning by mutableStateOf(false)
        private set

    /** 本机快照导出的时间（空表示还没导出过） */
    var lastExportAt by mutableStateOf(0L)
        private set

    fun refreshApps(context: Context) {
        if (scanning) return
        viewModelScope.launch {
            scanning = true
            errorText = null
            try {
                apps = withContext(Dispatchers.IO) { AppScanner.scan(context, emptySet()) }
                statusText = "已扫描 ${apps.size} 个应用"
            } catch (t: Throwable) {
                errorText = "扫描失败：${t.message}"
            } finally {
                scanning = false
            }
        }
    }

    // ================= 阶段与状态 =================

    var stage by mutableStateOf(UiStage.Idle)
        private set

    var statusText by mutableStateOf("")
        private set

    var errorText by mutableStateOf<String?>(null)
        private set

    var progress by mutableStateOf(0f)
        private set

    // ================= 扫描 MiShare =================

    val miShareDir: String = "/storage/emulated/0/Download/MiShare"

    /** MiShare 里发现的清单文件 */
    var manifests by mutableStateOf<List<SharedFile>>(emptyList())
        private set

    /** MiShare 里发现的 APK / zip（留给发送功能） */
    var packages by mutableStateOf<List<SharedFile>>(emptyList())
        private set

    fun scanMiShare(context: Context) {
        viewModelScope.launch {
            statusText = "正在扫描 MiShare ..."
            errorText = null
            try {
                if (apps.isEmpty()) {
                    apps = withContext(Dispatchers.IO) { AppScanner.scan(context, emptySet()) }
                }
                val all = withContext(Dispatchers.IO) {
                    RootFileOps.listFiles(
                        miShareDir,
                        listOf(AppManifest.FILE_SUFFIX, ".apk", ".zip"),
                    )
                }
                manifests = all.filter { it.name.endsWith(AppManifest.FILE_SUFFIX, true) }
                packages = all.filter {
                    it.name.endsWith(".apk", true) || it.name.endsWith(".zip", true)
                }
                stage = UiStage.Scanned
                statusText = ""
                if (manifests.isEmpty()) {
                    errorText = "MiShare 里没有清单文件。让对方在另一台手机上「导出快照」后传过来。"
                }
            } catch (t: Throwable) {
                errorText = "扫描失败：${t.message}"
            }
        }
    }

    // ================= 对比 =================

    var diff by mutableStateOf<DiffResult?>(null)
        private set

    /** 当前筛选 */
    var filter by mutableStateOf(DiffFilter.All)
        private set

    /** 当前排序 */
    var sortOrder by mutableStateOf(SortOrder.Label)
        private set

    /** 已选中的清单（用于顶部显示来源设备） */
    var selectedManifest by mutableStateOf<SharedFile?>(null)
        private set

    /** 按筛选+排序整理后的展示列表 */
    val visibleItems: List<DiffItem>
        get() = diff?.let { ManifestDiff.apply(it.items, filter, sortOrder) } ?: emptyList()

    // ---------- 选中状态 ----------
    // 只在「对比后」阶段有意义；切换筛选时会保留已选，全选只作用于当前可见列表

    private var selectedKeys by mutableStateOf<Set<String>>(emptySet())

    /** 某条是否被选中 */
    fun isSelected(item: DiffItem): Boolean = item.uniqueKey in selectedKeys

    /** 单条切换 */
    fun toggleSelect(item: DiffItem) {
        selectedKeys = if (item.uniqueKey in selectedKeys) {
            selectedKeys - item.uniqueKey
        } else {
            selectedKeys + item.uniqueKey
        }
    }

    /** 当前可见列表是否全被选中 */
    val allVisibleSelected: Boolean
        get() {
            val vis = visibleItems
            return vis.isNotEmpty() && vis.all { it.uniqueKey in selectedKeys }
        }

    /**
     * 全选 / 取消全选。
     * 只影响当前可见（筛选后）的列表，符合「完成两次选择之后选出来的应用」这个语义。
     */
    fun toggleSelectAllVisible() {
        val vis = visibleItems
        if (vis.isEmpty()) return
        selectedKeys = if (allVisibleSelected) {
            selectedKeys - vis.map { it.uniqueKey }.toSet()
        } else {
            selectedKeys + vis.map { it.uniqueKey }.toSet()
        }
    }

    /** 已选数量 */
    val selectedCount: Int
        get() = visibleItems.count { it.uniqueKey in selectedKeys }

    fun applyFilter(f: DiffFilter) {
        filter = f
    }

    fun applySortOrder(o: SortOrder) {
        sortOrder = o
    }

    fun compareWith(context: Context, file: SharedFile) {
        viewModelScope.launch {
            statusText = "正在读取 ${file.name} ..."
            errorText = null
            try {
                val localCopy = withContext(Dispatchers.IO) {
                    RootFileOps.copyToAccessible(file.path, context.cacheDir.absolutePath + "/inbox")
                }
                if (localCopy == null) {
                    errorText = "读取清单失败（root 可能被拒绝）"
                    return@launch
                }
                val remote = withContext(Dispatchers.IO) { ManifestFile.read(localCopy) }

                if (apps.isEmpty()) {
                    apps = withContext(Dispatchers.IO) { AppScanner.scan(context, emptySet()) }
                }

                val result = ManifestDiff.compare(deviceName, apps, remote)
                diff = result
                selectedManifest = file
                stage = UiStage.Compared
                filter = DiffFilter.All
                statusText = ""
            } catch (t: Throwable) {
                errorText = "对比失败：${t.message}"
            }
        }
    }

    /** 回到已扫描状态（重新选清单） */
    fun backToScan() {
        stage = if (manifests.isEmpty()) UiStage.Idle else UiStage.Scanned
        diff = null
        selectedManifest = null
    }

    // ================= 导出快照 =================

    fun exportSnapshot(context: Context) {
        viewModelScope.launch {
            try {
                errorText = null
                statusText = "正在生成快照 ..."
                if (apps.isEmpty()) {
                    apps = withContext(Dispatchers.IO) { AppScanner.scan(context, emptySet()) }
                }
                val manifest = AppManifest.fromApps(deviceName, apps)
                val file = withContext(Dispatchers.IO) { ManifestFile.write(context, manifest) }
                lastExportAt = manifest.exportedAt
                val shared = ManifestFile.share(context, file, deviceName)
                statusText = if (shared) {
                    "快照已生成：${manifest.entries.size} 个应用，${formatSize(file.length())}"
                } else {
                    "快照已生成但调起分享失败：${file.name}"
                }
                if (!shared) {
                    errorText = "分享面板打不开，文件已保存在应用缓存：${file.absolutePath}"
                }
            } catch (t: Throwable) {
                errorText = "导出失败：${t.message}"
            }
        }
    }

    // ================= APK 打包 =================

    /** 正在打包，用于禁用悬浮按钮避免重复点击 */
    var packing by mutableStateOf(false)
        private set

    fun shareApkZip(context: Context, packageNames: List<String>) {
        if (packing) return
        if (packageNames.isEmpty()) {
            errorText = "没有可发送的应用"
            return
        }
        viewModelScope.launch {
            try {
                packing = true
                progress = 0f
                errorText = null
                statusText = "正在打包 ${packageNames.size} 个应用 ..."

                // 拆分包要带上全部分片，否则装不上
                val targets = packageNames.mapNotNull { pkg ->
                    apps.firstOrNull { it.packageName == pkg }?.let { app ->
                        val exportable = app.allApkPaths.filter { p ->
                            java.io.File(p).let { it.exists() && it.canRead() }
                        }
                        if (exportable.isEmpty()) null else pkg to exportable
                    }
                }
                if (targets.isEmpty()) {
                    errorText = "这些应用都读不到 APK（系统应用通常无法导出）"
                    return@launch
                }

                val result = withContext(Dispatchers.IO) {
                    ApkPacker.packToZip(context, targets) { done, total ->
                        progress = if (total > 0) done.toFloat() / total else 0f
                    }
                }

                when (result) {
                    is ApkPacker.PackResult.Success -> {
                        progress = 1f
                        statusText = "打包完成：${result.apkCount} 个文件，" +
                            "${formatSize(result.file.length())}"
                        ApkPacker.shareZip(context, result.file)
                    }

                    is ApkPacker.PackResult.TooLarge -> {
                        errorText = "总大小 ${formatSize(result.totalBytes)} 超过上限 " +
                            "${formatSize(result.limitBytes)}，请少选一些应用"
                    }

                    is ApkPacker.PackResult.NothingToPack -> {
                        errorText = "没有可读的 APK 文件"
                    }
                }
            } catch (t: Throwable) {
                errorText = "打包失败：${t.message}"
            } finally {
                packing = false
            }
        }
    }

    /**
     * 发送当前差异里「本机独有 + 本机更新」的 APK。
     *
     * 注意：对比前调用没有意义，之前没挡住，点了会把整个应用列表都打包，
     * 产生几十 GB 的 zip 把存储写满。现在直接拦下。
     */
    fun shareDiffApks(context: Context) {
        val d = diff
        if (d == null) {
            errorText = "请先对比出差异，再发送 APK"
            return
        }
        val pkgs = d.items
            .filter {
                it.kind == com.example.miuixdemo.data.DiffKind.OnlyLocal ||
                    it.kind == com.example.miuixdemo.data.DiffKind.LocalNewer
            }
            .map { it.packageName }
        if (pkgs.isEmpty()) {
            errorText = "没有需要发送给对方的应用"
            return
        }
        shareApkZip(context, pkgs)
    }

    fun clearError() {
        errorText = null
    }

    // ================= 内部 =================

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



