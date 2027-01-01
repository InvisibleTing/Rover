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
 * Si la página no lo da, se abre en un navegador oculto y, por último, se pregunta a tikwm.com.
 */
object RoverTikTok {
    private const val TAG = "RoverTikTok"
    private const val UA =
        "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36"
    private const val CACHE_MS = 10 * 60_000L

    private val idRegex = Regex("""/(?:video|photo|v)/(\d{15,22})""")

    private fun cacheDir() = File(App.context.cacheDir, "rover_tiktok").apply { mkdirs() }

    /** Por qué falló cada intento con un enlace; se añade al informe de error. */
    private val notes = java.util.concurrent.ConcurrentHashMap<String, String>()
    private val ids = java.util.concurrent.ConcurrentHashMap<String, String>()

    fun noteFor(url: String): String? = notes[url]

    /** De dónde salió el último intento de cada video, y qué fuentes ya fueron rechazadas. */
    private val used = java.util.concurrent.ConcurrentHashMap<String, String>()
    private val rejected = java.util.concurrent.ConcurrentHashMap<String, Set<String>>()

    /**
     * Olvida lo guardado de este enlace (las direcciones de TikTok vencen) para pedirlo de nuevo.
     * Si TikTok rechazó el archivo, el próximo intento usa otra fuente en vez de repetir la misma.
     */
    fun forget(url: String, blocked: Boolean) {
        val id = ids[url] ?: return
        File(cacheDir(), "$id.info.json").delete()
        val source = used.remove(id) ?: return
        if (blocked) rejected[id] = rejected[id].orEmpty() + source
    }

    /** Request de yt-dlp: con el info-json resuelto por Rover si se pudo, o con la URL tal cual. */
    fun request(url: String): YoutubeDLRequest {
        if (!RoverJs.isTikTok(url)) return YoutubeDLRequest(url)
        val reasons = mutableListOf<String>()
        fun attempt(name: String, block: () -> File?): File? = runCatching(block)
            .onFailure { reasons += "$name: ${it.message}"; Log.w(TAG, "$name $url", it) }.getOrNull()

        val id = runCatching { idOf(url) }.onFailure { reasons += "enlace: ${it.message}" }.getOrNull()
        val cached = id?.let { File(cacheDir(), "$it.info.json") }
            ?.takeIf { it.exists() && System.currentTimeMillis() - it.lastModified() < CACHE_MS }
        var info = cached
        fun from(source: String, block: () -> File?) {
            if (info != null || id == null || "fotos" in reasons) return
            if (source in rejected[id].orEmpty()) { reasons += "$source: rechazó el archivo"; return }
            info = attempt(source, block)?.also { used[id] = source }
        }
        from("web") { viaPage(id!!, url, reasons, plain = false) }
        // Misma página, pero con la dirección que no depende de cookies
        if (id != null && "web" in rejected[id].orEmpty()) from("web directo") { viaPage(id!!, url, reasons, plain = true) }
        from("navegador") { viaBrowser(id!!, url, reasons) }
        from("tikwm") { viaTikwm(url, reasons) }
        val ready = info
        if (ready == null) {
            id?.let { rejected.remove(it) } // ya se probó todo: la próxima vez, desde el principio
            notes[url] = reasons.joinToString(" | ").replace(Regex("[\\r\\n]"), " ").take(400)
            return YoutubeDLRequest(url)
        }
        notes.remove(url)
        return YoutubeDLRequest(emptyList<String>()).apply {
            addOption("--load-info-json", ready.absolutePath)
        }
    }

    /** Id del video. En enlaces cortos (vt./vm.) sigue la redirección sin cargar la página. */
    private fun idOf(url: String): String? {
        idRegex.find(url)?.let { return it.groupValues[1].also { id -> ids[url] = id } }
        ids[url]?.let { return it }
        var current = url
        repeat(6) {
            val c = (URL(current).openConnection() as HttpURLConnection).apply {
                instanceFollowRedirects = false
                connectTimeout = 10_000
                readTimeout = 15_000
                setRequestProperty("User-Agent", UA)
            }
            try {
                val code = c.responseCode
                val next = c.getHeaderField("Location")
                if (code !in 300..399 || next.isNullOrBlank()) {
                    val body = runCatching { c.inputStream.bufferedReader().readText() }.getOrDefault("")
                    return idRegex.find(body)?.groupValues?.get(1)?.also { ids[url] = it }
                        ?: error("no lleva a un video (HTTP $code)")
                }
                current = URL(URL(current), next).toString()
                idRegex.find(current)?.let { return it.groupValues[1].also { id -> ids[url] = id } }
            } finally {
                c.disconnect()
            }
        }
        return null
    }

