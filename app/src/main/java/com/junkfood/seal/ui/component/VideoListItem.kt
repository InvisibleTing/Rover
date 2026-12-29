package com.junkfood.seal.ui.component

import androidx.compose.ui.graphics.Shape
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.windowsizeclass.WindowWidthSizeClass
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.junkfood.seal.R
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import coil.compose.AsyncImagePainter
import com.junkfood.seal.util.RoverThumbs
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import com.junkfood.seal.ui.common.AsyncImageImpl
import com.junkfood.seal.ui.common.LocalWindowWidthState
import com.junkfood.seal.util.toFileSizeText

private const val AUDIO_REGEX = "\\.(mp3|aac|opus|m4a|flac|wav)"

@Composable
@Preview
fun MediaListItemPreview() {
    MaterialTheme() {
        Surface() {
            MediaListItem(
                title = stringResource(id = R.string.video_title_sample_text),
                author = stringResource(
                    id = (R.string.video_creator_sample_text)
                ), videoFileSize = 5678 * 1024 * 1024L
            )
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun MediaListItem(
    modifier: Modifier = Modifier,
    title: String = "",
    author: String = "",
    thumbnailUrl: String = "",
    videoPath: String = "",
    videoUrl: String = "",
    videoFileSize: Long = 0L,
    isSelectEnabled: () -> Boolean = { false },
    isSelected: () -> Boolean = { false },
    onSelect: () -> Unit = {},
    onClick: () -> Unit = {},
    onLongClick: () -> Unit = {},
    onShowContextMenu: () -> Unit = {},
) {
    val isAudio = videoPath.contains(Regex(AUDIO_REGEX))
    val imageWeight = when (LocalWindowWidthState.current) {
        WindowWidthSizeClass.Expanded -> {
            if (isAudio) 0.30f else 0.40f
        }

        WindowWidthSizeClass.Medium -> {
            if (isAudio) 0.20f else 0.30f
        }

        else -> {
            if (isAudio) 0.25f else 0.45f
        }
    }
    val haptic = LocalHapticFeedback.current
    val context = LocalContext.current
    val isFileAvailable = videoFileSize != 0L
    val fileSizeText = videoFileSize.toFileSizeText()

    Box(
        modifier = with(modifier) {
            if (!isSelectEnabled()) combinedClickable(
                enabled = true,
                onClick = { onClick() },
                onClickLabel = stringResource(R.string.open_file),
                onLongClick = {
                    onLongClick()
                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                },
                onLongClickLabel = stringResource(R.string.multiselect_mode)
            )
            else selectable(selected = isSelected(), onClick = onSelect)
        }.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp)
        ) {
            AnimatedVisibility(
                modifier = Modifier.align(Alignment.CenterVertically),
                visible = isSelectEnabled(),
            ) {
                Checkbox(
                    modifier = Modifier.padding(start = 4.dp, end = 16.dp),
                    checked = isSelected(),
                    onCheckedChange = null
                )
            }
            RoverMediaImage(
                modifier = Modifier.weight(imageWeight),
                thumbnailUrl = thumbnailUrl,
                videoPath = videoPath,
                isAudio = isAudio
            )
            Column(
                modifier = Modifier
                    .weight(1f - imageWeight)
                    .padding(horizontal = 12.dp)
                    .fillMaxWidth(), verticalArrangement = Arrangement.Top
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                if (author != "null") Text(
                    modifier = Modifier.padding(top = 3.dp),
                    text = author,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    modifier = Modifier.padding(top = 3.dp),
                    text = if (isFileAvailable) fileSizeText else stringResource(
                        R.string.unavailable
                    ),
                    style = MaterialTheme.typography.labelSmall,
                    color = with(MaterialTheme.colorScheme) { if (isFileAvailable) onSurfaceVariant else error },
                    maxLines = 1,
                )


            }
        }
        AnimatedVisibility(
            modifier = Modifier.align(Alignment.BottomEnd),
            visible = !isSelectEnabled(),
            enter = fadeIn(tween(100)),
            exit = fadeOut(tween(100))
        ) {
            IconButton(
                modifier = Modifier.clearAndSetSemantics { }, onClick = onShowContextMenu
            ) {
                Icon(
                    modifier = Modifier.size(18.dp),
                    imageVector = Icons.Outlined.MoreVert,
                    contentDescription = stringResource(id = R.string.show_more_actions)
                )
            }
        }
    }
}

/** Rover: si la miniatura de internet falla, muestra un cuadro del archivo descargado. */
@Composable
fun RoverMediaImage(
    modifier: Modifier = Modifier,
    thumbnailUrl: String,
    videoPath: String,
    isAudio: Boolean = false,
    /** Proporción fija (ancho / alto); sin ella, 16:9 o cuadrada en los audios. */
    aspect: Float? = null,
    shape: Shape = MaterialTheme.shapes.extraSmall,
) {
    var failed by remember(thumbnailUrl) { mutableStateOf(thumbnailUrl.isBlank()) }
    val local by produceState<android.graphics.Bitmap?>(null, videoPath, failed) {
        if (failed) value = withContext(Dispatchers.IO) { RoverThumbs.frame(videoPath) }
    }
    val shaped = modifier
        .aspectRatio(aspect ?: if (!isAudio) 16f / 9f else 1f, matchHeightConstraintsFirst = aspect == null)
        .clip(shape)
    val bmp = local
    if (bmp != null) {
        Image(
            bitmap = bmp.asImageBitmap(),
            contentDescription = null,
            modifier = shaped.background(Color.Black),
            contentScale = if (aspect == null && bmp.height > bmp.width) ContentScale.Fit else ContentScale.Crop,
        )
    } else if (failed) {
        Box(shaped.background(MaterialTheme.colorScheme.surfaceVariant))
    } else {
        AsyncImageImpl(
            modifier = shaped,
            model = thumbnailUrl,
            contentDescription = null,
            contentScale = ContentScale.Crop,
            onState = { if (it is AsyncImagePainter.State.Error) failed = true },
        )
    }
}

@Composable
fun MediaImage(
    modifier: Modifier = Modifier,
    imageModel: String,
    isAudio: Boolean = false,
    contentDescription: String? = null
) {
    AsyncImageImpl(
        modifier = modifier
            .aspectRatio(
                if (!isAudio) 16f / 9f else 1f, matchHeightConstraintsFirst = true
            )
            .clip(MaterialTheme.shapes.extraSmall),
        model = imageModel,
        contentDescription = contentDescription,
        contentScale = ContentScale.Crop,
    )
}
