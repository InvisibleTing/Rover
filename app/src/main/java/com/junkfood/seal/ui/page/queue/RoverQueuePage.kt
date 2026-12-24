package com.junkfood.seal.ui.page.queue

import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ArrowBack
import androidx.compose.material.icons.outlined.ArrowDownward
import androidx.compose.material.icons.outlined.ArrowUpward
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.DoneAll
import androidx.compose.material.icons.outlined.Error
import androidx.compose.material.icons.outlined.FileDownload
import androidx.compose.material.icons.outlined.Pause
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material3.AssistChip
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.junkfood.seal.R
import com.junkfood.seal.RoverQueue
import com.junkfood.seal.RoverQueue.Status
import com.junkfood.seal.ui.common.AsyncImageImpl
import com.junkfood.seal.util.RoverErrors
import com.junkfood.seal.util.RoverSites
import com.junkfood.seal.util.RoverThumbs
import com.junkfood.seal.util.ToastUtil
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

/** Orden en pantalla: lo que baja, lo que espera, lo que necesita atención y lo terminado. */
private fun rank(status: Status) = when (status) {
    Status.FETCHING, Status.DOWNLOADING -> 0
    Status.WAITING -> 1
    Status.QUEUED -> 2
    Status.PAUSED -> 3
    Status.FAILED -> 4
    Status.SKIPPED -> 5
    Status.DONE -> 6
}

fun List<RoverQueue.Item>.forDisplay() = sortedBy { rank(it.status) }

/** Rover · pantalla «Descargas»: la cola completa. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RoverQueuePage(
    onBack: () -> Unit,
    onOpenPlayer: (String) -> Unit,
    onNavigateToAccounts: () -> Unit,
) {
    val items by RoverQueue.items.collectAsStateWithLifecycle()
    val parallel by RoverQueue.parallel.collectAsStateWithLifecycle()
    val autoRetry by RoverQueue.autoRetry.collectAsStateWithLifecycle()

    Scaffold(topBar = {
        TopAppBar(
            title = {
                Text(stringResource(R.string.rover_queue_title), style = MaterialTheme.typography.headlineSmall)
            },
            navigationIcon = {
                IconButton(onClick = onBack) {
                    Icon(Icons.Outlined.ArrowBack, stringResource(R.string.back))
                }
            }
        )
    }) { padding ->
        LazyColumn(
            modifier = Modifier
                .padding(padding)
                .fillMaxSize()
                .padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            item(key = "opciones") {
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
                        Text(
                            stringResource(R.string.rover_queue_parallel),
                            style = MaterialTheme.typography.titleSmall
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            for (n in 1..4) FilterChip(
                                selected = parallel == n,
                                onClick = { RoverQueue.setParallel(n) },
                                label = { Text("$n") }
                            )
                        }
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .clip(RoundedCornerShape(12.dp))
                                .clickable { RoverQueue.setAutoRetry(!autoRetry) }
                        ) {
                            Column(Modifier.weight(1f)) {
                                Text(
                                    stringResource(R.string.rover_queue_auto_retry),
                                    style = MaterialTheme.typography.titleSmall
                                )
                                Text(
                                    stringResource(R.string.rover_queue_auto_retry_desc),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Switch(checked = autoRetry, onCheckedChange = { RoverQueue.setAutoRetry(it) })
                        }
                    }
                }
            }
            if (items.isNotEmpty()) item(key = "todas") {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.horizontalScroll(rememberScrollState())
                ) {
                    if (items.any { it.isPending }) AssistChip(
                        onClick = { RoverQueue.pauseAll() },
                        label = { Text(stringResource(R.string.rover_queue_pause_all)) },
                        leadingIcon = { Icon(Icons.Outlined.Pause, null, Modifier.size(18.dp)) }
                    )
                    if (items.any { it.status == Status.PAUSED }) AssistChip(
                        onClick = { RoverQueue.resumeAll() },
                        label = { Text(stringResource(R.string.rover_queue_resume_all)) },
                        leadingIcon = { Icon(Icons.Outlined.PlayArrow, null, Modifier.size(18.dp)) }
                    )
                    if (items.any { it.status == Status.FAILED }) AssistChip(
                        onClick = { RoverQueue.retryAll() },
                        label = { Text(stringResource(R.string.rover_queue_retry_all)) }
                    )
                    if (items.any { it.isFinished }) AssistChip(
                        onClick = { RoverQueue.clearFinished() },
                        label = { Text(stringResource(R.string.rover_queue_clear)) },
                        leadingIcon = { Icon(Icons.Outlined.DoneAll, null, Modifier.size(18.dp)) }
                    )
                }
            }
            if (items.isEmpty()) item(key = "vacia") {
                Text(
                    stringResource(R.string.rover_queue_empty),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(vertical = 24.dp)
                )
            }
            items(items.forDisplay(), key = { it.id }) { item ->
                QueueCard(item, onOpenPlayer, onNavigateToAccounts)
            }
            item(key = "fin") { Spacer(Modifier.height(32.dp)) }
        }
    }
}

/** Resumen de la cola en Explorar: lo activo o con problemas, hasta tres. */
@Composable
fun QueueSummary(
    onOpenQueue: () -> Unit,
    onOpenPlayer: (String) -> Unit,
    onNavigateToAccounts: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val items by RoverQueue.items.collectAsStateWithLifecycle()
    if (items.isEmpty()) return
    val shown = items.forDisplay().let { list ->
        list.filterNot { it.isFinished }.ifEmpty { list.takeLast(1) }
    }.take(3)
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                stringResource(R.string.rover_queue_title),
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.weight(1f)
            )
            TextButton(onClick = onOpenQueue) {
                Text(stringResource(R.string.rover_queue_see_all, items.size))
            }
        }
        shown.forEach { QueueCard(it, onOpenPlayer, onNavigateToAccounts, showOrder = false) }
    }
}

