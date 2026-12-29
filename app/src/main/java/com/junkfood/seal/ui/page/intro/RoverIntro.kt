package com.junkfood.seal.ui.page.intro

import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.getValue
import com.junkfood.seal.ui.rover.RoverGlass
import com.junkfood.seal.util.PreferenceUtil.updateInt
import com.junkfood.seal.util.PreferenceUtil.getInt
import androidx.compose.ui.graphics.ImageShader
import androidx.compose.ui.graphics.ShaderBrush
import android.app.Activity
import android.media.AudioAttributes
import android.media.AudioManager
import android.media.MediaPlayer
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.imageResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.em
import androidx.core.view.WindowCompat
import com.junkfood.seal.R
import com.junkfood.seal.ui.common.LocalDarkTheme
import com.junkfood.seal.ui.rover.RiftColors
import com.junkfood.seal.ui.rover.RiftSpot
import com.junkfood.seal.ui.rover.RoverMark
import com.junkfood.seal.ui.rover.drawHalo
import com.junkfood.seal.ui.rover.drawRift
import com.junkfood.seal.ui.rover.riftColors
import com.junkfood.seal.ui.theme.RoverSans
import com.junkfood.seal.ui.theme.RoverSerif
import com.junkfood.seal.util.PreferenceUtil.getBoolean
import com.junkfood.seal.util.PreferenceUtil.updateBoolean
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin

/*
 * Rover · animación de entrada (4,9 s, toque para saltar):
 * 1. un cielo estrellado entre nebulosas doradas; la luz se junta en un punto; 2. boom sónico: el espacio se rasga a
 * pantalla completa y dos ondas de choque deforman la nebulosa; 3. la grieta se condensa en la marca; 4. el nombre;
 * 5. la marca vuela a su lugar en la portada, donde es el botón de descargar.
 * La vista previa (tools/intro_preview.html) usa la misma matemática. Sonido: tools/intro_sound.py.
 */

const val ROVER_INTRO = "rover_intro_animation"
const val ROVER_INTRO_SOUND = "rover_intro_sound"

var roverIntroEnabled: Boolean
    get() = ROVER_INTRO.getBoolean(true)
    set(value) {
        ROVER_INTRO.updateBoolean(value)
    }

var roverIntroSoundEnabled: Boolean
    get() = ROVER_INTRO_SOUND.getBoolean(true)
    set(value) {
        ROVER_INTRO_SOUND.updateBoolean(value)
    }

/**
 * Seguro de la entrada: si la app se cierra sola dos veces seguidas a mitad de la animación, la entrada y el cristal se
 * apagan para que Rover siempre pueda abrirse. Se pueden volver a encender en Ajustes → Tema.
 */
object IntroGuard {
    private const val UNFINISHED = "rover_intro_unfinished"

    /** Verdadero mientras la entrada tapa la portada: así la portada no se dibuja debajo sin que nadie la vea. */
    var covers by mutableStateOf(false)
        internal set

    fun allow(): Boolean {
        if (UNFINISHED.getInt(0) >= 2) {
            UNFINISHED.updateInt(0)
            roverIntroEnabled = false
            RoverGlass.enabled = false
        }
        return roverIntroEnabled
    }

    internal fun begin() {
        UNFINISHED.updateInt(UNFINISHED.getInt(0) + 1)
        covers = true
        RiftSpot.flying = true
    }

    internal fun end() {
        UNFINISHED.updateInt(0)
        covers = false
        RiftSpot.flying = false
    }
}

private const val TOTAL = 4.9f
private const val BOOM = 1.25f

/** Desde aquí la marca se dibuja aparte y vuela a la portada mientras el cielo se desvanece. */
private const val LAND = 4.35f

private val Night = Color(0xFF050506)
private val GoldWhite = Color(0xFFFFF6E6)
private val GoldLight = Color(0xFFF6E3C6)
private val Gold = Color(0xFFD9B98A)
private val GoldDeep = Color(0xFF9A7442)
private val Ember = Color(0xFFFFAA46)
private val Shadow = Color(0xFF261C10)

private fun clamp01(x: Float) = x.coerceIn(0f, 1f)
private fun Color.a(alpha: Float) = copy(alpha = clamp01(alpha))
private fun seg(t: Float, a: Float, b: Float) = clamp01((t - a) / (b - a))
private fun easeOut(x: Float) = 1f - (1f - x).pow(3)
private fun easeIn(x: Float) = x * x * x
private fun easeInOut(x: Float) =
    if (x < 0.5f) 4f * x * x * x else 1f - (-2f * x + 2f).pow(3) / 2f

