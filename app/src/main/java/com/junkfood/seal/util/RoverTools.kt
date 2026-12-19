package com.junkfood.seal.util

import android.content.Context
import android.media.MediaScannerConnection
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

/**
 * Rover · herramientas sobre archivos descargados (recortar, extraer audio, GIF).
 * Usa el FFmpeg que ya trae Rover (mismo binario que usa yt-dlp).
 */
object RoverTools {

    enum class Tool { TRIM, AUDIO, GIF, UNMARK }

    private fun ffmpegBinary(context: Context) =
        File(context.applicationInfo.nativeLibraryDir, "libffmpeg.so")

    private fun ffmpegLibDir(context: Context) =
        File(context.noBackupFilesDir, "youtubedl-android/packages/ffmpeg/usr/lib")

    private fun runFfmpeg(context: Context, cmd: List<String>): Pair<Int, String> {
        val process = ProcessBuilder(cmd)
            .redirectErrorStream(true)
            .apply {
                // Igual que youtubedl-android: python trae libc++_shared.so que FFmpeg necesita
                val base = File(context.noBackupFilesDir, "youtubedl-android/packages")
                environment()["LD_LIBRARY_PATH"] = listOf(
                    File(base, "python/usr/lib"), ffmpegLibDir(context), File(base, "aria2c/usr/lib"),
                ).joinToString(":") { it.absolutePath } + ":" + context.applicationInfo.nativeLibraryDir
            }
            .start()
        val log = process.inputStream.bufferedReader().readText()
        return process.waitFor() to log
    }

    /** Lee las etiquetas del archivo (yt-dlp guarda ahí el enlace y el autor). */
    fun readTags(context: Context, path: String): Map<String, String> = runCatching {
        val (_, log) = runFfmpeg(context, listOf(ffmpegBinary(context).absolutePath, "-hide_banner", "-i", path))
        val tags = mutableMapOf<String, String>()
        log.lineSequence().takeWhile { !it.trimStart().startsWith("Stream #") }.forEach { line ->
            val m = Regex("^\\s{4,}([A-Za-z_]+)\\s*:\\s(.*)$").find(line) ?: return@forEach
            tags.putIfAbsent(m.groupValues[1].lowercase(), m.groupValues[2].trim())
        }
        tags
    }.getOrDefault(emptyMap())

    /** "1:05" / "65" / "01:02:03" → segundos. */
    fun parseTime(text: String): Double? {
        val parts = text.trim().split(":").map { it.trim().replace(',', '.') }
        if (parts.isEmpty() || parts.any { it.isEmpty() }) return null
        return runCatching {
            parts.fold(0.0) { acc, p -> acc * 60 + p.toDouble() }
        }.getOrNull()?.takeIf { it >= 0 }
    }

    private fun uniqueOutput(source: File, suffix: String, ext: String): File {
        val dir = source.parentFile ?: source.absoluteFile.parentFile
        val base = source.nameWithoutExtension
        var out = File(dir, "$base - $suffix.$ext")
        var n = 2
        while (out.exists()) out = File(dir, "$base - $suffix $n.$ext").also { n++ }
        return out
    }

    /**
     * Ejecuta la herramienta y devuelve el archivo creado.
     * [start]/[end] en segundos (para TRIM y GIF; [end] null = hasta el final, o 10 s en GIF).
     */
    suspend fun run(
        context: Context,
        path: String,
        tool: Tool,
        start: Double = 0.0,
        end: Double? = null,
        corner: RoverWatermark.Corner = RoverWatermark.Corner.AUTO,
    ): Result<File> = withContext(Dispatchers.IO) {
        runCatching {
            val source = File(path)
            require(source.exists()) { "El archivo ya no existe" }
            val ext = source.extension.ifEmpty { "mp4" }
            val args = mutableListOf(ffmpegBinary(context).absolutePath, "-hide_banner", "-y")
            val output: File
            when (tool) {
                Tool.TRIM -> {
                    output = uniqueOutput(source, "recorte", ext)
                    args += listOf("-ss", "%.3f".format(java.util.Locale.US, start), "-i", source.absolutePath)
                    end?.let { args += listOf("-t", "%.3f".format(java.util.Locale.US, (it - start).coerceAtLeast(0.1))) }
                    args += listOf("-map", "0", "-c", "copy", "-avoid_negative_ts", "make_zero", output.absolutePath)
                }

                Tool.AUDIO -> {
                    output = uniqueOutput(source, "audio", "mp3")
                    args += listOf("-i", source.absolutePath, "-vn", "-c:a", "libmp3lame", "-q:a", "2", output.absolutePath)
                }

                Tool.UNMARK -> {
                    output = uniqueOutput(source, "sin marca", if (ext.lowercase() == "webm") "mkv" else ext)
                    val box = RoverWatermark.detect(source.absolutePath, corner)
                        ?: RoverWatermark.fallback(source.absolutePath, corner)
                        ?: error("No pude leer el video")
                    val m = 8
                    val ox = (box.x - m).coerceAtLeast(0); val oy = (box.y - m).coerceAtLeast(0)
                    val radius = (minOf(box.w, box.h) / 4).coerceIn(2, 14)
                    val chroma = (radius / 2).coerceAtLeast(1)
                    val graph = "[0:v]delogo=x=${box.x}:y=${box.y}:w=${box.w}:h=${box.h},split[a][b];" +
                        "[b]crop=${box.w + 2 * m}:${box.h + 2 * m}:$ox:$oy," +
                        "boxblur=luma_radius=$radius:luma_power=2:chroma_radius=$chroma:chroma_power=2[bl];" +
                        "[a][bl]overlay=$ox:$oy[out]"
                    args += listOf(
                        "-i", source.absolutePath,
                        "-filter_complex", graph,
                        "-map", "[out]", "-map", "0:a?",
                        "-c:a", "copy",
                    )
                    // El códec de video se agrega al ejecutar (libx264, o mpeg4 si no existe)
                }

                Tool.GIF -> {
                    output = uniqueOutput(source, "gif", "gif")
                    val duration = ((end ?: (start + 10.0)) - start).coerceIn(0.5, 60.0)
                    args += listOf(
                        "-ss", "%.3f".format(java.util.Locale.US, start),
                        "-t", "%.3f".format(java.util.Locale.US, duration),
                        "-i", source.absolutePath,
                        "-vf", "fps=12,scale=480:-1:flags=lanczos,split[a][b];[a]palettegen[p];[b][p]paletteuse",
                        "-loop", "0", output.absolutePath
                    )
                }
            }
            fun exec(cmd: List<String>): Pair<Int, String> = runFfmpeg(context, cmd)
            var (code, log) = if (tool == Tool.UNMARK) {
                exec(args + listOf("-c:v", "libx264", "-preset", "veryfast", "-crf", "20", "-pix_fmt", "yuv420p", output.absolutePath))
            } else exec(args)
            if (tool == Tool.UNMARK && (code != 0 || !output.exists() || output.length() == 0L)) {
                // Sin libx264: usar el codificador MPEG-4 integrado de FFmpeg
                output.delete()
                val retry = exec(args + listOf("-c:v", "mpeg4", "-q:v", "2", output.absolutePath))
                code = retry.first
                log = retry.second
            }
            if (code != 0 || !output.exists() || output.length() == 0L) {
                output.delete()
                error("FFmpeg (código $code): " + log.takeLast(600))
            }
            if (!RoverPrefs.isInVault(output.absolutePath)) {
                MediaScannerConnection.scanFile(context, arrayOf(output.absolutePath), null, null)
            }
            output
        }
    }
}
