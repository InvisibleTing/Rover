package com.junkfood.seal.ui.page.videolist

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth

import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ContentCut
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.junkfood.seal.R
import com.junkfood.seal.util.FileUtil
import com.junkfood.seal.util.RoverTools
import com.junkfood.seal.util.RoverWatermark
import com.junkfood.seal.util.ToastUtil
import kotlinx.coroutines.launch

/** Rover · recortar, extraer audio o crear un GIF de un archivo descargado. */
@OptIn(ExperimentalMaterial3Api::class, androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
fun RoverToolsDialog(path: String, onDismissRequest: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var tool by remember { mutableStateOf(RoverTools.Tool.TRIM) }
    var startText by remember { mutableStateOf("0:00") }
    var endText by remember { mutableStateOf("") }
    var working by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }

    val tools = listOf(
        RoverTools.Tool.TRIM to R.string.rover_tool_trim,
        RoverTools.Tool.AUDIO to R.string.rover_tool_audio,
        RoverTools.Tool.GIF to R.string.rover_tool_gif,
        RoverTools.Tool.UNMARK to R.string.rover_tool_unmark,
    )
    var corner by remember { mutableStateOf(RoverWatermark.Corner.AUTO) }
    val corners = listOf(
        RoverWatermark.Corner.AUTO to R.string.rover_corner_auto,
        RoverWatermark.Corner.TOP_LEFT to R.string.rover_corner_tl,
        RoverWatermark.Corner.TOP_RIGHT to R.string.rover_corner_tr,
        RoverWatermark.Corner.BOTTOM_LEFT to R.string.rover_corner_bl,
        RoverWatermark.Corner.BOTTOM_RIGHT to R.string.rover_corner_br,
    )

    AlertDialog(
        onDismissRequest = { if (!working) onDismissRequest() },
        icon = { Icon(Icons.Outlined.ContentCut, null) },
        title = { Text(stringResource(R.string.rover_tools)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                androidx.compose.foundation.layout.FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    tools.forEach { (t, label) ->
                        androidx.compose.material3.FilterChip(
                            selected = tool == t,
                            onClick = { tool = t; error = null },
                            label = { Text(stringResource(label), maxLines = 1) }
                        )
                    }
                }
                if (tool == RoverTools.Tool.UNMARK) {
                    androidx.compose.foundation.layout.FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        corners.forEach { (c, label) ->
                            androidx.compose.material3.FilterChip(
                                selected = corner == c,
                                onClick = { corner = c },
                                label = { Text(stringResource(label)) }
                            )
                        }
                    }
                }
                if (tool == RoverTools.Tool.TRIM || tool == RoverTools.Tool.GIF) {
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        OutlinedTextField(
                            value = startText,
                            onValueChange = { startText = it },
                            label = { Text(stringResource(R.string.rover_tool_from)) },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = endText,
                            onValueChange = { endText = it },
                            label = { Text(stringResource(R.string.rover_tool_to)) },
                            placeholder = {
                                Text(if (tool == RoverTools.Tool.GIF) "+10 s" else stringResource(R.string.rover_tool_end))
                            },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
                Text(
                    text = stringResource(
                        when (tool) {
                            RoverTools.Tool.TRIM -> R.string.rover_tool_trim_desc
                            RoverTools.Tool.AUDIO -> R.string.rover_tool_audio_desc
                            RoverTools.Tool.GIF -> R.string.rover_tool_gif_desc
                            RoverTools.Tool.UNMARK -> R.string.rover_tool_unmark_desc
                        }
                    ),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                error?.let {
                    Text(
                        it,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                        maxLines = 6
                    )
                }
                if (working) {
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 3.dp)
                        Text(stringResource(R.string.rover_tool_working))
                    }
                }
            }
        },
        confirmButton = {
            TextButton(enabled = !working, onClick = {
                val start = RoverTools.parseTime(startText) ?: 0.0
                val end = endText.takeIf { it.isNotBlank() }?.let { RoverTools.parseTime(it) }
                if (end != null && end <= start) {
                    error = context.getString(R.string.rover_tool_bad_range)
                    return@TextButton
                }
                error = null
                working = true
                scope.launch {
                    RoverTools.run(context, path, tool, start, end, corner)
                        .onSuccess { file ->
                            working = false
                            ToastUtil.makeToast(context.getString(R.string.rover_tool_done, file.name))
                            onDismissRequest()
                            FileUtil.openFile(file.absolutePath) {}
                        }
                        .onFailure {
                            working = false
                            error = it.message
                        }
                }
            }) { Text(stringResource(R.string.rover_tool_create)) }
        },
        dismissButton = {
            TextButton(enabled = !working, onClick = onDismissRequest) {
                Text(stringResource(R.string.dismiss))
            }
        }
    )
}

