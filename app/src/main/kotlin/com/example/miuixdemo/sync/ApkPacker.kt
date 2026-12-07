package com.example.miuixdemo.sync

import android.content.Context
import android.content.Intent
import androidx.core.content.FileProvider
import java.io.File
import java.util.zip.CRC32
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/**
 * 打包导出 APK / APKS，然后调用系统分享。
 *
 * 输出结构（与系统「应用分享」产出的格式一致）：
 *
 *   外层 zip（多个应用共用的容器）
 *     ├── Miuix_1.1.0.fd606f8c.apk          <- 单 APK 应用
 *     └── 小米服务框架_7.6.12-C.apks         <- 拆分应用打成一个 .apks
 *
 * 命名统一是「显示名_版本名.扩展名」，显示名里不适合做文件名的字符会被替换。
 *
 * .apks 内部（就是标准的 APKS 容器，所有条目在根级，不能套子目录）：
 *     base.apk
 *     split_atom.apk
 *     split_config.arm64_v8a.apk
 *     split_config.xxxhdpi.apk
 *     ...
 * 文件名必须是 PackageInfo.splitNames 里的**真实 split 名**，
 * 写成 split_1.apk / split_2.apk 这种顺序编号系统安装器认不出来。
 *
 * 压缩策略：外层和 .apks 都用 STORED（不压缩）。
 * APK 本身已是 zip，再压收益极低却要多花几倍时间，这里优先速度。
 */
object ApkPacker {

    /** 单次打包的体积上限：10 GB。超过就不打，避免把存储写满。 */
    const val MAX_TOTAL_BYTES: Long = 10L * 1024 * 1024 * 1024

    sealed class PackResult {
        data class Success(val file: File, val apkCount: Int, val skipped: Int) : PackResult()
        data class TooLarge(val totalBytes: Long, val limitBytes: Long) : PackResult()
        data class NothingToPack(val skipped: Int) : PackResult()
    }

    /**
     * 一个待打包应用。
     *
     * @param label 桌面显示名，用作文件名前缀
     * @param versionName 版本名，用作文件名后缀
     * @param basePath base APK 路径（可能为 null，极少数只有分片的异常情况）
     * @param splits 分片列表，(split 名, 文件路径)。split 名取自 PackageInfo.splitNames，
     *               必须和 APK 内的 split 名字一致，否则安装器会拒绝。
     */
    data class Target(
        val label: String,
        val versionName: String?,
        val basePath: String?,
        val splits: List<Pair<String, String>>,
    ) {
        /** 是否拆分应用（有分片就走 .apks 分支） */
        val isSplit: Boolean get() = splits.isNotEmpty()

        /** 实际存在的全部文件 */
        fun existingFiles(): List<File> =
            (listOfNotNull(basePath) + splits.map { it.second })
                .map { File(it) }
                .filter { it.exists() && it.canRead() }

        /** 对外的文件名（不含扩展名）：显示名_版本名 */
        fun fileStem(): String {
            val safeLabel = sanitize(label)
            val ver = versionName?.trim().orEmpty()
            return if (ver.isEmpty()) safeLabel else "${safeLabel}_${sanitize(ver)}"
        }
    }

