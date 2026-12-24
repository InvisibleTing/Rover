package com.junkfood.seal.ui.page.download

import androidx.compose.material3.FilterChip
import androidx.compose.material.icons.outlined.DoneAll
import androidx.compose.material.icons.outlined.Lock
import com.junkfood.seal.util.RoverPrefs
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.SuggestionChip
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
import androidx.compose.material.icons.outlined.ContentPaste
import androidx.compose.material.icons.outlined.FileDownload
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Terminal
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material.icons.outlined.DarkMode
import androidx.compose.material.icons.outlined.LightMode
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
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
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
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
import com.junkfood.seal.ui.component.NavigationBarSpacer
import com.junkfood.seal.util.CELLULAR_DOWNLOAD
import com.junkfood.seal.util.CONFIGURE
import com.junkfood.seal.util.NOTIFICATION
import com.junkfood.seal.util.PreferenceUtil
import com.junkfood.seal.util.PreferenceUtil.getBoolean
import com.junkfood.seal.util.PreferenceUtil.updateBoolean
import com.junkfood.seal.util.ToastUtil
import com.junkfood.seal.util.matchUrlFromClipboard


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
        DownloadPageImpl(downloaderState = downloaderState,
            viewState = viewState,
            errorState = errorState,
            downloadCallback = downloadCallback,
            navigateToSettings = navigateToSettings,
            navigateToDownloads = navigateToDownloads,
            onNavigateToTaskList = onNavigateToTaskList,
            processCount = processCount,
            pasteCallback = {
                matchUrlFromClipboard(
                    string = clipboardManager.getText().toString(),
                    isMatchingMultiLink = true
                )
                    .let { downloadViewModel.updateUrl(it) }
            },
            cancelCallback = {
                Downloader.cancelFetch()
            },
            onNavigateToQueue = onNavigateToQueue,
            onOpenPlayer = onOpenPlayer,
            onUrlChanged = { url -> downloadViewModel.updateUrl(url) },
            onNavigateToAccounts = onNavigateToAccounts,
            clipboardUrl = clipboardUrl,
            onUseClipboardUrl = {
                downloadViewModel.updateUrl(clipboardUrl)
                dismissedClipboardUrl = clipboardUrl
                clipboardUrl = ""
                downloadCallback()
            },
            onDismissClipboardUrl = {
                dismissedClipboardUrl = clipboardUrl
                clipboardUrl = ""
            }) {}


        DownloadSettingDialog(useDialog = useDialog,
            showDialog = showDownloadDialog,
            onNavigateToCookieGeneratorPage = onNavigateToCookieGeneratorPage,
            onDownloadConfirm = { checkPermissionOrDownload() },
            onDismissRequest = {
                showDownloadDialog = false
            }
        )
    }

}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DownloadPageImpl(
    downloaderState: Downloader.State,
    viewState: DownloadViewModel.ViewState,
    errorState: Downloader.ErrorState,
    processCount: Int = 0,
    downloadCallback: () -> Unit = {},
    navigateToSettings: () -> Unit = {},
    navigateToDownloads: () -> Unit = {},
    onNavigateToTaskList: () -> Unit = {},
    pasteCallback: () -> Unit = {},
    cancelCallback: () -> Unit = {},
    onNavigateToQueue: () -> Unit = {},
    onOpenPlayer: (String) -> Unit = {},
    onUrlChanged: (String) -> Unit = {},
    onNavigateToAccounts: () -> Unit = {},
    clipboardUrl: String = "",
    onUseClipboardUrl: () -> Unit = {},
    onDismissClipboardUrl: () -> Unit = {},
    content: @Composable () -> Unit
) {
    val view = LocalView.current
    val clipboardManager = LocalClipboardManager.current
    var audioOnly by remember { mutableStateOf(EXTRACT_AUDIO.getBoolean()) }
    var skipDownloaded by remember { mutableStateOf(RoverPrefs.skipDownloaded) }
    var toVault by remember { mutableStateOf(RoverPrefs.vaultMode) }

    val queue by RoverQueue.items.collectAsStateWithLifecycle()
    val pending = queue.count { it.isPending }
    Scaffold(modifier = Modifier.fillMaxSize(), topBar = {
        TopAppBar(title = {}, modifier = Modifier.padding(horizontal = 8.dp), actions = {
            if (processCount > 0) {
                BadgedBox(badge = { Badge { Text("$processCount") } }) {
                    IconButton(onClick = {
                        view.slightHapticFeedback()
                        onNavigateToTaskList()
                    }) {
                        Icon(
                            imageVector = Icons.Outlined.Terminal,
                            contentDescription = stringResource(id = R.string.running_tasks)
                        )
                    }
                }
            }
            if (queue.isNotEmpty()) IconButton(onClick = {
                view.slightHapticFeedback()
                onNavigateToQueue()
            }) {
                BadgedBox(badge = { if (pending > 0) Badge { Text("$pending") } }) {
                    Icon(Icons.Outlined.FileDownload, stringResource(R.string.rover_queue_title))
                }
            }
            // Rover: día / noche
            val isDark = com.junkfood.seal.ui.common.LocalDarkTheme.current.isDarkTheme()
            IconButton(onClick = {
                view.slightHapticFeedback()
                com.junkfood.seal.util.PreferenceUtil.modifyDarkThemePreference(
                    if (isDark) com.junkfood.seal.util.DarkThemePreference.OFF
                    else com.junkfood.seal.util.DarkThemePreference.ON
                )
            }) {
                Icon(
                    imageVector = if (isDark) androidx.compose.material.icons.Icons.Outlined.LightMode
                    else androidx.compose.material.icons.Icons.Outlined.DarkMode,
                    contentDescription = stringResource(
                        if (isDark) R.string.rover_theme_day else R.string.rover_theme_night
                    )
                )
            }
            IconButton(onClick = {
                view.slightHapticFeedback()
                navigateToSettings()
            }) {
                Icon(
                    imageVector = Icons.Outlined.Settings,
                    contentDescription = stringResource(id = R.string.settings)
                )
            }
        })
    }, floatingActionButton = {
        ExtendedFloatingActionButton(
            onClick = downloadCallback,
            icon = { Icon(Icons.Outlined.FileDownload, contentDescription = null) },
            text = { Text(stringResource(R.string.rover_download)) },
            modifier = Modifier.imePadding()
        )
    }) {
        Column(
            modifier = Modifier
                .padding(it)
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
        ) {
            // Encabezado Quetzal: nombre en serif, mayúsculas con tracking
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = stringResource(R.string.app_name).uppercase(),
                    style = MaterialTheme.typography.displaySmall.copy(letterSpacing = 3.sp),
                    color = MaterialTheme.colorScheme.primary
                )
                AnimatedVisibility(visible = downloaderState is Downloader.State.FetchingInfo) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        CircularProgressIndicator(
                            modifier = Modifier
                                .padding(start = 14.dp)
                                .size(18.dp),
                            strokeWidth = 3.dp
                        )
                        TextButton(onClick = cancelCallback) {
                            Text(stringResource(R.string.cancel))
                        }
                    }
                }
            }
            Text(
                text = stringResource(R.string.rover_tagline),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 6.dp, bottom = 16.dp)
            )

            AnimatedVisibility(visible = clipboardUrl.isNotEmpty() && clipboardUrl != viewState.url) {
                ClipboardSuggestion(
                    url = clipboardUrl,
                    onUse = onUseClipboardUrl,
                    onDismiss = onDismissClipboardUrl
                )
            }

                Surface(
                    shape = RoundedCornerShape(24.dp),
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(horizontal = 16.dp)) {
                        InputUrl(
                            url = viewState.url,
                            error = errorState != Downloader.ErrorState.None,
                            onDone = downloadCallback,
                        ) { url -> onUrlChanged(url) }
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(bottom = 8.dp)
                        ) {
                            FilledTonalButton(onClick = {
                                view.slightHapticFeedback()
                                pasteCallback()
                            }) {
                                Icon(
                                    Icons.Outlined.ContentPaste,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(Modifier.width(8.dp))
                                Text(stringResource(R.string.rover_paste))
                            }
                            Spacer(Modifier.weight(1f))
                            SingleChoiceSegmentedButtonRow {
                                SegmentedButton(
                                    selected = !audioOnly,
                                    onClick = {
                                        audioOnly = false
                                        EXTRACT_AUDIO.updateBoolean(false)
                                    },
                                    shape = SegmentedButtonDefaults.itemShape(index = 0, count = 2)
                                ) { Text(stringResource(R.string.rover_mode_video)) }
                                SegmentedButton(
                                    selected = audioOnly,
                                    onClick = {
                                        audioOnly = true
                                        EXTRACT_AUDIO.updateBoolean(true)
                                    },
                                    shape = SegmentedButtonDefaults.itemShape(index = 1, count = 2)
                                ) { Text(stringResource(R.string.rover_mode_audio)) }
                            }
                        }
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.padding(bottom = 12.dp)
                        ) {
                            FilterChip(
                                selected = skipDownloaded,
                                onClick = {
                                    skipDownloaded = !skipDownloaded
                                    RoverPrefs.skipDownloaded = skipDownloaded
                                },
                                label = { Text(stringResource(R.string.rover_skip_downloaded)) },
                                leadingIcon = {
                                    Icon(Icons.Outlined.DoneAll, null, Modifier.size(18.dp))
                                }
                            )
                            FilterChip(
                                selected = toVault,
                                onClick = {
                                    toVault = !toVault
                                    RoverPrefs.vaultMode = toVault
                                },
                                label = { Text(stringResource(R.string.rover_to_vault)) },
                                leadingIcon = {
                                    Icon(Icons.Outlined.Lock, null, Modifier.size(18.dp))
                                }
                            )
                        }
                    }
                }

            AnimatedVisibility(visible = errorState != Downloader.ErrorState.None) {
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.55f),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 16.dp)
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        val kind = remember(errorState) { RoverErrors.classify(errorState.report, errorState.url) }
                        Text(
                            stringResource(kind.title),
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.error
                        )
                        ErrorHelp(
                            kind = kind, url = errorState.url, report = errorState.report,
                            onRetry = {
                                onUrlChanged(errorState.url)
                                downloadCallback()
                            },
                            onNavigateToAccounts = onNavigateToAccounts
                        )
                    }
                }
            }

            QueueSummary(
                onOpenQueue = onNavigateToQueue,
                onOpenPlayer = onOpenPlayer,
                onNavigateToAccounts = onNavigateToAccounts,
                modifier = Modifier.padding(top = 20.dp)
            )

            com.junkfood.seal.bubble.BubbleToggleCard(modifier = Modifier.padding(top = 20.dp))
            Text(
                text = stringResource(R.string.rover_works_with),
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 28.dp, bottom = 8.dp)
            )
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(RoverSites.known) { site ->
                    SuggestionChip(
                        onClick = {},
                        label = { Text(site.name) },
                        icon = {
                            Box(
                                modifier = Modifier
                                    .size(8.dp)
                                    .clip(CircleShape)
                                    .background(site.color)
                            )
                        }
                    )
                }
                item {
                    SuggestionChip(onClick = {}, label = { Text(stringResource(R.string.rover_more_sites)) })
                }
            }
            Text(
                text = stringResource(R.string.rover_no_watermark_note),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 12.dp)
            )
            content()
            NavigationBarSpacer()
            Spacer(modifier = Modifier.height(120.dp))
        }
    }
}

