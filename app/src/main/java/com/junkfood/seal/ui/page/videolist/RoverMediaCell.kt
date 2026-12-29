package com.junkfood.seal.ui.page.videolist

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.outlined.MusicNote
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.junkfood.seal.R
import com.junkfood.seal.database.objects.DownloadedVideoInfo
import com.junkfood.seal.ui.component.RoverMediaImage
import com.junkfood.seal.ui.rover.RoverCutSmall
import com.junkfood.seal.util.AUDIO_REGEX
import com.junkfood.seal.util.RoverSiteName
import com.junkfood.seal.util.toFileSizeText

private val audioRegex = Regex(AUDIO_REGEX)
internal val DownloadedVideoInfo.isAudio get() = videoPath.contains(audioRegex)

/** Los sitios de video corto van en vertical; los audios, en cuadro. */
private val DownloadedVideoInfo.coverAspect: Float
    get() = when {
        isAudio -> 1f
        listOf("tiktok.", "douyin.", "instagram.", "/shorts/", "/reel", "kuaishou.").any { it in videoUrl } -> 0.72f
        else -> 1.45f
    }

/** Una portada del mosaico de la biblioteca. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun RoverMediaCell(
    info: DownloadedVideoInfo, size: Long, selecting: Boolean, selected: Boolean,
    onClick: () -> Unit, onLongClick: () -> Unit, onMore: () -> Unit, modifier: Modifier = Modifier,
) {
    val scheme = MaterialTheme.colorScheme
    val haptic = LocalHapticFeedback.current
    Column(
        modifier
            .semantics { if (selecting) this.selected = selected }
            .combinedClickable(
                onClick = onClick, onClickLabel = stringResource(R.string.open_file),
                onLongClick = {
                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    onLongClick()
                },
                onLongClickLabel = stringResource(R.string.multiselect_mode)
            )
    ) {
        Box {
            RoverMediaImage(
                Modifier
                    .fillMaxWidth()
                    .then(if (selected) Modifier.border(3.dp, scheme.primary, RoverCutSmall) else Modifier)
                    .alpha(if (selecting && !selected) 0.55f else 1f),
                info.thumbnailUrl, info.videoPath, info.isAudio, info.coverAspect, RoverCutSmall
            )
            if (selected) Box(
                Modifier
                    .align(Alignment.TopStart)
                    .background(scheme.primary)
                    .padding(4.dp)
            ) { Icon(Icons.Outlined.Check, null, tint = scheme.onPrimary, modifier = Modifier.size(20.dp)) }
            if (info.isAudio) Icon(
                Icons.Outlined.MusicNote, null, tint = Color.White,
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .background(Color.Black.copy(alpha = 0.55f))
                    .padding(4.dp)
                    .size(18.dp)
            )
        }
        Row(Modifier.padding(top = 6.dp)) {
            Column(Modifier.weight(1f)) {
                Text(
                    info.videoTitle, style = MaterialTheme.typography.bodyMedium, color = scheme.onSurface,
                    maxLines = 2, overflow = TextOverflow.Ellipsis
                )
                Text(
                    if (size == 0L) stringResource(R.string.unavailable)
                    else stringResource(R.string.rover_cell_detail, RoverSiteName.of(info.extractor, info.videoUrl), size.toFileSizeText()),
                    style = MaterialTheme.typography.bodySmall,
                    color = if (size == 0L) scheme.error else scheme.onSurfaceVariant,
                    maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 1.dp)
                )
            }
            if (!selecting) Icon(
                Icons.Outlined.MoreVert, stringResource(R.string.show_more_actions), tint = scheme.onSurfaceVariant,
                modifier = Modifier
                    .clickable(role = Role.Button, onClick = onMore)
                    .padding(start = 8.dp, top = 6.dp, bottom = 12.dp)
                    .size(20.dp)
            )
        }
    }
}

/** Lo último que se bajó, a todo el ancho. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun RoverLatest(
    info: DownloadedVideoInfo, selecting: Boolean, selected: Boolean,
    onClick: () -> Unit, onLongClick: () -> Unit, onMore: () -> Unit, modifier: Modifier = Modifier,
) {
    val scheme = MaterialTheme.colorScheme
    Box(modifier.combinedClickable(onClick = onClick, onLongClick = onLongClick)) {
        RoverMediaImage(
            Modifier.fillMaxWidth().alpha(if (selecting && !selected) 0.55f else 1f),
            info.thumbnailUrl, info.videoPath, info.isAudio, 1.62f,
            androidx.compose.ui.graphics.RectangleShape
        )
        Box(
            Modifier
                .matchParentSize()
                .background(Brush.verticalGradient(0.35f to Color.Transparent, 1f to scheme.background))
        )
        Row(
            verticalAlignment = Alignment.Bottom,
            modifier = Modifier
                .align(Alignment.BottomStart)
                .padding(horizontal = 22.dp, vertical = 10.dp)
        ) {
            Column(Modifier.weight(1f)) {
                Text(
                    info.videoTitle, style = MaterialTheme.typography.titleLarge.copy(lineHeight = MaterialTheme.typography.titleLarge.fontSize * 1.18f),
                    color = scheme.onBackground, maxLines = 2, overflow = TextOverflow.Ellipsis
                )
                Text(
                    stringResource(R.string.rover_latest), style = MaterialTheme.typography.bodySmall,
                    color = scheme.onSurfaceVariant, modifier = Modifier.padding(top = 3.dp)
                )
            }
            if (selecting) Icon(
                if (selected) Icons.Outlined.Check else Icons.Rounded.PlayArrow, null, tint = scheme.primary,
                modifier = Modifier.padding(start = 12.dp).size(40.dp)
            ) else {
                Icon(Icons.Rounded.PlayArrow, null, tint = scheme.primary, modifier = Modifier.padding(start = 12.dp).size(44.dp))
                Icon(
                    Icons.Outlined.MoreVert, stringResource(R.string.show_more_actions), tint = scheme.onSurfaceVariant,
                    modifier = Modifier
                        .clickable(role = Role.Button, onClick = onMore)
                        .padding(start = 8.dp, top = 10.dp, bottom = 12.dp)
                        .size(22.dp)
                )
            }
        }
    }
}

/** Se sale del margen de la cuadrícula para llegar a los bordes de la pantalla. */
fun Modifier.bleed(margin: Dp): Modifier = layout { measurable, constraints ->
    val extra = margin.roundToPx()
    val wide = constraints.maxWidth + extra * 2
    val placeable = measurable.measure(constraints.copy(minWidth = wide, maxWidth = wide))
    layout(constraints.maxWidth, placeable.height) { placeable.place(-extra, 0) }
}
