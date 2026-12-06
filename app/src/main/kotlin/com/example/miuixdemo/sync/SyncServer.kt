package com.example.miuixdemo.sync

import android.content.Context
import android.net.wifi.WifiManager
import fi.iki.elonen.NanoHTTPD
import java.io.File

/**
 * 局域网同步服务端。
 *
 * 这个 App 在两台手机上各跑一份，自己同时是 server 和 client：
 *   A 起 server -> B 拉 A 的 /manifest -> B 对比 -> B 从 A 的 /apk/<pkg> 下载缺的
 *
 * 只暴露三个端点：
 *   GET /manifest         返回应用清单 JSON
 *   GET /apk/<packageName> 返回该应用 APK 文件流
 *   GET /ping             存活探测
 *
 * 没有鉴权：仅用于同一局域网内自己两台设备之间的一次性同步，
 * 服务默认只在用户主动开启时监听，用完即停。
 */
class SyncServer(
    private val context: Context,
    private val port: Int = DEFAULT_PORT,
    /** 由外部注入，返回当前清单 JSON 字符串（在 IO 线程被调用） */
    private val manifestProvider: () -> String,
) : NanoHTTPD(port) {

    override fun serve(session: IHTTPSession): Response {
        val uri = session.uri ?: "/"

        return when {
            uri == "/ping" -> newFixedLengthResponse(
                Response.Status.OK, MIME_PLAINTEXT, "pong",
            )

            uri == "/manifest" -> {
                try {
                    val json = manifestProvider()
                    newFixedLengthResponse(
                        Response.Status.OK, "application/json; charset=utf-8", json,
                    )
                } catch (t: Throwable) {
                    android.util.Log.e("SyncServer", "manifest 生成失败", t)
                    newFixedLengthResponse(
                        Response.Status.INTERNAL_ERROR,
                        MIME_PLAINTEXT,
                        "manifest error: " + (t.message ?: t.javaClass.simpleName),
                    )
                }
            }

            uri.startsWith("/apk/") -> {
                val pkg = uri.removePrefix("/apk/").trim()
                serveApk(pkg)
            }

            else -> newFixedLengthResponse(
                Response.Status.NOT_FOUND, MIME_PLAINTEXT, "not found",
            )
        }
    }

    private fun serveApk(packageName: String): Response {
        if (packageName.isBlank() || packageName.contains("/")) {
            return newFixedLengthResponse(Response.Status.BAD_REQUEST, MIME_PLAINTEXT, "bad pkg")
        }
        val apkPath = runCatching {
            context.packageManager.getApplicationInfo(packageName, 0).sourceDir
        }.getOrNull()

        if (apkPath == null) {
            return newFixedLengthResponse(Response.Status.NOT_FOUND, MIME_PLAINTEXT, "no such app")
        }

        val file = File(apkPath)
        if (!file.exists() || !file.canRead()) {
            // 系统应用 / split APK 的 base 可能不可读，如实报错而不是返回空文件
            return newFixedLengthResponse(
                Response.Status.FORBIDDEN, MIME_PLAINTEXT, "apk not readable",
            )
        }

        return newChunkedResponse(
            Response.Status.OK,
            "application/vnd.android.package-archive",
            file.inputStream(),
        ).apply {
            addHeader("Content-Disposition", "attachment; filename=\"$packageName.apk\"")
        }
    }

    companion object {
        const val DEFAULT_PORT = 8080
    }
}

/** 取本机在局域网里的 IPv4 地址，用于告诉用户"让对方连这个地址" */
fun localIpAddress(context: Context): String? {
    return runCatching {
        @Suppress("DEPRECATION")
        val wifi = context.applicationContext
            .getSystemService(Context.WIFI_SERVICE) as WifiManager
        @Suppress("DEPRECATION")
        val ipInt = wifi.connectionInfo.ipAddress
        if (ipInt == 0) {
            null
        } else {
            listOf(
                ipInt and 0xff,
                ipInt shr 8 and 0xff,
                ipInt shr 16 and 0xff,
                ipInt shr 24 and 0xff,
            ).joinToString(".")
        }
    }.getOrNull()
}
