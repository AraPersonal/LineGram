package com.linegram.android.core.cache

import android.content.ComponentCallbacks2
import android.graphics.Bitmap
import android.os.Build
import android.util.LruCache
import java.util.concurrent.atomic.AtomicLong

/**
 * L1 RAM LRU cache dynamically sized to available VM heap (capped appropriately for ARM32 vs ARM64).
 * Uses zero-copy references and trims gracefully on Android memory pressure callbacks.
 */
class BitmapLruCache {
    private val maxCacheKb: Int = calculateOptimalCacheKb()
    private val hits = AtomicLong(0)
    private val misses = AtomicLong(0)

    private val cache = object : LruCache<String, Bitmap>(maxCacheKb) {
        override fun sizeOf(key: String, value: Bitmap): Int {
            return (value.allocationByteCount / 1024).coerceAtLeast(1)
        }
    }

    fun get(key: String): Bitmap? {
        val bmp = cache.get(key)
        if (bmp != null && !bmp.isRecycled) {
            hits.incrementAndGet()
            return bmp
        }
        misses.incrementAndGet()
        return null
    }

    fun put(key: String, bitmap: Bitmap) {
        if (!bitmap.isRecycled) {
            cache.put(key, bitmap)
        }
    }

    fun clear() {
        cache.evictAll()
    }

    @Suppress("DEPRECATION")
    fun trim(level: Int) {
        when {
            level >= ComponentCallbacks2.TRIM_MEMORY_MODERATE -> cache.evictAll()
            level >= ComponentCallbacks2.TRIM_MEMORY_RUNNING_LOW -> cache.trimToSize(maxCacheKb / 3)
            level >= ComponentCallbacks2.TRIM_MEMORY_UI_HIDDEN -> cache.trimToSize(maxCacheKb / 2)
        }
    }

    val currentSizeKb: Int get() = cache.size()
    val maxSizeKb: Int get() = maxCacheKb

    val hitRatePercent: Int
        get() {
            val h = hits.get()
            val total = h + misses.get()
            return if (total == 0L) 0 else ((h * 100L) / total).toInt()
        }

    private fun calculateOptimalCacheKb(): Int {
        val maxMemKb = (Runtime.getRuntime().maxMemory() / 1024L).toInt()
        val target = maxMemKb / 8
        // Tighter cap on 32-bit ARM devices where virtual address space is constrained.
        val is64Bit = Build.SUPPORTED_64_BIT_ABIS.isNotEmpty()
        val capKb = if (is64Bit) 96 * 1024 else 32 * 1024
        return target.coerceIn(8 * 1024, capKb)
    }
}
