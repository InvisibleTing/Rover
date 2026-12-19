package com.junkfood.seal.util

import android.graphics.Bitmap
import android.media.MediaMetadataRetriever
import java.io.File
import kotlin.math.max
import kotlin.math.min

/**
 * Rover · encuentra una marca de agua fija (texto claro que no se mueve) en las esquinas.
 * Compara varios cuadros del video: los píxeles de la marca son claros y casi no cambian.
 */
object RoverWatermark {

    enum class Corner { AUTO, TOP_LEFT, TOP_RIGHT, BOTTOM_LEFT, BOTTOM_RIGHT }

    /** Caja en píxeles del video original. */
    data class Box(val x: Int, val y: Int, val w: Int, val h: Int)

    private const val SAMPLE_W = 360

    private fun luminance(c: Int): Int {
        val r = (c shr 16) and 0xFF
        val g = (c shr 8) and 0xFF
        val b = c and 0xFF
        return (r * 299 + g * 587 + b * 114) / 1000
    }

    /** Región de búsqueda (en proporción del cuadro) para cada esquina. */
    private fun region(corner: Corner): FloatArray = when (corner) {
        Corner.TOP_LEFT -> floatArrayOf(0f, 0f, 0.6f, 0.14f)
        Corner.TOP_RIGHT -> floatArrayOf(0.4f, 0f, 1f, 0.14f)
        Corner.BOTTOM_LEFT -> floatArrayOf(0f, 0.86f, 0.6f, 1f)
        Corner.BOTTOM_RIGHT -> floatArrayOf(0.4f, 0.86f, 1f, 1f)
        Corner.AUTO -> floatArrayOf(0f, 0f, 1f, 1f)
    }

    private class Found(val box: Box, val score: Int)

    fun detect(path: String, corner: Corner): Box? {
        val retriever = MediaMetadataRetriever()
        try {
            retriever.setDataSource(path)
            val width = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)?.toIntOrNull() ?: return null
            val height = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)?.toIntOrNull() ?: return null
            val rotation = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_ROTATION)?.toIntOrNull() ?: 0
            val (vw, vh) = if (rotation == 90 || rotation == 270) height to width else width to height
            val durationMs = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: return null

            val sw = SAMPLE_W
            val sh = max(1, (vh.toLong() * sw / vw).toInt())
            val frames = (1..7).mapNotNull { i ->
                val t = durationMs * 1000L * i / 8
                retriever.getFrameAtTime(t, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
                    ?.let { Bitmap.createScaledBitmap(it, sw, sh, true) }
            }
            if (frames.size < 3) return null

            val minL = IntArray(sw * sh) { 255 }
            val maxL = IntArray(sw * sh) { 0 }
            val px = IntArray(sw * sh)
            for (f in frames) {
                f.getPixels(px, 0, sw, 0, 0, sw, sh)
                for (i in px.indices) {
                    val l = luminance(px[i])
                    if (l < minL[i]) minL[i] = l
                    if (l > maxL[i]) maxL[i] = l
                }
            }

            val corners = if (corner == Corner.AUTO)
                listOf(Corner.TOP_LEFT, Corner.TOP_RIGHT, Corner.BOTTOM_LEFT, Corner.BOTTOM_RIGHT)
            else listOf(corner)

            val best = corners.mapNotNull { c ->
                val r = region(c)
                val x0 = (r[0] * sw).toInt(); val x1 = (r[2] * sw).toInt() - 1
                val y0 = (r[1] * sh).toInt(); val y1 = (r[3] * sh).toInt() - 1
                var bx0 = Int.MAX_VALUE; var by0 = Int.MAX_VALUE; var bx1 = -1; var by1 = -1; var count = 0
                for (y in y0..y1) for (x in x0..x1) {
                    val i = y * sw + x
                    // Claro en todos los cuadros y casi sin cambio: típico de una marca fija
                    if (minL[i] >= 165 && maxL[i] - minL[i] <= 45) {
                        count++
                        bx0 = min(bx0, x); by0 = min(by0, y); bx1 = max(bx1, x); by1 = max(by1, y)
                    }
                }
                if (count < 25 || bx1 < 0) return@mapNotNull null
                val pad = 4
                val scale = vw.toFloat() / sw
                var x = ((bx0 - pad) * scale).toInt().coerceAtLeast(1)
                var y = ((by0 - pad) * scale).toInt().coerceAtLeast(1)
                var w = ((bx1 - bx0 + 1 + pad * 2) * scale).toInt()
                var h = ((by1 - by0 + 1 + pad * 2) * scale).toInt()
                w = w.coerceAtMost(vw - x - 1); h = h.coerceAtMost(vh - y - 1)
                // Una marca es una franja ancha y baja; si sale casi todo el cuadro, no es marca
                if (w < 8 || h < 6 || w * h > vw * vh / 6) return@mapNotNull null
                Found(Box(x, y, w, h), count)
            }.maxByOrNull { it.score }
            frames.forEach { it.recycle() }
            return best?.box
        } catch (e: Exception) {
            return null
        } finally {
            runCatching { retriever.release() }
        }
    }

    /** Caja por defecto si no se detecta nada (zona típica de la marca de Bilibili). */
    fun fallback(path: String, corner: Corner): Box? {
        val r = MediaMetadataRetriever()
        return try {
            r.setDataSource(path)
            val w0 = r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)?.toIntOrNull() ?: return null
            val h0 = r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)?.toIntOrNull() ?: return null
            val rot = r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_ROTATION)?.toIntOrNull() ?: 0
            val (vw, vh) = if (rot == 90 || rot == 270) h0 to w0 else w0 to h0
            val bw = (vw * 0.48f).toInt()
            val bh = (vh * 0.045f).toInt().coerceAtLeast(16)
            val top = (vh * 0.012f).toInt().coerceAtLeast(1)
            when (corner) {
                Corner.TOP_LEFT, Corner.AUTO -> Box((vw * 0.015f).toInt().coerceAtLeast(1), top, bw, bh)
                Corner.TOP_RIGHT -> Box(vw - bw - (vw * 0.015f).toInt().coerceAtLeast(2), top, bw, bh)
                Corner.BOTTOM_LEFT -> Box((vw * 0.015f).toInt().coerceAtLeast(1), vh - bh - top - 1, bw, bh)
                Corner.BOTTOM_RIGHT -> Box(vw - bw - (vw * 0.015f).toInt().coerceAtLeast(2), vh - bh - top - 1, bw, bh)
            }
        } catch (e: Exception) {
            null
        } finally {
            runCatching { r.release() }
        }
    }

    @Suppress("unused")
    private fun File.isVideo() = extension.lowercase() in setOf("mp4", "mkv", "webm", "mov")
}
