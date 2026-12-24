package com.junkfood.seal.ui.page.player

import android.app.Activity
import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.media3.common.MediaItem
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.PlayerView
import com.junkfood.seal.R
import com.junkfood.seal.util.RoverPrefs
import com.junkfood.seal.util.RoverVault
import java.io.File

/** Ruta del archivo que abrirá el reproductor (se fija justo antes de navegar). */
object PlayerRequest {
    var path: String = ""
}

/** Rover · reproductor interno (video, audio y GIF no animados) con Media3. */
@Composable
fun RoverPlayerPage(path: String, onBack: () -> Unit) {
    val context = LocalContext.current
    val player = remember(path) {
        ExoPlayer.Builder(context).build().apply {
            val uri = if (path.startsWith("content://")) Uri.parse(path) else Uri.fromFile(File(path))
            setMediaItem(MediaItem.fromUri(uri))
            prepare()
            playWhenReady = true
        }
    }
    val inVault = remember(path) { RoverPrefs.isInVault(path) }
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val window = (context as? Activity)?.window
    DisposableEffect(player) {
        // Los videos de la bóveda no se ven en capturas ni en la lista de apps recientes
        if (inVault) RoverVault.secure(window, true)
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_STOP -> player.pause()
                // Al salir de Rover la bóveda se bloquea: volver no debe mostrar el video
                Lifecycle.Event.ON_START -> if (inVault && !RoverVault.unlocked) onBack()
                else -> Unit
            }
        }
        lifecycle.addObserver(observer)
        onDispose {
            lifecycle.removeObserver(observer)
            if (inVault) RoverVault.secure(window, false)
            player.release()
        }
    }
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
    ) {
        AndroidView(
            factory = { ctx ->
                PlayerView(ctx).apply {
                    this.player = player
                    useController = true
                    keepScreenOn = true
                }
            },
            modifier = Modifier.fillMaxSize()
        )
        IconButton(
            onClick = onBack,
            modifier = Modifier
                .statusBarsPadding()
                .padding(8.dp)
        ) {
            Icon(Icons.Outlined.Close, stringResource(R.string.close), tint = Color.White)
        }
    }
}
