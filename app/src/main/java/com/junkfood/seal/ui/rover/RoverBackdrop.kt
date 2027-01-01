package com.junkfood.seal.ui.rover

import android.content.Context
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.view.TextureView
import androidx.annotation.OptIn
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.max
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.RawResourceDataSource
import androidx.media3.exoplayer.ExoPlayer
import com.junkfood.seal.R
import com.junkfood.seal.util.PreferenceUtil.getInt
import com.junkfood.seal.util.PreferenceUtil.updateInt

private const val ROVER_BACKDROP = "rover_backdrop"

/** Fondo de las pantallas en modo noche: la escena bajo la lluvia (con o sin movimiento) o la nebulosa. */
object RoverBackdrop {
    const val RAIN = 0
    const val RAIN_STILL = 1
    const val NEBULA = 2

    private var state by mutableIntStateOf(ROVER_BACKDROP.getInt(RAIN))
    var mode: Int
        get() = state
        set(value) {
            state = value
            ROVER_BACKDROP.updateInt(value)
        }
    val rain get() = mode != NEBULA

    /** Cambia con cada cuadro del video, para que el cristal se redibuje al mismo ritmo. */
    internal var frame by mutableIntStateOf(0)
}

/** La escena bajo la lluvia. Con [animated] se mueve; mientras carga el video se ve su primer cuadro. */
@Composable
internal fun RainScene(animated: Boolean) {
    Image(
        painterResource(R.drawable.rover_rain_still), null,
        contentScale = ContentScale.Crop, alignment = Alignment.TopCenter, modifier = Modifier.fillMaxSize()
    )
    val context = LocalContext.current.applicationContext
    val saving = remember { (context.getSystemService(Context.POWER_SERVICE) as? PowerManager)?.isPowerSaveMode == true }
    if (animated && RoverBackdrop.mode == RoverBackdrop.RAIN && !saving) RainVideo(context)
}

@OptIn(UnstableApi::class)
@Composable
private fun RainVideo(context: Context) {
    val owner = LocalLifecycleOwner.current
    var visible by remember { mutableStateOf(false) }
    val player = remember {
        ExoPlayer.Builder(context).build().apply {
            setMediaItem(MediaItem.fromUri(RawResourceDataSource.buildRawResourceUri(R.raw.rover_rain)))
            repeatMode = Player.REPEAT_MODE_ONE
            volume = 0f
            prepare()
        }
    }
    DisposableEffect(owner) {
        val main = Handler(Looper.getMainLooper())
        val listener = object : Player.Listener {
            override fun onRenderedFirstFrame() {
                visible = true
            }
        }
        player.addListener(listener)
        player.setVideoFrameMetadataListener { _, _, _, _ -> main.post { RoverBackdrop.frame++ } }
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) player.play()
            if (event == Lifecycle.Event.ON_PAUSE) player.pause()
        }
        owner.lifecycle.addObserver(observer)
        onDispose {
            owner.lifecycle.removeObserver(observer)
            player.release()
        }
    }
    BoxWithConstraints(Modifier.fillMaxSize().clipToBounds(), contentAlignment = Alignment.TopCenter) {
        // Cubre la pantalla igual que la imagen: el video mide 864 x 1920
        val w = max(maxWidth, maxHeight * 0.45f)
        AndroidView(
            factory = { TextureView(it).apply { isOpaque = false }.also(player::setVideoTextureView) },
            modifier = Modifier.wrapContentSize(Alignment.TopCenter, unbounded = true).requiredSize(w, w / 0.45f).alpha(if (visible) 1f else 0f)
        )
    }
}
