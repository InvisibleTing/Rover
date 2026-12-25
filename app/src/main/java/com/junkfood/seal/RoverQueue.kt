package com.junkfood.seal

import android.util.Log
import com.junkfood.seal.App.Companion.applicationScope
import com.junkfood.seal.App.Companion.context
import com.junkfood.seal.util.DownloadUtil
import com.junkfood.seal.util.FileUtil
import com.junkfood.seal.util.NotificationUtil
import com.junkfood.seal.util.PreferenceUtil
import com.junkfood.seal.util.PreferenceUtil.getBoolean
import com.junkfood.seal.util.PreferenceUtil.getInt
import com.junkfood.seal.util.PreferenceUtil.updateBoolean
import com.junkfood.seal.util.PreferenceUtil.updateInt
import com.junkfood.seal.util.RoverErrors
import com.junkfood.seal.util.RoverPrefs
import com.junkfood.seal.util.RoverTikTok
import com.junkfood.seal.util.ToastUtil
import com.junkfood.seal.util.VideoClip
import com.junkfood.seal.util.VideoInfo
import com.junkfood.seal.util.toHttpsUrl
import com.yausername.youtubedl_android.YoutubeDL
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.concurrent.atomic.AtomicLong

/**
 * Rover · cola de descargas.
 * Todas las descargas pasan por aquí: varias a la vez, pausar, reanudar, ordenar y reintentar solas.
 * La cola se guarda en disco, así que sobrevive si Android cierra la app.
 */
object RoverQueue {

    enum class Status { QUEUED, FETCHING, DOWNLOADING, PAUSED, WAITING, FAILED, DONE, SKIPPED }

    data class Item(
        val id: Long,
        val url: String,
        val prefs: DownloadUtil.DownloadPreferences,
        val title: String = "",
        val author: String = "",
        val thumbnail: String = "",
        val status: Status = Status.QUEUED,
        /** 0..100, o negativo si todavía no se sabe. */
        val progress: Float = -1f,
        val line: String = "",
        /** Cambia en cada arranque: así un intento viejo no puede tocar al nuevo. */
        val run: Int = 0,
        val attempt: Int = 0,
        val retryAt: Long = 0L,
        val report: String = "",
        val path: String? = null,
        val info: VideoInfo? = null,
        val playlistUrl: String = "",
        val playlistItem: Int = 0,
        /** Se agregó con datos móviles y el usuario lo permitió. */
        val allowMetered: Boolean = false,
    ) {
        val isActive get() = status == Status.FETCHING || status == Status.DOWNLOADING
        val isPending get() = isActive || status == Status.QUEUED || status == Status.WAITING
        val isFinished get() = status == Status.DONE || status == Status.SKIPPED
        val error: RoverErrors.Kind get() = RoverErrors.classify(report, url)
        fun fetchProcess(run: Int = this.run) = "q$id-$run-f"
        fun downloadProcess(run: Int = this.run) = "q$id-$run-d"
        val notificationId get() = "rover-$id".hashCode()
    }

    private const val TAG = "RoverQueue"
    private const val PARALLEL = "rover_queue_parallel"
    private const val AUTO_RETRY = "rover_queue_auto_retry"
    private const val MAX_FINISHED = 40
    private val RETRY_DELAYS = longArrayOf(10_000, 45_000, 120_000)
    val maxAttempts get() = RETRY_DELAYS.size

    private val lock = Any()
    private val ids = AtomicLong(System.currentTimeMillis())
    private val state = MutableStateFlow<List<Item>>(emptyList())
    val items = state.asStateFlow()

    private val parallelState = MutableStateFlow(PARALLEL.getInt(2).coerceIn(1, 4))
    val parallel = parallelState.asStateFlow()
    private val autoRetryState = MutableStateFlow(AUTO_RETRY.getBoolean(true))
    val autoRetry = autoRetryState.asStateFlow()

    /** true mientras haya algo bajando, en cola o esperando reintento (mantiene vivo el servicio). */
    val busy = items.map { list -> list.any { it.isPending } }.distinctUntilChanged()
    val isBusy get() = state.value.any { it.isPending }

    init {
        restore()
        // Mientras se actualiza yt-dlp no se puede bajar nada: seguir en cuanto termine
        applicationScope.launch(Dispatchers.Default) {
            Downloader.downloaderState.collect { pump() }
        }
    }

