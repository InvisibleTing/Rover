package com.junkfood.seal.ui.page.download

import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.material3.Surface
import androidx.compose.ui.unit.sp
import com.junkfood.seal.ui.rover.RoverButton
import com.junkfood.seal.ui.rover.RoverCut
import com.junkfood.seal.ui.rover.RoverLine
import com.junkfood.seal.ui.rover.RoverOption
import com.junkfood.seal.ui.rover.RoverSwitchRow
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.ModalBottomSheetValue
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.junkfood.seal.R
import com.junkfood.seal.ui.common.booleanState
import com.junkfood.seal.ui.common.intState
import com.junkfood.seal.ui.component.DismissButton
import com.junkfood.seal.ui.component.SealModalBottomSheet
import com.junkfood.seal.ui.component.SealModalBottomSheetM2
import com.junkfood.seal.ui.page.command.TemplatePickerDialog
import com.junkfood.seal.ui.page.settings.command.CommandTemplateDialog
import com.junkfood.seal.ui.page.settings.format.AudioConversionQuickSettingsDialog
import com.junkfood.seal.ui.page.settings.format.AudioQuickSettingsDialog
import com.junkfood.seal.ui.page.settings.format.FormatSortingDialog
import com.junkfood.seal.ui.page.settings.format.VideoFormatDialog
import com.junkfood.seal.ui.page.settings.format.VideoQualityDialog
import com.junkfood.seal.ui.page.settings.network.CookiesQuickSettingsDialog
import com.junkfood.seal.util.AUDIO_CONVERSION_FORMAT
import com.junkfood.seal.util.AUDIO_CONVERT
import com.junkfood.seal.util.CONVERT_M4A
import com.junkfood.seal.util.CONVERT_MP3
import com.junkfood.seal.util.COOKIES
import com.junkfood.seal.util.CUSTOM_COMMAND
import com.junkfood.seal.util.DOWNLOAD_TYPE_INITIALIZATION
import com.junkfood.seal.util.DatabaseUtil
import com.junkfood.seal.util.DownloadUtil
import com.junkfood.seal.util.DownloadUtil.toFormatSorter
import com.junkfood.seal.util.EXTRACT_AUDIO
import com.junkfood.seal.util.FORMAT_SELECTION
import com.junkfood.seal.util.FORMAT_SORTING
import com.junkfood.seal.util.FileUtil
import com.junkfood.seal.util.FileUtil.getCookiesFile
import com.junkfood.seal.util.PLAYLIST
import com.junkfood.seal.util.PreferenceStrings
import com.junkfood.seal.util.PreferenceUtil
import com.junkfood.seal.util.PreferenceUtil.getBoolean
import com.junkfood.seal.util.PreferenceUtil.getInt
import com.junkfood.seal.util.PreferenceUtil.getString
import com.junkfood.seal.util.PreferenceUtil.updateBoolean
import com.junkfood.seal.util.PreferenceUtil.updateInt
import com.junkfood.seal.util.PreferenceUtil.updateString
import com.junkfood.seal.util.SORTING_FIELDS
import com.junkfood.seal.util.SUBTITLE
import com.junkfood.seal.util.TEMPLATE_ID
import com.junkfood.seal.util.THUMBNAIL
import com.junkfood.seal.util.USE_PREVIOUS_SELECTION
import com.junkfood.seal.util.VIDEO_FORMAT
import com.junkfood.seal.util.VIDEO_QUALITY
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext


private enum class DownloadType {
    Audio, Video, Command, None
}

