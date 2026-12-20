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
    private val tiktok = Regex(
        """^https?://([\w-]+\.)*(tiktok\.com|tiktokv\.com)(/|$|\?)""",
        RegexOption.IGNORE_CASE
    )

    fun isTikTok(url: String?): Boolean = !url.isNullOrBlank() && tiktok.containsMatchIn(url.trim())

    /** Identificador de dispositivo fijo por instalación, con el formato que usa la app de TikTok. */
    private fun tiktokDeviceId(): String {
        val key = "rover_tiktok_device_id"
        val saved = PreferenceUtil.run { key.getString("") }
        if (saved.length == 19) return saved
        val id = "7" + (1..18).map { kotlin.random.Random.nextInt(10) }.joinToString("")
        PreferenceUtil.run { key.updateString(id) }
        return id
    }

    fun YoutubeDLRequest.applyRoverJs(url: String?) {
        // TikTok: sin «impersonation» en Android la web responde 403; la API de la app
        // (la misma que usa el teléfono) va primero y, si falla, yt-dlp vuelve a la web.
        if (isTikTok(url)) {
            addCommands(listOf("--extractor-args", "tiktok:device_id=${tiktokDeviceId()}"))
            return
        }
        if (!isYouTube(url)) return
        quickJs()?.let { addOption("--js-runtimes", "quickjs:${it.absolutePath}") }
        addOption("--remote-components", "ejs:github")
    }
}
