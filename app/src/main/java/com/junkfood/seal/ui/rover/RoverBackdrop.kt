package com.junkfood.seal.ui.rover

import android.content.Context
import android.graphics.ColorMatrixColorFilter
import android.graphics.Paint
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
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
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

/** Fondo de las pantallas: la escena bajo la lluvia (con o sin movimiento) o la nebulosa. De día, su versión clara. */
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

/**
 * De día la misma escena se ve como un dibujo en sepia entre neblina: lo oscuro pasa a tinta y lo claro a pergamino,
 * con un resto del color original. Así las letras oscuras se leen y no hace falta otro video.
 */
private val DayMatrix: FloatArray = run {
    val ink = floatArrayOf(0.34f, 0.27f, 0.20f)
    val paper = floatArrayOf(0.985f, 0.965f, 0.925f)
    val lum = floatArrayOf(0.2126f, 0.7152f, 0.0722f)
    val low = 0.08f
    val high = 0.42f
    val keep = 0.12f
    FloatArray(20).also { m ->
        for (c in 0..2) {
            val gain = (paper[c] - ink[c]) / (high - low)
            for (i in 0..2) m[c * 5 + i] = lum[i] * (gain - keep) + if (i == c) keep else 0f
            m[c * 5 + 4] = (ink[c] - gain * low) * 255f
        }
        m[18] = 1f
    }
}

/** La escena bajo la lluvia. Con [animated] se mueve; mientras carga el video se ve su primer cuadro. */
@Composable
internal fun RainScene(animated: Boolean, dark: Boolean) {
    Image(
        painterResource(R.drawable.rover_rain_still), null,
        contentScale = ContentScale.Crop, alignment = Alignment.TopCenter, modifier = Modifier.fillMaxSize(),
        colorFilter = if (dark) null else ColorFilter.colorMatrix(ColorMatrix(DayMatrix))
    )
    val context = LocalContext.current.applicationContext
    val saving = remember { (context.getSystemService(Context.POWER_SERVICE) as? PowerManager)?.isPowerSaveMode == true }
    if (animated && RoverBackdrop.mode == RoverBackdrop.RAIN && !saving) RainVideo(context, dark)
}

@OptIn(UnstableApi::class)
@Composable
private fun RainVideo(context: Context, dark: Boolean) {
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
            update = {
                it.setLayerPaint(if (dark) null else Paint().apply { colorFilter = ColorMatrixColorFilter(DayMatrix) })
            },
            modifier = Modifier.wrapContentSize(Alignment.TopCenter, unbounded = true).requiredSize(w, w / 0.45f).alpha(if (visible) 1f else 0f)
        )
    }
}
