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
import com.example.miuixdemo.data.DiffKind
import com.example.miuixdemo.data.DiffItem
import com.example.miuixdemo.data.DiffResult
import com.example.miuixdemo.data.IgnoreKind
import com.example.miuixdemo.data.IgnoreStore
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
        // 手动设置过的名字优先，其次是市场名，最后才退回 Build.MODEL。
        deviceName = sp.getString(KEY_DEVICE_NAME, null)
            ?: readMarketName()
            ?: (android.os.Build.MODEL ?: "Android")
    }

    /**
     * 读系统属性 ro.product.marketname，也就是「Xiaomi 15 Pro」这种面向消费者的机型名。
     *
     * Build.MODEL 拿到的是 2410DPN6CC 这种内部代号，界面上不好认，所以优先用市场名。
     * 这条路走 android.os.SystemProperties 反射：
     *   - 它是 @hide API，不能直接编进 APK，只能反射调用；
     *   - 部分 ROM 会按分区隔离，ro.product.marketname 取不到时再试 vendor/odm 两个分区变体；
     *   - 任何一步失败都静默返回 null，交给调用方降级，不能让读机型名把界面拖崩。
     */
    private fun readMarketName(): String? {
        val keys = listOf(
            "ro.product.marketname",
            "ro.product.vendor.marketname",
            "ro.product.odm.marketname",
        )
        for (key in keys) {
            val value = runCatching {
                val clazz = Class.forName("android.os.SystemProperties")
                val get = clazz.getMethod("get", String::class.java)
                (get.invoke(null, key) as? String)?.trim()
            }.getOrNull()
            if (!value.isNullOrBlank()) return value
        }
        return null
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
                statusText = ""
            } catch (t: Throwable) {
                errorText = "扫描失败：${t.message}"
                com.example.miuixdemo.util.Toasts.show(context, "扫描失败：${t.message}")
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

    // 错误不再显示在界面上（那块 UI 已删），统一走 Toast。
    // 仍然保留这个字段方便内部判断。
    var errorText: String? = null
        private set(value) {
            field = value
            if (!value.isNullOrBlank()) {
                pendingToast = value
            }
        }

    /** 待弹出的 Toast，界面读一次就清空 */
    var pendingToast by mutableStateOf<String?>(null)
        private set

    fun consumeToast() {
        pendingToast = null
    }

    /** 统一出口：既记录又提示 */
    private fun toast(context: Context, msg: String) {
        pendingToast = msg
        com.example.miuixdemo.util.Toasts.show(context, msg)
    }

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
            // 不写 statusText：扫描很快，界面保持原样直到结果出来，
            // 否则会闪一下「正在扫描」的文字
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
                statusText = ""
                stage = UiStage.Scanned
                if (manifests.isEmpty()) {
                    errorText = "MiShare 里没有清单文件。让对方在另一台手机上「导出快照」后传过来。"
                com.example.miuixdemo.util.Toasts.show(context, "MiShare 里没有清单文件。让对方在另一台手机上「导出快照」后传过来。")
                }
            } catch (t: Throwable) {
                errorText = "扫描失败：${t.message}"
                com.example.miuixdemo.util.Toasts.show(context, "扫描失败：${t.message}")
            }
        }
    }

    // ================= 对比 =================

    var diff by mutableStateOf<DiffResult?>(null)
        private set

    /** 当前筛选 */
    var filter by mutableStateOf(DiffFilter.All)
        private set

    /** 当前排序。默认按更新时间，用户选过之后会被 rememberSort 从 SP 还原。 */
    var sortOrder by mutableStateOf(SortOrder.UpdateTime)
        private set

    /** 排序是否倒序 */
    var sortReversed by mutableStateOf(false)
        private set

    /**
     * 从 SharedPreferences 还原上次的排序设置。
     *
     * 存的是 enum 的 name 而不是 ordinal：以后往 SortOrder 里加/删字段时，
     * ordinal 会整体错位，存 name 就不会串。
     * 存的名字如果已经不存在（比如删掉了「安装时间」），直接回退到默认值。
     */
    fun loadSort(context: Context) {
        val sp = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val savedName = sp.getString(KEY_SORT_ORDER, null)
        sortOrder = savedName
            ?.let { name -> SortOrder.entries.firstOrNull { it.name == name } }
            ?: SortOrder.UpdateTime
        sortReversed = sp.getBoolean(KEY_SORT_REVERSED, false)
    }

    /** 写回排序设置 */
    private fun persistSort(context: Context) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_SORT_ORDER, sortOrder.name)
            .putBoolean(KEY_SORT_REVERSED, sortReversed)
            .apply()
    }

    /** 已选中的清单（用于顶部显示来源设备） */
    var selectedManifest by mutableStateOf<SharedFile?>(null)
        private set

    /** 加载忽略规则（App 启动 / 对比时都调一次） */
    fun loadIgnoreRules(context: Context) {
        IgnoreStore.load(context)
        ignoreVersion += 1  // 触发重组
    }

    /** 改一下这个值就能让依赖忽略状态的列表重新计算 */
    var ignoreVersion by mutableStateOf(0)
        private set

    /** 当前对比的对方机型，用于「仅对此机型忽略」 */
    val currentRemoteDevice: String?
        get() = diff?.remoteDevice

    /** 按筛选+排序整理后的展示列表（已排除被忽略的） */
    val visibleItems: List<DiffItem>
        get() {
            ignoreVersion  // 读一下，建立依赖
            val d = diff ?: return emptyList()
            return ManifestDiff.apply(
                items = d.items,
                filter = filter,
                order = sortOrder,
                reversed = sortReversed,
                ignoredPackages = IgnoreStore.allIgnoredPackages(),
            )
        }

    /**
     * 一次性算出所有分类的列表。
     *
     * 之前在 pager 的 pageContent 里用 remember(ignoreVersion, ...) 现算，
     * 点忽略时 ignoreVersion 一变，pager 内所有页面同时重建，
     * 正在显示卡片的动画被打断，表现为「界面只显示一半」的卡死。
     * 改成在这里统一预算好，界面只读结果。
     */
    val allFilterItems: Map<DiffFilter, List<DiffItem>>
        get() {
            ignoreVersion
            val d = diff ?: return emptyMap()
            val ignoredSet = IgnoreStore.allIgnoredPackages()
            return DiffFilter.entries.associateWith { f ->
                ManifestDiff.apply(
                    items = d.items,
                    filter = f,
                    order = sortOrder,
                    reversed = sortReversed,
                    ignoredPackages = ignoredSet,
                )
            }
        }

    /** 各类计数（用于筛选胶囊） */
    fun countsPerFilter(): Map<DiffFilter, Int> {
        ignoreVersion
        val d = diff ?: return emptyMap()
        val ignoredSet = IgnoreStore.allIgnoredPackages()
        val visible = d.items.filterNot { it.packageName in ignoredSet }
        val ignored = d.items.filter { it.packageName in ignoredSet }
        return mapOf(
            DiffFilter.All to visible.size,
            DiffFilter.LocalNewer to visible.count { it.kind == DiffKind.LocalNewer },
            DiffFilter.RemoteNewer to visible.count { it.kind == DiffKind.RemoteNewer },
            DiffFilter.OnlyLocal to visible.count { it.kind == DiffKind.OnlyLocal },
            DiffFilter.OnlyRemote to visible.count { it.kind == DiffKind.OnlyRemote },
            DiffFilter.Ignored to ignored.size,
        )
    }

    // ---------- 忽略操作 ----------

    /** 全局忽略：永远不显示 */
    fun ignoreGlobally(context: Context, pkg: String) {
        IgnoreStore.setGlobal(context, pkg)
        ignoreVersion += 1
        com.example.miuixdemo.util.Toasts.show(context, "已全局忽略")
    }

    /** 仅对当前对比的机型忽略 */
    fun ignoreForCurrentDevice(context: Context, pkg: String) {
        val dev = currentRemoteDevice
        if (dev == null) {
            errorText = "还没有对比过任何机型，无法按机型忽略"
                com.example.miuixdemo.util.Toasts.show(context, "还没有对比过任何机型，无法按机型忽略")
            return
        }
        IgnoreStore.setPerDevice(context, pkg, dev)
        ignoreVersion += 1
        com.example.miuixdemo.util.Toasts.show(context, "已忽略（$dev）")
    }

    /** 取消忽略 */
    fun unignore(context: Context, pkg: String) {
        IgnoreStore.clear(context, pkg)
        ignoreVersion += 1
        com.example.miuixdemo.util.Toasts.show(context, "已取消忽略")
    }

    /** 查某个包的忽略状态 */
    fun ignoreKindOf(pkg: String): IgnoreKind {
        ignoreVersion
        return IgnoreStore.ignoreKindOf(pkg)
    }

    /** 某包针对的机型（用于在忽略栏里显示） */
    fun ignoreDevicesOf(pkg: String): List<String> {
        ignoreVersion
        return IgnoreStore.devicesOf(pkg)
    }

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

    /** 切换排序字段，并把选择写回 SP，下次启动仍然是这个排序 */
    fun applySortOrder(context: Context, o: SortOrder) {
        sortOrder = o
        persistSort(context)
    }

    /** 切换正序 / 倒序，同样持久化 */
    fun toggleSortReversed(context: Context) {
        sortReversed = !sortReversed
        persistSort(context)
    }

    fun compareWith(context: Context, file: SharedFile) {
        viewModelScope.launch {
            // 不写 statusText：读取很快，界面应保持原样直到切换完成，
            // 否则会闪一下「正在读取」的跳变，观感很差
            errorText = null
            try {
                val localCopy = withContext(Dispatchers.IO) {
                    RootFileOps.copyToAccessible(file.path, context.cacheDir.absolutePath + "/inbox")
                }
                if (localCopy == null) {
                    errorText = "读取清单失败（root 可能被拒绝）"
                com.example.miuixdemo.util.Toasts.show(context, "读取清单失败（root 可能被拒绝）")
                    return@launch
                }
                val remote = withContext(Dispatchers.IO) { ManifestFile.read(localCopy) }

                if (apps.isEmpty()) {
                    apps = withContext(Dispatchers.IO) { AppScanner.scan(context, emptySet()) }
                }

                val result = ManifestDiff.compare(deviceName, apps, remote)
                // 一次性把状态全部就位，让界面直接切到结果页。
                // 排序不重置：用户选过的排序（含倒序）要一直生效，
                // 之前这里强制写回 InstallTime，等于每次对比都把选择抹掉。
                diff = result
                selectedManifest = file
                filter = DiffFilter.All
                selectedKeys = emptySet()
                statusText = ""
                stage = UiStage.Compared
            } catch (t: Throwable) {
                errorText = "对比失败：${t.message}"
                com.example.miuixdemo.util.Toasts.show(context, "对比失败：${t.message}")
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
                statusText = ""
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
                com.example.miuixdemo.util.Toasts.show(context, "分享面板打不开，文件已保存在应用缓存：${file.absolutePath}")
                }
            } catch (t: Throwable) {
                errorText = "导出失败：${t.message}"
                com.example.miuixdemo.util.Toasts.show(context, "导出失败：${t.message}")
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
                com.example.miuixdemo.util.Toasts.show(context, "没有可发送的应用")
            return
        }
        viewModelScope.launch {
            try {
                packing = true
                progress = 0f
                errorText = null
                statusText = ""

                // 拆分包要带上全部分片，否则装不上。
                // 同时把显示名与版本名带上，用于「显示名_版本名.apk/.apks」的文件命名。
                val targets = packageNames.mapNotNull { pkg ->
                    apps.firstOrNull { it.packageName == pkg }?.let { app ->
                        val target = ApkPacker.Target(
                            label = app.label,
                            versionName = app.versionName,
                            basePath = app.apkPath,
                            splits = app.splitEntries,
                        )
                        if (target.existingFiles().isEmpty()) null else target
                    }
                }
                if (targets.isEmpty()) {
                    errorText = "这些应用都读不到 APK（系统应用通常无法导出）"
                com.example.miuixdemo.util.Toasts.show(context, "这些应用都读不到 APK（系统应用通常无法导出）")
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
                        statusText = ""
                        com.example.miuixdemo.util.Toasts.show(
                            context,
                            "打包完成 ${formatSize(result.file.length())}",
                        )
                        ApkPacker.shareZip(context, result.file)
                    }

                    is ApkPacker.PackResult.TooLarge -> {
                        errorText = "总大小 ${formatSize(result.totalBytes)} 超过上限 " +
                            "${formatSize(result.limitBytes)}，请少选一些应用"
                    }

                    is ApkPacker.PackResult.NothingToPack -> {
                        errorText = "没有可读的 APK 文件"
                com.example.miuixdemo.util.Toasts.show(context, "没有可读的 APK 文件")
                    }
                }
            } catch (t: Throwable) {
                errorText = "打包失败：${t.message}"
                com.example.miuixdemo.util.Toasts.show(context, "打包失败：${t.message}")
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
    /**
     * 发送「当前勾选」的应用。
     *
     * 之前这里是拿 diff.items 里所有 OnlyLocal/LocalNewer，完全没看勾选状态，
     * 所以不管选没选都是同一个数量。现在只发 selectedKeys 里的。
     */
    fun shareDiffApks(context: Context) {
        val d = diff
        if (d == null) {
            errorText = "请先对比出差异，再发送 APK"
                com.example.miuixdemo.util.Toasts.show(context, "请先对比出差异，再发送 APK")
            return
        }
        if (selectedKeys.isEmpty()) {
            errorText = "还没有勾选任何应用。勾选后再点发送。"
                com.example.miuixdemo.util.Toasts.show(context, "还没有勾选任何应用。勾选后再点发送。")
            return
        }
        // 只取被勾选、且方向自成"本机可发"的条目
        val pkgs = d.items
            .filter { it.uniqueKey in selectedKeys }
            .filter {
                it.kind == com.example.miuixdemo.data.DiffKind.OnlyLocal ||
                    it.kind == com.example.miuixdemo.data.DiffKind.LocalNewer
            }
            .map { it.packageName }
            .distinct()

        if (pkgs.isEmpty()) {
            errorText = "勾选的应用里没有「本机独有」或「本机更新」的，无法发送"
                com.example.miuixdemo.util.Toasts.show(context, "勾选的应用里没有「本机独有」或「本机更新」的，无法发送")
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
        private const val KEY_SORT_ORDER = "sort_order"
        private const val KEY_SORT_REVERSED = "sort_reversed"
    }
}














