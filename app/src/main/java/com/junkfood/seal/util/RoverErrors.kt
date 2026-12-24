package com.junkfood.seal.util

import androidx.annotation.StringRes
import com.junkfood.seal.R

/** Rover · traduce el informe largo de yt-dlp a un motivo que se entiende. */
object RoverErrors {

    enum class Kind(
        @StringRes val title: Int,
        @StringRes val desc: Int,
        /** Si vale la pena que Rover pruebe otra vez sin que nadie toque nada. */
        val retryable: Boolean = false,
    ) {
        NETWORK(R.string.rover_err_network, R.string.rover_err_network_desc, true),
        BLOCKED(R.string.rover_err_blocked, R.string.rover_err_blocked_desc, true),
        LOGIN(R.string.rover_err_login, R.string.rover_err_login_desc),
        PHOTOS(R.string.rover_err_photos, R.string.rover_err_photos_desc),
        UNAVAILABLE(R.string.rover_err_gone, R.string.rover_err_gone_desc),
        GEO(R.string.rover_err_geo, R.string.rover_err_geo_desc),
        DRM(R.string.rover_err_drm, R.string.rover_err_drm_desc),
        UNSUPPORTED(R.string.rover_err_unsupported, R.string.rover_err_unsupported_desc),
        STORAGE(R.string.rover_err_storage, R.string.rover_err_storage_desc),
        PERMISSION(R.string.rover_err_permission, R.string.rover_err_permission_desc),
        FORMAT(R.string.rover_err_format, R.string.rover_err_format_desc),
        PROCESS(R.string.rover_err_process, R.string.rover_err_process_desc),
        OUTDATED(R.string.rover_err_outdated, R.string.rover_err_outdated_desc),
        UNKNOWN(R.string.rover_err_unknown, R.string.rover_err_unknown_desc),
    }

    /** Marca que Rover pone delante de sus propias notas en el informe. */
    const val NOTE = "Rover:"

    /**
     * Lo importante del informe: las líneas de error y las notas de Rover.
     * El resto (la lista de opciones, avisos…) contiene palabras como «cookies» que confunden.
     */
    fun core(report: String?): String {
        val lines = report.orEmpty().lines().map { it.trim() }.filter { it.isNotEmpty() }
        val key = lines.filter { it.startsWith("ERROR", ignoreCase = true) || it.startsWith(NOTE) }
        if (key.isNotEmpty()) return key.joinToString("\n")
        return lines.filterNot { it.startsWith("[debug]") || it.startsWith("WARNING") || it.startsWith("File \"") }
            .takeLast(3).joinToString("\n")
    }

    private fun String.has(vararg words: String) = words.any { it in this }

    fun classify(report: String?, url: String?): Kind {
        // yt-dlp añade consejos genéricos al final de algunos errores
        val t = core(report).lowercase()
            .substringBefore("; please report this issue").substringBefore(". if you encounter errors")
        return when {
            t.has("no space left", "enospc", "disk quota") -> Kind.STORAGE
            t.has("permission denied", "operation not permitted", "read-only file system") -> Kind.PERMISSION
            t.has("rover: fotos") -> Kind.PHOTOS
            t.has("unsupported url", "is not a valid url") -> Kind.UNSUPPORTED
            t.has("drm") -> Kind.DRM
            t.has("in your country", "in your region", "from your location", "geo restrict", "geo-restrict", "geo restriction") -> Kind.GEO
            t.has("not a bot", "sign in to confirm", "sign in if", "private video", "login required", "requires login", "login page") -> Kind.LOGIN
            t.has("ip address is blocked", "status code 10231", "status code 10204", "too many requests", "rate-limit", "rate limit", "captcha") ||
                Regex("""\b(403|412|429)\b""").containsMatchIn(t) -> Kind.BLOCKED
            t.has(
                "timed out", "timeout", "name resolution", "name or service not known", "no address associated",
                "unable to resolve host", "network is unreachable", "no route to host", "connection reset",
                "connection refused", "connection aborted", "remote end closed", "incompleteread",
                "bytes missing", "bytes read", "eof occurred", "no respondió", "did not respond",
            ) || Regex("""http error 5\d\d""").containsMatchIn(t) -> Kind.NETWORK
            RoverSites.looksLikeLoginError(report, url) -> Kind.LOGIN
            t.has("requested format is not available", "no video formats", "no video could be found") -> Kind.FORMAT
            t.has(
                "removed", "deleted", "unavailable", "not available", "does not exist", "no longer exists",
                "http error 404", "http error 410", "this video is private", "has been terminated",
            ) -> Kind.UNAVAILABLE
            t.has("postprocessing", "ffmpeg", "conversion failed") -> Kind.PROCESS
            t.has("unable to extract", "failed to parse json", "failed to extract") -> Kind.OUTDATED
            else -> Kind.UNKNOWN
        }
    }

    /** Lo que se copia con «Copiar informe». */
    fun fullReport(url: String, report: String): String =
        com.junkfood.seal.App.getVersionReport() + "\nURL: $url\n$report"
}
