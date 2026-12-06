package com.example.miuixdemo.data

import android.content.Context
import android.content.Intent
import androidx.core.content.FileProvider
import java.io.File

/**
 * 清单文件的读写与分享。
 *
 * 清单只是个几百 KB 以内的 JSON 文本，所以：
 *   - 写到 App 自己的 cache 目录
 *   - 用 FileProvider 暴露，走系统分享发出去
 *   - 对方收到后落在 MiShare 里，用 root 读出来解析
 */
object ManifestFile {

    /** 生成清单文件，返回文件对象 */
    fun write(context: Context, manifest: AppManifest): File {
        val dir = File(context.cacheDir, "exports").apply { mkdirs() }
        // 文件名里带上设备名，对方一眼能看出是谁的清单
        val safeName = manifest.deviceName
            .replace(Regex("[\\\\/:*?\"<>|]"), "_")
            .take(40)
        val file = File(dir, "$safeName${AppManifest.FILE_SUFFIX}")
        file.writeText(manifest.toJson(), Charsets.UTF_8)
        return file
    }

    /** 调起系统分享把清单发出去 */
    fun share(context: Context, file: File, deviceName: String): Boolean {
        return try {
            val uri = FileProvider.getUriForFile(
                context,
                context.packageName + ".fileprovider",
                file,
            )
            // 用 */* 而不是 application/json：很多分享目标（互传/微信/蓝牙）
            // 不认 application/json，会导致分享面板弹出来是空的或者根本不弹。
            val intent = Intent(Intent.ACTION_SEND).apply {
                type = "*/*"
                putExtra(Intent.EXTRA_STREAM, uri)
                putExtra(Intent.EXTRA_SUBJECT, "应用清单 - $deviceName")
                putExtra(Intent.EXTRA_TITLE, file.name)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                // ClipData 是部分系统可靠传递 uri 权限的关键
                clipData = android.content.ClipData.newRawUri(file.name, uri)
            }
            val chooser = Intent.createChooser(intent, "分享应用清单").apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            context.startActivity(chooser)
            true
        } catch (t: Throwable) {
            android.util.Log.e("ManifestFile", "分享失败", t)
            false
        }
    }

    /** 读一个清单文件（root 拿到的路径也能直接读，因为已经解到 App 能访问的位置） */
    fun read(path: String): AppManifest {
        val text = File(path).readText(Charsets.UTF_8)
        return AppManifest.fromJson(text)
    }
}
