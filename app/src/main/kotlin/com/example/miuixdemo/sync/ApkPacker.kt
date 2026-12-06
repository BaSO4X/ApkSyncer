package com.example.miuixdemo.sync

import android.content.Context
import android.content.Intent
import androidx.core.content.FileProvider
import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/**
 * 把一批 APK 打成 zip，然后调用系统分享发出去。
 *
 * 适用方向：「本机有、对方没有」。
 * 本机把对方缺的包打成一个 zip，通过任意渠道（蓝牙 / 微信 / 快传）发到对方手机上装。
 * 反过来「对方有我缺的」直接走 HTTP 下载，不用分享。
 */
object ApkPacker {

    /**
     * @param apkPaths 要打包的 APK 绝对路径
     * @return 生成的 zip 文件（位于 cache/exports/）
     */
    fun packToZip(
        context: Context,
        apkPaths: List<String>,
        onProgress: ((done: Int, total: Int) -> Unit)? = null,
    ): File {
        val exportDir = File(context.cacheDir, "exports").apply { mkdirs() }
        // 用时间戳命名，避免覆盖上一次的包
        val zipFile = File(exportDir, "apk-sync-" + System.currentTimeMillis() + ".zip")
        if (zipFile.exists()) zipFile.delete()

        // 单次打包内用过的 entry 名，防止同名 APK 覆盖
        val usedNames = mutableSetOf<String>()

        ZipOutputStream(zipFile.outputStream().buffered()).use { zos ->
            zos.setLevel(6)
            apkPaths.forEachIndexed { index, path ->
                val f = File(path)
                if (!f.exists() || !f.canRead()) return@forEachIndexed

                var name = f.name
                var dup = 1
                while (!usedNames.add(name)) {
                    name = f.nameWithoutExtension + "_" + dup++ + ".apk"
                }

                zos.putNextEntry(ZipEntry(name))
                f.inputStream().use { it.copyTo(zos, 64 * 1024) }
                zos.closeEntry()

                onProgress?.invoke(index + 1, apkPaths.size)
            }
        }
        return zipFile
    }

    /** 调用系统分享把 zip 发出去 */
    fun shareZip(context: Context, zipFile: File) {
        val uri = FileProvider.getUriForFile(
            context,
            context.packageName + ".fileprovider",
            zipFile,
        )
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "application/zip"
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_SUBJECT, "APK 同步包")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        val chooser = Intent.createChooser(intent, "分享 APK 包").apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(chooser)
    }

    /** 直接调起系统安装器装单个 APK */
    fun installApk(context: Context, apkFile: File) {
        val uri = FileProvider.getUriForFile(
            context,
            context.packageName + ".fileprovider",
            apkFile,
        )
        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, "application/vnd.android.package-archive")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
    }
}
