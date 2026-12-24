package com.junkfood.seal

import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.ui.platform.ClipboardManager
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import com.junkfood.seal.App.Companion.applicationScope
import com.junkfood.seal.App.Companion.context
import com.junkfood.seal.App.Companion.startService
import com.junkfood.seal.App.Companion.stopService
import com.junkfood.seal.database.objects.CommandTemplate
import com.junkfood.seal.util.COMMAND_DIRECTORY
import com.junkfood.seal.util.DownloadUtil
import com.junkfood.seal.util.Entries
import com.junkfood.seal.util.FileUtil
import com.junkfood.seal.util.Format
import com.junkfood.seal.util.NotificationUtil
import com.junkfood.seal.util.PlaylistResult
import com.junkfood.seal.util.PreferenceUtil.getString
import com.junkfood.seal.util.ToastUtil
import com.junkfood.seal.util.VideoClip
import com.junkfood.seal.util.VideoInfo
import com.yausername.youtubedl_android.YoutubeDL
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch


/**
 * Singleton Downloader for state holder & perform downloads, used by `Activity` & `Service`
 */
object Downloader {

    sealed class State {
        data object FetchingInfo : State()
        data object Idle : State()
        data object Updating : State()
    }

    sealed class ErrorState(
        open val url: String = "",
        open val report: String = "",
    ) {
        data class FetchInfoError(override val url: String, override val report: String) :
            ErrorState(url = url, report = report)

        data object None : ErrorState()

        val title: String
            @Composable get() = when (this) {
                is FetchInfoError -> stringResource(id = R.string.fetch_info_error_msg)
                None -> ""
            }
    }


    data class CustomCommandTask(
        val template: CommandTemplate,
        val url: String,
        val output: String,
        val state: State,
        val currentLine: String
    ) {
        fun toKey() = makeKey(url, template.name)
        sealed class State {
            data class Error(val errorReport: String) : State()
            object Completed : State()
            object Canceled : State()
            data class Running(val progress: Float) : State()
        }

        override fun hashCode(): Int {
            return (this.url + this.template.name + this.template.template).hashCode()
        }

        override fun equals(other: Any?): Boolean {
            if (this === other) return true
            if (javaClass != other?.javaClass) return false

            other as CustomCommandTask

            if (template != other.template) return false
            if (url != other.url) return false
            if (output != other.output) return false
            if (state != other.state) return false
            if (currentLine != other.currentLine) return false

            return true
        }


        fun onCopyLog(clipboardManager: ClipboardManager) {
            clipboardManager.setText(AnnotatedString(output))
        }


        fun onRestart() {
            applicationScope.launch(Dispatchers.IO) {
                DownloadUtil.executeCommandInBackground(url, template)
            }
        }


        fun onCopyError(clipboardManager: ClipboardManager) {
            clipboardManager.setText(AnnotatedString(currentLine))
            ToastUtil.makeToast(R.string.error_copied)
        }

        fun onCancel() {
            toKey().run {
                YoutubeDL.destroyProcessById(this)
                onProcessCanceled(this)
            }
        }
    }


    private val mutableDownloaderState: MutableStateFlow<State> = MutableStateFlow(State.Idle)
    private val mutablePlaylistResult = MutableStateFlow(PlaylistResult())
    private val mutableErrorState: MutableStateFlow<ErrorState> = MutableStateFlow(ErrorState.None)
    private val mutableProcessCount = MutableStateFlow(0)

    val mutableTaskList = mutableStateMapOf<String, CustomCommandTask>()

    val downloaderState = mutableDownloaderState.asStateFlow()
    val playlistResult = mutablePlaylistResult.asStateFlow()
    val errorState = mutableErrorState.asStateFlow()
    val processCount = mutableProcessCount.asStateFlow()

    init {
        applicationScope.launch {
            downloaderState.combine(processCount) { state, cnt ->
                if (cnt > 0) true
                else when (state) {
                    is State.Idle -> false
                    else -> true
                }
            }.combine(RoverQueue.busy) { isRunning, queueBusy ->
                isRunning || queueBusy
            }.collect {
                if (it) startService()
                else stopService()
            }

        }
    }

    fun isDownloaderAvailable(): Boolean {
        if (downloaderState.value !is State.Idle) {
            ToastUtil.makeToastSuspend(context.getString(R.string.task_running))
            return false
        }
        return true
    }


    fun makeKey(url: String, templateName: String): String = "${templateName}_$url"

    fun onTaskStarted(template: CommandTemplate, url: String) =
        CustomCommandTask(
            template = template,
            url = url,
            output = "",
            state = CustomCommandTask.State.Running(0f),
            currentLine = ""
        ).run {
            mutableTaskList.put(this.toKey(), this)
        }


    fun updateTaskOutput(template: CommandTemplate, url: String, line: String, progress: Float) {
        val key = makeKey(url, template.name)
        val oldValue = mutableTaskList[key] ?: return
        val newValue = oldValue.run {
            copy(
                output = output + line + "\n",
                currentLine = line,
                state = CustomCommandTask.State.Running(progress)
            )
        }
        mutableTaskList[key] = newValue
    }


    fun onTaskEnded(
        template: CommandTemplate,
        url: String,
        response: String? = null
    ) {
        val key = makeKey(url, template.name)
        NotificationUtil.finishNotification(
            notificationId = key.toNotificationId(),
            title = key,
            text = context.getString(R.string.status_completed),
        )
        mutableTaskList.run {
            val oldValue = get(key) ?: return
            val newValue = oldValue.copy(state = CustomCommandTask.State.Completed).run {
                response?.let { copy(output = response) } ?: this
            }
            this[key] = newValue
        }
        FileUtil.scanDownloadDirectoryToMediaLibrary(COMMAND_DIRECTORY.getString())
    }