private fun bell(t: Float, a: Float, m: Float, b: Float) =
    if (t < a || t > b) 0f else if (t < m) (t - a) / (m - a) else 1f - (t - m) / (b - m)

/** Generador repetible, el mismo que en la vista previa. */
private class Lcg(seed: Long) {
    private var s = seed and 0xFFFFFFFFL
    fun next(): Float {
        s = (s * 1664525L + 1013904223L) and 0xFFFFFFFFL
        return (s.toDouble() / 4294967296.0).toFloat()
    }
}

private class IntroModel {
    val sky: List<FloatArray>
    val rays: List<FloatArray>
    val shards: List<FloatArray>
    val branches: List<Pair<List<Offset>, Float>>
    val motes: List<FloatArray>

    init {
        val r1 = Lcg(5)
        sky = List(120) {
            floatArrayOf(r1.next(), r1.next(), 0.35f + r1.next() * r1.next() * 1.5f, r1.next() * 6.28f, 0.6f + r1.next() * 1.6f)
        }
        val r2 = Lcg(9)
        rays = List(44) { floatArrayOf(r2.next() * 6.283f, 0.35f + r2.next() * 0.9f, 0.4f + r2.next()) }
        val r3 = Lcg(431)
        shards = List(30) {
            floatArrayOf(
                if (r3.next() < 0.5f) -1f else 1f, (r3.next() - 0.5f) * 0.9f, 0.10f + r3.next() * 0.62f,
                (r3.next() * 2 - 1) * 0.35f, 0.012f + 0.030f * r3.next() * r3.next(), r3.next() * 6.28f,
                (r3.next() * 2 - 1) * 5f, r3.next()
            )
        }
        val r5 = Lcg(808)
        branches = List(16) { k ->
            var y = (r5.next() - 0.5f) * 0.86f
            var x = 0f
            val dir = if (k % 2 == 1) 1f else -1f
            val line = arrayListOf(Offset(0f, y))
            repeat(3 + floor(r5.next() * 4).toInt()) {
                x += dir * (0.02f + r5.next() * 0.05f)
                y += (r5.next() * 2 - 1) * 0.02f
                line += Offset(x, y)
            }
            line to r5.next()
        }
        val r6 = Lcg(66)
        motes = List(70) {
            floatArrayOf(r6.next() * 6.283f, 0.15f + r6.next() * 0.9f, r6.next(), 0.5f + r6.next(), r6.next())
        }
    }
}

private class Sky(val far: ImageBitmap, val near: ImageBitmap)

private fun DrawScope.sparkle(x: Float, y: Float, r: Float, col: Color, a: Float) {
    if (a <= 0.01f || r <= 0f) return
    val c = Offset(x, y)
    drawCircle(col.a(a * 0.07f), r * 2.8f, c)
    drawCircle(col.a(a * 0.16f), r * 1.4f, c)
    val k = r * 0.22f
    val l = r * 1.9f
    drawPath(Path().apply {
        moveTo(x, y - l); lineTo(x + k, y - k); lineTo(x + l, y); lineTo(x + k, y + k)
        lineTo(x, y + l); lineTo(x - k, y + k); lineTo(x - l, y); lineTo(x - k, y - k); close()
    }, col.a(a))
}

/** Dibuja la imagen cubriendo la pantalla, ampliada [zoom] veces y centrada. Con decimales: así no tiembla. */
private fun DrawScope.cover(img: ImageBitmap, zoom: Float, dx: Float, dy: Float, alpha: Float) {
    val s = max(size.width / img.width, size.height / img.height) * zoom
    translate(size.width / 2 + dx, size.height / 2 + dy) {
        scale(s, s, Offset.Zero) {
            drawImage(img, Offset(-img.width / 2f, -img.height / 2f), alpha = clamp01(alpha))
        }
    }
}

/** La misma imagen de [cover], como pincel. */
private fun DrawScope.coverBrush(img: ImageBitmap, zoom: Float, dy: Float): Brush {
    val s = max(size.width / img.width, size.height / img.height) * zoom
    val shader = ImageShader(img)
    shader.setLocalMatrix(android.graphics.Matrix().apply {
        setScale(s, s)
        postTranslate(size.width / 2 - img.width * s / 2, size.height / 2 + dy - img.height * s / 2)
    })
    return ShaderBrush(shader)
}