    fun setParallel(value: Int) {
        PARALLEL.updateInt(value.coerceIn(1, 4))
        parallelState.value = value.coerceIn(1, 4)
        pump()
    }

    fun setAutoRetry(value: Boolean) {
        AUTO_RETRY.updateBoolean(value)
        autoRetryState.value = value
    }

    // ───────────── Acciones ─────────────

    /** Agrega un video. Devuelve false si ya estaba en la cola. */
    fun add(
        url: String,
        prefs: DownloadUtil.DownloadPreferences = DownloadUtil.DownloadPreferences(),
        info: VideoInfo? = null,
        title: String = "",
        playlistUrl: String = "",
        playlistItem: Int = 0,
        quiet: Boolean = false,
    ): Boolean {
        val clean = url.trim()
        if (clean.isEmpty()) return false
        val item = Item(
            id = ids.incrementAndGet(), url = clean, prefs = prefs,
            title = title.ifEmpty { info?.title.orEmpty() },
            author = info?.let { authorOf(it) }.orEmpty(),
            thumbnail = info?.thumbnail.toHttpsUrl(),
            info = info, playlistUrl = playlistUrl, playlistItem = playlistItem,
            allowMetered = !PreferenceUtil.isNetworkAvailableForDownload(),
        )
        var paused: Item? = null
        val added = synchronized(lock) {
            fun same(o: Item) = o.url == clean && o.playlistItem == playlistItem &&
                o.prefs.extractAudio == prefs.extractAudio && o.prefs.formatIdString == prefs.formatIdString &&
                o.prefs.videoClips == prefs.videoClips
            val twin = state.value.firstOrNull { same(it) && (it.isPending || it.status == Status.PAUSED) }
            if (twin != null) {
                if (twin.status == Status.PAUSED) paused = twin
                false
            } else {
                // Un intento anterior que falló o se omitió se reemplaza por el nuevo
                state.update { list ->
                    list.filterNot { same(it) && (it.status == Status.FAILED || it.status == Status.SKIPPED) } + item
                }
                true
            }
        }
        paused?.let { resume(it.id) }
        if (!quiet) ToastUtil.makeToastSuspend(
            context.getString(if (added) R.string.rover_queue_added else R.string.rover_queue_duplicate)
        )
        if (added) {
            save()
            pump()
        }
        return added
    }

    /** Agrega varios enlaces de una vez. */
    fun addAll(urls: List<String>) {
        val prefs = DownloadUtil.DownloadPreferences()
        val count = urls.distinct().count { add(it, prefs = prefs, quiet = true) }
        ToastUtil.makeToastSuspend(context.getString(R.string.rover_queue_added_many, count))
    }

    fun pause(id: Long) {
        val item = find(id) ?: return
        if (!item.isPending) return
        change(id) { it.copy(status = Status.PAUSED, line = "", retryAt = 0) }
        kill(item)
        NotificationUtil.cancelNotification(item.notificationId)
        pump()
    }

    fun resume(id: Long) = requeue(id) { it.status == Status.PAUSED }

    /** Reintento a mano: vuelve a empezar la cuenta de intentos. */
    fun retry(id: Long) = requeue(id) { it.status == Status.FAILED || it.status == Status.WAITING }

    /** «Descargar de nuevo» algo que se omitió porque ya estaba. */
    fun downloadAgain(id: Long) {
        change(id) { it.copy(prefs = it.prefs.copy(ignoreArchive = true)) }
        requeue(id) { it.status == Status.SKIPPED }
    }

    private fun requeue(id: Long, condition: (Item) -> Boolean) {
        change(id) {
            if (!condition(it)) it
            else it.copy(
                status = Status.QUEUED, attempt = 0, retryAt = 0, report = "", line = "",
                allowMetered = !PreferenceUtil.isNetworkAvailableForDownload()
            )
        }
        NotificationUtil.cancelNotification("rover-$id".hashCode())
        pump()
    }

    fun remove(id: Long) {
        val item = find(id) ?: return
        synchronized(lock) { state.update { list -> list.filterNot { it.id == id } } }
        kill(item)
        NotificationUtil.cancelNotification(item.notificationId)
        if (!item.isFinished) applicationScope.launch(Dispatchers.IO) {
            delay(1500) // que yt-dlp termine de soltar los archivos
            deletePartials(item)
        }
        save()
        pump()
    }