    fun onProcessEnded() =
        mutableProcessCount.update { it - 1 }


    fun onProcessCanceled(taskId: String) =
        mutableTaskList.run {
            get(taskId)?.let {
                this.put(
                    taskId,
                    it.copy(state = CustomCommandTask.State.Canceled)
                )
            }
        }

    fun onTaskError(errorReport: String, template: CommandTemplate, url: String) =
        mutableTaskList.run {
            val key = makeKey(url, template.name)
            NotificationUtil.makeErrorReportNotification(
                notificationId = key.toNotificationId(),
                error = errorReport
            )
            val oldValue = mutableTaskList[key] ?: return
            mutableTaskList[key] = oldValue.copy(
                state = CustomCommandTask.State.Error(
                    errorReport
                ), currentLine = errorReport, output = oldValue.output + "\n" + errorReport
            )
        }


    fun updateState(state: State) = mutableDownloaderState.update { state }

    fun clearErrorState() {
        mutableErrorState.update { ErrorState.None }
    }

    private fun fetchInfoError(url: String, errorReport: String) {
        mutableErrorState.update { ErrorState.FetchInfoError(url, errorReport) }
    }

    fun updatePlaylistResult(playlistResult: PlaylistResult = PlaylistResult()) =
        mutablePlaylistResult.update { playlistResult }

    /** Uno o varios enlaces compartidos desde otra app o desde la burbuja. */
    fun quickDownload(urls: List<String>) {
        if (urls.size > 1) RoverQueue.addAll(urls) else urls.firstOrNull()?.let { RoverQueue.add(it) }
    }

    /**
     * Triggers a download with extra configurations made by user in the custom format selection page
     */
    fun downloadVideoWithConfigurations(
        videoInfo: VideoInfo,
        formatList: List<Format>,
        videoClips: List<VideoClip>,
        splitByChapter: Boolean,
        newTitle: String,
        selectedSubtitleCodes: List<String>,
    ) {
        applicationScope.launch(Dispatchers.IO) {
            val fileSize = formatList.fold(.0) { acc, format ->
                acc + (format.fileSize ?: format.fileSizeApprox ?: .0)
            }

            val info = videoInfo
                .run { if (fileSize != .0) copy(fileSize = fileSize) else this }
                .run { if (newTitle.isNotEmpty()) copy(title = newTitle) else this }

            val audioOnly =
                formatList.isNotEmpty() && formatList.fold(true) { acc: Boolean, format: Format ->
                    acc && (format.vcodec == "none" && format.acodec != "none")
                }

            val mergeAudioStream = formatList.count { format ->
                format.vcodec == "none" && format.acodec != "none"
            } > 1

            val formatId = formatList.joinToString(separator = "+") { it.formatId.toString() }

            val downloadPreferences = DownloadUtil.DownloadPreferences(
                formatIdString = formatId,
                videoClips = videoClips,
                splitByChapter = splitByChapter,
                newTitle = newTitle,
                mergeAudioStream = mergeAudioStream
            ).run {
                copy(extractAudio = extractAudio || audioOnly)
            }.run {
                selectedSubtitleCodes.takeIf { it.isNotEmpty() }
                    ?.let {
                        val autoSubtitle = !info.subtitles.keys.containsAll(selectedSubtitleCodes)
                        copy(
                            downloadSubtitle = true,
                            autoSubtitle = autoSubtitle,
                            subtitleLanguage = selectedSubtitleCodes.joinToString(separator = ",") { it }
                        )
                    }
                    ?: this
            }
            RoverQueue.add(url = urlOf(info), prefs = downloadPreferences, info = info)
        }
    }

    private fun urlOf(info: VideoInfo) = info.originalUrl ?: info.webpageUrl ?: ""

    fun downloadVideoWithInfo(info: VideoInfo) {
        RoverQueue.add(url = urlOf(info), info = info)
    }

    /** [indexList]: posiciones en la lista, empezando en 1. */
    fun downloadVideoInPlaylistByIndexList(
        url: String,
        indexList: List<Int>,
        playlistItemList: List<Entries> = emptyList(),
        preferences: DownloadUtil.DownloadPreferences = DownloadUtil.DownloadPreferences()
    ) {
        applicationScope.launch(Dispatchers.IO) {
            val count = indexList.sorted().count { index ->
                val entry = playlistItemList.getOrNull(index - 1)
                RoverQueue.add(
                    url = entry?.url ?: url, prefs = preferences, title = entry?.title.orEmpty(),
                    playlistUrl = url, playlistItem = index, quiet = true
                )
            }
            ToastUtil.makeToastSuspend(context.getString(R.string.rover_queue_added_many, count))
        }
    }

    /** Falló la lectura previa (lista de reproducción o selección de formato). */
    fun manageFetchError(th: Throwable, url: String) {
        updateState(State.Idle)
        if (th is YoutubeDL.CanceledException) return
        th.printStackTrace()
        fetchInfoError(url = url, errorReport = th.message.toString())
    }

    /** Cancela esa lectura previa. Las descargas se manejan desde la cola. */
    fun cancelFetch() {
        DownloadUtil.currentFetchProcessId?.let { runCatching { YoutubeDL.destroyProcessById(it) } }
        updateState(State.Idle)
    }

    fun executeCommandWithUrl(url: String) =
        applicationScope.launch(Dispatchers.IO) {
            DownloadUtil.executeCommandInBackground(
                url
            )
        }

    fun onProcessStarted() = mutableProcessCount.update { it + 1 }
    fun String.toNotificationId(): Int = this.hashCode()
}