@OptIn(
    ExperimentalMaterial3Api::class,
)
@Composable
fun DownloadSettingDialog(
    useDialog: Boolean = false,
    showDialog: Boolean = false,
    isQuickDownload: Boolean = false,
    url: String = "",
    onNavigateToCookieGeneratorPage: (String) -> Unit = {},
    onDownloadConfirm: () -> Unit,
    onDismissRequest: () -> Unit,
) {
//    val audio by remember { mutableStateOf(PreferenceUtil.getValue(EXTRACT_AUDIO)) }

    var thumbnail by remember { mutableStateOf(PreferenceUtil.getValue(THUMBNAIL)) }
    var playlist by remember { mutableStateOf(PreferenceUtil.getValue(PLAYLIST)) }
    var subtitle by remember { mutableStateOf(PreferenceUtil.getValue(SUBTITLE)) }
    var formatSelection by FORMAT_SELECTION.booleanState
    var videoFormatPreference by VIDEO_FORMAT.intState
    var videoQuality by VIDEO_QUALITY.intState
    var cookies by COOKIES.booleanState
    var formatSorting by FORMAT_SORTING.booleanState

    var type by remember(showDialog) {
        mutableStateOf(
            when (DOWNLOAD_TYPE_INITIALIZATION.getInt()) {
                USE_PREVIOUS_SELECTION -> {
                    if (CUSTOM_COMMAND.getBoolean()) {
                        DownloadType.Command
                    } else if (EXTRACT_AUDIO.getBoolean()) {
                        DownloadType.Audio
                    } else {
                        DownloadType.Video
                    }
                }

                else -> {
                    DownloadType.None
                }
            }
        )
    }


    var showAudioSettingsDialog by remember { mutableStateOf(false) }
    var showVideoQualityDialog by remember { mutableStateOf(false) }
    var showVideoFormatDialog by remember { mutableStateOf(false) }
    var showAudioConversionDialog by remember { mutableStateOf(false) }
    var showFormatSortingDialog by remember { mutableStateOf(false) }

    var sortingFields by remember(showFormatSortingDialog) { mutableStateOf(SORTING_FIELDS.getString()) }

    var showTemplateSelectionDialog by remember { mutableStateOf(false) }
    var showTemplateCreatorDialog by remember { mutableStateOf(false) }
    var showTemplateEditorDialog by remember { mutableStateOf(false) }

    var showCookiesDialog by rememberSaveable { mutableStateOf(false) }

    val cookiesProfiles by DatabaseUtil.getCookiesFlow().collectAsStateWithLifecycle(emptyList())

    val template by remember(
        showTemplateCreatorDialog,
        showTemplateSelectionDialog,
        showTemplateEditorDialog
    ) {
        mutableStateOf(PreferenceUtil.getTemplate())
    }

    val scope = rememberCoroutineScope()
    val context = LocalContext.current

    LaunchedEffect(showCookiesDialog) {
        withContext(Dispatchers.IO) {
            DownloadUtil.getCookiesContentFromDatabase().getOrNull()?.let {
                FileUtil.writeContentToFile(it, context.getCookiesFile())
            }
        }
    }

    LaunchedEffect(showDialog) {
        if (showDialog) {

        }
    }

    val updatePreferences = {
        scope.launch {
            PreferenceUtil.updateValue(EXTRACT_AUDIO, type == DownloadType.Audio)
            PreferenceUtil.updateValue(THUMBNAIL, thumbnail)
            PreferenceUtil.updateValue(CUSTOM_COMMAND, type == DownloadType.Command)
            PreferenceUtil.updateValue(PLAYLIST, playlist)
            PreferenceUtil.updateValue(SUBTITLE, subtitle)
        }
    }

    val downloadButtonCallback = {
        updatePreferences()
        onDismissRequest()
        onDownloadConfirm()
    }

    var showMore by rememberSaveable { mutableStateOf(false) }
    val isCommand = type == DownloadType.Command

    val sheetContent: @Composable () -> Unit = {
        Column(Modifier.animateContentSize()) {
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.padding(bottom = 18.dp)) {
                KindTile(
                    stringResource(R.string.rover_mode_video), stringResource(R.string.rover_kind_video),
                    type == DownloadType.Video, Modifier.weight(1f)
                ) {
                    type = DownloadType.Video
                    updatePreferences()
                }
                KindTile(
                    stringResource(R.string.rover_mode_audio), stringResource(R.string.rover_kind_audio),
                    type == DownloadType.Audio, Modifier.weight(1f)
                ) {
                    type = DownloadType.Audio
                    updatePreferences()
                }
            }
            val adjustable = !formatSorting && type != DownloadType.None
            if (isCommand) {
                RoverOption(stringResource(R.string.template_selection), template.name, { showTemplateSelectionDialog = true })
                RoverOption(stringResource(R.string.edit_template, template.name), "", { showTemplateEditorDialog = true })
                RoverOption(stringResource(R.string.new_template), "", { showTemplateCreatorDialog = true })
            } else {
                if (type != DownloadType.Audio) {
                    RoverOption(
                        stringResource(R.string.rover_quality), PreferenceStrings.getVideoResolutionDescComp(),
                        { showVideoQualityDialog = true }, adjustable
                    )
                    RoverOption(
                        stringResource(R.string.rover_prefer), PreferenceStrings.getVideoFormatLabel(videoFormatPreference),
                        { showVideoFormatDialog = true }, adjustable
                    )
                }
                if (type == DownloadType.Audio) {
                    val converted = remember(showAudioConversionDialog, type) {
                        if (!AUDIO_CONVERT.getBoolean()) null else when (AUDIO_CONVERSION_FORMAT.getInt()) {
                            CONVERT_MP3 -> "MP3"
                            CONVERT_M4A -> "M4A"
                            else -> null
                        }
                    }
                    RoverOption(
                        stringResource(R.string.rover_convert_audio),
                        converted ?: stringResource(R.string.not_convert), { showAudioConversionDialog = true }
                    )
                    RoverOption(stringResource(R.string.audio_format), "", { showAudioSettingsDialog = true }, adjustable)
                }
                RoverSwitchRow(stringResource(R.string.download_subtitles), subtitle, {
                    subtitle = it
                    updatePreferences()
                })
            }
            if (showMore) {
                if (!isCommand) {
                    if (type != DownloadType.Audio) RoverOption(
                        stringResource(R.string.audio_format), "", { showAudioSettingsDialog = true }, adjustable
                    )
                    RoverSwitchRow(stringResource(R.string.create_thumbnail), thumbnail, {
                        thumbnail = it
                        updatePreferences()
                    })
                    if (!isQuickDownload) {
                        RoverSwitchRow(stringResource(R.string.rover_pick_format), formatSelection && !playlist, {
                            formatSelection = it
                            FORMAT_SELECTION.updateBoolean(it)
                        }, enabled = !playlist)
                        RoverSwitchRow(stringResource(R.string.download_playlist), playlist, {
                            playlist = it
                            formatSelection = false
                            updatePreferences()
                        })
                    }
                    if (sortingFields.isNotEmpty()) RoverOption(
                        stringResource(R.string.format_sorting), "", { showFormatSortingDialog = true }
                    )
                }
                if (cookiesProfiles.isNotEmpty()) RoverSwitchRow(stringResource(R.string.rover_accounts_use), cookies, {
                    if (isQuickDownload) {
                        cookies = it
                        COOKIES.updateBoolean(it)
                    } else showCookiesDialog = true
                })
                RoverSwitchRow(stringResource(R.string.rover_use_command), isCommand, {
                    type = if (it) DownloadType.Command else DownloadType.Video
                    updatePreferences()
                })
            }
            RoverLine()
            TextButton(
                onClick = { showMore = !showMore }, contentPadding = PaddingValues(0.dp),
                modifier = Modifier.padding(top = 2.dp)
            ) { Text(stringResource(if (showMore) R.string.rover_less_options else R.string.rover_more_options)) }
        }
    }
    if (showDialog) {

        @Composable
        fun SheetContent(onDismissRequest: () -> Unit) {
            Column {
                Column(
                    Modifier
                        .weight(1f, fill = false)
                        .verticalScroll(rememberScrollState())
                ) {
                    Text(stringResource(R.string.rover_sheet_title), style = MaterialTheme.typography.headlineSmall)
                    val links = url.lines().filter { it.isNotBlank() }
                    if (links.isNotEmpty()) Text(
                        text = if (links.size > 1) stringResource(R.string.rover_clipboard_found_many, links.size)
                        else links.first().substringAfter("://").removePrefix("www."),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(top = 2.dp)
                    )
                    Spacer(Modifier.height(18.dp))
                    sheetContent()
                }
                RoverButton(
                    text = stringResource(R.string.rover_download),
                    onClick = downloadButtonCallback,
                    enabled = type != DownloadType.None,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 10.dp)
                )
            }
        }

        if (!useDialog) {
            val useMD2BottomSheet = Build.VERSION.SDK_INT < 30
            if (useMD2BottomSheet) {
                val sheetState = androidx.compose.material.rememberModalBottomSheetState(
                    initialValue = ModalBottomSheetValue.Hidden,
                    skipHalfExpanded = true
                )

                BackHandler(sheetState.targetValue == ModalBottomSheetValue.Expanded) {
                    scope.launch {
                        sheetState.hide()
                    }
                }

                LaunchedEffect(Unit) {
                    sheetState.show()
                }

                LaunchedEffect(sheetState.isVisible) {
                    if (sheetState.targetValue == ModalBottomSheetValue.Hidden) {
                        onDismissRequest()
                    }
                }

                SealModalBottomSheetM2(
                    sheetState = sheetState,
                    horizontalPadding = PaddingValues(horizontal = 22.dp),
                    sheetContent = {
                        SheetContent(onDismissRequest = {
                            scope.launch {
                                sheetState.hide()
                            }
                        })
                    }
                )
            } else {
                val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
                val onSheetDismiss: () -> Unit =
                    {
                        scope.launch {
                            sheetState.hide()
                        }.invokeOnCompletion { onDismissRequest() }
                    }


                SealModalBottomSheet(
                    sheetState = sheetState,
                    horizontalPadding = PaddingValues(horizontal = 22.dp),
                    onDismissRequest = onDismissRequest,
                    content = {
                        SheetContent(onDismissRequest = onSheetDismiss)
                    }
                )
            }
        } else {
            AlertDialog(onDismissRequest = onDismissRequest, confirmButton = {
                TextButton(onClick = downloadButtonCallback) {
                    Text(text = stringResource(R.string.rover_download))
                }
            }, dismissButton = { DismissButton { onDismissRequest() } }, title = {
                Text(stringResource(R.string.rover_sheet_title))
            }, text = {
                Column(Modifier.verticalScroll(rememberScrollState())) {
                    sheetContent()
                }
            })
        }
    }



    if (showAudioSettingsDialog) {
        AudioQuickSettingsDialog(onDismissRequest = { showAudioSettingsDialog = false })
    }
    if (showVideoFormatDialog) {
        VideoFormatDialog(videoFormatPreference = videoFormatPreference,
            onDismissRequest = { showVideoFormatDialog = false },
            onConfirm = {
                videoFormatPreference = it
                VIDEO_FORMAT.updateInt(it)
            })
    }
    if (showVideoQualityDialog) {
        VideoQualityDialog(videoQuality = videoQuality,
            onDismissRequest = { showVideoQualityDialog = false },
            onConfirm = {
                VIDEO_QUALITY.updateInt(it)
                videoQuality = it
            })
    }


    if (showTemplateSelectionDialog) {
        TemplatePickerDialog { showTemplateSelectionDialog = false }
    }
    if (showTemplateCreatorDialog) {
        CommandTemplateDialog(
            onDismissRequest = { showTemplateCreatorDialog = false },
            confirmationCallback = {
                scope.launch {
                    TEMPLATE_ID.updateInt(it)
                }
            })
    }
    if (showTemplateEditorDialog) {
        CommandTemplateDialog(
            commandTemplate = template,
            onDismissRequest = { showTemplateEditorDialog = false }
        )
    }
    if (showCookiesDialog && cookiesProfiles.isNotEmpty()) {
        CookiesQuickSettingsDialog(
            onDismissRequest = { showCookiesDialog = false },
            onConfirm = {},
            cookieProfiles = cookiesProfiles,
            onCookieProfileClicked = {
                onNavigateToCookieGeneratorPage(it.url)
            },
            isCookiesEnabled = cookies,
            onCookiesToggled = {
                cookies = it
                COOKIES.updateBoolean(cookies)
            }
        )
    }
    if (showAudioConversionDialog) {
        AudioConversionQuickSettingsDialog(onDismissRequest = {
            showAudioConversionDialog = false
        })
    }
    if (showFormatSortingDialog) {
        FormatSortingDialog(
            fields = sortingFields,
            showSwitch = true,
            toggleableValue = formatSorting,
            onSwitchChecked = {
                formatSorting = it
                FORMAT_SORTING.updateBoolean(it)
            }, onImport = {
                sortingFields = DownloadUtil.DownloadPreferences().toFormatSorter()
            }, onDismissRequest = { showFormatSortingDialog = false },
            onConfirm = {
                sortingFields = it
                SORTING_FIELDS.updateString(it)
            })
    }
}

/** Video o audio: lo primero que se elige. */
@Composable
private fun KindTile(title: String, detail: String, selected: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    Surface(
        selected = selected, onClick = onClick, shape = RoverCut, modifier = modifier,
        color = if (selected) scheme.primary else scheme.surfaceContainerHighest,
        contentColor = if (selected) scheme.onPrimary else scheme.onSurface
    ) {
        Column(Modifier.padding(horizontal = 16.dp, vertical = 14.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium.copy(fontSize = 18.sp))
            Text(detail, style = MaterialTheme.typography.bodySmall)
        }
    }
}