    private class Page(val body: String, val cookies: Map<String, String>, val finalUrl: String)

    private fun get(start: String, cookies: MutableMap<String, String> = mutableMapOf(), post: String? = null): Page {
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
                if (post != null) {
                    requestMethod = "POST"
                    doOutput = true
                    setRequestProperty("Content-Type", "application/x-www-form-urlencoded; charset=UTF-8")
                    setRequestProperty("X-Requested-With", "XMLHttpRequest")
                    outputStream.use { it.write(post.toByteArray()) }
                }
            }
            try {
                c.headerFields.filterKeys { it?.equals("Set-Cookie", true) == true }.values.flatten().forEach { raw ->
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

    private fun viaPage(id: String, original: String, reasons: MutableList<String>, plain: Boolean): File? {
        val cookies = mutableMapOf<String, String>()
        val pageUrl = "https://www.tiktok.com/@_/video/$id"
        var page = get(pageUrl, cookies)
        var item = itemFrom(page.body)
        if (item == null && solveChallenge(page.body, cookies)) {
            page = get(pageUrl, cookies)
            item = itemFrom(page.body)
        }
        if (item == null) {
            reasons += "web: sin datos del video (${page.body.length} b" +
                (if (page.body.contains("id=\"cs\"")) ", verificación" else "") + ")"
            return null
        }
        val cookieHeader = page.cookies.entries.joinToString("; ") { "${it.key}=${it.value}" }
        return save(id, original, item, cookieHeader, UA, if (plain) "web directo" else "web", reasons, plain)
    }

    private fun viaBrowser(id: String, original: String, reasons: MutableList<String>): File? {
        val found = RoverWebTikTok.fetch(id)
            ?: run { reasons += "navegador: la página no mostró el video"; return null }
        return save(id, original, found.item, found.cookies, found.userAgent, "navegador", reasons)
    }

    /** Escribe el video como archivo de información para yt-dlp. */
    private fun save(
        id: String, original: String, item: JSONObject, cookieHeader: String, userAgent: String,
        source: String, reasons: MutableList<String>, plain: Boolean = false,
    ): File? {
        if (item.has("imagePost")) { reasons += "fotos"; return null }
        val video = item.optJSONObject("video") ?: run { reasons += "$source: sin video"; return null }
        val author = item.optJSONObject("author")
        val uniqueId = author?.optString("uniqueId").orEmpty()

        val headers = JSONObject()
            .put("User-Agent", userAgent)
            .put("Referer", "https://www.tiktok.com/")
            .apply { if (cookieHeader.isNotEmpty()) put("Cookie", cookieHeader) }

        val formats = JSONArray()
        val seen = mutableSetOf<String>()
        fun addFormat(fid: String, url: String?, w: Int, h: Int, codec: String?, tbr: Double?, note: String, silent: Boolean = false) {
            if (url.isNullOrBlank() || !seen.add(url)) return
            formats.put(JSONObject().apply {
                put("format_id", fid)
                put("url", url)
                put("ext", "mp4")
                put("protocol", "https")
                if (w > 0) put("width", w)
                if (h > 0) put("height", h)
                put("vcodec", if (codec?.contains("265") == true || codec?.contains("hev", true) == true) "h265" else "h264")
                put("acodec", if (silent) "none" else "aac")
                tbr?.let { put("tbr", it) }
                put("format_note", note)
                put("http_headers", headers)
            })
        }
        // En algunos videos ciertas calidades («dash») traen solo la imagen y el sonido va en otro archivo:
        // se declara así para que yt-dlp baje las dos partes y las una.
        val audios = video.optJSONArray("bitrateAudioInfo")
        for (i in 0 until (audios?.length() ?: 0)) {
            val a = audios?.optJSONObject(i) ?: continue
            val urls = a.optJSONObject("UrlList") ?: continue
            val url = listOf("MainUrl", "BackupUrl").map { urls.optString(it) }.firstOrNull { it.startsWith("http") } ?: continue
            val rate = a.optDouble("Bitrate").takeIf { !it.isNaN() && it > 0 }?.div(1000)
            formats.put(JSONObject().apply {
                put("format_id", "nw-audio-$i")
                put("url", url)
                put("ext", "m4a")
                put("protocol", "https")
                put("vcodec", "none")
                put("acodec", "aac")
                rate?.let { put("abr", it); put("tbr", it) }
                put("format_note", "sonido")
                put("http_headers", headers)
            })
        }
        val hasAudio = formats.length() > 0
        video.optJSONArray("bitrateInfo")?.let { arr ->
            for (i in 0 until arr.length()) {
                val b = arr.optJSONObject(i) ?: continue
                val addr = b.optJSONObject("PlayAddr") ?: continue
                val silent = b.optString("Format").equals("dash", true)
                if (silent && !hasAudio) continue // sin el sonido aparte saldría mudo
                val urls = addr.optJSONArray("UrlList") ?: continue
                val url = (0 until urls.length()).map { urls.optString(it) }
                    .firstOrNull { it.startsWith("http") && ("/aweme/v1/play" in it) == plain }
                addFormat(
                    "nw-${b.optString("GearName", i.toString())}", url,
                    addr.optInt("Width"), addr.optInt("Height"), b.optString("CodecType"),
                    b.optDouble("Bitrate").takeIf { !it.isNaN() && it > 0 }?.div(1000), "sin marca de agua",
                    silent
                )
            }
        }
        // playAddr suele repetir una de las anteriores; si no, también puede venir sin sonido
        if (!plain) addFormat("nw-play", video.optString("playAddr"), video.optInt("width"), video.optInt("height"), video.optString("codecType"), null, "sin marca de agua", video.optString("format").equals("dash", true))
        val hasVideo = (0 until formats.length()).any { formats.getJSONObject(it).optString("vcodec") != "none" }
        if (!hasVideo) { reasons += "$source: sin direcciones"; return null }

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
        return File(cacheDir(), "$id.info.json").apply { writeText(info.toString()) }
    }

    private val dataRegex = Regex("""<script[^>]+id="__UNIVERSAL_DATA_FOR_REHYDRATION__"[^>]*>(.*?)</script>""", RegexOption.DOT_MATCHES_ALL)

    /** itemStruct del video, venga como «webapp.video-detail» (escritorio) o «webapp.reflow.video.detail» (móvil). */
    private fun itemFrom(html: String): JSONObject? {
        val raw = dataRegex.find(html)?.groupValues?.get(1) ?: return null
        val scope = runCatching { JSONObject(raw).optJSONObject("__DEFAULT_SCOPE__") }.getOrNull() ?: return null
        val keys = scope.keys().asSequence().sortedByDescending { it == "webapp.video-detail" }
        for (k in keys) {
            val item = scope.optJSONObject(k)?.optJSONObject("itemInfo")?.optJSONObject("itemStruct")
            if (item != null && (item.has("video") || item.has("imagePost"))) return item
        }
        return null
    }

    private fun classOf(html: String, id: String): String? {
        val tag = Regex("""<[a-zA-Z]+[^>]*\bid="${Regex.escape(id)}"[^>]*>""").find(html)?.value ?: return null
        return Regex("""\bclass="([^"]*)"""").find(tag)?.groupValues?.get(1)
    }

    private fun b64(text: String): ByteArray {
        val clean = text.trim().replace('-', '+').replace('_', '/').trimEnd('=')
        return android.util.Base64.decode(clean + "=".repeat((4 - clean.length % 4) % 4), android.util.Base64.DEFAULT)
    }

    /** Verificación de TikTok (prueba de trabajo SHA-256), igual que hace yt-dlp. */
    private fun solveChallenge(html: String, cookies: MutableMap<String, String>): Boolean = runCatching {
        val cs = classOf(html, "cs") ?: return false
        val cookieName = classOf(html, "wci") ?: return false
        val data = JSONObject(String(b64(cs)))
        val v = data.getJSONObject("v")
        val target = b64(v.getString("c"))
        val base = java.security.MessageDigest.getInstance("SHA-256").apply { update(b64(v.getString("a"))) }
        for (i in 0..1_000_000) {
            val md = base.clone() as java.security.MessageDigest
            md.update(i.toString().toByteArray())
            if (md.digest().contentEquals(target)) {
                data.put("d", android.util.Base64.encodeToString(i.toString().toByteArray(), android.util.Base64.NO_WRAP))
                val json = data.toString().replace("\\/", "/")
                cookies[cookieName] = android.util.Base64.encodeToString(json.toByteArray(), android.util.Base64.NO_WRAP)
                val rci = classOf(html, "rci"); val rs = classOf(html, "rs")
                if (rci != null && rs != null) cookies[rci] = rs
                return true
            }
        }
        false
    }.getOrDefault(false)

    /**
     * Respaldo: tikwm.com, un servicio público que entrega el video de TikTok sin marca.
     * Solo se usa si la página de TikTok no dio el video; recibe el enlace, nada más.
     */
    private fun viaTikwm(original: String, reasons: MutableList<String>): File? {
        val q = java.net.URLEncoder.encode(original, "UTF-8")
        val body = runCatching { get("https://www.tikwm.com/api/", post = "url=$q&count=12&cursor=0&web=1&hd=1").body }
            .getOrElse { get("https://www.tikwm.com/api/?url=$q&hd=1").body }
        val root = JSONObject(body)
        if (root.optInt("code", -1) != 0) { reasons += "tikwm: ${root.optString("msg")}"; return null }
        val d = root.optJSONObject("data") ?: return null
        val id = d.optString("id").ifEmpty { return null }
        fun abs(u: String?) = when {
            u.isNullOrBlank() -> null
            u.startsWith("http") -> u
            else -> "https://www.tikwm.com" + (if (u.startsWith("/")) u else "/$u")
        }
        val headers = JSONObject().put("User-Agent", UA)
        val formats = JSONArray()
        abs(d.optString("hdplay"))?.let {
            formats.put(JSONObject().put("format_id", "nw-hd").put("url", it).put("ext", "mp4").put("protocol", "https")
                .put("vcodec", "h264").put("acodec", "aac").put("quality", 2).put("format_note", "HD sin marca de agua").put("http_headers", headers))
        }
        abs(d.optString("play"))?.let {
            formats.put(JSONObject().put("format_id", "nw-sd").put("url", it).put("ext", "mp4").put("protocol", "https")
                .put("vcodec", "h264").put("acodec", "aac").put("quality", 1).put("format_note", "sin marca de agua").put("http_headers", headers))
        }
        if (formats.length() == 0) { reasons += "fotos"; return null }
        val author = d.optJSONObject("author")
        val uniqueId = author?.optString("unique_id").orEmpty()
        val title = d.optString("title").trim()
        val info = JSONObject().apply {
            put("_type", "video")
            put("id", id)
            put("title", title.ifEmpty { "TikTok $id" }.take(180))
            put("description", title)
            put("uploader", author?.optString("nickname").orEmpty().ifEmpty { uniqueId })
            put("uploader_id", uniqueId)
            put("duration", d.optInt("duration"))
            abs(d.optString("origin_cover").ifEmpty { d.optString("cover") })?.let { put("thumbnail", it) }
            put("timestamp", d.optLong("create_time"))
            put("extractor", "TikTok")
            put("extractor_key", "TikTok")
            put("webpage_url", "https://www.tiktok.com/@${uniqueId.ifEmpty { "_" }}/video/$id")
            put("original_url", original)
            put("webpage_url_basename", id)
            put("http_headers", headers)
            put("formats", formats)
        }
        return File(cacheDir(), "$id.info.json").apply { writeText(info.toString()) }
    }
}
