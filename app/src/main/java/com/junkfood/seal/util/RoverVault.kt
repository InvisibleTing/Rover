package com.junkfood.seal.util

import android.content.Context
import android.media.MediaScannerConnection
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.junkfood.seal.App
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

/** Rover · bóveda privada: archivos en el almacenamiento interno de la app, fuera de la galería. */
object RoverVault {

    /** Desbloqueo de la sesión actual; se bloquea al salir de Rover. */
    var unlocked by mutableStateOf(false)

    private var secureCount = 0

    /** Oculta la pantalla de capturas y recientes. Cuenta quién lo pide: la bóveda y su reproductor se cruzan. */
    fun secure(window: android.view.Window?, on: Boolean) {
        secureCount = (secureCount + if (on) 1 else -1).coerceAtLeast(0)
        val flag = android.view.WindowManager.LayoutParams.FLAG_SECURE
        if (secureCount > 0) window?.addFlags(flag) else window?.clearFlags(flag)
    }

    fun lock() {
        unlocked = false
    }

    private val hidden = Regex("""\.(part|ytdl|temp|tmp|json|vtt|srt|ass|lrc)$""", RegexOption.IGNORE_CASE)

    fun files(): List<File> =
        RoverPrefs.vaultDir().walkTopDown()
            .filter { it.isFile && !hidden.containsMatchIn(it.name) && !it.name.startsWith(".") }
            .sortedByDescending { it.lastModified() }
            .toList()

    private fun uniqueIn(dir: File, name: String): File {
        dir.mkdirs()
        var out = File(dir, name)
        var n = 2
        val base = name.substringBeforeLast('.')
        val ext = name.substringAfterLast('.', "")
        while (out.exists()) {
            out = File(dir, if (ext.isEmpty()) "$base ($n)" else "$base ($n).$ext")
            n++
        }
        return out
    }

    private fun move(source: File, target: File): File {
        if (!source.renameTo(target)) {
            source.copyTo(target, overwrite = false)
            source.delete()
        }
        return target
    }

    /** Mueve un archivo descargado a la bóveda. */
    suspend fun moveIn(path: String): Result<File> = withContext(Dispatchers.IO) {
        runCatching {
            val source = File(path)
            require(source.exists()) { "El archivo ya no existe" }
            val target = move(source, uniqueIn(RoverPrefs.vaultDir(), source.name))
            // Avisar a la galería de que el archivo ya no está
            MediaScannerConnection.scanFile(App.context, arrayOf(path), null, null)
            target
        }
    }

    private val audioExt = Regex("""\.(mp3|m4a|opus|ogg|flac|wav|aac)$""", RegexOption.IGNORE_CASE)

    fun isAudio(file: File) = audioExt.containsMatchIn(file.name)

    /** Saca un archivo de la bóveda a la carpeta de descargas de Rover. */
    suspend fun moveOut(context: Context, file: File): Result<File> = withContext(Dispatchers.IO) {
        runCatching {
            val dir = File(if (isAudio(file)) App.audioDownloadDir else App.videoDownloadDir)
            val target = move(file, uniqueIn(dir, file.name))
            // Al guardarlo se quitó de la Biblioteca; al sacarlo tiene que poder volver
            RoverLibrarySync.unforget(target.absolutePath)
            MediaScannerConnection.scanFile(context, arrayOf(target.absolutePath), null, null)
            target
        }
    }

    suspend fun delete(file: File): Boolean = withContext(Dispatchers.IO) { file.delete() }
}
