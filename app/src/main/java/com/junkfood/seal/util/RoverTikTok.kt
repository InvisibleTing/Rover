package com.junkfood.seal.util

import android.util.Log
import com.junkfood.seal.App
import com.yausername.youtubedl_android.YoutubeDLRequest
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.util.zip.GZIPInputStream

/**
 * Rover · TikTok sin «impersonation».
 * yt-dlp en Android pide la página con el TLS de Python y TikTok responde 403.
 * Aquí la pide Android (su propio TLS, como Chrome), saca la dirección del video sin marca
 * y se la entrega a yt-dlp como un archivo de información (--load-info-json).
 * Si algo falla, se sigue con yt-dlp normal.
 */
object RoverTikTok {
    private const val TAG = "RoverTikTok"
    private const val UA =
        "Mozilla/5.0 (Linux; Android 14; Pixel 8) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Mobile Safari/537.36"
    private const val CACHE_MS = 10 * 60_000L

    private val idRegex = Regex("""/(?:video|photo|v)/(\d{15,22})""")

    private fun cacheDir() = File(App.context.cacheDir, "rover_tiktok").apply { mkdirs() }

    /** Request de yt-dlp: con el info-json resuelto por Rover si se pudo, o con la URL tal cual. */
    fun request(url: String): YoutubeDLRequest {
        if (!RoverJs.isTikTok(url)) return YoutubeDLRequest(url)
        val info = runCatching { resolve(url) }
            .onFailure { Log.w(TAG, "No se pudo resolver $url", it) }.getOrNull()
            ?: return YoutubeDLRequest(url)
        return YoutubeDLRequest(emptyList<String>()).apply {
            addOption("--load-info-json", info.absolutePath)
        }
    }

    private class Page(val body: String, val cookies: Map<String, String>, val finalUrl: String)

    private fun get(start: String, cookies: MutableMap<String, String> = mutableMapOf()): Page {
        var current = start
        repeat(6) {
            val c = (URL(current).openConnection() as HttpURLConnection).apply {
                instanceFollowRedirects = false
                connectTimeout = 10_000
                readTimeout = 15_000
                setRequestProperty("User-Agent", UA)
                setRequestProperty("Accept", "text/html,application/xhtml+xml,application/xml;q=0.9,*/*;q=0.8")
                setRequestProperty("Accept-Language", "es-419,es;q=0.9,en;q=0.8")
                setRequestProperty("Accept-Encoding", "gzip")
                if (cookies.isNotEmpty()) setRequestProperty("Cookie", cookies.entries.joinToString("; ") { "${it.key}=${it.value}" })
            }
            try {
                c.headerFields["Set-Cookie"]?.forEach { raw ->
                    val pair = raw.substringBefore(';')
                    val k = pair.substringBefore('=').trim()
                    if (k.isNotEmpty()) cookies[k] = pair.substringAfter('=', "").trim()
                }
                val code = c.responseCode
                if (code in 300..399) {
                    val loc = c.getHeaderField("Location") ?: error("Redirección sin destino")
                    current = URL(URL(current), loc).toString()
                    return@repeat
                }
                if (code != 200) error("HTTP $code")
                val stream = if (c.contentEncoding.equals("gzip", true)) GZIPInputStream(c.inputStream) else c.inputStream
                return Page(stream.bufferedReader().readText(), cookies, current)
            } finally {
                c.disconnect()
            }
        }
        error("Demasiadas redirecciones")
    }