/** Sonido de la entrada. Sigue el volumen del sistema: en silencio o vibración no suena. */
private class IntroSound {
    private var player: MediaPlayer? = null
    private var released = false

    fun prepare(context: android.content.Context) {
        val made = runCatching {
            val attrs = AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_ASSISTANCE_SONIFICATION)
                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build()
            MediaPlayer.create(context, R.raw.rover_intro, attrs, AudioManager.AUDIO_SESSION_ID_GENERATE)
        }.getOrNull() ?: return
        synchronized(this) { if (released) made.release() else player = made }
    }

    fun start() = synchronized(this) { runCatching { player?.start() }; Unit }

    fun release() = synchronized(this) {
        released = true
        runCatching { player?.release() }
        player = null
    }
}

@OptIn(ExperimentalTextApi::class)
@Composable
fun RoverIntro(onFinished: () -> Unit) {
    val context = LocalContext.current.applicationContext
    val time = remember { Animatable(0f) }
    val model = remember { IntroModel() }
    val sound = remember { IntroSound() }
    val measurer = rememberTextMeasurer()
    val tagline = stringResource(R.string.rover_intro_tagline)
    val sky = Sky(
        ImageBitmap.imageResource(R.drawable.rover_nebula), ImageBitmap.imageResource(R.drawable.rover_mist)
    )
    // La entrada va siempre en el oro de Rover; al aterrizar, la marca toma la paleta elegida
    val palette = riftColors()
    val gold = RiftColors(GoldWhite, GoldLight, Gold, GoldDeep, Ember, GoldWhite, palette.halo)

    DisposableEffect(Unit) {
        IntroGuard.begin()
        onDispose {
            sound.release()
            IntroGuard.end()
        }
    }
    // El cielo es oscuro aun en modo día: los íconos del sistema van claros mientras dura
    val view = LocalView.current
    val dark = LocalDarkTheme.current.isDarkTheme()
    DisposableEffect(dark) {
        val bars = (view.context as? Activity)?.window?.let { WindowCompat.getInsetsController(it, view) }
        fun light(icons: Boolean) {
            bars?.isAppearanceLightStatusBars = !icons
            bars?.isAppearanceLightNavigationBars = !icons
        }
        light(true)
        view.post { light(true) }
        onDispose { light(dark) }
    }
    LaunchedEffect(Unit) {
        if (roverIntroSoundEnabled) {
            withContext(Dispatchers.IO) { sound.prepare(context) }
            sound.start()
        }
        time.animateTo(LAND, tween((LAND * 1000).toInt(), easing = LinearEasing))
        IntroGuard.covers = false // la portada aparece detrás
        time.animateTo(TOTAL, tween(((TOTAL - LAND) * 1000).toInt(), easing = LinearEasing))
        onFinished()
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onFinished
            )
    ) {
        Canvas(
            Modifier
                .fillMaxSize()
                .graphicsLayer { alpha = 1f - easeInOut(seg(time.value, LAND, TOTAL - 0.05f)) }
        ) { drawIntro(time.value, model, sky, gold.halo, measurer, tagline) }
        Canvas(Modifier.fillMaxSize()) { drawLanding(time.value, gold, palette) }
    }
}

/** Medidas comunes: la marca formada queda en [markCenter] con alto [mark]. */
private val DrawScope.unit get() = min(size.width, size.height * 0.6f)
private val DrawScope.mark get() = unit * 0.86f
private val DrawScope.markCenter get() = Offset(size.width / 2, size.height * 0.44f - unit * 0.10f)

private fun DrawScope.drawLanding(t: Float, gold: RiftColors, palette: RiftColors) {
    if (t < LAND) return
    val spot = RiftSpot.center
    val k = easeInOut(seg(t, LAND, TOTAL - 0.08f))
    val colors = gold.towards(palette, k)
    if (spot == null || RiftSpot.height <= 0f) {
        return drawRift(markCenter, mark, colors, 1f) { 1f - k }
    }
    drawRift(
        Offset(markCenter.x + (spot.x - markCenter.x) * k, markCenter.y + (spot.y - markCenter.y) * k),
        mark + (RiftSpot.height - mark) * k, colors
    )
}

