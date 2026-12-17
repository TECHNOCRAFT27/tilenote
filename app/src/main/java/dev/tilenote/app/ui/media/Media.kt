package dev.tilenote.app.ui.media

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.MediaMetadataRetriever
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.util.Locale

/** Decode a local image off the main thread, downsampled so a big photo cannot blow up. */
suspend fun loadImageBitmap(path: String, maxSize: Int = 1400): ImageBitmap? =
    withContext(Dispatchers.IO) { cachedBitmap(path, maxSize)?.asImageBitmap() }

/**
 * Small LRU of decoded page images. Panels, tab switches, and recompositions ask for the
 * same files repeatedly; re-decoding a 12 MP photo each time is the expensive part. The
 * cache is sized by bitmap bytes and never recycles entries still handed to a canvas.
 */
private val imageCache = object : android.util.LruCache<String, Bitmap>(
    (Runtime.getRuntime().maxMemory() / 8L).coerceAtMost(64L * 1024 * 1024).toInt(),
) {
    override fun sizeOf(key: String, value: Bitmap): Int = value.allocationByteCount
}

private fun cachedBitmap(path: String, maxSize: Int): Bitmap? {
    val key = "$path@$maxSize"
    imageCache.get(key)?.let { return it }
    val decoded = decodeSampled(path, maxSize) ?: return null
    return imageCache.put(key, decoded) ?: decoded
}

/** Duration of a local audio file, or 0 when the provider gives no metadata. */
fun readAudioDurationMs(path: String): Long {
    val retriever = MediaMetadataRetriever()
    return try {
        retriever.setDataSource(path)
        retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)
            ?.toLongOrNull() ?: 0L
    } catch (_: Exception) {
        0L
    } finally {
        try {
            retriever.release()
        } catch (_: Exception) {
            Unit
        }
    }
}

fun formatDuration(ms: Long): String {
    val totalSeconds = (ms / 1000L).coerceAtLeast(0L)
    val minutes = totalSeconds / 60L
    val seconds = totalSeconds % 60L
    return String.format(Locale.US, "%d:%02d", minutes, seconds)
}

fun decodeSampled(path: String, maxSize: Int): Bitmap? {
    val file = File(path)
    if (!file.exists()) return null
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeFile(path, bounds)
    if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
    var sample = 1
    while (bounds.outWidth / sample > maxSize || bounds.outHeight / sample > maxSize) {
        sample *= 2
    }
    val options = BitmapFactory.Options().apply { inSampleSize = sample }
    return runCatching { BitmapFactory.decodeFile(path, options) }.getOrNull()
}