    /**
     * @param targets 待打包应用列表
     */
    fun packToZip(
        context: Context,
        targets: List<Target>,
        onProgress: ((done: Int, total: Int) -> Unit)? = null,
    ): PackResult {
        // 先算总大小，超限直接拒绝，别等写了一半才发现
        val readable = targets.mapNotNull { t ->
            val files = t.existingFiles()
            if (files.isEmpty()) null else t to files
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

        // 进度按「文件数」算：拆分应用整体算 1 项，避免 16 个分片把进度条撑爆
        val totalItems = readable.size
        var done = 0
        // 同一次导出里可能出现同名应用（不同包但显示名相同），加序号避免互相覆盖
        val usedNames = mutableSetOf<String>()

        ZipOutputStream(zipFile.outputStream().buffered()).use { zos ->
            zos.setMethod(ZipOutputStream.STORED)
            readable.forEach { (target, files) ->
                val entryName = uniqueName(target, usedNames)
                if (target.isSplit) {
                    // 拆分应用：先把各个分片打进一个独立的 .apks，再把 .apks 写进外层 zip
                    val apksBytes = buildApks(target, files)
                    putStoredBytes(zos, entryName, apksBytes)
                } else {
                    // 单 APK 应用：直接放进去，重命名成「显示名_版本名.apk」
                    val src = files.first()
                    putStoredFile(zos, entryName, src)
                }
                done++
                onProgress?.invoke(done, totalItems)
            }
        }

        val apkCount = readable.sumOf { it.first.existingFiles().size }
        return PackResult.Success(zipFile, apkCount, skipped)
    }

    /**
     * 把拆分应用的全部 APK 打成一个标准 .apks。
     *
     * 所有条目必须在根级、文件名用真实 split 名：
     *   base.apk
     *   split_atom.apk
     *   split_config.arm64_v8a.apk
     * 一旦套上子目录或改成 split_1.apk，系统安装器就无法把它们识别成同一个应用。
     */
    private fun buildApks(target: Target, files: List<File>): ByteArray {
        val out = java.io.ByteArrayOutputStream()
        ZipOutputStream(out.buffered()).use { apks ->
            apks.setMethod(ZipOutputStream.STORED)

            // base 在最前，名字固定为 base.apk
            target.basePath?.let { path ->
                val f = File(path)
                if (f.exists() && f.canRead()) putStoredFile(apks, "base.apk", f)
            }

            // 分片按真实 split 名写入
            target.splits.forEach { (splitName, path) ->
                val f = File(path)
                if (!f.exists() || !f.canRead()) return@forEach
                // split 名本身已带 split_ 前缀（如 split_config.arm64_v8a），
                // 补上 .apk 就是最终文件名；万一没有前缀也不重复添加。
                val cleaned = splitName.substringAfterLast('/').removeSuffix(".apk")
                val name = if (cleaned.startsWith("split")) "$cleaned.apk" else "split_$cleaned.apk"
                putStoredFile(apks, name, f)
            }
        }
        return out.toByteArray()
    }

    /** 生成不重复的条目名 */
    private fun uniqueName(target: Target, used: MutableSet<String>): String {
        val stem = target.fileStem().ifBlank { "app" }
        val ext = if (target.isSplit) ".apks" else ".apk"
        var candidate = "$stem$ext"
        var n = 2
        while (!used.add(candidate)) {
            candidate = "${stem}($n)$ext"
            n++
        }
        return candidate
    }

    /** 以 STORED 方式写入一个文件（entry 需要预先给出 size / crc） */
    private fun putStoredFile(zos: ZipOutputStream, entryName: String, file: File) {
        val entry = ZipEntry(entryName).apply {
            method = ZipEntry.STORED
            size = file.length()
            compressedSize = file.length()
            crc = crc32Of(file)
        }
        zos.putNextEntry(entry)
        file.inputStream().use { it.copyTo(zos, 256 * 1024) }
        zos.closeEntry()
    }

    /** 以 STORED 方式写入一段内存数据 */
    private fun putStoredBytes(zos: ZipOutputStream, entryName: String, bytes: ByteArray) {
        val crc = CRC32().apply { update(bytes) }
        val entry = ZipEntry(entryName).apply {
            method = ZipEntry.STORED
            size = bytes.size.toLong()
            compressedSize = bytes.size.toLong()
            this.crc = crc.value
        }
        zos.putNextEntry(entry)
        zos.write(bytes)
        zos.closeEntry()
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
     * 把显示名 / 版本名里不能出现在文件名中的字符替换掉。
     *
     * Windows、Android 的分享面板对下列字符都不友好，统一换成下划线：
     *   \ / : * ? " < > |  以及控制字符
     * 版本名里常见的是 "-" 和 "."，这些保留。
     */
    private fun sanitize(raw: String): String {
        val cleaned = raw.trim().map { ch ->
            when {
                ch.code < 0x20 -> '_'
                ch in "\\/:*?\"<>|" -> '_'
                else -> ch
            }
        }.joinToString("")
        // 避免名字过长导致某些文件系统写入失败
        return cleaned.take(80).trim().ifBlank { "app" }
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

    /** 清理导出目录下的所有产物（用户主动清理时用） */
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
