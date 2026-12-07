package com.example.miuixdemo.sync

import android.content.Context
import android.content.Intent
import androidx.core.content.FileProvider
import java.io.File
import java.util.zip.CRC32
import java.util.zip.Deflater
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/**
 * 把一批 APK 打成 zip，然后调用系统分享发出去。
 *
 * 支持 APKS（拆分安装）：一个应用的 base + 所有 split 分片都会放进同一个子目录，
 * 结构如下，这样对方解压后用 `pm install-multiple` 或系统安装器都能识别：
 *
 *   包名/
 *     base.apk
 *     split_config.arm64_v8a.apk
 *     split_config.xxhdpi.apk
 */
object ApkPacker {

    /** 单次打包的体积上限：2 GB。超过就不打，避免把存储写满。 */
    const val MAX_TOTAL_BYTES: Long = 10L * 1024 * 1024 * 1024

    sealed class PackResult {
        data class Success(val file: File, val apkCount: Int, val skipped: Int) : PackResult()
        data class TooLarge(val totalBytes: Long, val limitBytes: Long) : PackResult()
        data class NothingToPack(val skipped: Int) : PackResult()
    }

    /**
     * @param targets 每一项是 (包名, 该应用的全部 APK 路径)
     */
    fun packToZip(
        context: Context,
        targets: List<Pair<String, List<String>>>,
        onProgress: ((done: Int, total: Int) -> Unit)? = null,
    ): PackResult {
        // 先算总大小，超限直接拒绝，别等写了一半才发现
        val readable = targets.mapNotNull { (pkg, paths) ->
            val files = paths.map { File(it) }.filter { it.exists() && it.canRead() }
            if (files.isEmpty()) null else pkg to files
        }
        val totalBytes = readable.sumOf { (_, files) -> files.sumOf { it.length() } }
        val skipped = targets.size - readable.size

        if (readable.isEmpty()) return PackResult.NothingToPack(skipped)
        if (totalBytes > MAX_TOTAL_BYTES) {
            return PackResult.TooLarge(totalBytes, MAX_TOTAL_BYTES)
        }

        val exportDir = File(context.cacheDir, "exports").apply { mkdirs() }
        clearOldZips(exportDir)

        val zipFile = File(exportDir, "apk-sync-" + System.currentTimeMillis() + ".zip")
        if (zipFile.exists()) zipFile.delete()

        var done = 0
        val totalApks = readable.sumOf { it.second.size }

        ZipOutputStream(zipFile.outputStream().buffered()).use { zos ->
            // 不压缩（STORED）：APK 本身已经是 zip 压缩格式，再压一遍收益极低
            // （通常只有 1-2%），但耗时能翻好几倍。这里优先速度。
            zos.setMethod(ZipOutputStream.STORED)
            zos.setLevel(Deflater.NO_COMPRESSION)
            readable.forEach { (pkg, files) ->
                // 每个应用一个子目录，拆分包才能被正确识别
                val dirPrefix = if (files.size > 1) "$pkg/" else ""
                files.forEachIndexed { idx, f ->
                    val entryName = if (dirPrefix.isEmpty()) {
                        "$pkg.apk"
                    } else {
                        // base 放前面，split 依次编号
                        dirPrefix + if (idx == 0) "base.apk" else "split_$idx.apk"
                    }
                    // STORED 模式要求 entry 预先带上 size / compressedSize / crc
                    val entry = ZipEntry(entryName).apply {
                        method = ZipEntry.STORED
                        size = f.length()
                        compressedSize = f.length()
                        crc = crc32Of(f)
                    }
                    zos.putNextEntry(entry)
                    f.inputStream().use { it.copyTo(zos, 256 * 1024) }
                    zos.closeEntry()
                    done++
                    onProgress?.invoke(done, totalApks)
                }
            }
        }
        return PackResult.Success(zipFile, totalApks, skipped)
    }


    /** 计算文件 CRC32（STORED 模式的 entry 需要） */
    private fun crc32Of(file: File): Long {
        val crc = CRC32()
        file.inputStream().buffered(256 * 1024).use { input ->
            val buf = ByteArray(256 * 1024)
            while (true) {
                val n = input.read(buf)
                if (n <= 0) break
                crc.update(buf, 0, n)
            }
        }
        return crc.value
    }

    /**
     * 清理旧的打包产物，但保留最近一次生成的。
     *
     * 必须保留最新的：分享是异步的，用户可能过一会儿才在分享面板里选目标，
     * 这时候把 zip 删了会导致分享失败。
     * 所以这里只删「除了最新一个之外」的旧文件。
     */
    fun clearOldZips(dir: File = File(""), keepLatest: Boolean = true) {
        if (dir.path.isEmpty()) return
        runCatching {
            val zips = dir.listFiles { f ->
                f.name.startsWith("apk-sync-") && f.name.endsWith(".zip")
            }?.sortedByDescending { it.lastModified() } ?: return@runCatching

            val toDelete = if (keepLatest) zips.drop(1) else zips
            toDelete.forEach { it.delete() }
        }
    }

    /**
     * 清理某个目录下的所有打包产物（用于用户主动清理）。
     * 会跳过 stillSharing 指定的文件。
     */
    fun cleanAll(context: android.content.Context, except: File? = null) {
        runCatching {
            File(context.cacheDir, "exports").listFiles()?.forEach {
                if (it.absolutePath != except?.absolutePath) it.delete()
            }
        }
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

    /** 直接调起系统安装器 */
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