/** Se rasga desde el centro hacia los extremos, de un golpe y con un rebote corto. */
private fun gap(y: Float, t: Float): Float {
    val q = clamp01((t - BOOM - abs(y) * 2 * 0.20f) / 0.30f)
    return if (q <= 0f) 0f else easeOut(q) * (1f + 0.10f * sin(q * PI.toFloat()))
}

@OptIn(ExperimentalTextApi::class)
private fun DrawScope.drawIntro(t: Float, m: IntroModel, sky: Sky, glow: ImageBitmap, measurer: TextMeasurer, tagline: String) {
    val w = size.width
    val h = size.height
    val u = unit
    val cx = w / 2
    val big = h * 1.02f
    val heart = Offset(cx, h * 0.5f + RoverMark.HEART * big) // de donde sale el estallido
    val after = max(0f, t - BOOM)
    val open = after > 0f
    val suck = if (open) 0f else easeIn(seg(t, 0.70f, BOOM))
    val punch = if (open) exp(-after * 4.2f) else 0f
    val quake = if (open) exp(-after * 5f) * u * 0.030f else 0f

    drawRect(Night)
    translate(sin(t * 97) * quake, cos(t * 83) * quake) {
        // 1. la nebulosa: dos capas a distinta velocidad
        val seen = easeOut(seg(t, 0f, 0.7f))
        val zoom = 1.10f + 0.035f * t - 0.05f * suck + 0.16f * punch
        val drift = -t * u * 0.006f
        cover(sky.far, zoom, 0f, drift, seen)
        cover(
            sky.near, 1.22f + 0.075f * t - 0.10f * suck + 0.34f * punch,
            sin(t * 0.5f) * u * 0.02f, -t * u * 0.020f, seen * 0.75f
        )
        if (suck > 0f) drawRect(Color.Black.a(0.55f * suck), Offset(-u * 0.1f, -u * 0.1f), Size(w + u * 0.2f, h + u * 0.2f))

        // ondas de choque: deforman la nebulosa a su paso
        if (open) for ((delay, speed, force) in Waves) {
            val k = after - delay
            if (k <= 0f || k > 1f) continue
            val r = u * speed * easeOut(k)
            val al = force * (1 - k).pow(1.4f)
            val band = min(r, u * 0.075f * (1 - k) + 2f)
            val mid = r - band / 2
            if (mid > 1f) {
                // un aro pintado con la nebulosa un poco más grande: parece que la onda la dobla
                drawCircle(
                    coverBrush(sky.far, zoom * 1.14f, drift), mid, heart, clamp01(al * 1.3f), Stroke(band)
                )
                drawCircle(GoldLight.a(0.18f * al), mid, heart, style = Stroke(band))
                drawCircle(GoldWhite.a(0.40f * al), r - band * 0.12f, heart, style = Stroke(band * 0.24f))
            }
            drawCircle(GoldWhite.a(0.85f * al), r, heart, style = Stroke(u * 0.004f))
        }

        // estrellas: el punto de luz las atrae y el estallido las empuja
        val front = u * 1.9f * easeOut(clamp01(after))
        for (s in m.sky) {
            val x = s[0] * w
            val y = s[1] * h
            val d = hypot(x - heart.x, y - heart.y) + 1f
            val nx = (x - heart.x) / d
            val ny = (y - heart.y) / d
            val push = if (open) clamp01((front - d) / (u * 0.25f) + 0.5f) * exp(-after * 1.6f) * u * 0.16f else 0f
            val move = push - suck * min(d * 0.55f, u * 0.20f)
            val a = seg(t, 0.05f + s[0] * 0.3f, 0.8f) * (0.55f + 0.45f * sin(t * s[4] * 2 + s[3]))
            val at = Offset(x + nx * move, y + ny * move)
            val tail = (suck * 0.10f + punch * 0.16f) * u * s[2]
            if (tail > u * 0.006f) {
                val end = Offset(at.x + nx * tail, at.y + ny * tail)
                drawLine(Brush.linearGradient(listOf(GoldLight.a(0.7f * a), GoldLight.a(0f)), at, end), at, end, u * 0.0028f * s[2])
            }
            sparkle(at.x, at.y, s[2] * u * 0.0048f, if (s[4] > 1.7f) GoldWhite else GoldLight, a * 0.9f)
        }

        // la luz se junta en un punto
        val point = if (open) 0f else easeIn(seg(t, 0.80f, BOOM))
        if (point > 0f) {
            val r = u * (0.30f - 0.22f * point)
            drawCircle(
                Brush.radialGradient(0f to GoldWhite.a(point), 0.25f to Gold.a(0.5f * point), 1f to Gold.a(0f), center = heart, radius = r),
                r, heart
            )
            val l = u * 0.55f * point
            drawPath(Path().apply {
                moveTo(cx, heart.y - l); lineTo(cx + u * 0.004f, heart.y)
                lineTo(cx, heart.y + l); lineTo(cx - u * 0.004f, heart.y); close()
            }, GoldWhite.a(0.9f * point))
        }
        // sombra bajo el nombre, detrás de la marca
        val shade = seg(t, 2.95f, 3.65f)
        if (shade > 0f) {
            val at = Offset(cx, markCenter.y + mark * 0.5f + u * 0.21f)
            drawCircle(Brush.radialGradient(listOf(Night.a(0.62f * shade), Night.a(0f)), at, u * 0.62f), u * 0.62f, at)
        }
        if (open) drawTear(t, after, m, glow, u, cx, big, heart)
    }
    drawName(t, u, cx, measurer, tagline)
}