    private fun resolve(original: String): File? {
        var id = idRegex.find(original)?.groupValues?.get(1)
        val cookies = mutableMapOf<String, String>()
        if (id == null) {
            // Enlace corto (vt./vm.tiktok.com): seguir la redirección hasta el video
            val p = get(original, cookies)
            id = idRegex.find(p.finalUrl)?.groupValues?.get(1)
                ?: idRegex.find(p.body)?.groupValues?.get(1) ?: return null
        }
        val cached = File(cacheDir(), "$id.info.json")
        if (cached.exists() && System.currentTimeMillis() - cached.lastModified() < CACHE_MS) return cached

        val page = get("https://www.tiktok.com/@_/video/$id", cookies)
        val raw = Regex("""<script[^>]+id="__UNIVERSAL_DATA_FOR_REHYDRATION__"[^>]*>(.*?)</script>""", RegexOption.DOT_MATCHES_ALL)
            .find(page.body)?.groupValues?.get(1) ?: return null
        val item = JSONObject(raw).optJSONObject("__DEFAULT_SCOPE__")
            ?.optJSONObject("webapp.video-detail")?.optJSONObject("itemInfo")
            ?.optJSONObject("itemStruct") ?: return null
        val video = item.optJSONObject("video") ?: return null
        val author = item.optJSONObject("author")
        val uniqueId = author?.optString("uniqueId").orEmpty()

        val cookieHeader = page.cookies.entries.joinToString("; ") { "${it.key}=${it.value}" }
        val headers = JSONObject()
            .put("User-Agent", UA)
            .put("Referer", "https://www.tiktok.com/")
            .apply { if (cookieHeader.isNotEmpty()) put("Cookie", cookieHeader) }

        val formats = JSONArray()
        val seen = mutableSetOf<String>()
        fun addFormat(fid: String, url: String?, w: Int, h: Int, codec: String?, tbr: Double?, note: String) {
            if (url.isNullOrBlank() || !seen.add(url)) return
            formats.put(JSONObject().apply {
                put("format_id", fid)
                put("url", url)
                put("ext", "mp4")
                put("protocol", "https")
                if (w > 0) put("width", w)
                if (h > 0) put("height", h)
                put("vcodec", if (codec?.contains("265") == true || codec?.contains("hev", true) == true) "h265" else "h264")
                put("acodec", "aac")
                tbr?.let { put("tbr", it) }
                put("format_note", note)
                put("http_headers", headers)
            })
        }
        video.optJSONArray("bitrateInfo")?.let { arr ->
            for (i in 0 until arr.length()) {
                val b = arr.optJSONObject(i) ?: continue
                val addr = b.optJSONObject("PlayAddr") ?: continue
                val urls = addr.optJSONArray("UrlList") ?: continue
                val url = (0 until urls.length()).map { urls.optString(it) }.firstOrNull { it.startsWith("http") }
                addFormat(
                    "nw-${b.optString("GearName", i.toString())}", url,
                    addr.optInt("Width"), addr.optInt("Height"), b.optString("CodecType"),
                    b.optDouble("Bitrate").takeIf { !it.isNaN() && it > 0 }?.div(1000), "sin marca de agua"
                )
            }
        }
        addFormat("nw-play", video.optString("playAddr"), video.optInt("width"), video.optInt("height"), video.optString("codecType"), null, "sin marca de agua")
        if (formats.length() == 0) return null

        val desc = item.optString("desc").trim()
        val info = JSONObject().apply {
            put("_type", "video")
            put("id", id)
            put("title", desc.ifEmpty { "TikTok $id" }.take(180))
            put("description", desc)
            put("uploader", author?.optString("nickname").orEmpty().ifEmpty { uniqueId })
            put("uploader_id", uniqueId)
            put("channel", author?.optString("nickname").orEmpty())
            put("duration", video.optInt("duration"))
            put("thumbnail", video.optString("originCover").ifEmpty { video.optString("cover") })
            put("timestamp", item.optLong("createTime"))
            put("extractor", "TikTok")
            put("extractor_key", "TikTok")
            put("webpage_url", "https://www.tiktok.com/@${uniqueId.ifEmpty { "_" }}/video/$id")
            put("original_url", original)
            put("webpage_url_basename", id)
            put("http_headers", headers)
            put("formats", formats)
        }
        cached.writeText(info.toString())
        return cached
    }
}
