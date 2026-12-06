package com.example.miuixdemo.sync

import com.example.miuixdemo.data.AppList
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

/**
 * 对端客户端：从另一台手机拉清单、下载 APK。
 *
 * 只依赖 HttpURLConnection，不引 OkHttp，减少依赖体积。
 */
class SyncClient {

    /**
     * 拉取对方的应用清单。
     *
     * @param host 对方 IP，例如 "192.168.1.23"
     */
    suspend fun fetchManifest(host: String, port: Int = SyncServer.DEFAULT_PORT): AppList =
        withContext(Dispatchers.IO) {
            val url = URL("http://$host:$port/manifest")
            val conn = (url.openConnection() as HttpURLConnection).apply {
                connectTimeout = 5_000
                readTimeout = 10_000
                requestMethod = "GET"
            }
            try {
                val code = conn.responseCode
                if (code != 200) {
                    throw IllegalStateException("清单请求失败：HTTP " + code)
                }
                val text = conn.inputStream.bufferedReader().use { it.readText() }
                AppList.fromJson(text)
            } finally {
                conn.disconnect()
            }
        }

    /** 探测对方服务是否活着 */
    suspend fun ping(host: String, port: Int = SyncServer.DEFAULT_PORT): Boolean =
        withContext(Dispatchers.IO) {
            runCatching {
                val url = URL("http://" + host + ":" + port + "/ping")
                val conn = (url.openConnection() as HttpURLConnection).apply {
                    connectTimeout = 3_000
                    readTimeout = 3_000
                    requestMethod = "GET"
                }
                try {
                    conn.responseCode == 200
                } finally {
                    conn.disconnect()
                }
            }.getOrElse { false }
        }

    /**
     * 下载某个包的 APK 到本地缓存目录。
     *
     * @return 下载好的文件；失败抛异常
     */
    suspend fun downloadApk(
        host: String,
        packageName: String,
        destDir: File,
        port: Int = SyncServer.DEFAULT_PORT,
        onProgress: ((bytesRead: Long, total: Long) -> Unit)? = null,
    ): File = withContext(Dispatchers.IO) {
        destDir.mkdirs()
        val target = File(destDir, packageName + ".apk")
        if (target.exists()) target.delete()

        val url = URL("http://" + host + ":" + port + "/apk/" + packageName)
        val conn = (url.openConnection() as HttpURLConnection).apply {
            connectTimeout = 5_000
            // 大 APK 给长一点
            readTimeout = 60_000
            requestMethod = "GET"
        }

        try {
            val code = conn.responseCode
            if (code != 200) {
                throw IllegalStateException("下载 " + packageName + " 失败：HTTP " + code)
            }
            val total = conn.contentLengthLong
            var read = 0L
            conn.inputStream.use { input ->
                target.outputStream().use { output ->
                    val buf = ByteArray(64 * 1024)
                    while (true) {
                        val n = input.read(buf)
                        if (n <= 0) break
                        output.write(buf, 0, n)
                        read += n
                        onProgress?.invoke(read, total)
                    }
                }
            }
            if (target.length() == 0L) {
                throw IllegalStateException("下载 " + packageName + " 得到空文件")
            }
            target
        } finally {
            conn.disconnect()
        }
    }
}
