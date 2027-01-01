package com.junkfood.seal.ui.page.download

import com.junkfood.seal.ui.rover.RoverBackdrop
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.em
import com.junkfood.seal.ui.common.LocalDarkTheme
import com.junkfood.seal.ui.rover.RiftButton
import com.junkfood.seal.ui.rover.LocalDockSpace
import com.junkfood.seal.ui.rover.RoverPanel
import com.junkfood.seal.ui.rover.RoverSky
import com.junkfood.seal.ui.rover.RoverTab
import com.junkfood.seal.ui.rover.RoverToggle
import com.junkfood.seal.ui.theme.RoverSerif
import com.junkfood.seal.util.DarkThemePreference

import androidx.compose.material.icons.outlined.DoneAll
import androidx.compose.material.icons.outlined.Lock
import com.junkfood.seal.util.RoverPrefs
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.lazy.items
import androidx.compose.ui.unit.sp
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import com.junkfood.seal.util.EXTRACT_AUDIO
import com.junkfood.seal.util.RoverSites
import com.junkfood.seal.util.RoverErrors
import com.junkfood.seal.util.matchAllUrls
import com.junkfood.seal.RoverQueue
import com.junkfood.seal.ui.page.queue.ErrorHelp
import com.junkfood.seal.ui.page.queue.QueueSummary
import android.Manifest
import android.os.Build
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Terminal
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material.icons.outlined.DarkMode
import androidx.compose.material.icons.outlined.LightMode
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.windowsizeclass.WindowWidthSizeClass
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.google.accompanist.permissions.ExperimentalPermissionsApi
import com.google.accompanist.permissions.PermissionStatus
import com.google.accompanist.permissions.isGranted
import com.google.accompanist.permissions.rememberPermissionState
import com.junkfood.seal.Downloader
import com.junkfood.seal.R
import com.junkfood.seal.ui.common.HapticFeedback.slightHapticFeedback
import com.junkfood.seal.ui.common.LocalWindowWidthState
import com.junkfood.seal.ui.component.ClearButton
import com.junkfood.seal.util.CELLULAR_DOWNLOAD
import com.junkfood.seal.util.CONFIGURE
import com.junkfood.seal.util.NOTIFICATION
import com.junkfood.seal.util.PreferenceUtil
import com.junkfood.seal.util.PreferenceUtil.getBoolean
import com.junkfood.seal.util.PreferenceUtil.updateBoolean
import com.junkfood.seal.util.ToastUtil