    fun pauseAll() = state.value.filter { it.isPending }.sortedBy { it.isActive }.forEach { pause(it.id) }
    fun resumeAll() = state.value.filter { it.status == Status.PAUSED }.forEach { resume(it.id) }
    fun retryAll() = state.value.filter { it.status == Status.FAILED }.forEach { retry(it.id) }

    fun clearFinished() {
        synchronized(lock) { state.update { list -> list.filterNot { it.isFinished } } }
        save()
    }

    /** Sube (-1) o baja (+1) un video dentro de los que esperan turno. */
    fun move(id: Long, step: Int) {
        synchronized(lock) {
            val list = state.value.toMutableList()
            val waiting = list.indices.filter { list[it].status == Status.QUEUED }
            val at = waiting.indexOfFirst { list[it].id == id }
            val to = at + step
            if (at < 0 || to !in waiting.indices) return
            val a = waiting[at]
            val b = waiting[to]
            list[a] = list[b].also { list[b] = list[a] }
            state.value = list
        }
        save()
    }

    // ───────────── Motor ─────────────

    private fun find(id: Long) = state.value.firstOrNull { it.id == id }

    private fun change(id: Long, persist: Boolean = true, block: (Item) -> Item) {
        synchronized(lock) { state.update { list -> list.map { if (it.id == id) block(it) else it } } }
        if (persist) save()
    }

    private fun kill(item: Item) {
        for (process in listOf(item.fetchProcess(), item.downloadProcess()))
            runCatching { YoutubeDL.getInstance().destroyProcessById(process) }
    }

    /** Arranca lo que quepa según cuántas descargas a la vez permite el usuario. */
    private fun pump() {
        if (Downloader.downloaderState.value is Downloader.State.Updating) return
        val started = mutableListOf<Item>()
        synchronized(lock) {
            var free = parallelState.value - state.value.count { it.isActive }
            if (free <= 0) return
            state.value = state.value.map {
                if (free > 0 && it.status == Status.QUEUED) {
                    free--
                    it.copy(
                        status = if (it.info == null) Status.FETCHING else Status.DOWNLOADING,
                        run = it.run + 1, progress = -1f, line = ""
                    ).also(started::add)
                } else it
            }
        }
        started.forEach { item ->
            applicationScope.launch(Dispatchers.IO) {
                runCatching { work(item) }.onFailure {
                    Log.w(TAG, "work", it)
                    if (isCurrent(item)) fail(item, it)
                }
                pump()
            }
        }
    }

    private fun isCurrent(item: Item) = find(item.id)?.let { it.run == item.run && it.isActive } == true

    private fun work(item: Item) {
        val info = item.info ?: DownloadUtil.fetchVideoInfoFromUrl(
            url = item.playlistUrl.ifEmpty { item.url },
            playlistItem = item.playlistItem,
            preferences = item.prefs,
            processId = item.fetchProcess(),
        ).getOrElse {
            if (isCurrent(item)) fail(item, it)
            return
        }.let { if (item.prefs.newTitle.isNotEmpty()) it.copy(title = item.prefs.newTitle) else it }
        if (!isCurrent(item)) return

        if (item.prefs.skipDownloaded && !item.prefs.ignoreArchive &&
            RoverPrefs.isInArchive(info.extractorKey, info.id)
        ) {
            change(item.id) {
                it.copy(
                    status = Status.SKIPPED, info = info, title = info.title,
                    author = authorOf(info), thumbnail = info.thumbnail.toHttpsUrl()
                )
            }
            return
        }
        change(item.id) {
            if (it.run != item.run || !it.isActive) it
            else it.copy(
                status = Status.DOWNLOADING, info = info, title = info.title,
                author = authorOf(info), thumbnail = info.thumbnail.toHttpsUrl()
            )
        }
        NotificationUtil.notifyQueueProgress(item.id, item.notificationId, info.title, -1, null)

        val process = item.downloadProcess()
        var lastShown = 0L
        var lastNotified = 0L
        val result = DownloadUtil.downloadVideo(
            videoInfo = info,
            playlistUrl = item.playlistUrl,
            playlistItem = item.playlistItem,
            taskId = process,
            downloadPreferences = item.prefs,
        ) { progress, _, line ->
            if (!isCurrent(item)) {
                // Se pausó justo cuando yt-dlp arrancaba
                runCatching { YoutubeDL.getInstance().destroyProcessById(process) }
                return@downloadVideo
            }
            val now = System.currentTimeMillis()
            // yt-dlp escribe muchas líneas por segundo; la pantalla y Android no necesitan tantas
            if (now - lastShown > 250) {
                lastShown = now
                change(item.id, persist = false) { it.copy(progress = progress, line = line.trim().take(200)) }
            }
            if (now - lastNotified > 900) {
                lastNotified = now
                NotificationUtil.notifyQueueProgress(
                    item.id, item.notificationId, info.title, progress.toInt(), shortLine(line)
                )
            }
        }
        if (!isCurrent(item)) {
            NotificationUtil.cancelNotification(item.notificationId)
            return
        }
        result.onSuccess { paths ->
            change(item.id) {
                it.copy(status = Status.DONE, progress = 100f, line = "", report = "", path = paths.firstOrNull())
            }
            trimFinished()
            NotificationUtil.notifyQueueDone(item.notificationId, info.title, paths.firstOrNull())
        }.onFailure { fail(item, it) }
    }

