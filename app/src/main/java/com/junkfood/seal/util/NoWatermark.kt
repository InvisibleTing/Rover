package com.junkfood.seal.util

/**
 * Rover: descargas sin marca de agua.
 *
 * En TikTok, Douyin y Kuaishou/Kwai, yt-dlp ofrece dos tipos de archivo: el original
 * (sin marca) y el de "descarga" de la app, que trae la marca de agua grabada y se
 * identifica con "watermarked" en `format_note`. Rover siempre excluye esos formatos.
 *
 * Bilibili, YouTube, Facebook, X/Twitter, etc. sirven el flujo original sin marca
 * grabada (la marca que se ve en esos sitios es una capa del reproductor), así que
 * no necesitan filtro.
 */
object NoWatermark {

    private val watermarkSites = Regex(
        """^https?://([\w-]+\.)*(tiktok|tiktokv|douyin|iesdouyin|kuaishou|kwai|kwai-video)\.(com|net|app)(/|$|\?)""",
        RegexOption.IGNORE_CASE
    )

    /** Selector de yt-dlp: primero imagen y sonido por separado (si el sitio los da así); si no, el mejor archivo sin marca de agua; si no existe, el mejor disponible. */
    const val FORMAT_SELECTOR =
        "bv*[format_note!*=?watermark]+ba/b[format_note!*=?watermark]/b"

    fun isWatermarkSite(url: String?): Boolean =
        !url.isNullOrBlank() && watermarkSites.containsMatchIn(url.trim())

}

private fun Format.hasWatermark(): Boolean =
    formatNote?.contains("watermark", ignoreCase = true) == true ||
        format?.contains("watermark", ignoreCase = true) == true

/** Quita de la lista los formatos con marca de agua (si todos la tienen, deja la lista igual). */
fun List<Format>?.withoutWatermark(): List<Format> {
    val all = this.orEmpty()
    return all.filterNot { it.hasWatermark() }.ifEmpty { all }
}
