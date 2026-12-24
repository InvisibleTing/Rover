package com.junkfood.seal.util

import android.media.MediaScannerConnection
import com.junkfood.seal.App
import com.junkfood.seal.database.objects.DownloadedVideoInfo
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File

/**
 * Rover · mantiene la Biblioteca completa.
 * Agrega los archivos de las carpetas de Rover que no estén en la lista (menos los que quitaste a mano)
 * y pone el sitio correcto a los que se agregaron sin él, leyendo el enlace que yt-dlp guarda en el archivo.
 */
object RoverLibrarySync {
    private val MEDIA = setOf("mp4", "mkv", "webm", "mov", "m4v", "3gp", "flv", "avi", "ts", "mp3", "m4a", "opus", "ogg", "aac", "flac", "wav")
    private val lock = Mutex()

    private fun forgottenFile() = File(App.context.filesDir, "rover_library_forgotten.txt")

    private fun forgotten(): MutableSet<String> =
        runCatching { forgottenFile().readLines().filter { it.isNotBlank() }.toMutableSet() }.getOrDefault(mutableSetOf())

    /** Lo que quitas de la Biblioteca no vuelve a aparecer en la próxima revisión. */
    fun forget(paths: List<String>) {
        runCatching {
            // Los que ya no existen no hace falta recordarlos (salvo los que se acaban de quitar)
            val set = forgotten().filterTo(mutableSetOf()) { File(it).exists() }
            set.addAll(paths)
            forgottenFile().writeText(set.joinToString("\n"))
        }
    }

    /** Vuelve a permitir un archivo (por ejemplo, al sacarlo de la bóveda). */
    fun unforget(path: String) {
        runCatching {
            val set = forgotten()
            if (set.remove(path)) forgottenFile().writeText(set.joinToString("\n"))
        }
    }

    private fun describe(f: File, fallbackTitle: String): Triple<String, String, String> {
        val tags = RoverTools.readTags(App.context, f.absolutePath)
        val url = listOf("purl", "comment", "synopsis", "description")
            .mapNotNull { tags[it] }.firstOrNull { it.startsWith("http") }.orEmpty()
        val title = tags["title"]?.takeIf { it.isNotBlank() } ?: fallbackTitle
        val author = tags["artist"] ?: tags["album_artist"] ?: "null"
        return Triple(title, author, url)
    }

    suspend fun sync(): Int = withContext(Dispatchers.IO) {
        lock.withLock {
            val known = DatabaseUtil.allInfo()
            val knownPaths = known.map { it.videoPath }.toSet()
            val skip = forgotten()
            val vault = RoverPrefs.vaultDir().absolutePath
            val temp = FileUtil.getExternalTempDir().absolutePath + File.separator
            val dirs = listOf(App.videoDownloadDir, App.audioDownloadDir, App.privateDownloadDir)
                .map { File(it) }.filter { it.isDirectory }.distinctBy { it.absolutePath }
            val found = dirs.flatMap { dir ->
                dir.walkTopDown().maxDepth(6)
                    .onEnter { !it.name.startsWith(".") || it == dir || it.absolutePath == File(App.privateDownloadDir).absolutePath }
                    .filter {
                        it.isFile && it.extension.lowercase() in MEDIA &&
                            !it.name.contains(".part") && !it.name.matches(Regex(".*\\.f\\d+\\.[^.]+$")) &&
                            !it.name.startsWith(".") && it.length() > 0 &&
                            !it.absolutePath.startsWith(vault) &&
                            // Pedazos de descargas en curso: no son videos terminados
                            !it.absolutePath.startsWith(temp) &&
                            it.absolutePath !in knownPaths && it.absolutePath !in skip
                    }.toList()
            }.distinctBy { it.absolutePath }

            found.forEach { f ->
                val clean = f.nameWithoutExtension.replace(Regex("\\s*\\[[^\\]]{4,}]$"), "").ifBlank { f.nameWithoutExtension }
                val (title, author, url) = describe(f, clean)
                DatabaseUtil.insertInfo(
                    DownloadedVideoInfo(
                        id = 0, videoTitle = title, videoAuthor = author, videoUrl = url,
                        thumbnailUrl = "", videoPath = f.absolutePath,
                        extractor = RoverSiteName.of(null, url)
                    )
                )
            }
            if (found.isNotEmpty()) {
                MediaScannerConnection.scanFile(App.context, found.map { it.absolutePath }.toTypedArray(), null, null)
            }

            // Arreglar los que entraron como «Rover» en la versión anterior
            known.filter { it.extractor == "Rover" && File(it.videoPath).exists() }.forEach { info ->
                val (title, author, url) = describe(File(info.videoPath), info.videoTitle)
                DatabaseUtil.updateInfo(
                    info.copy(
                        videoTitle = title, videoAuthor = author, videoUrl = url,
                        extractor = RoverSiteName.of(null, url)
                    )
                )
            }
            found.size
        }
    }
}
