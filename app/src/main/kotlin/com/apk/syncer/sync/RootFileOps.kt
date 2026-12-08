package com.apk.syncer.sync

import android.content.Context
import com.apk.syncer.data.InstalledApp
import java.io.File

/**
 * 通过 root 访问 MiShare 目录。
 *
 * 为什么必须用 root：
 *   /storage/emulated/0/Download/MiShare 的权限是 drwxrws--- (0770)，
 *   属主是「执行分享的那个 App」的 uid（比如 u0_a221），
 *   普通 App 根本进不去，连 ls 都会被拒。
 *   App 自己即使申请了 MANAGE_EXTERNAL_STORAGE 也读不到别的 App 的私有分享目录。
 *
 * 所以这里用 KernelSU / Magisk 的 su 来读写。
 */
object RootFileOps {

    /** root 是否可用 */
    fun hasRoot(): Boolean = runCatching {
        val p = ProcessBuilder("su", "-c", "id").redirectErrorStream(true).start()
        val out = p.inputStream.bufferedReader().readText()
        p.waitFor()
        out.contains("uid=0")
    }.getOrDefault(false)

    /**
     * 执行一条 root 命令，返回 stdout。
     * 注意：命令里不要拼用户输入，避免注入。
     */
    private fun runRoot(cmd: String): String? = runCatching {
        val p = ProcessBuilder("su", "-c", cmd).redirectErrorStream(true).start()
        val out = p.inputStream.bufferedReader().readText()
        val code = p.waitFor()
        if (code == 0) out else null
    }.getOrNull()

    /**
     * 列出 MiShare 目录里符合后缀的文件。
     *
     * @param dir MiShare 目录绝对路径
     * @param suffixes 例如 listOf(".zip", ".apk")
     */
    fun listFiles(dir: String, suffixes: List<String>): List<SharedFile> {
        // 用 find + -newer 不需要，直接列出来按时间排序
        val safeDir = dir.replace("'", "")
        val out = runRoot("ls -la '$safeDir' 2>/dev/null") ?: return emptyList()
        val result = mutableListOf<SharedFile>()

        out.lineSequence().forEach { line ->
            val parts = line.trim().split(Regex("\\s+"), limit = 8)
            if (parts.size < 8) return@forEach
            if (!parts[0].startsWith("-")) return@forEach  // 只要普通文件

            val size = parts[4].toLongOrNull() ?: return@forEach
            val name = parts[7]

            if (suffixes.any { name.endsWith(it, ignoreCase = true) }) {
                result += SharedFile(
                    name = name,
                    path = "$dir/$name",
                    sizeBytes = size,
                    modifiedTime = parts[5] + " " + parts[6],
                )
            }
        }
        return result.sortedByDescending { it.modifiedTime }
    }

    /**
     * 把一个 zip 解到临时目录，返回其中所有 apk 的路径。
     *
     * @param zipPath zip 的绝对路径
     * @param outDir 解压目标（App 自己的 cache 目录，root 可写）
     */
    fun unzipApks(zipPath: String, outDir: String): List<String> {
        val safeZip = zipPath.replace("'", "")
        val safeOut = outDir.replace("'", "")
        runRoot("rm -rf '$safeOut' && mkdir -p '$safeOut'") ?: return emptyList()
        runRoot("unzip -o '$safeZip' -d '$safeOut' >/dev/null 2>&1")
        val out = runRoot("find '$safeOut' -name '*.apk' -type f 2>/dev/null") ?: return emptyList()
        return out.lines().filter { it.isNotBlank() }
    }

    /** 直接删除一个文件（用于清理已处理的包） */
    fun delete(path: String): Boolean {
        val safe = path.replace("'", "")
        return runRoot("rm -f '$safe'") != null
    }

    /**
     * 把 MiShare 里的文件拷到 App 自己能读的位置。
     *
     * MiShare 目录是 0770、属主是别的 App，普通读会 Permission denied，
     * 所以必须用 root 拷出来，之后 App 就能正常 File.readText 了。
     *
     * @return 拷贝后的绝对路径；失败返回 null
     */
    fun copyToAccessible(srcPath: String, destDir: String): String? {
        val safeSrc = srcPath.replace("'", "")
        val safeDir = destDir.replace("'", "")
        val fileName = safeSrc.substringAfterLast('/')
        val destPath = "$safeDir/$fileName"

        // 目标是 App 的 cacheDir，root 写进去后要改属主给 App 的 uid，否则 App 读不到
        runRoot("mkdir -p '$safeDir'") ?: return null
        runRoot("cp -f '$safeSrc' '$destPath'") ?: return null
        runRoot("chmod 644 '$destPath'") ?: return null

        // 拷出来的文件在 /data/data/<pkg>/cache 下，属主是 root，改回 App uid。
        //
        // 包名从 destDir 里推导，不写死常量：debug 构建带 .debug 后缀，
        // 写死会导致 debug 版 chown 到错误目录、文件仍然读不到。
        // destDir 形如 /data/data/com.apk.syncer.debug/cache，
        // 取 /data/data/ 之后的第一个路径段即为真实包名。
        val pkg = safeDir
            .substringAfter("/data/data/", "")
            .substringBefore("/")
            .takeIf { it.isNotBlank() }
        if (pkg != null) {
            runRoot("chown -R \$(stat -c '%u:%g' /data/data/$pkg/cache) '$destPath'")
        }

        return if (File(destPath).canRead()) destPath else null
    }

    /**
     * 静默安装（root）。
     *
     * 用 pm install，加 -r 覆盖安装、-d 允许降级。
     * 返回 (是否成功, 输出信息)。
     */
    fun installApk(apkPath: String): Pair<Boolean, String> {
        val safe = apkPath.replace("'", "")
        val out = runRoot("pm install -r -d '$safe' 2>&1")
        val ok = out?.contains("Success") == true
        return ok to (out ?: "unknown error")
    }
}

/** MiShare 目录里的一个文件 */
data class SharedFile(
    val name: String,
    val path: String,
    val sizeBytes: Long,
    val modifiedTime: String,
) {
    val sizeText: String
        get() = when {
            sizeBytes > 1024L * 1024 * 1024 -> "%.2f GB".format(sizeBytes / 1024.0 / 1024 / 1024)
            sizeBytes > 1024L * 1024 -> "%.1f MB".format(sizeBytes / 1024.0 / 1024)
            sizeBytes > 1024 -> "%.0f KB".format(sizeBytes / 1024.0)
            else -> "$sizeBytes B"
        }
}