@Composable
private fun statusText(item: RoverQueue.Item): String = when (item.status) {
    Status.QUEUED -> stringResource(R.string.rover_queue_waiting_turn)
    Status.FETCHING -> stringResource(R.string.rover_queue_fetching)
    Status.DOWNLOADING -> {
        val detail = RoverQueue.shortLine(item.line)
        when {
            item.progress in 0f..99.9f && detail.isNotEmpty() -> "${item.progress.toInt()} % · $detail"
            item.progress >= 99.9f && detail.isEmpty() -> stringResource(R.string.rover_queue_finishing)
            item.progress >= 0f -> "${item.progress.toInt()} %"
            else -> stringResource(R.string.rover_queue_starting)
        }
    }

    Status.PAUSED -> stringResource(R.string.rover_queue_paused)
    Status.WAITING -> {
        val seconds by produceState(initialValue = 0L, item.retryAt) {
            while (true) {
                value = ((item.retryAt - System.currentTimeMillis() + 999) / 1000).coerceAtLeast(0)
                delay(500)
            }
        }
        val reason = stringResource(item.error.title)
        if (seconds > 0) stringResource(
            R.string.rover_queue_retrying, reason, seconds.toInt(), item.attempt, RoverQueue.maxAttempts
        ) else stringResource(R.string.rover_queue_waiting_network)
    }

    Status.FAILED -> stringResource(item.error.title)
    Status.SKIPPED -> stringResource(R.string.rover_already_title)
    Status.DONE -> stringResource(R.string.status_completed)
}

@Composable
fun QueueCard(
    item: RoverQueue.Item,
    onOpenPlayer: (String) -> Unit,
    onNavigateToAccounts: () -> Unit,
    showOrder: Boolean = true,
) {
    // Sin miniatura del sitio, un cuadro del propio archivo ya descargado
    val local by produceState<android.graphics.Bitmap?>(null, item.path, item.thumbnail) {
        value = if (item.path != null && item.thumbnail.isEmpty())
            withContext(Dispatchers.IO) { RoverThumbs.frame(item.path) } else null
    }
    val failed = item.status == Status.FAILED
    val scheme = MaterialTheme.colorScheme
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = if (failed) scheme.errorContainer.copy(alpha = 0.55f) else scheme.surfaceContainer,
        modifier = Modifier
            .fillMaxWidth()
            .then(
                if (item.path != null) Modifier
                    .clip(RoundedCornerShape(20.dp))
                    .clickable { onOpenPlayer(item.path) } else Modifier
            )
    ) {
        Column(
            Modifier
                .animateContentSize()
                .padding(12.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(width = 72.dp, height = 48.dp)
                        .clip(RoundedCornerShape(10.dp))
                ) {
                    Surface(color = scheme.surfaceContainerHighest, modifier = Modifier.fillMaxSize()) {}
                    val frame = local
                    if (frame != null) Image(
                        bitmap = frame.asImageBitmap(), contentDescription = null,
                        contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize()
                    ) else if (item.thumbnail.isNotEmpty()) AsyncImageImpl(
                        model = item.thumbnail,
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    ) else StatusIcon(item.status)
                }
                Column(
                    Modifier
                        .weight(1f)
                        .padding(horizontal = 12.dp)
                ) {
                    Text(
                        text = item.title.ifEmpty { shortUrl(item.url) },
                        style = MaterialTheme.typography.titleSmall,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = statusText(item),
                        style = MaterialTheme.typography.bodySmall,
                        color = if (failed) scheme.error else scheme.onSurfaceVariant
                    )
                }
                when (item.status) {
                    Status.QUEUED, Status.FETCHING, Status.DOWNLOADING, Status.WAITING ->
                        IconButton(onClick = { RoverQueue.pause(item.id) }) {
                            Icon(Icons.Outlined.Pause, stringResource(R.string.rover_queue_pause))
                        }

                    Status.PAUSED -> IconButton(onClick = { RoverQueue.resume(item.id) }) {
                        Icon(Icons.Outlined.PlayArrow, stringResource(R.string.rover_queue_resume))
                    }

                    else -> Unit
                }
                IconButton(onClick = { RoverQueue.remove(item.id) }) {
                    Icon(Icons.Outlined.Close, stringResource(R.string.rover_queue_remove))
                }
            }
            if (item.isActive) {
                Spacer(Modifier.height(10.dp))
                val bar = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(4.dp))
                if (item.progress > 0f) LinearProgressIndicator(
                    progress = { (item.progress / 100f).coerceIn(0f, 1f) }, modifier = bar
                ) else LinearProgressIndicator(modifier = bar)
            }
            when (item.status) {
                Status.QUEUED -> if (showOrder) Row(Modifier.align(Alignment.End)) {
                    IconButton(onClick = { RoverQueue.move(item.id, -1) }) {
                        Icon(Icons.Outlined.ArrowUpward, stringResource(R.string.rover_queue_up))
                    }
                    IconButton(onClick = { RoverQueue.move(item.id, 1) }) {
                        Icon(Icons.Outlined.ArrowDownward, stringResource(R.string.rover_queue_down))
                    }
                }

                Status.WAITING -> TextButton(
                    onClick = { RoverQueue.retry(item.id) },
                    modifier = Modifier.align(Alignment.End)
                ) { Text(stringResource(R.string.rover_queue_retry_now)) }

                Status.SKIPPED -> TextButton(
                    onClick = { RoverQueue.downloadAgain(item.id) },
                    modifier = Modifier.align(Alignment.End)
                ) { Text(stringResource(R.string.rover_already_again)) }

                Status.FAILED -> ErrorHelp(
                    kind = item.error, url = item.url, report = item.report,
                    onRetry = { RoverQueue.retry(item.id) },
                    onNavigateToAccounts = onNavigateToAccounts
                )

                else -> Unit
            }
        }
    }
}

