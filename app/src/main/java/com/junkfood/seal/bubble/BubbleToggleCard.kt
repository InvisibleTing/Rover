package com.junkfood.seal.bubble

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.BubbleChart
import androidx.compose.material.icons.outlined.TouchApp
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import com.junkfood.seal.ui.rover.RoverSwitch as Switch
import com.junkfood.seal.ui.rover.glass
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import com.junkfood.seal.R
import com.junkfood.seal.util.PreferenceUtil.getBoolean
import com.junkfood.seal.util.PreferenceUtil.updateBoolean

/** Tarjeta para activar o desactivar la burbuja flotante de Rover. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BubbleToggleCard(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    var enabled by remember {
        mutableStateOf(FLOATING_BUBBLE.getBoolean(false) && BubbleService.canDrawOverlays(context))
    }
    var waitingForPermission by remember { mutableStateOf(false) }
    var autoDetect by remember { mutableStateOf(RoverAccessibilityService.isEnabled(context)) }

    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                if (waitingForPermission && BubbleService.canDrawOverlays(context)) {
                    waitingForPermission = false
                    FLOATING_BUBBLE.updateBoolean(true)
                    BubbleService.start(context)
                }
                autoDetect = RoverAccessibilityService.isEnabled(context)
                // La burbuja puede haberse ocultado desde la notificación o con pulsación larga
                enabled = FLOATING_BUBBLE.getBoolean(false) && BubbleService.canDrawOverlays(context)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    fun toggle() {
        if (enabled) {
            enabled = false
            FLOATING_BUBBLE.updateBoolean(false)
            BubbleService.stop(context)
        } else if (!BubbleService.canDrawOverlays(context)) {
            waitingForPermission = true
            runCatching { context.startActivity(BubbleService.overlayPermissionIntent(context)) }
        } else {
            enabled = true
            FLOATING_BUBBLE.updateBoolean(true)
            BubbleService.start(context)
        }
    }

    Column(modifier = modifier) {
    Surface(
        onClick = ::toggle,
        color = androidx.compose.ui.graphics.Color.Transparent,
        contentColor = MaterialTheme.colorScheme.onSurface,
        modifier = Modifier.fillMaxWidth().glass()
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                Icons.Outlined.BubbleChart, null,
                tint = MaterialTheme.colorScheme.primary
            )
            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(horizontal = 16.dp)
            ) {
                Text(
                    text = stringResource(R.string.rover_bubble_title),
                    style = MaterialTheme.typography.titleMedium
                )
                Text(
                    text = stringResource(R.string.rover_bubble_desc),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Switch(checked = enabled, onCheckedChange = null)
        }
    }
    AnimatedVisibility(visible = enabled) {
        Surface(
            onClick = {
                runCatching { context.startActivity(RoverAccessibilityService.settingsIntent()) }
            },
            shape = com.junkfood.seal.ui.rover.RoverCut,
            color = if (autoDetect) MaterialTheme.colorScheme.primaryContainer
            else MaterialTheme.colorScheme.tertiaryContainer,
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 8.dp)
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    if (autoDetect) Icons.Outlined.AutoAwesome else Icons.Outlined.TouchApp,
                    null
                )
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .padding(start = 16.dp)
                ) {
                    Text(
                        text = stringResource(R.string.rover_a11y_title),
                        style = MaterialTheme.typography.titleSmall
                    )
                    Text(
                        text = stringResource(if (autoDetect) R.string.rover_a11y_on else R.string.rover_a11y_off),
                        style = MaterialTheme.typography.bodySmall
                    )
                }
                val diag = RoverAccessibilityService.diagnosticFile(context)
                if (autoDetect && diag.exists()) {
                    TextButton(onClick = {
                        val text = runCatching { diag.readText() }.getOrDefault("")
                        val cm = context.getSystemService(android.content.Context.CLIPBOARD_SERVICE)
                            as android.content.ClipboardManager
                        cm.setPrimaryClip(android.content.ClipData.newPlainText("Rover", text))
                        android.widget.Toast.makeText(
                            context, R.string.rover_a11y_diag_copied, android.widget.Toast.LENGTH_LONG
                        ).show()
                    }) { Text(stringResource(R.string.rover_a11y_diag)) }
                }
            }
        }
    }
}
}