    private fun fail(item: Item, error: Throwable) {
        if (error is YoutubeDL.CanceledException) {
            change(item.id) { if (it.run == item.run) it.copy(status = Status.PAUSED, line = "") else it }
            NotificationUtil.cancelNotification(item.notificationId)
            return
        }
        Log.w(TAG, "falló ${item.url}", error)
        val source = item.playlistUrl.ifEmpty { item.url }
        val report = listOfNotNull(
            error.message ?: error.toString(),
            RoverTikTok.noteFor(source)?.let { "${RoverErrors.NOTE} $it" }
        ).joinToString("\n").takeLast(60_000)
        val kind = RoverErrors.classify(report, item.url)
        RoverTikTok.forget(source, blocked = kind == RoverErrors.Kind.BLOCKED)
        val attempt = (find(item.id) ?: return).attempt
        if (autoRetryState.value && kind.retryable && attempt < maxAttempts) {
            val wait = RETRY_DELAYS[attempt]
            change(item.id) {
                it.copy(
                    status = Status.WAITING, attempt = attempt + 1, report = report, line = "",
                    retryAt = System.currentTimeMillis() + wait
                )
            }
            NotificationUtil.cancelNotification(item.notificationId)
            scheduleRetry(item.id, item.run, wait)
        } else {
            change(item.id) { it.copy(status = Status.FAILED, report = report, line = "") }
            NotificationUtil.notifyQueueFailed(
                item.id, item.notificationId, find(item.id)?.title.orEmpty().ifEmpty { item.url },
                context.getString(kind.title), RoverErrors.fullReport(item.url, report)
            )
        }
    }

    private fun scheduleRetry(id: Long, run: Int, wait: Long) = applicationScope.launch(Dispatchers.IO) {
        delay(wait)
        while (true) {
            val item = find(id)
            if (item == null || item.run != run || item.status != Status.WAITING) return@launch
            // Sin internet, o solo con datos móviles que no se permitieron: seguir esperando
            if (isOnline() && (item.allowMetered || PreferenceUtil.isNetworkAvailableForDownload())) break
            delay(5_000)
        }
        change(id) { if (it.run == run && it.status == Status.WAITING) it.copy(status = Status.QUEUED, retryAt = 0) else it }
        pump()
    }

    @Suppress("DEPRECATION")
    private fun isOnline(): Boolean =
        runCatching { App.connectivityManager.activeNetworkInfo?.isConnected == true }.getOrDefault(true)

    private fun authorOf(info: VideoInfo) = info.uploader ?: info.channel ?: info.uploaderId ?: ""

    /** «12.3% · 2.1MiB/s · 00:20» a partir de la línea de yt-dlp. */
    fun shortLine(line: String): String {
        val speed = Regex("""at\s+([\d.]+\s*[KMG]?i?B/s)""").find(line)?.groupValues?.get(1)
        val eta = Regex("""ETA\s+([\d:]+)""").find(line)?.groupValues?.get(1)
        return listOfNotNull(speed?.replace("iB", "B"), eta).joinToString(" · ")
    }

    private fun trimFinished() = synchronized(lock) {
        val extra = state.value.filter { it.isFinished }.dropLast(MAX_FINISHED).map { it.id }.toSet()
        if (extra.isNotEmpty()) state.update { list -> list.filterNot { it.id in extra } }
    }

