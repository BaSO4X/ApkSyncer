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
 * 应用图标缓存 —— 照搬 Mishka 的实现。
 *
 * 关键点：
 *   1. LruCache 按字节算容量（maxMemory/8），不是按条目数
 *   2. Semaphore(4) 限制并发解码，避免一次滚几百个图标把 CPU 打满
 *   3. 转成 Config.HARDWARE 位图，上传 GPU 后不再占普通内存，滚动更顺
 *   4. 双重检查：进协程前查一次，拿到许可后再查一次，避免重复解码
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

    fun getFromCache(packageName: String): Bitmap? {
        synchronized(lruCache) { return lruCache.get(packageName) }
    }

    suspend fun loadIcon(context: Context, packageName: String, sizePx: Int): Bitmap {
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
                val drawable = context.packageManager.getApplicationIcon(packageName)
                val bitmap = drawable.toBitmap(width = sizePx, height = sizePx)

                val gpuBitmap = try {
                    bitmap.copy(Bitmap.Config.HARDWARE, false)?.also {
                        bitmap.recycle()
                    } ?: bitmap.also { it.prepareToDraw() }
                } catch (_: Exception) {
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
