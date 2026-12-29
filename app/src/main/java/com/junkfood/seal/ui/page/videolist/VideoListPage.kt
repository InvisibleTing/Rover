package com.junkfood.seal.ui.page.videolist

import androidx.compose.foundation.layout.WindowInsets
import com.junkfood.seal.ui.rover.LocalDockSpace
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.size
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.foundation.lazy.staggeredgrid.LazyVerticalStaggeredGrid
import androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridCells
import androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridItemSpan
import androidx.compose.foundation.lazy.staggeredgrid.items
import androidx.compose.foundation.lazy.staggeredgrid.rememberLazyStaggeredGridState
import com.junkfood.seal.ui.rover.RiftMark
import com.junkfood.seal.ui.rover.RoverHeader
import com.junkfood.seal.ui.rover.RoverTab
import androidx.compose.material.icons.outlined.Lock
import com.junkfood.seal.util.RoverVault
import VideoStreamSVG
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material.ExperimentalMaterialApi
import androidx.compose.material.ModalBottomSheetValue
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.DriveFileMove
import androidx.compose.material.icons.outlined.DeleteSweep
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.outlined.Restore
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.rememberModalBottomSheetState
import androidx.compose.material3.BottomAppBar
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconToggleButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TriStateCheckbox
import androidx.compose.material3.windowsizeclass.WindowWidthSizeClass
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.junkfood.seal.App
import com.junkfood.seal.R
import com.junkfood.seal.database.backup.BackupUtil
import com.junkfood.seal.database.backup.BackupUtil.BackupDestination.Clipboard
import com.junkfood.seal.database.backup.BackupUtil.BackupDestination.File
import com.junkfood.seal.database.backup.BackupUtil.toJsonString
import com.junkfood.seal.database.backup.BackupUtil.toURLListString
import com.junkfood.seal.database.objects.DownloadedVideoInfo
import com.junkfood.seal.ui.common.HapticFeedback.slightHapticFeedback
import com.junkfood.seal.ui.common.LocalWindowWidthState
import com.junkfood.seal.ui.component.CheckBoxItem
import com.junkfood.seal.ui.component.ConfirmButton
import com.junkfood.seal.ui.component.DismissButton
import com.junkfood.seal.ui.component.SealDialog
import com.junkfood.seal.ui.component.SealSearchBar
import com.junkfood.seal.util.AUDIO_REGEX
import com.junkfood.seal.util.FileUtil
import com.junkfood.seal.util.ToastUtil
import com.junkfood.seal.util.toFileSizeText
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

fun DownloadedVideoInfo.filterByType(
    videoFilter: Boolean = false,
    audioFilter: Boolean = true
): Boolean {
    return if (!(videoFilter || audioFilter))
        true
    else if (audioFilter)
        this.videoPath.contains(Regex(AUDIO_REGEX))
    else !this.videoPath.contains(Regex(AUDIO_REGEX))
}

fun DownloadedVideoInfo.filterSort(
    viewState: VideoListViewModel.VideoListViewState,
    filterSet: Set<String>
): Boolean {
    return filterByType(
        videoFilter = viewState.videoFilter,
        audioFilter = viewState.audioFilter
    ) && filterByExtractor(
        filterSet.elementAtOrNull(viewState.activeFilterIndex)
    )
}

fun DownloadedVideoInfo.filterByExtractor(extractor: String?): Boolean {
    return extractor.isNullOrEmpty() || (com.junkfood.seal.util.RoverSiteName.of(this.extractor, this.videoUrl) == extractor)
}

private const val TAG = "VideoListPage"