private val Waves = listOf(Triple(0f, 1.9f, 1f), Triple(0.13f, 1.5f, 0.75f))

/** La grieta: se abre a pantalla completa y luego se condensa en la marca. */
private fun DrawScope.drawTear(
    t: Float, after: Float, m: IntroModel, glow: ImageBitmap, u: Float, cx: Float, big: Float, heart: Offset,
) {
    val w = size.width
    val h = size.height
    val con = easeInOut(seg(t, 2.15f, 2.95f))
    val end = markCenter
    val center = Offset(cx, h * 0.5f + (end.y - h * 0.5f) * con)
    val mh = big + (mark - big) * con
    val wide = 1.12f - 0.12f * con
    val core = Offset(cx, center.y + RoverMark.HEART * mh)

    val br = easeOut(seg(after, 0.05f, 0.40f)) * (1 - seg(t, 2.05f, 2.5f))
    if (br > 0.01f) for ((line, ph) in m.branches) {
        val k = clamp01(br * 1.3f - ph * 0.3f)
        val p = Path()
        line.forEachIndexed { i, q ->
            if (i == 0) p.moveTo(cx, h * 0.5f + q.y * big) else p.lineTo(cx + q.x * k * w * 1.6f, h * 0.5f + q.y * big)
        }
        drawPath(p, Gold.a(0.6f * k * br), style = Stroke(u * 0.0028f))
    }
    val gl = (1 - 0.55f * con) * clamp01(after * 9)
    val pulse = 1 + 0.05f * sin(t * 9)
    halo(core, mh * 0.30f * pulse, mh * 0.62f, gl)
    halo(core, mh * 0.46f * pulse, mh * 0.14f, gl * 0.9f)

    val ra = exp(-after * 1.7f) * clamp01(after * 12) + 0.55f * bell(t, 2.55f, 2.95f, 3.5f)
    if (ra > 0.01f) for (r in m.rays) {
        val len = u * r[1] * (0.5f + 1.1f * easeOut(clamp01(after * 1.5f)))
        val tip = Offset(core.x + cos(r[0]) * len, core.y + sin(r[0]) * len)
        drawLine(Brush.linearGradient(listOf(GoldLight.a(0.55f * ra * r[2]), Gold.a(0f)), core, tip), core, tip, u * 0.005f * r[2])
    }

    if (t < LAND) {
        val path = RoverMark.path(center, mh) { y -> wide * gap(y, t) }
        drawHalo(glow, center, mh, wide * gap(0f, t), Ember, (0.85f - 0.23f * con) * clamp01(after * 5))
        drawPath(path, Brush.radialGradient(
            0f to GoldWhite, 0.28f to GoldLight, 0.62f to Gold, 1f to GoldDeep, center = core, radius = mh * 0.52f
        ))
        drawPath(path, GoldWhite.a(0.95f), style = Stroke(u * (0.0045f - 0.002f * con)))
    }

    // esquirlas del cielo
    val f = seg(after, 0f, 1.25f)
    if (f < 1f) for (s in m.shards) {
        val e = easeOut(f)
        val x = cx + s[0] * (0.02f + e * s[2]) * w * 1.15f
        val y = h * 0.5f + s[1] * h * 0.9f + s[3] * e * u * 0.5f + f * f * u * 0.12f
        val z = u * s[4] * (1 + f * 0.8f)
        val an = s[5] + s[6] * f
        val p = Path().apply {
            moveTo(x + cos(an) * z * 2f, y + sin(an) * z * 2f)
            lineTo(x + cos(an + 2.2f) * z * 0.9f, y + sin(an + 2.2f) * z * 0.9f)
            lineTo(x + cos(an - 2.5f) * z * 1.1f, y + sin(an - 2.5f) * z * 1.1f)
            close()
        }
        val al = (1 - f).pow(1.2f)
        drawPath(p, (if (s[7] > 0.55f) Gold else Shadow).a(al * 0.9f))
        drawPath(p, GoldLight.a(al), style = Stroke(u * 0.0018f))
    }

    val flash = exp(-after * 7f)
    if (flash > 0.01f) drawRect(
        Brush.radialGradient(
            0f to GoldWhite.a(flash), 0.35f to GoldLight.a(0.75f * flash), 1f to Ember.a(0.25f * flash),
            center = heart, radius = h * 0.75f
        ), Offset(-u * 0.1f, -u * 0.1f), Size(w + u * 0.2f, h + u * 0.2f)
    )

    val mo = seg(t, BOOM + 0.05f, 4.4f)
    if (mo > 0f && mo < 1f) for (q in m.motes) {
        val d = easeOut(clamp01(mo * 1.3f - q[4] * 0.3f)) * u * q[1]
        sparkle(
            core.x + cos(q[0]) * d, core.y + sin(q[0]) * d * 1.3f - mo * u * 0.10f * q[2], u * 0.0042f * q[3],
            if (q[2] > 0.6f) GoldWhite else Gold, (1 - mo) * clamp01(d / (u * 0.30f) - 0.35f)
        )
    }
    val k = seg(t, 2.90f, 3.55f)
    if (k > 0f && k < 1f) drawCircle(
        GoldLight.a(0.5f * (1 - k) * (1 - k)), u * (0.30f + 0.55f * easeOut(k)), end, style = Stroke(u * 0.006f * (1 - k) + 1f)
    )
}

