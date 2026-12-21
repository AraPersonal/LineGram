package com.linegram.android.core.media

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import com.linegram.android.core.cache.BitmapLruCache
import com.linegram.android.core.config.ApiCredentialsStore
import com.linegram.android.core.tdlib.LineTdEngine
import com.linegram.android.core.threading.LineDispatchers
import com.linegram.android.nativeaccel.NativeAccel
import kotlinx.coroutines.withContext
import org.drinkless.tdlib.TdApi
import java.io.File
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicInteger

/**
 * Priority-driven media pipeline combining:
 * - L1 RAM LRU cache
 * - ARM32/ARM64 NEON-accelerated blurred Minithumbnail decoding
 * - Adaptive RGB_565 (50% less RAM) vs ARGB_8888 decoding
 * - Automatic cancellation of off-screen file downloads during fast scrolling
 */
class MediaPipeline(
    private val engine: LineTdEngine,
    private val cache: BitmapLruCache,
    private val credentialsStore: ApiCredentialsStore
) {
    private val activeDownloads = ConcurrentHashMap<Int, Boolean>()
    private val activeDownloadCount = AtomicInteger(0)

    val activeDownloadsCount: Int get() = activeDownloadCount.get()

    suspend fun decodeMinithumbnail(
        key: String,
        minithumbnail: TdApi.Minithumbnail?
    ): Bitmap? {
        if (minithumbnail == null || minithumbnail.data.isEmpty()) return null
        val cacheKey = "mini:$key"
        cache.get(cacheKey)?.let { return it }

        return withContext(LineDispatchers.frameCritical) {
            cache.get(cacheKey)?.let { return@withContext it }
            val raw = BitmapFactory.decodeByteArray(
                minithumbnail.data,
                0,
                minithumbnail.data.size
            ) ?: return@withContext null

            val w = raw.width
            val h = raw.height
            val pixels = IntArray(w * h)
            raw.getPixels(pixels, 0, w, 0, 0, w, h)
            raw.recycle()

            // Run ARM NEON SIMD box blur in-place via GetPrimitiveArrayCritical.
            NativeAccel.fastBoxBlur(pixels, w, h, radius = 2)

            val blurred = Bitmap.createBitmap(pixels, w, h, Bitmap.Config.ARGB_8888)
            cache.put(cacheKey, blurred)
            blurred
        }
    }

    suspend fun loadFileBitmap(
        file: TdApi.File?,
        targetSizePx: Int,
        priority: Int = 16
    ): Bitmap? {
        if (file == null) return null
        val cacheKey = "file:${file.id}:$targetSizePx"
        cache.get(cacheKey)?.let { return it }

        val localPath = file.local?.path
        val isCompleted = file.local?.isDownloadingCompleted == true &&
            !localPath.isNullOrEmpty() &&
            File(localPath).exists()

        if (isCompleted) {
            activeDownloads.remove(file.id)?.let { activeDownloadCount.decrementAndGet() }
            return withContext(LineDispatchers.frameCritical) {
                cache.get(cacheKey)?.let { return@withContext it }
                val decoded = decodeSampledBitmap(
                    path = localPath!!,
                    reqSize = targetSizePx,
                    useRgb565 = credentialsStore.perfSettings.value.lowRamRgb565Mode
                )
                if (decoded != null) {
                    cache.put(cacheKey, decoded)
                }
                decoded
            }
        }

        if (credentialsStore.perfSettings.value.autoDownloadThumbnails &&
            file.local?.canBeDownloaded == true &&
            file.local?.isDownloadingActive == false
        ) {
            requestDownload(file.id, priority)
        }
        return null
    }

    suspend fun requestDownload(fileId: Int, priority: Int = 16) {
        if (activeDownloads.putIfAbsent(fileId, true) != null) return
        activeDownloadCount.incrementAndGet()
        runCatching {
            engine.send(TdApi.DownloadFile(fileId, priority, 0, 0, false))
        }.onFailure {
            if (activeDownloads.remove(fileId) != null) {
                activeDownloadCount.decrementAndGet()
            }
        }
    }

    suspend fun cancelDownload(fileId: Int) {
        if (activeDownloads.remove(fileId) != null) {
            activeDownloadCount.decrementAndGet()
        }
        runCatching {
            engine.send(TdApi.CancelDownloadFile(fileId, true))
        }
    }

    fun markFileUpdated(file: TdApi.File) {
        if (file.local?.isDownloadingCompleted == true || file.local?.isDownloadingActive == false) {
            if (activeDownloads.remove(file.id) != null) {
                activeDownloadCount.decrementAndGet()
            }
        }
    }

    private fun decodeSampledBitmap(
        path: String,
        reqSize: Int,
        useRgb565: Boolean
    ): Bitmap? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(path, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null

        val sample = calculateInSampleSize(bounds.outWidth, bounds.outHeight, reqSize, reqSize)
        val opts = BitmapFactory.Options().apply {
            inSampleSize = sample
            inPreferredConfig = if (useRgb565) Bitmap.Config.RGB_565 else Bitmap.Config.ARGB_8888
            inMutable = false
        }
        return runCatching { BitmapFactory.decodeFile(path, opts) }.getOrNull()
    }

    private fun calculateInSampleSize(
        width: Int,
        height: Int,
        reqWidth: Int,
        reqHeight: Int
    ): Int {
        var inSampleSize = 1
        if (height > reqHeight || width > reqWidth) {
            val halfHeight = height / 2
            val halfWidth = width / 2
            while ((halfHeight / inSampleSize) >= reqHeight && (halfWidth / inSampleSize) >= reqWidth) {
                inSampleSize *= 2
            }
        }
        return inSampleSize.coerceAtLeast(1)
    }
}
