package com.example.data.media

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.util.LruCache
import com.example.model.MediaType
import com.example.model.SpatialMediaItem
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import java.io.File
import java.util.Collections
import kotlin.math.max
import kotlin.math.min

/**
 * Asynchronous multi-LOD thumbnail decoding pipeline with memory-bounded LRU caching.
 */
class ThumbnailPipeline(private val context: Context) {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val decodeSemaphore = Semaphore(3)
    private val inFlight = Collections.synchronizedSet(HashSet<String>())

    private val maxCacheBytes = min(
        (Runtime.getRuntime().maxMemory() / 8L).toInt(),
        40 * 1024 * 1024
    )

    private val bitmapCache = object : LruCache<String, Bitmap>(maxCacheBytes) {
        override fun sizeOf(key: String, value: Bitmap): Int = value.allocationByteCount
    }

    fun getCached(itemId: String, lod: Int): Bitmap? = bitmapCache.get(cacheKey(itemId, lod))

    fun requestDecode(
        item: SpatialMediaItem,
        lod: Int,
        onReady: (String, Int, Bitmap) -> Unit
    ) {
        val key = cacheKey(item.id, lod)
        bitmapCache.get(key)?.let { cached ->
            if (!cached.isRecycled) {
                onReady(item.id, lod, cached)
                return
            }
        }
        if (!inFlight.add(key)) return

        scope.launch {
            try {
                decodeSemaphore.withPermit {
                    val targetMaxPx = when (lod) {
                        0 -> 160
                        1 -> 384
                        else -> 768
                    }
                    val decoded = decodeItemThumbnail(item, targetMaxPx)
                    if (decoded != null) {
                        bitmapCache.put(key, decoded)
                        onReady(item.id, lod, decoded)
                    }
                }
            } finally {
                inFlight.remove(key)
            }
        }
    }

    fun trimMemory() {
        bitmapCache.evictAll()
    }

    private fun decodeItemThumbnail(item: SpatialMediaItem, maxPx: Int): Bitmap? {
        val uri = Uri.parse(item.uriString)
        if (item.mediaType == MediaType.VIDEO) {
            val retriever = MediaMetadataRetriever()
            return try {
                if (uri.scheme == "file" && uri.path != null) {
                    retriever.setDataSource(uri.path)
                } else {
                    retriever.setDataSource(context, uri)
                }
                val frame = retriever.getFrameAtTime(500_000L, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
                    ?: retriever.getFrameAtTime(0, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
                frame?.let { scaleDownBitmap(it, maxPx) }
            } catch (_: Throwable) {
                null
            } finally {
                runCatching { retriever.release() }
            }
        }

        return runCatching {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            openStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return@runCatching null

            val maxOrig = max(bounds.outWidth, bounds.outHeight)
            var sampleSize = 1
            while (maxOrig / (sampleSize * 2) >= maxPx) {
                sampleSize *= 2
            }

            val opts = BitmapFactory.Options().apply {
                inSampleSize = sampleSize
                inPreferredConfig = Bitmap.Config.ARGB_8888
            }
            val raw = openStream(uri)?.use { BitmapFactory.decodeStream(it, null, opts) } ?: return@runCatching null
            val rotated = if (item.orientationDeg != 0) {
                val matrix = Matrix().apply { postRotate(item.orientationDeg.toFloat()) }
                Bitmap.createBitmap(raw, 0, 0, raw.width, raw.height, matrix, true).also {
                    if (it != raw) raw.recycle()
                }
            } else {
                raw
            }
            scaleDownBitmap(rotated, maxPx)
        }.getOrNull()
    }

    private fun scaleDownBitmap(source: Bitmap, maxPx: Int): Bitmap {
        val w = source.width
        val h = source.height
        val longest = max(w, h)
        if (longest <= maxPx) return source
        val ratio = maxPx.toFloat() / longest.toFloat()
        val dstW = max(1, (w * ratio).toInt())
        val dstH = max(1, (h * ratio).toInt())
        return Bitmap.createScaledBitmap(source, dstW, dstH, true).also {
            if (it != source) source.recycle()
        }
    }

    private fun openStream(uri: Uri) =
        if (uri.scheme == "file" && uri.path != null) File(uri.path!!).inputStream()
        else context.contentResolver.openInputStream(uri)

    private fun cacheKey(id: String, lod: Int): String = "$id#$lod"
}
