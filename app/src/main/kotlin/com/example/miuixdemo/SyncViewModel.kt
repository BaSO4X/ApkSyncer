package com.example.miuixdemo

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.miuixdemo.data.AppList
import com.example.miuixdemo.data.AppScanner
import com.example.miuixdemo.data.DiffEngine
import com.example.miuixdemo.data.DiffItem
import com.example.miuixdemo.data.InstalledApp
import com.example.miuixdemo.sync.SyncClient
import com.example.miuixdemo.sync.SyncServer
import com.example.miuixdemo.sync.localIpAddress
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

/** 当前处于同步流程的哪一步 */
enum class SyncStage {
    Idle,
    Scanning,
    Fetching,
    Comparing,
    Done,
    Error,
}

class SyncViewModel : ViewModel() {

    // ---------- 应用列表 ----------
    var apps by mutableStateOf<List<InstalledApp>>(emptyList())
        private set

    var scanning by mutableStateOf(false)
        private set

    /** 被用户标记忽略的包名，持久化在 SharedPreferences */
    private val ignoredSet = mutableSetOf<String>()

    // ---------- 局域网权限（Android 17+） ----------
    var localNetworkGranted by mutableStateOf(true)
        private set

    /** 是否需要向用户申请（权限被拒且还能弹窗） */
    var localNetworkDenied by mutableStateOf(false)
        private set

    fun refreshPermissionState(context: Context) {
        localNetworkGranted = com.example.miuixdemo.permission.LocalNetworkPermission.isGranted(context)
    }

    /** 申请结果回调 */
    fun onPermissionResult(granted: Boolean) {
        localNetworkGranted = granted
        localNetworkDenied = !granted
        if (!granted) {
            errorText = "没有局域网权限，Android 17 会拦掉所有局域网连接。请点「申请权限」或去系统设置里开。"
        } else {
            errorText = null
        }
    }

    // ---------- 服务端 ----------
    var serverRunning by mutableStateOf(false)
        private set

    var serverIp by mutableStateOf<String?>(null)
        private set

    var serverPort by mutableStateOf(SyncServer.DEFAULT_PORT)
        private set

    private var server: SyncServer? = null

    // ---------- 客户端同步 ----------
    var targetHost by mutableStateOf("")
    var stage by mutableStateOf(SyncStage.Idle)
        private set

    var statusText by mutableStateOf("")
        private set

    var errorText by mutableStateOf<String?>(null)
        private set

    var remoteDevice by mutableStateOf<String?>(null)
        private set

    val diffItems = mutableStateListOf<DiffItem>()

    /** 已下载到本地的 APK 路径（包名 -> 文件路径） */
    val downloaded = mutableStateListOf<Pair<String, String>>()

    var progress by mutableStateOf(0f)
        private set

    private val client = SyncClient()

    // ================= 扫描 =================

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

    /** 切换某个包的忽略状态 */
    fun toggleIgnore(context: Context, packageName: String) {
        if (!ignoredSet.add(packageName)) {
            ignoredSet.remove(packageName)
        }
        saveIgnored(context)
        apps = apps.map {
            if (it.packageName == packageName) it.copy(ignored = packageName in ignoredSet) else it
        }
    }

    private fun prefsName() = "apk_sync"

    private fun loadIgnored(context: Context): Set<String> {
        val sp = context.getSharedPreferences(prefsName(), Context.MODE_PRIVATE)
        val raw = sp.getStringSet("ignored", emptySet()) ?: emptySet()
        return raw.toSet()
    }

    private fun saveIgnored(context: Context) {
        context.getSharedPreferences(prefsName(), Context.MODE_PRIVATE)
            .edit()
            .putStringSet("ignored", ignoredSet.toSet())
            .apply()
    }

    // ================= 服务端 =================

    fun startServer(context: Context) {
        if (serverRunning) return
        // Android 17 起，没有局域网权限时 ServerSocket 会被系统静默拦截，
        // 这里先自查一遍，给用户明确提示而不是让它"开了但连不上"。
        if (!com.example.miuixdemo.permission.LocalNetworkPermission.isGranted(context)) {
            refreshPermissionState(context)
            errorText = "缺少局域网权限，先点上方「申请局域网权限」。"
            return
        }
        val ip = localIpAddress(context)
        if (ip == null) {
            android.util.Log.e("SyncVM", "localIpAddress 返回 null，无法起服务")
            errorText = "拿不到本机局域网 IP。请确认已连接 WiFi（不是仅蜂窝），然后重试。"
            statusText = ""
            return
        }
        android.util.Log.i("SyncVM", "准备起服务，IP=$ip, apps=${apps.size}")
        // 快照依赖应用列表；如果还没扫过，先同步扫一次再起服务
        if (apps.isEmpty()) {
            viewModelScope.launch {
                apps = AppScanner.scan(context, ignoredSet)
                startServer(context)
            }
            statusText = "正在扫描应用，稍后自动开启服务 ..."
            return
        }
        serverIp = ip
        try {
            // 关键：不能在这里 runBlocking + 实时扫描。
            // NanoHTTPD 的 serve() 跑在自己的工作线程上，实时扫描要几百毫秒到几秒，
            // 大机型（400+ 应用）会直接把请求拖到超时。
            // 改成：启动时先扫描一次生成快照，之后 /manifest 只读快照。
            val snapshot = AppList.fromApps(
                android.os.Build.MODEL ?: "Android",
                apps.filterNot { it.ignored },
            ).toJson()

            val s = SyncServer(context.applicationContext, serverPort) { snapshot }
            s.start(10_000, false)
            server = s
            serverRunning = true
            statusText = "服务已开启：http://" + ip + ":" + serverPort +
                "（清单含 " + apps.count { !it.ignored } + " 个应用）"
        } catch (t: Throwable) {
            errorText = "开启服务失败：" + t.message
            serverRunning = false
        }
    }

