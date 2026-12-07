package com.example.miuixdemo.util

import android.content.Context
import android.graphics.Bitmap
import android.util.LruCache
import androidx.core.graphics.drawable.toBitmap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext

/**
 * 应用图标缓存 —— 照搬 Mishka 的实现，加上失败缓存。
 *
 * 关键点：
 *   1. LruCache 按字节算容量（maxMemory/8），不是按条目数
 *   2. Semaphore(4) 限制并发解码，避免一次滚几百个图标把 CPU 打满
 *   3. 转成 Config.HARDWARE 位图，上传 GPU 后不再占普通内存，滚动更顺
 *   4. 双重检查：进协程前查一次，拿到许可后再查一次，避免重复解码
 *   5. 失败也记一笔：某些包（已卸载残留、权限受限）取图标必抛异常，
 *      不记录的话每次滚到都会重试一次，白白浪费
 */
object AppIconCache {
    private val maxMemory = Runtime.getRuntime().maxMemory() / 1024
    private val cacheSize = (maxMemory / 8).toInt()
    private val loadSemaphore = Semaphore(4)

    private val lruCache = object : LruCache<String, Bitmap>(cacheSize) {
        override fun sizeOf(key: String, value: Bitmap): Int {
            return value.allocationByteCount / 1024
        }
    }

    /** 取过图标且失败的包名，避免反复重试 */
    private val failed = mutableSetOf<String>()

    fun isKnownFailed(packageName: String): Boolean = synchronized(failed) { packageName in failed }

    fun getFromCache(packageName: String): Bitmap? {
        synchronized(lruCache) { return lruCache.get(packageName) }
    }

    /** 返回 null 表示取不到图标（会走默认机器人图标兜底） */
    suspend fun loadIcon(context: Context, packageName: String, sizePx: Int): Bitmap? {
        synchronized(failed) {
            if (packageName in failed) return null
        }
        synchronized(lruCache) {
            val cached = lruCache.get(packageName)
            if (cached != null) return cached
        }

        return loadSemaphore.withPermit {
            synchronized(lruCache) {
                val cached = lruCache.get(packageName)
                if (cached != null) return@withPermit cached
            }

            withContext(Dispatchers.IO) {
                val bitmap = try {
                    val drawable = context.packageManager.getApplicationIcon(packageName)
                    drawable.toBitmap(width = sizePx, height = sizePx)
                } catch (_: Throwable) {
                    synchronized(failed) { failed.add(packageName) }
                    return@withContext null
                }

                val gpuBitmap = try {
                    bitmap.copy(Bitmap.Config.HARDWARE, false)?.also {
                        bitmap.recycle()
                    } ?: bitmap.also { it.prepareToDraw() }
                } catch (_: Throwable) {
                    bitmap.also { it.prepareToDraw() }
                }

                synchronized(lruCache) {
                    lruCache.put(packageName, gpuBitmap)
                }

                gpuBitmap
            }
        }
    }
}