@OptIn(
    ExperimentalPermissionsApi::class,
    ExperimentalMaterial3Api::class,
)
@Composable
fun DownloadPage(
    navigateToSettings: () -> Unit = {},
    navigateToDownloads: () -> Unit = {},
    navigateToPlaylistPage: () -> Unit = {},
    navigateToFormatPage: () -> Unit = {},
    onNavigateToTaskList: () -> Unit = {},
    onNavigateToCookieGeneratorPage: (String) -> Unit = {},
    onNavigateToAccounts: () -> Unit = {},
    onNavigateToQueue: () -> Unit = {},
    onOpenPlayer: (String) -> Unit = {},
    downloadViewModel: DownloadViewModel = hiltViewModel(),
) {

    val scope = rememberCoroutineScope()
    val downloaderState by Downloader.downloaderState.collectAsStateWithLifecycle()
    val viewState by downloadViewModel.viewStateFlow.collectAsStateWithLifecycle()
    val playlistInfo by Downloader.playlistResult.collectAsStateWithLifecycle()
    val videoInfo by downloadViewModel.videoInfoFlow.collectAsStateWithLifecycle()
    val errorState by Downloader.errorState.collectAsStateWithLifecycle()
    val processCount by Downloader.processCount.collectAsStateWithLifecycle()

    var showNotificationDialog by remember { mutableStateOf(false) }
    val notificationPermission = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        rememberPermissionState(permission = Manifest.permission.POST_NOTIFICATIONS) { isGranted: Boolean ->
            showNotificationDialog = false
            if (!isGranted) {
                ToastUtil.makeToast(R.string.permission_denied)
            }
        }
    } else null

    val clipboardManager = LocalClipboardManager.current
    val keyboardController = LocalSoftwareKeyboardController.current
    val useDialog = LocalWindowWidthState.current != WindowWidthSizeClass.Compact
    val view = LocalView.current
    var showDownloadDialog by rememberSaveable { mutableStateOf(false) }
    var showMeteredNetworkDialog by remember { mutableStateOf(false) }

    val checkNetworkOrDownload = {
        if (!PreferenceUtil.isNetworkAvailableForDownload()) {
            showMeteredNetworkDialog = true
        } else {
            downloadViewModel.startDownloadVideo()
        }
    }

    val storagePermission = rememberPermissionState(
        permission = Manifest.permission.WRITE_EXTERNAL_STORAGE
    ) { b: Boolean ->
        if (b) {
            checkNetworkOrDownload()
        } else {
            ToastUtil.makeToast(R.string.permission_denied)
        }
    }

    val checkPermissionOrDownload = {
        if (Build.VERSION.SDK_INT > 29 || storagePermission.status == PermissionStatus.Granted) {
            checkNetworkOrDownload()
        } else {
            storagePermission.launchPermissionRequest()
        }
    }


    val downloadCallback: () -> Unit = {
        view.slightHapticFeedback()
        keyboardController?.hide()
        if (NOTIFICATION.getBoolean() && notificationPermission?.status?.isGranted == false) {
            showNotificationDialog = true
        }
        if (CONFIGURE.getBoolean()) {
            showDownloadDialog = true
        } else {
            checkPermissionOrDownload()
        }
    }

    if (showNotificationDialog) {
        NotificationPermissionDialog(onDismissRequest = {
            showNotificationDialog = false
            NOTIFICATION.updateBoolean(false)
        }, onPermissionGranted = {
            notificationPermission?.launchPermissionRequest()
        })
    }

    if (showMeteredNetworkDialog) {
        MeteredNetworkDialog(
            onDismissRequest = { showMeteredNetworkDialog = false },
            onAllowOnceConfirm = {
                downloadViewModel.startDownloadVideo()
                showMeteredNetworkDialog = false
            },
            onAllowAlwaysConfirm = {
                downloadViewModel.startDownloadVideo()
                CELLULAR_DOWNLOAD.updateBoolean(true)
                showMeteredNetworkDialog = false
            })
    }


    DisposableEffect(viewState.showPlaylistSelectionDialog) {
        if (!playlistInfo.entries.isNullOrEmpty() && viewState.showPlaylistSelectionDialog) navigateToPlaylistPage()
        onDispose { downloadViewModel.hidePlaylistDialog() }
    }

    DisposableEffect(viewState.showFormatSelectionPage) {
        if (viewState.showFormatSelectionPage) {
            if (!videoInfo.formats.isNullOrEmpty()) navigateToFormatPage()
        }
        onDispose { downloadViewModel.hideFormatPage() }
    }
    // Como efecto: durante el dibujado podía dispararse dos veces y descargar repetido
    LaunchedEffect(viewState.isUrlSharingTriggered) {
        if (viewState.isUrlSharingTriggered) {
            downloadViewModel.onShareIntentConsumed()
            downloadCallback()
        }
    }

    // Rover: detectar un enlace en el portapapeles al volver a la app
    var clipboardUrl by remember { mutableStateOf("") }
    var dismissedClipboardUrl by rememberSaveable { mutableStateOf("") }
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                view.postDelayed({
                    val text = runCatching { clipboardManager.getText()?.text }.getOrNull().orEmpty()
                    val found = matchAllUrls(text).take(100).joinToString("\n")
                    clipboardUrl =
                        if (found.isNotEmpty() && found != dismissedClipboardUrl) found else ""
                }, 400)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
    ) {
        DownloadPageImpl(
            downloaderState = downloaderState,
            viewState = viewState,
            errorState = errorState,
            processCount = processCount,
            clipboardUrl = clipboardUrl,
            // La grieta: baja lo escrito, lo recién copiado o lo que haya en el portapapeles
            onRift = {
                if (viewState.url.isNotBlank()) downloadCallback()
                else {
                    val found = clipboardUrl.ifEmpty {
                        matchAllUrls(runCatching { clipboardManager.getText()?.text }.getOrNull().orEmpty())
                            .take(100).joinToString("\n")
                    }
                    if (found.isEmpty()) ToastUtil.makeToast(R.string.rover_rift_empty)
                    else {
                        downloadViewModel.updateUrl(found)
                        dismissedClipboardUrl = found
                        clipboardUrl = ""
                        downloadCallback()
                    }
                }
            },
            onCancel = { Downloader.cancelFetch() },
            onUrlChanged = { url ->
                // Al escribir otro enlace, el copiado deja de tener prioridad
                if (clipboardUrl.isNotEmpty()) {
                    dismissedClipboardUrl = clipboardUrl
                    clipboardUrl = ""
                }
                downloadViewModel.updateUrl(url)
            },
            onRetry = {
                downloadViewModel.updateUrl(errorState.url)
                downloadCallback()
            },
            navigateToSettings = navigateToSettings,
            onNavigateToTaskList = onNavigateToTaskList,
            onNavigateToQueue = onNavigateToQueue,
            onOpenPlayer = onOpenPlayer,
            onNavigateToAccounts = onNavigateToAccounts,
        )

        DownloadSettingDialog(useDialog = useDialog,
            showDialog = showDownloadDialog,
            url = viewState.url,
            onNavigateToCookieGeneratorPage = onNavigateToCookieGeneratorPage,
            onDownloadConfirm = { checkPermissionOrDownload() },
            onDismissRequest = {
                showDownloadDialog = false
            }
        )
    }

}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun DownloadPageImpl(
    downloaderState: Downloader.State,
    viewState: DownloadViewModel.ViewState,
    errorState: Downloader.ErrorState,
    processCount: Int = 0,
    clipboardUrl: String = "",
    onRift: () -> Unit = {},
    onCancel: () -> Unit = {},
    onUrlChanged: (String) -> Unit = {},
    onRetry: () -> Unit = {},
    navigateToSettings: () -> Unit = {},
    onNavigateToTaskList: () -> Unit = {},
    onNavigateToQueue: () -> Unit = {},
    onOpenPlayer: (String) -> Unit = {},
    onNavigateToAccounts: () -> Unit = {},
) {
    val view = LocalView.current
    val scheme = MaterialTheme.colorScheme
    var audioOnly by remember { mutableStateOf(EXTRACT_AUDIO.getBoolean()) }
    var skipDownloaded by remember { mutableStateOf(RoverPrefs.skipDownloaded) }
    var toVault by remember { mutableStateOf(RoverPrefs.vaultMode) }

    val queue by RoverQueue.items.collectAsStateWithLifecycle()
    val fetching = downloaderState is Downloader.State.FetchingInfo
    val target = viewState.url.ifBlank { clipboardUrl }

    RoverSky(veil = if (queue.isEmpty()) 0.56f else 0.44f, animated = true) {
        BoxWithConstraints(Modifier.fillMaxSize()) {
            // La grieta ocupa lo que deja libre el resto; con descargas en curso cede sitio
            val room = maxHeight * if (queue.isEmpty()) 0.44f else 0.33f
            val riftHeight by animateDpAsState(room.coerceIn(190.dp, 520.dp), label = "alto de la grieta")
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .imePadding()
                    .verticalScroll(rememberScrollState())
                    .statusBarsPadding()
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.padding(start = 22.dp, end = 6.dp, top = 6.dp)
                ) {
                    Text(
                        text = stringResource(R.string.app_name).uppercase(),
                        style = TextStyle(fontFamily = RoverSerif, fontSize = 21.sp, letterSpacing = 0.12.em),
                        color = scheme.primary,
                        maxLines = 1,
                        modifier = Modifier.weight(1f)
                    )
                    if (processCount > 0) IconButton(onClick = {
                        view.slightHapticFeedback()
                        onNavigateToTaskList()
                    }) {
                        BadgedBox(badge = { Badge { Text("$processCount") } }) {
                            Icon(Icons.Outlined.Terminal, stringResource(R.string.running_tasks))
                        }
                    }
                    val isDark = LocalDarkTheme.current.isDarkTheme()
                    IconButton(onClick = {
                        view.slightHapticFeedback()
                        PreferenceUtil.modifyDarkThemePreference(
                            if (isDark) DarkThemePreference.OFF else DarkThemePreference.ON
                        )
                    }) {
                        Icon(
                            if (isDark) Icons.Outlined.LightMode else Icons.Outlined.DarkMode,
                            stringResource(if (isDark) R.string.rover_theme_day else R.string.rover_theme_night)
                        )
                    }
                    IconButton(onClick = {
                        view.slightHapticFeedback()
                        navigateToSettings()
                    }) { Icon(Icons.Outlined.Tune, stringResource(R.string.settings)) }
                }

                // Con la escena de lluvia la grieta va arriba a la izquierda, para no tapar la figura
                val aside = LocalDarkTheme.current.isDarkTheme() && RoverBackdrop.rain
                Box(Modifier.fillMaxWidth().height(riftHeight)) {
                    val tall = if (aside) (riftHeight * 0.66f).coerceAtLeast(180.dp) else riftHeight
                    RiftButton(
                        ready = target.isNotBlank(), busy = fetching,
                        label = stringResource(R.string.rover_download),
                        onClick = {
                            view.slightHapticFeedback()
                            if (!fetching) onRift()
                        },
                        modifier = if (aside) Modifier
                            .align(Alignment.TopStart)
                            .padding(start = 10.dp)
                            .size(tall * 0.46f, tall)
                        else Modifier
                            .align(Alignment.Center)
                            .fillMaxWidth(0.72f)
                            .height(tall)
                    )
                }

                RiftStatus(target, copied = viewState.url.isBlank(), fetching = fetching, onCancel = onCancel)

                Column(Modifier.padding(horizontal = 16.dp)) {
                    RoverPanel(Modifier.padding(top = 4.dp)) {
                    UrlLine(viewState.url, errorState != Downloader.ErrorState.None, onDone = onRift, onChange = onUrlChanged)
                    FlowRow(
                        horizontalArrangement = Arrangement.SpaceBetween,
                        modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp)
                    ) {
                        Row(Modifier.offset(x = (-10).dp)) {
                            RoverTab(stringResource(R.string.rover_mode_video), !audioOnly, {
                                audioOnly = false
                                EXTRACT_AUDIO.updateBoolean(false)
                            })
                            RoverTab(stringResource(R.string.rover_mode_audio), audioOnly, {
                                audioOnly = true
                                EXTRACT_AUDIO.updateBoolean(true)
                            })
                        }
                        Row(Modifier.offset(x = 8.dp)) {
                            RoverToggle(stringResource(R.string.rover_no_repeats), Icons.Outlined.DoneAll, skipDownloaded, {
                                skipDownloaded = it
                                RoverPrefs.skipDownloaded = it
                            })
                            RoverToggle(stringResource(R.string.rover_vault), Icons.Outlined.Lock, toVault, {
                                toVault = it
                                RoverPrefs.vaultMode = it
                            })
                        }
                    }
                    }

                    AnimatedVisibility(visible = errorState != Downloader.ErrorState.None) {
                        RoverPanel(Modifier.padding(top = 12.dp)) {
                            val kind = remember(errorState) { RoverErrors.classify(errorState.report, errorState.url) }
                            Text(
                                stringResource(kind.title),
                                style = MaterialTheme.typography.titleMedium,
                                color = scheme.error,
                                modifier = Modifier.padding(top = 14.dp)
                            )
                            ErrorHelp(
                                kind = kind, url = errorState.url, report = errorState.report,
                                onRetry = onRetry, onNavigateToAccounts = onNavigateToAccounts
                            )
                            Spacer(Modifier.height(12.dp))
                        }
                    }

                    QueueSummary(
                        onOpenQueue = onNavigateToQueue,
                        onOpenPlayer = onOpenPlayer,
                        onNavigateToAccounts = onNavigateToAccounts,
                        modifier = Modifier.padding(top = 12.dp)
                    )
                    com.junkfood.seal.bubble.BubbleToggleCard(modifier = Modifier.padding(top = 12.dp))
                    Spacer(Modifier.height(28.dp + LocalDockSpace.current))
                }
            }
        }
    }
}

