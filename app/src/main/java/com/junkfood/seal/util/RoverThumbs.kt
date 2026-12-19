package com.junkfood.seal.util

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.MediaMetadataRetriever
import android.util.LruCache
import com.junkfood.seal.App
import java.io.File

/**
 * Rover · miniatura sacada del propio archivo descargado.
 * Se usa cuando la imagen de internet ya no carga (Facebook, X e Instagram la vencen en horas).
 */
object RoverThumbs {
    private val memory = LruCache<String, Bitmap>(40)

    private fun cacheFile(path: String) =
        File(App.context.cacheDir, "rover_thumbs").apply { mkdirs() }
            .resolve("${path.hashCode().toUInt()}.jpg")

    fun frame(path: String): Bitmap? {
        if (path.isBlank()) return null
        memory.get(path)?.let { return it }
        val source = File(path)
        if (!source.exists()) return null
        val cached = cacheFile(path)
        if (cached.exists() && cached.lastModified() >= source.lastModified()) {
            BitmapFactory.decodeFile(cached.absolutePath)?.let { memory.put(path, it); return it }
        }
        val r = MediaMetadataRetriever()
        return try {
            r.setDataSource(path)
            val duration = r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L
            val at = (duration * 1000L / 5).coerceAtMost(5_000_000L)
            val raw = r.getFrameAtTime(at, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
                ?: r.embeddedPicture?.let { BitmapFactory.decodeByteArray(it, 0, it.size) }
                ?: return null
            val w = 480
            val bmp = if (raw.width > w) Bitmap.createScaledBitmap(raw, w, (raw.height.toLong() * w / raw.width).toInt().coerceAtLeast(1), true) else raw
            runCatching { cached.outputStream().use { bmp.compress(Bitmap.CompressFormat.JPEG, 82, it) } }
            memory.put(path, bmp)
            bmp
        } catch (e: Exception) {
            null
        } finally {
            runCatching { r.release() }
        }
    }
}
