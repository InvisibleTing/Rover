package com.junkfood.seal.util

import com.junkfood.seal.App
import com.yausername.youtubedl_android.YoutubeDLRequest
import java.io.File

/**
 * Rover · motor JavaScript para YouTube.
 * YouTube exige resolver un desafío en JavaScript (EJS). Rover incluye QuickJS-ng
 * (libqjs.so, compilado en GitHub Actions) y se lo indica a yt-dlp.
 */
object RoverJs {
    private val youtube = Regex(
        """^https?://([\w-]+\.)*(youtube\.com|youtu\.be|youtube-nocookie\.com)(/|$|\?)""",
        RegexOption.IGNORE_CASE
    )

    fun quickJs(): File? =
        File(App.context.applicationInfo.nativeLibraryDir, "libqjs.so").takeIf { it.exists() }

    fun isYouTube(url: String?): Boolean = !url.isNullOrBlank() && youtube.containsMatchIn(url.trim())

    /** Añade el motor JS solo para enlaces de YouTube (yt-dlp antiguos no conocen estas opciones). */
    fun YoutubeDLRequest.applyRoverJs(url: String?) {
        if (!isYouTube(url)) return
        quickJs()?.let { addOption("--js-runtimes", "quickjs:${it.absolutePath}") }
        addOption("--remote-components", "ejs:github")
    }
}