    fun stopServer() {
        runCatching { server?.stop() }
        server = null
        serverRunning = false
        statusText = "服务已停止"
    }

    // ================= 客户端 =================

    /** 拉对方清单并对比 */
    fun syncFrom(context: Context, host: String) {
        if (host.isBlank()) {
            errorText = "请先填对方 IP"
            return
        }
        // 用户很可能直接粘贴「192.168.1.23:8080」这种带端口的地址，
        // 这里统一解析：去掉 http:// 前缀、拆出端口、去掉路径和空白。
        val (cleanHost, cleanPort) = parseHostPort(host)
        if (cleanHost.isBlank()) {
            errorText = "IP 格式不对，示例：192.168.1.23 或 192.168.1.23:8080"
            return
        }
        if (!com.example.miuixdemo.permission.LocalNetworkPermission.isGranted(context)) {
            refreshPermissionState(context)
            errorText = "缺少局域网权限，先点上方「申请局域网权限」。"
            return
        }
        viewModelScope.launch {
            stage = SyncStage.Fetching
            errorText = null
            diffItems.clear()
            downloaded.clear()
            progress = 0f
            try {
                statusText = "正在连接 " + cleanHost + ":" + cleanPort + " ..."
                if (!client.ping(cleanHost, cleanPort)) {
                    throw IllegalStateException("连不上对方服务，检查 IP、端口、以及对方是否已开启服务")
                }

                statusText = "正在拉取对方清单 ..."
                val remote = client.fetchManifest(cleanHost, cleanPort)
                remoteDevice = remote.deviceName

                stage = SyncStage.Comparing
                statusText = "正在对比 ..."

                if (apps.isEmpty()) {
                    apps = AppScanner.scan(context, ignoredSet)
                }
                val diff = DiffEngine.diff(apps, remote)
                diffItems.addAll(diff)

                stage = SyncStage.Done
                statusText = "对比完成：共 " + diff.size + " 处差异"
            } catch (t: Throwable) {
                stage = SyncStage.Error
                errorText = t.message ?: t.toString()
                statusText = "同步失败"
            }
        }
    }

    /**
     * 把「对方有、本机没有」的包全部下载下来。
     */
    fun downloadMissing(context: Context, host: String) {
        val missing = diffItems.filter { it.kind == DiffItem.Kind.OnlyRemote }
        if (missing.isEmpty()) {
            statusText = "没有需要下载的包"
            return
        }
        val (cleanHost, cleanPort) = parseHostPort(host)
        viewModelScope.launch {
            val destDir = java.io.File(context.cacheDir, "apk")
            var ok = 0
            missing.forEachIndexed { index, item ->
                try {
                    statusText = "下载 " + item.label + " (" + (index + 1) + "/" + missing.size + ")"
                    val f = client.downloadApk(cleanHost, item.packageName, destDir, cleanPort) { read, total ->
                        if (total > 0) {
                            progress = ((index + read.toFloat() / total) / missing.size)
                        }
                    }
                    downloaded.add(item.packageName to f.absolutePath)
                    ok++
                } catch (t: Throwable) {
                    // 单个失败不影响后面的
                    errorText = (errorText ?: "") + "\n" + item.label + ": " + t.message
                }
            }
            progress = 1f
            statusText = "下载完成：" + ok + "/" + missing.size
        }
    }

    /**
     * 把「本机有、对方没有」的包打成 zip 并分享。
     */
    fun packAndShare(context: Context) {
        val onlyLocal = diffItems.filter { it.kind == DiffItem.Kind.OnlyLocal }
        if (onlyLocal.isEmpty()) {
            statusText = "没有需要分享的包"
            return
        }
        viewModelScope.launch {
            try {
                statusText = "正在打包 ..."
                val paths = onlyLocal.mapNotNull { d ->
                    apps.firstOrNull { it.packageName == d.packageName }?.apkPath
                }
                if (paths.isEmpty()) {
                    throw IllegalStateException("找不到可读的 APK 文件")
                }
                val zip = withContext(Dispatchers.IO) {
                    com.example.miuixdemo.sync.ApkPacker.packToZip(context, paths) { done, total ->
                        progress = done.toFloat() / total
                    }
                }
                statusText = "打包完成：" + zip.name
                com.example.miuixdemo.sync.ApkPacker.shareZip(context, zip)
            } catch (t: Throwable) {
                errorText = "打包失败：" + t.message
            }
        }
    }

    fun clearError() {
        errorText = null
    }

    /**
     * 解析用户输入的地址，容忍这些写法：
     *   192.168.1.23
     *   192.168.1.23:8080
     *   http://192.168.1.23:8080
     *   http://192.168.1.23:8080/manifest
     *   " 192.168.1.23 "（带空格）
     *
     * @return host 到 port，port 缺省用 serverPort
     */
    private fun parseHostPort(raw: String): Pair<String, Int> {
        var s = raw.trim()

        // 去协议前缀
        s = s.removePrefix("http://").removePrefix("https://")

        // 去路径
        s = s.substringBefore('/')

        // 拆端口
        val host: String
        val port: Int
        if (s.contains(':')) {
            val idx = s.lastIndexOf(':')
            host = s.substring(0, idx).trim()
            port = s.substring(idx + 1).trim().toIntOrNull() ?: serverPort
        } else {
            host = s
            port = serverPort
        }
        return host to port
    }

    override fun onCleared() {
        stopServer()
        super.onCleared()
    }
}