private fun DrawScope.halo(c: Offset, rx: Float, ry: Float, a: Float) {
    if (rx < 1f || ry < 1f || a <= 0.01f) return
    translate(c.x, c.y) {
        scale(1f, ry / rx, Offset.Zero) {
            drawCircle(
                Brush.radialGradient(
                    0f to Ember.a(0.50f * a), 0.4f to Gold.a(0.24f * a), 1f to Gold.a(0f), center = Offset.Zero, radius = rx
                ), rx, Offset.Zero
            )
        }
    }
}

@OptIn(ExperimentalTextApi::class)
private fun DrawScope.drawName(t: Float, u: Float, cx: Float, measurer: TextMeasurer, tagline: String) {
    val name = seg(t, 2.95f, 3.65f)
    if (name <= 0f) return
    val fs = u * 0.17f
    val base = markCenter.y + mark * 0.5f + u * 0.23f
    val lay = measurer.measure(
        "ROVER", TextStyle(fontFamily = RoverSerif, fontWeight = FontWeight.Bold, fontSize = fs.toSp(), letterSpacing = 0.12.em)
    )
    val tw = lay.size.width - fs * 0.12f
    val half = easeInOut(name) * (tw / 2 + fs * 0.2f)
    val sh = -0.3f + 1.7f * seg(t, 3.25f, 4.05f)
    clipRect(cx - half, base - fs * 1.3f, cx + half, base + fs * 0.5f) {
        drawText(
            lay, topLeft = Offset(cx - tw / 2, base - lay.firstBaseline), brush = Brush.linearGradient(
                0f to Gold, clamp01(sh - 0.14f) to Gold, clamp01(sh) to GoldWhite, clamp01(sh + 0.14f) to Gold, 1f to Gold,
                start = Offset.Zero, end = Offset(tw, fs)
            )
        )
    }
    val sub = seg(t, 3.4f, 3.8f)
    if (sub > 0f) {
        val line = measurer.measure(tagline, TextStyle(fontFamily = RoverSans, fontSize = (u * 0.036f).toSp(), color = GoldLight))
        drawText(line, topLeft = Offset(cx - line.size.width / 2f, base + u * 0.085f - line.firstBaseline), alpha = 0.85f * sub)
    }
}