/** «TikTok · ZSGsEvM5c»: para distinguir enlaces del mismo sitio antes de saber su título. */
private fun shortUrl(url: String): String {
    val site = RoverSites.displayName(url) ?: return url
    val tail = url.substringAfter("://").substringBefore('?').trimEnd('/').substringAfterLast('/', "")
    val id = tail.takeIf { it.isNotEmpty() && it != "watch" } ?: url.substringAfter("v=", "").substringBefore('&')
    return if (id.isEmpty()) site else "$site · ${id.take(24)}"
}

@Composable
private fun StatusIcon(status: Status) {
    val tint = MaterialTheme.colorScheme.onSurfaceVariant
    when (status) {
        Status.FETCHING, Status.DOWNLOADING -> CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
        Status.FAILED -> Icon(Icons.Outlined.Error, null, tint = MaterialTheme.colorScheme.error)
        Status.DONE, Status.SKIPPED -> Icon(Icons.Outlined.CheckCircle, null, tint = tint)
        Status.QUEUED, Status.WAITING -> Icon(Icons.Outlined.Schedule, null, tint = tint)
        Status.PAUSED -> Icon(Icons.Outlined.FileDownload, null, tint = tint)
    }
}

/** Qué pasó, qué hacer y los botones. El informe técnico queda detrás de «Copiar informe». */
@Composable
fun ErrorHelp(
    kind: RoverErrors.Kind,
    url: String,
    report: String,
    onRetry: () -> Unit,
    onNavigateToAccounts: () -> Unit,
) {
    val clipboard = LocalClipboardManager.current
    var details by remember(report) { mutableStateOf(false) }
    Column {
        Text(
            stringResource(kind.desc),
            style = MaterialTheme.typography.bodyMedium,
            modifier = Modifier.padding(top = 10.dp)
        )
        if (details) Text(
            RoverErrors.core(report).ifEmpty { report }.take(600),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(top = 8.dp)
        )
        Row(
            horizontalArrangement = Arrangement.spacedBy(4.dp, Alignment.End),
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 8.dp)
                .horizontalScroll(rememberScrollState(), reverseScrolling = true)
        ) {
            if (!details) TextButton(onClick = { details = true }) {
                Text(stringResource(R.string.rover_error_details))
            }
            TextButton(onClick = {
                clipboard.setText(AnnotatedString(RoverErrors.fullReport(url, report)))
                ToastUtil.makeToast(R.string.error_copied)
            }) { Text(stringResource(R.string.rover_copy_report)) }
            Spacer(Modifier.width(4.dp))
            if (kind == RoverErrors.Kind.LOGIN) FilledTonalButton(onClick = onNavigateToAccounts) {
                Text(stringResource(R.string.rover_connect_account))
            } else FilledTonalButton(onClick = onRetry) { Text(stringResource(R.string.rover_queue_retry)) }
        }
    }
}
