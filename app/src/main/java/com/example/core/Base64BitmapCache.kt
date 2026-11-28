package com.example.core

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.Base64
import android.util.LruCache
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.security.MessageDigest

/**
 * Memory-bounded LRU bitmap cache + off-main-thread sampled decoder for inline Base64/Data-URI images.
 * Prevents LazyColumn scroll jank and OOM crashes on 2GB-3GB RAM budget Android phones.
 */
object Base64BitmapCache {
    private val maxCacheKb: Int = ((Runtime.getRuntime().maxMemory() / 1024L) / 10L)
        .toInt()
        .coerceIn(4096, 12288)

    private val cache = object : LruCache<String, CachedBitmap>(maxCacheKb) {
        override fun sizeOf(key: String, value: CachedBitmap): Int = value.sizeKb.coerceAtLeast(1)
    }

    private class CachedBitmap(val imageBitmap: ImageBitmap, val sizeKb: Int)

    fun get(cacheKey: String): ImageBitmap? = cache.get(cacheKey)?.imageBitmap

    fun clear() {
        cache.evictAll()
    }

    suspend fun decodeCached(rawOrDataUri: String, maxDimPx: Int = 512): ImageBitmap? {
        val clean = rawOrDataUri.substringAfter("base64,", rawOrDataUri).trim()
        if (clean.isEmpty()) return null
        val key = "${maxDimPx}_${sha256Prefix(clean)}"
        cache.get(key)?.let { return it.imageBitmap }

        return withContext(Dispatchers.Default) {
            cache.get(key)?.let { return@withContext it.imageBitmap }
            val decoded = decodeSampledBitmap(clean, maxDimPx) ?: return@withContext null
            val sizeKb = (decoded.allocationByteCount / 1024).coerceAtLeast(1)
            val imageBitmap = decoded.asImageBitmap()
            cache.put(key, CachedBitmap(imageBitmap, sizeKb))
            imageBitmap
        }
    }

    internal fun computeInSampleSize(width: Int, height: Int, maxDimPx: Int): Int {
        var inSampleSize = 1
        if (height > maxDimPx || width > maxDimPx) {
            val halfHeight = height / 2
            val halfWidth = width / 2
            while ((halfHeight / inSampleSize) >= maxDimPx && (halfWidth / inSampleSize) >= maxDimPx) {
                inSampleSize *= 2
            }
        }
        return inSampleSize.coerceAtLeast(1)
    }

    internal fun hasSupportedImageHeader(bytes: ByteArray): Boolean {
        if (bytes.size < 8) return false
        val b0 = bytes[0].toInt() and 0xFF
        val b1 = bytes[1].toInt() and 0xFF
        val b2 = bytes[2].toInt() and 0xFF
        val b3 = bytes[3].toInt() and 0xFF
        // JPEG: FF D8 FF
        if (b0 == 0xFF && b1 == 0xD8 && b2 == 0xFF) return true
        // PNG: 89 50 4E 47
        if (b0 == 0x89 && b1 == 0x50 && b2 == 0x4E && b3 == 0x47) return true
        // GIF: GIF8
        if (b0 == 0x47 && b1 == 0x49 && b2 == 0x46 && b3 == 0x38) return true
        // WEBP: RIFF....WEBP
        if (bytes.size >= 12 &&
            b0 == 0x52 && b1 == 0x49 && b2 == 0x46 && b3 == 0x46 &&
            (bytes[8].toInt() and 0xFF) == 0x57 && (bytes[9].toInt() and 0xFF) == 0x45 &&
            (bytes[10].toInt() and 0xFF) == 0x42 && (bytes[11].toInt() and 0xFF) == 0x50
        ) return true
        // BMP: BM
        if (b0 == 0x42 && b1 == 0x4D) return true
        // ISO BMFF (HEIC/AVIF): ....ftyp
        if (bytes[4] == 0x66.toByte() && bytes[5] == 0x74.toByte() && bytes[6] == 0x79.toByte() && bytes[7] == 0x70.toByte()) {
            return true
        }
        return false
    }

    private fun decodeSampledBitmap(cleanBase64: String, maxDimPx: Int): Bitmap? {
        return runCatching {
            val bytes = Base64.decode(cleanBase64, Base64.DEFAULT)
            if (!hasSupportedImageHeader(bytes)) return null
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null

            val opts = BitmapFactory.Options().apply {
                inSampleSize = computeInSampleSize(bounds.outWidth, bounds.outHeight, maxDimPx)
                inPreferredConfig = Bitmap.Config.RGB_565
            }
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size, opts)
        }.getOrNull()
    }

    private fun sha256Prefix(input: String): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(input.toByteArray(Charsets.UTF_8))
        return buildString(16) {
            for (i in 0 until 8) {
                append(String.format("%02x", digest[i]))
            }
        }
    }
}

@Composable
fun rememberDecodedBase64Bitmap(
    rawOrDataUri: String,
    maxDimPx: Int = 512
): ImageBitmap? {
    val clean = rawOrDataUri.trim()
    val state by produceState<ImageBitmap?>(initialValue = null, key1 = clean, key2 = maxDimPx) {
        value = if (clean.isBlank()) null else Base64BitmapCache.decodeCached(clean, maxDimPx)
    }
    return state
}