@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterialApi::class)
@Composable
fun VideoListPage(
    viewModel: VideoListViewModel = androidx.lifecycle.viewmodel.compose.viewModel(),
    onOpenPlayer: (String) -> Unit = {},
    onOpenVault: () -> Unit = {},
    onNavigateBack: () -> Unit
) {
    val viewState by viewModel.stateFlow.collectAsStateWithLifecycle()
    val fullVideoList by viewModel.videoListFlow.collectAsStateWithLifecycle(emptyList())
    val searchedVideoList by viewModel.searchedVideoListFlow.collectAsStateWithLifecycle(
        emptyList()
    )

    val videoList = if (viewState.isSearching) searchedVideoList else fullVideoList
    // Rover: recupera descargas que no quedaron en la lista
    LaunchedEffect(Unit) {
        runCatching { com.junkfood.seal.util.RoverLibrarySync.sync() }
    }
    val filterSet by viewModel.filterSetFlow.collectAsState(mutableSetOf())

    val scope = rememberCoroutineScope()
    val softKeyboardController = LocalSoftwareKeyboardController.current
    val view = LocalView.current
    val context = LocalContext.current
    val clipboardManager = LocalClipboardManager.current

    val fileSizeMap by viewModel.fileSizeMapFlow.collectAsStateWithLifecycle(initialValue = emptyMap())
    val sheetState = rememberModalBottomSheetState(initialValue = ModalBottomSheetValue.Hidden)
    val hostState = remember { SnackbarHostState() }


    var currentVideoInfo by remember {
        mutableStateOf(DownloadedVideoInfo())
    }

    var isSelectEnabled by remember { mutableStateOf(false) }
    var showRemoveMultipleItemsDialog by remember { mutableStateOf(false) }

    var showExportDialog by remember { mutableStateOf(false) }
    var showImportDialog by remember { mutableStateOf(false) }

    val gridState = rememberLazyStaggeredGridState()

    @Composable
    fun FilterChips(modifier: Modifier = Modifier) {
        Row(
            modifier
                .horizontalScroll(rememberScrollState())
                .selectableGroup()
                .padding(horizontal = 12.dp),
        ) {
            val everything = !viewState.audioFilter && !viewState.videoFilter && viewState.activeFilterIndex == -1
            RoverTab(stringResource(R.string.rover_library_all), everything, {
                if (viewState.audioFilter) viewModel.clickAudioFilter()
                if (viewState.videoFilter) viewModel.clickVideoFilter()
                if (viewState.activeFilterIndex != -1) viewModel.clickExtractorFilter(viewState.activeFilterIndex)
            })
            RoverTab(stringResource(R.string.rover_videos), viewState.videoFilter, { viewModel.clickVideoFilter() })
            RoverTab(stringResource(R.string.rover_audios), viewState.audioFilter, { viewModel.clickAudioFilter() })
            filterSet.forEachIndexed { i, name ->
                RoverTab(name, viewState.activeFilterIndex == i, { viewModel.clickExtractorFilter(i) })
            }
        }
    }

    val selectedItemIds =
        remember(videoList, viewState) { mutableStateListOf<Int>() }

    LaunchedEffect(isSelectEnabled) {
        if (!isSelectEnabled) {
            delay(200)
            selectedItemIds.clear()
        }
    }


    val selectedVideoCount = remember(selectedItemIds.size) {
        mutableIntStateOf(
            videoList.count { info ->
                selectedItemIds.contains(info.id) && info.filterByType(
                    videoFilter = true,
                    audioFilter = false
                )
            })
    }
    val selectedAudioCount = remember(selectedItemIds.size) {
        mutableIntStateOf(
            videoList.count { info ->
                selectedItemIds.contains(info.id) && info.filterByType(
                    videoFilter = false,
                    audioFilter = true
                )
            })
    }

    val selectedFileSizeSum by remember(selectedItemIds.size) {
        derivedStateOf {
            selectedItemIds.fold(0L) { acc: Long, id: Int ->
                acc + fileSizeMap.getOrElse(id) { 0L }
            }
        }
    }

    val visibleItemCount = remember(
        videoList, viewState
    ) { mutableIntStateOf(videoList.count { it.filterSort(viewState, filterSet) }) }

    val checkBoxState by remember(selectedItemIds, visibleItemCount) {
        derivedStateOf {
            if (selectedItemIds.isEmpty())
                ToggleableState.Off
            else if (selectedItemIds.size == visibleItemCount.intValue && selectedItemIds.isNotEmpty())
                ToggleableState.On
            else
                ToggleableState.Indeterminate
        }
    }

    var showRemoveDialog by remember { mutableStateOf(false) }
    var showBottomSheet by remember { mutableStateOf(false) }
    var toolsPath by remember { mutableStateOf<String?>(null) }

    BackHandler(isSelectEnabled || viewState.isSearching) {
        if (isSelectEnabled) {
            isSelectEnabled = false
        } else {
            viewModel.toggleSearch(false)
        }
    }


    LaunchedEffect(sheetState.targetValue, isSelectEnabled) {
        if (showBottomSheet || isSelectEnabled) {
            softKeyboardController?.hide()
        }
    }

    Scaffold(
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        topBar = {
            Column {
                RoverHeader(stringResource(R.string.rover_tab_library)) {
                        IconButton(onClick = onOpenVault) {
                            Icon(
                                Icons.Outlined.Lock,
                                stringResource(R.string.rover_vault)
                            )
                        }
                        if (fullVideoList.isNotEmpty()) {
                            IconToggleButton(
                                modifier = Modifier,
                                onCheckedChange = {
                                    view.slightHapticFeedback()
                                    viewModel.toggleSearch(it)
                                    if (it) {
                                        scope.launch {
                                            delay(50)
                                            gridState.animateScrollToItem(0)
                                        }
                                    }
                                },
                                checked = viewState.isSearching
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Search,
                                    contentDescription = stringResource(R.string.search)
                                )
                            }
                        }
                        var expanded by remember { mutableStateOf(false) }
                        Box(
                            modifier = Modifier.wrapContentSize(Alignment.TopEnd)
                        ) {
                            IconButton(onClick = { expanded = true }) {
                                Icon(
                                    imageVector = Icons.Outlined.MoreVert,
                                    contentDescription = stringResource(
                                        id = R.string.show_more_actions
                                    )
                                )
                            }
                            DropdownMenu(
                                expanded = expanded,
                                onDismissRequest = { expanded = false }) {
                                if (visibleItemCount.intValue > 0) {
                                    DropdownMenuItem(
                                        leadingIcon = {
                                            Icon(
                                                imageVector = Icons.AutoMirrored.Outlined.DriveFileMove,
                                                contentDescription = null
                                            )
                                        },
                                        text = { Text(text = stringResource(id = R.string.export_backup)) },
                                        onClick = {
                                            showExportDialog = true
                                            expanded = false
                                        })
                                }
                                DropdownMenuItem(
                                    leadingIcon = {
                                        Icon(
                                            imageVector = Icons.Outlined.Restore,
                                            contentDescription = null
                                        )
                                    },
                                    text = { Text(text = stringResource(id = R.string.import_backup)) },
                                    onClick = {
                                        showImportDialog = true
                                        expanded = false
                                    })
                            }

                        }
                }
                AnimatedVisibility(visible = viewState.isSearching) {
                    SealSearchBar(
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp),
                        text = viewState.searchText,
                        placeholderText = stringResource(R.string.search_in_downloads),
                        onValueChange = viewModel::updateSearchText
                    )
                }
                if (fullVideoList.isNotEmpty()) FilterChips(Modifier.fillMaxWidth().padding(bottom = 6.dp))
            }
        }, bottomBar = {
            AnimatedVisibility(
                isSelectEnabled,
                enter = expandVertically() + fadeIn(),
                exit = shrinkVertically() + fadeOut()
            ) {
                BottomAppBar(
                    windowInsets = WindowInsets(0, 0, 0, 0),
                    modifier = Modifier.padding(bottom = LocalDockSpace.current)
                ) {
                    val selectAllText = stringResource(R.string.select_all)
                    TriStateCheckbox(
                        modifier = Modifier.semantics {
                            this.contentDescription = selectAllText
                        },
                        state = checkBoxState,
                        onClick = {
                            view.slightHapticFeedback()
                            when (checkBoxState) {
                                ToggleableState.On -> selectedItemIds.clear()
                                else -> {
                                    for (item in videoList) {
                                        if (!selectedItemIds.contains(item.id)
                                            && item.filterSort(viewState, filterSet)
                                        ) {
                                            selectedItemIds.add(item.id)
                                        }
                                    }
                                }
                            }
                        },
                    )
                    Text(
                        modifier = Modifier.weight(1f),
                        text = stringResource(R.string.multiselect_item_count).format(
                            selectedVideoCount.intValue,
                            selectedAudioCount.intValue
                        ),
                        style = MaterialTheme.typography.labelLarge
                    )
                    IconButton(
                        onClick = {
                            view.slightHapticFeedback()
                            showRemoveMultipleItemsDialog = true
                        },
                        enabled = selectedItemIds.isNotEmpty()
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.DeleteSweep,
                            contentDescription = stringResource(id = R.string.remove)
                        )
                    }
                }
            }
        },
        snackbarHost = {
            SnackbarHost(hostState = hostState, modifier = Modifier.padding(bottom = LocalDockSpace.current))
        }
    ) { innerPadding ->
        if (fullVideoList.isEmpty()) Column(
            modifier = Modifier.padding(innerPadding).fillMaxSize(),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            RiftMark(Modifier.size(120.dp, 220.dp))
            Text(
                stringResource(R.string.rover_library_empty), style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.padding(top = 20.dp)
            )
            Text(
                stringResource(R.string.rover_library_empty_hint), textAlign = TextAlign.Center,
                style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 40.dp, vertical = 4.dp)
            )
        }

        val shown = remember(videoList, viewState, filterSet) { videoList.filter { it.filterSort(viewState, filterSet) } }
        val latest = shown.firstOrNull().takeIf { !viewState.isSearching }
        fun open(info: DownloadedVideoInfo) {
            val path = info.videoPath
            if (java.io.File(path).exists() || path.startsWith("content://")) onOpenPlayer(path)
            else FileUtil.openFile(path = path) {
                ToastUtil.makeToastSuspend(App.context.getString(R.string.file_unavailable))
            }
        }
        fun startSelecting(info: DownloadedVideoInfo) {
            isSelectEnabled = true
            if (info.id !in selectedItemIds) selectedItemIds.add(info.id)
        }
        fun tap(info: DownloadedVideoInfo) {
            if (!isSelectEnabled) open(info)
            else if (!selectedItemIds.remove(info.id)) selectedItemIds.add(info.id)
        }
        fun more(info: DownloadedVideoInfo) {
            view.slightHapticFeedback()
            currentVideoInfo = info
            scope.launch {
                showBottomSheet = true
                delay(50)
                sheetState.show()
            }
        }
        if (fullVideoList.isNotEmpty()) LazyVerticalStaggeredGrid(
            columns = StaggeredGridCells.Fixed(
                when (LocalWindowWidthState.current) {
                    WindowWidthSizeClass.Expanded -> 4
                    WindowWidthSizeClass.Medium -> 3
                    else -> 2
                }
            ),
            state = gridState,
            verticalItemSpacing = 14.dp,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            contentPadding = PaddingValues(horizontal = 22.dp),
            modifier = Modifier.padding(innerPadding).fillMaxSize()
        ) {
            if (latest != null) item(key = "ultimo", span = StaggeredGridItemSpan.FullLine) {
                RoverLatest(
                    latest, selecting = isSelectEnabled, selected = latest.id in selectedItemIds,
                    onClick = { tap(latest) }, onLongClick = { startSelecting(latest) }, onMore = { more(latest) },
                    modifier = Modifier.bleed(22.dp)
                )
            }
            item(key = "cuenta", span = StaggeredGridItemSpan.FullLine) {
                val audios = shown.count { it.isAudio }
                val videos = shown.size - audios
                val bytes = shown.sumOf { fileSizeMap[it.id] ?: 0L }
                Text(
                    listOfNotNull(
                        if (videos > 0) pluralStringResource(R.plurals.rover_count_videos, videos, videos) else null,
                        if (audios > 0) pluralStringResource(R.plurals.rover_count_audios, audios, audios) else null,
                        if (shown.isEmpty()) stringResource(R.string.rover_library_none) else bytes.toFileSizeText()
                    ).joinToString(", "),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(vertical = 2.dp)
                )
            }
            items(if (latest == null) shown else shown.drop(1), key = { it.id }) { info ->
                RoverMediaCell(
                    info = info, size = fileSizeMap.getOrElse(info.id) { 1L },
                    selecting = isSelectEnabled, selected = info.id in selectedItemIds,
                    onClick = { tap(info) }, onLongClick = { startSelecting(info) }, onMore = { more(info) }
                )
            }
            item(key = "fin", span = StaggeredGridItemSpan.FullLine) {
                Spacer(Modifier.height(20.dp + if (isSelectEnabled) 0.dp else LocalDockSpace.current))
            }
        }
    }


    if (showBottomSheet) {
        val isFileAvailable = fileSizeMap[currentVideoInfo.id] != 0L
        VideoDetailDrawer(
            sheetState = sheetState,
            info = currentVideoInfo,
            isFileAvailable = isFileAvailable,
            onDismissRequest = {
                scope.launch { sheetState.hide() }.invokeOnCompletion {
                    showBottomSheet = false
                }
            },
            onDelete = { showRemoveDialog = true },
            onTools = { toolsPath = currentVideoInfo.videoPath },
            onMoveToVault = {
                val info = currentVideoInfo
                scope.launch {
                    RoverVault.moveIn(info.videoPath)
                        .onSuccess {
                            viewModel.deleteDownloadHistory(listOf(info), deleteFile = false)
                            ToastUtil.makeToast(App.context.getString(R.string.rover_vault_moved_in))
                        }
                        .onFailure { ToastUtil.makeToast(it.message ?: "Error") }
                }
            })
    }
    toolsPath?.let { path ->
        RoverToolsDialog(path = path, onDismissRequest = { toolsPath = null })
    }

    var deleteFile by remember { mutableStateOf(false) }

    if (showRemoveDialog) {
        RemoveItemDialog(
            info = currentVideoInfo,
            deleteFile = deleteFile,
            onDeleteFileToggled = { deleteFile = it },
            onRemoveConfirm = {
                viewModel.deleteDownloadHistory(
                    listOf(currentVideoInfo),
                    deleteFile = deleteFile
                )
            }, onDismissRequest = {
                showRemoveDialog = false
            })
    }

    if (showRemoveMultipleItemsDialog) {
        SealDialog(
            onDismissRequest = { showRemoveMultipleItemsDialog = false },
            icon = { Icon(Icons.Outlined.DeleteSweep, null) },
            title = { Text(stringResource(R.string.delete_info)) }, text = {
                Column {
                    Text(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 24.dp),
                        text = stringResource(R.string.delete_multiple_items_msg).format(
                            selectedItemIds.size
                        )
                    )
                    CheckBoxItem(
                        modifier = Modifier.padding(horizontal = 12.dp),
                        text = stringResource(R.string.delete_file) + " (${selectedFileSizeSum.toFileSizeText()})",
                        checked = deleteFile
                    ) { deleteFile = !deleteFile }
                }
            }, confirmButton = {
                ConfirmButton {
                    viewModel.deleteDownloadHistory(infoList = videoList.filter {
                        selectedItemIds.contains(
                            it.id
                        )
                    }, deleteFile = deleteFile)
                    showRemoveMultipleItemsDialog = false
                    isSelectEnabled = false

                }
            }, dismissButton = {
                DismissButton {
                    showRemoveMultipleItemsDialog = false
                }
            }
        )
    }

    var backupString by remember { mutableStateOf("") }

    val exportLauncher =
        rememberLauncherForActivityResult(contract = ActivityResultContracts.CreateDocument("text/plain")) { uri ->
            uri?.let {
                scope.launch(Dispatchers.IO) {
                    context.contentResolver.openOutputStream(uri)?.use {
                        it.write(backupString.toByteArray())
                    }
                    withContext(Dispatchers.Main) {
                        showExportDialog = false
                    }
                }
            }
        }


    if (showExportDialog) {
        val list = if (selectedItemIds.isNotEmpty()) {
            videoList.filter { selectedItemIds.contains(it.id) }
        } else {
            videoList.filter { it.filterSort(viewState, filterSet) }
        }

        ExportDialog(
            onDismissRequest = { showExportDialog = false },
            itemCount = list.size
        ) { type, destination ->
            list.backupToString(type).let {
                when (destination) {
                    Clipboard -> clipboardManager.setText(AnnotatedString(it))
                    File -> {
                        backupString = it
                        exportLauncher.launch(BackupUtil.getDownloadHistoryExportFilename(context = context))
                    }
                }
                view.slightHapticFeedback()
                showExportDialog = false
            }
        }
    }

    val importLauncher =
        rememberLauncherForActivityResult(
            contract = ActivityResultContracts.GetContent()
        ) { uri ->
            uri?.let {
                viewModel.importBackupFromUri(context, uri) {
                    viewModel.showImportedSnackbar(hostState, context, it)
                }
            }
        }

    if (showImportDialog) {

        ImportDialog(onDismissRequest = { showImportDialog = false }) { destination ->
            scope.launch {
                when (destination) {
                    Clipboard -> {
                        clipboardManager.getText()?.text?.let { str ->
                            viewModel.importBackupFromText(str) {
                                viewModel.showImportedSnackbar(hostState, context, it)
                            }
                        }
                    }

                    File -> {
                        importLauncher.launch("text/plain")
                    }
                }
            }
            view.slightHapticFeedback()
            showImportDialog = false
        }
    }
}

private fun List<DownloadedVideoInfo>.backupToString(
    type: BackupUtil.BackupType,
): String {
    return when (type) {
        BackupUtil.BackupType.DownloadHistory -> reversed().toJsonString()
        BackupUtil.BackupType.URLList -> toURLListString()
        else -> throw IllegalArgumentException()
    }
}