@Composable
private fun ClipboardSuggestion(url: String, onUse: () -> Unit, onDismiss: () -> Unit) {
    val count = url.lines().size
    val site = if (count == 1) RoverSites.siteOf(url) else null
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.secondaryContainer,
        modifier = Modifier
            .fillMaxWidth()
            .padding(bottom = 12.dp)
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(10.dp)
                        .clip(CircleShape)
                        .background(site?.color ?: MaterialTheme.colorScheme.primary)
                )
                Text(
                    text = if (count == 1) stringResource(R.string.rover_clipboard_found)
                    else stringResource(R.string.rover_clipboard_found_many, count),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                    modifier = Modifier.padding(start = 10.dp)
                )
            }
            Text(
                text = if (count == 1) RoverSites.displayName(url) ?: url
                else url.lines().mapNotNull { RoverSites.displayName(it) }.distinct().joinToString(),
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSecondaryContainer,
                modifier = Modifier.padding(top = 8.dp)
            )
            if (count == 1) Text(
                text = url,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSecondaryContainer,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Row(modifier = Modifier.align(Alignment.End).padding(top = 8.dp)) {
                TextButton(onClick = onDismiss) { Text(stringResource(R.string.rover_dismiss)) }
                Spacer(Modifier.width(8.dp))
                FilledTonalButton(onClick = onUse) {
                    Icon(Icons.Outlined.FileDownload, null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(
                        if (count == 1) stringResource(R.string.rover_download)
                        else stringResource(R.string.rover_download_many, count)
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalComposeUiApi::class)
@Composable
fun InputUrl(
    url: String,
    error: Boolean,
    onDone: () -> Unit,
    onValueChange: (String) -> Unit
) {
    val softwareKeyboardController = LocalSoftwareKeyboardController.current
    OutlinedTextField(
        value = url,
        isError = error,
        onValueChange = onValueChange,
        label = { Text(stringResource(R.string.video_url)) },
        modifier = Modifier
            .padding(0f.dp, 16f.dp)
            .fillMaxWidth(),
        textStyle = MaterialTheme.typography.bodyLarge,
        maxLines = 3,
        trailingIcon = {
            if (url.isNotEmpty()) ClearButton { onValueChange("") }
//            else PasteUrlButton { onPaste() }
        }, keyboardActions = KeyboardActions(onDone = { onDone() }),
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done)
    )
}