    /** Borra los pedazos que quedan al quitar una descarga a medias. */
    private fun deletePartials(item: Item) {
        val videoId = item.info?.id ?: find(item.id)?.info?.id ?: return
        if (videoId.length < 5 || state.value.any { it.info?.id == videoId }) return
        FileUtil.getExternalTempDir().listFiles()
            ?.filter { it.isFile && it.name.contains("[$videoId]") }
            ?.forEach { it.delete() }
    }

    // ───────────── Guardar en disco ─────────────

    private val file get() = File(context.filesDir, "rover_queue.json")
    private val saving = java.util.concurrent.atomic.AtomicBoolean(false)

    private fun save() {
        // Junta los cambios seguidos en una sola escritura
        if (!saving.compareAndSet(false, true)) return
        applicationScope.launch(Dispatchers.IO) {
            delay(300)
            saving.set(false)
            synchronized(file.absolutePath.intern()) {
                runCatching {
                    val json = JSONArray()
                    state.value.filterNot { it.isFinished }.forEach { json.put(encode(it)) }
                    val temp = File(file.path + ".tmp")
                    temp.writeText(json.toString())
                    if (!temp.renameTo(file)) {
                        file.writeText(json.toString())
                        temp.delete()
                    }
                }.onFailure { Log.w(TAG, "guardar cola", it) }
            }
        }
    }

    private fun encode(i: Item) = JSONObject()
        .put("url", i.url).put("title", i.title).put("author", i.author).put("thumbnail", i.thumbnail)
        .put("failed", i.status == Status.FAILED).put("report", i.report.takeLast(8_000))
        .put("playlistUrl", i.playlistUrl).put("playlistItem", i.playlistItem)
        .put("audio", i.prefs.extractAudio).put("vault", i.prefs.toVault)
        .put("playlist", i.prefs.downloadPlaylist).put("again", i.prefs.ignoreArchive)
        .put("private", i.prefs.privateMode)
        .put("format", i.prefs.formatIdString).put("newTitle", i.prefs.newTitle)
        .put("mergeAudio", i.prefs.mergeAudioStream).put("chapters", i.prefs.splitByChapter)
        .put("subs", i.prefs.downloadSubtitle).put("autoSubs", i.prefs.autoSubtitle)
        .put("subLang", i.prefs.subtitleLanguage)
        .put("clips", JSONArray().apply { i.prefs.videoClips.forEach { put(JSONArray().put(it.start).put(it.end)) } })

    private fun decode(o: JSONObject): Item {
        val clips = o.optJSONArray("clips") ?: JSONArray()
        return Item(
            id = ids.incrementAndGet(),
            url = o.getString("url"),
            title = o.optString("title"), author = o.optString("author"), thumbnail = o.optString("thumbnail"),
            status = if (o.optBoolean("failed")) Status.FAILED else Status.PAUSED,
            report = if (o.optBoolean("failed")) o.optString("report") else "",
            playlistUrl = o.optString("playlistUrl"), playlistItem = o.optInt("playlistItem"),
            prefs = DownloadUtil.DownloadPreferences(
                extractAudio = o.optBoolean("audio"),
                toVault = o.optBoolean("vault"),
                downloadPlaylist = o.optBoolean("playlist"),
                ignoreArchive = o.optBoolean("again"),
                privateMode = o.optBoolean("private"),
                formatIdString = o.optString("format"),
                newTitle = o.optString("newTitle"),
                mergeAudioStream = o.optBoolean("mergeAudio"),
                splitByChapter = o.optBoolean("chapters"),
                downloadSubtitle = o.optBoolean("subs"),
                autoSubtitle = o.optBoolean("autoSubs"),
                subtitleLanguage = o.optString("subLang"),
                videoClips = (0 until clips.length()).map {
                    clips.getJSONArray(it).run { VideoClip(getInt(0), getInt(1)) }
                },
            ),
        )
    }

    /** Lo que quedó a medias vuelve en pausa: bajar o no lo decide el usuario. */
    private fun restore() {
        runCatching {
            if (!file.exists()) return
            val json = JSONArray(file.readText())
            state.value = (0 until json.length()).mapNotNull { runCatching { decode(json.getJSONObject(it)) }.getOrNull() }
        }.onFailure { Log.w(TAG, "leer cola", it) }
    }
}
