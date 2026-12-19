package com.junkfood.seal.util

import java.net.HttpURLConnection
import java.net.URL

/**
 * Rover · arregla enlaces que yt-dlp todavía no reconoce.
 * Bilibili ahora redirige a direcciones con idioma (www.bilibili.com/es/video/BV…),
 * y yt-dlp cae al lector genérico. Aquí se resuelve el enlace corto y se quita el idioma.
 */
object RoverUrlFix {

    private val shortHosts = Regex("""^https?://(?:www\.)?(b23\.tv|bili2233\.cn)/""", RegexOption.IGNORE_CASE)
    private val biliLang = Regex(
        """^(https?://)(?:www\.|m\.)?bilibili\.com/[a-z]{2}(?:-[a-z]{2,4})?/(video|bangumi|festival|list|medialist|audio|cheese)/""",
        RegexOption.IGNORE_CASE
    )
    private val biliMobile = Regex("""^(https?://)m\.bilibili\.com/""", RegexOption.IGNORE_CASE)
    private val biliVideo = Regex("""^(https?://www\.bilibili\.com/video/[A-Za-z0-9]+)/?(\?.*)?$""")

    /** Sigue redirecciones de un enlace corto sin descargar la página. */
    private fun resolveShort(url: String): String {
        var current = url
        repeat(5) {
            val conn = (URL(current).openConnection() as HttpURLConnection).apply {
                instanceFollowRedirects = false
                requestMethod = "GET"
                connectTimeout = 8000
                readTimeout = 8000
                setRequestProperty(
                    "User-Agent",
                    "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0 Mobile Safari/537.36"
                )
            }
            try {
                val code = conn.responseCode
                val location = conn.getHeaderField("Location")
                if (code in 300..399 && !location.isNullOrBlank()) {
                    current = URL(URL(current), location).toString()
                } else return current
            } finally {
                conn.disconnect()
            }
        }
        return current
    }

    fun normalize(url: String): String {
        val trimmed = url.trim()
        return runCatching {
            var u = trimmed
            if (shortHosts.containsMatchIn(u)) u = resolveShort(u)
            u = biliLang.replace(u) { m -> "${m.groupValues[1]}www.bilibili.com/${m.groupValues[2]}/" }
            u = biliMobile.replace(u) { m -> "${m.groupValues[1]}www.bilibili.com/" }
            // Quitar parámetros de rastreo de videos de Bilibili, conservando la parte (?p=N)
            biliVideo.find(u)?.let { m ->
                val page = Regex("""[?&]p=(\d+)""").find(m.groupValues[2])?.groupValues?.get(1)
                u = m.groupValues[1] + "/" + (if (page != null && page != "1") "?p=$page" else "")
            }
            u
        }.getOrDefault(trimmed)
    }
}
