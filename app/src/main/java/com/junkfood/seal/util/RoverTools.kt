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

    enum class Tool { TRIM, AUDIO, GIF }

    private fun ffmpegBinary(context: Context) =
        File(context.applicationInfo.nativeLibraryDir, "libffmpeg.so")

    private fun ffmpegLibDir(context: Context) =
        File(context.noBackupFilesDir, "youtubedl-android/packages/ffmpeg/usr/lib")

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
            val process = ProcessBuilder(args)
                .redirectErrorStream(true)
                .apply {
                    environment()["LD_LIBRARY_PATH"] = ffmpegLibDir(context).absolutePath
                }
                .start()
            val log = process.inputStream.bufferedReader().readText()
            val code = process.waitFor()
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
