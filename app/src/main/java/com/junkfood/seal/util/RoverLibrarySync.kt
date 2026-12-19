package com.junkfood.seal.util

import android.media.MediaScannerConnection
import com.junkfood.seal.App
import com.junkfood.seal.database.objects.DownloadedVideoInfo
import com.junkfood.seal.util.PreferenceUtil.getString
import com.junkfood.seal.util.PreferenceUtil.updateString
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

/**
 * Rover · agrega a la Biblioteca los archivos descargados que no quedaron registrados.
 * Solo mira archivos más nuevos que la última revisión, así lo que borraste de la lista no vuelve.
 */
object RoverLibrarySync {
    private const val LAST_SYNC = "rover_library_last_sync"
    private val MEDIA = setOf("mp4", "mkv", "webm", "mov", "m4v", "3gp", "flv", "avi", "mp3", "m4a", "opus", "ogg", "aac", "flac", "wav")

    suspend fun sync(): Int = withContext(Dispatchers.IO) {
        val knownPaths = DatabaseUtil.knownPaths()
        val since = LAST_SYNC.getString("0").toLongOrNull() ?: 0L
        val started = System.currentTimeMillis()
        val dirs = listOf(App.videoDownloadDir, App.audioDownloadDir)
            .map { File(it) }.filter { it.isDirectory }.distinctBy { it.absolutePath }
        val vault = RoverPrefs.vaultDir().absolutePath
        val found = dirs.flatMap { dir ->
            dir.walkTopDown().maxDepth(3)
                .filter {
                    it.isFile && it.extension.lowercase() in MEDIA &&
                        !it.name.contains(".part") && !it.name.matches(Regex(".*\\.f\\d+\\..*")) &&
                        it.length() > 0 && it.lastModified() > since &&
                        !it.absolutePath.startsWith(vault) &&
                        it.absolutePath !in knownPaths
                }.toList()
        }.distinctBy { it.absolutePath }
        found.forEach { f ->
            val title = f.nameWithoutExtension.replace(Regex("\\s*\\[[^\\]]{4,}]$"), "").ifBlank { f.nameWithoutExtension }
            DatabaseUtil.insertInfo(
                DownloadedVideoInfo(
                    id = 0, videoTitle = title, videoAuthor = "null", videoUrl = "",
                    thumbnailUrl = "", videoPath = f.absolutePath, extractor = "Rover"
                )
            )
        }
        if (found.isNotEmpty()) {
            MediaScannerConnection.scanFile(App.context, found.map { it.absolutePath }.toTypedArray(), null, null)
        }
        LAST_SYNC.updateString(started.toString())
        found.size
    }
}