/** Qué pasará al tocar la grieta. */
@Composable
private fun RiftStatus(target: String, copied: Boolean, fetching: Boolean, onCancel: () -> Unit) {
    val count = if (target.isBlank()) 0 else target.lines().count { it.isNotBlank() }
    val title = when {
        fetching -> stringResource(R.string.rover_queue_fetching)
        count > 1 -> stringResource(R.string.rover_rift_many, count)
        count == 1 -> stringResource(R.string.rover_rift_ready, RoverSites.displayName(target) ?: target)
        else -> stringResource(R.string.rover_rift_title)
    }
    val hint = when {
        count == 0 -> stringResource(R.string.rover_rift_hint)
        copied -> stringResource(R.string.rover_rift_copied)
        else -> stringResource(R.string.rover_rift_tap)
    }
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier.fillMaxWidth().padding(horizontal = 22.dp, vertical = 8.dp)
    ) {
        Text(title, style = MaterialTheme.typography.titleMedium.copy(fontSize = 18.sp), textAlign = TextAlign.Center, maxLines = 2)
        if (fetching) TextButton(onClick = onCancel) { Text(stringResource(R.string.cancel)) }
        else Text(
            hint, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center, modifier = Modifier.padding(top = 3.dp)
        )
    }
}

/** El enlace, sobre una sola línea. */
@Composable
private fun UrlLine(url: String, error: Boolean, onDone: () -> Unit, onChange: (String) -> Unit) {
    val scheme = MaterialTheme.colorScheme
    val source = remember { MutableInteractionSource() }
    val focused by source.collectIsFocusedAsState()
    val line by animateFloatAsState(if (focused) 1f else 0f, label = "línea")
    val color = if (error) scheme.error else scheme.primary
    BasicTextField(
        value = url,
        onValueChange = onChange,
        maxLines = 3,
        textStyle = MaterialTheme.typography.bodyLarge.copy(color = scheme.onSurface),
        cursorBrush = SolidColor(scheme.primary),
        interactionSource = source,
        keyboardActions = KeyboardActions(onDone = { onDone() }),
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done, keyboardType = KeyboardType.Uri),
        modifier = Modifier
            .fillMaxWidth()
            .drawBehind {
                val y = size.height
                drawLine(color.copy(alpha = 0.55f), Offset(0f, y), Offset(size.width, y), 1.2.dp.toPx())
                drawLine(color, Offset(0f, y), Offset(size.width * line, y), 2.4.dp.toPx())
            },
        decorationBox = { field ->
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.heightIn(min = 52.dp)) {
                Box(Modifier.weight(1f)) {
                    if (url.isEmpty()) Text(
                        stringResource(R.string.rover_type_link),
                        style = MaterialTheme.typography.bodyLarge, color = scheme.onSurfaceVariant
                    )
                    field()
                }
                if (url.isNotEmpty()) ClearButton { onChange("") }
            }
        }
    )
}
