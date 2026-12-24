package com.junkfood.seal.ui.page.intro

import android.media.AudioAttributes
import android.media.AudioManager
import android.media.MediaPlayer
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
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
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.em
import com.junkfood.seal.R
import com.junkfood.seal.ui.theme.RoverSerif
import com.junkfood.seal.util.PreferenceUtil.getBoolean
import com.junkfood.seal.util.PreferenceUtil.updateBoolean
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin

/*
 * Rover · animación de entrada (4,7 s, toque para saltar):
 * 1. una fisura quebrada cruza la pantalla de arriba abajo; 2. se rompe en cinco cortes afilados
 * (dos arriba, el grande en medio, dos abajo) con sonido de vidrio; 3. destello con rayos;
 * 4. las partículas forman la marca de cinco cortes; 5. aparece ROVER.
 * La vista previa (tools/intro_preview.html) usa la misma matemática.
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

private const val TOTAL = 4.7f
private const val PI_F = PI.toFloat()
private const val MARK_W = 0.86f

private val Night = Color(0xFF050506)
private val GoldWhite = Color(0xFFFFF6E6)
private val GoldLight = Color(0xFFF6E3C6)
private val Gold = Color(0xFFD9B98A)
private val GoldDeep = Color(0xFF9A7442)

private fun clamp01(x: Float) = x.coerceIn(0f, 1f)
private fun Color.a(alpha: Float) = copy(alpha = clamp01(alpha))
private fun seg(t: Float, a: Float, b: Float) = clamp01((t - a) / (b - a))
private fun easeOut(x: Float) = 1f - (1f - x).pow(3)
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

/**
 * Un corte de la marca. c = centro, hh = medio alto, b = medio ancho del cuerpo (altura total = 1).
 * left/right = púas de cada lado, en pares: posición (-1..1) y largo.
 */
private class Cut(
    val c: Float, val hh: Float, val b: Float, val left: FloatArray, val right: FloatArray
) {
    val reach: Float =
        max(left.filterIndexed { i, _ -> i % 2 == 1 }.max(), right.filterIndexed { i, _ -> i % 2 == 1 }.max())
}

private val Cuts = listOf(
    Cut(-0.405f, 0.074f, 0.019f,
        floatArrayOf(-0.42f, 0.034f, 0.10f, 0.088f, 0.55f, 0.030f),
        floatArrayOf(-0.15f, 0.074f, 0.34f, 0.036f)),
    Cut(-0.232f, 0.079f, 0.025f,
        floatArrayOf(-0.50f, 0.040f, -0.02f, 0.150f, 0.40f, 0.062f),
        floatArrayOf(-0.30f, 0.050f, 0.14f, 0.132f, 0.62f, 0.036f)),
    Cut(0f, 0.134f, 0.043f,
        floatArrayOf(-0.62f, 0.050f, -0.24f, 0.110f, 0.03f, 0.300f, 0.36f, 0.092f, 0.70f, 0.040f),
        floatArrayOf(-0.46f, 0.072f, -0.05f, 0.285f, 0.22f, 0.125f, 0.58f, 0.052f)),
    Cut(0.232f, 0.079f, 0.025f,
        floatArrayOf(-0.60f, 0.034f, -0.12f, 0.126f, 0.34f, 0.052f),
        floatArrayOf(-0.36f, 0.058f, 0.04f, 0.155f, 0.48f, 0.042f)),
    Cut(0.405f, 0.074f, 0.019f,
        floatArrayOf(-0.30f, 0.036f, 0.12f, 0.076f),
        floatArrayOf(-0.52f, 0.028f, -0.08f, 0.090f, 0.44f, 0.032f)),
)
private val CutStart = floatArrayOf(1.06f, 0.90f, 0.74f, 0.94f, 1.10f)

/** Un lado del corte, de arriba abajo: púas finas y valles en ángulo. */
private fun side(cut: Cut, list: FloatArray, dir: Float, open: Float): List<Offset> {
    val pts = ArrayList<Offset>()
    fun add(x: Float, y: Float) { pts += Offset(dir * x * open, cut.c + y * cut.hh) }
    fun body(y: Float) = cut.b * (1f - abs(y)).coerceAtLeast(0f).pow(0.6f)
    val n = list.size / 2
    add(0f, -1f)
    for (i in 0 until n) {
        val y = list[i * 2]
        val len = list[i * 2 + 1]
        val prev = if (i > 0) list[i * 2 - 2] else -1f
        val next = if (i < n - 1) list[i * 2 + 2] else 1f
        val y0 = y - min(0.16f, (y - prev) * 0.45f)
        val y1 = y + min(0.16f, (next - y) * 0.45f)
        val base = body(y)
        val tip = base + (len - base) * open.pow(1.6f) // las púas se estiran al final
        val neck = base + (tip - base) * 0.26f
        add(body(y0), y0)
        add(neck, y0 + (y - y0) * 0.66f)
        add(tip * 1.12f, y)
        add(neck, y1 - (y1 - y) * 0.66f)
        add(body(y1), y1)
    }
    add(0f, 1f)
    return pts
}

private fun outline(cut: Cut, open: Float) =
    side(cut, cut.left, -1f, open) + side(cut, cut.right, 1f, open).asReversed()

private fun Path.addCut(cut: Cut, cx: Float, cy: Float, w: Float, h: Float, open: Float) {
    val tall = 0.55f + 0.45f * open
    outline(cut, open).forEachIndexed { i, p ->
        val x = cx + p.x * w
        val y = cy + (cut.c + (p.y - cut.c) * tall) * h
        if (i == 0) moveTo(x, y) else lineTo(x, y)
    }
    close()
}

private fun inside(poly: List<Offset>, x: Float, y: Float): Boolean {
    var hit = false
    var j = poly.size - 1
    for (i in poly.indices) {
        val a = poly[i]
        val b = poly[j]
        if ((a.y > y) != (b.y > y) && x < (b.x - a.x) * (y - a.y) / (b.y - a.y) + a.x) hit = !hit
        j = i
    }
    return hit
}

private class IntroModel {
    val dots: List<FloatArray>
    val sky: List<FloatArray>
    val rays: List<FloatArray>
    val kids: List<FloatArray>
    val fissure: List<Offset>
    val branches: List<Pair<List<Offset>, Float>>

    init {
        val polys = Cuts.map { outline(it, 1f) }
        val r0 = Lcg(77)
        val d = ArrayList<FloatArray>()
        var guard = 0
        while (d.size < 900 && guard++ < 90000) {
            val x = (r0.next() * 2 - 1) * 0.31f
            val y = r0.next() - 0.5f
            if (polys.any { inside(it, x, y) }) d += floatArrayOf(x, y, r0.next(), r0.next(), r0.next())
        }
        dots = d
        val r1 = Lcg(5)
        sky = List(80) { floatArrayOf(r1.next(), r1.next(), 0.4f + r1.next(), r1.next() * 6.28f, 0.6f + r1.next() * 1.6f) }
        val r2 = Lcg(9)
        rays = List(56) { floatArrayOf(r2.next() * 6.283f, 0.35f + r2.next() * 0.75f, 0.5f + r2.next()) }
        val r3 = Lcg(21)
        kids = List(14) { floatArrayOf(r3.next() * 6.283f, 0.35f + r3.next() * 0.6f, 0.5f + r3.next(), r3.next() * 6.28f) }
        val r4 = Lcg(314)
        fissure = List(47) { i -> Offset((r4.next() * 2 - 1) * 0.016f * (if (i % 2 == 1) 1f else 0.4f), i / 46f - 0.5f) }
        val r5 = Lcg(808)
        branches = List(22) { k ->
            var y = (r5.next() - 0.5f) * 0.92f
            var x = 0f
            val dir = if (k % 2 == 1) 1f else -1f
            val line = arrayListOf(Offset(0f, y))
            repeat(3 + floor(r5.next() * 4).toInt()) {
                x += dir * (0.02f + r5.next() * 0.06f)
                y += (r5.next() * 2 - 1) * 0.022f
                line += Offset(x, y)
            }
            line to r5.next()
        }
    }
}

private fun DrawScope.sparkle(x: Float, y: Float, r: Float, col: Color, a: Float) {
    if (a <= 0.01f || r <= 0f) return
    val c = Offset(x, y)
    drawCircle(Brush.radialGradient(listOf(col.a(a * 0.5f), col.a(0f)), c, r * 3f), r * 3f, c)
    val k = r * 0.28f
    val l = r * 1.7f
    drawPath(Path().apply {
        moveTo(x, y - l); lineTo(x + k, y - k); lineTo(x + l, y); lineTo(x + k, y + k)
        lineTo(x, y + l); lineTo(x - k, y + k); lineTo(x - l, y); lineTo(x - k, y - k); close()
    }, col.a(a))
}

private fun DrawScope.glow(x: Float, y: Float, rx: Float, ry: Float, a: Float) {
    if (rx < 1f || ry < 1f || a <= 0.01f) return
    translate(x, y) {
        scale(1f, ry / rx, Offset.Zero) {
            drawCircle(
                Brush.radialGradient(
                    0f to Gold.a(0.55f * a), 0.45f to Gold.a(0.22f * a), 1f to Gold.a(0f),
                    center = Offset.Zero, radius = rx
                ), rx, Offset.Zero
            )
        }
    }
}

private fun DrawScope.cutGlow(cut: Cut, cx: Float, cy: Float, w: Float, h: Float, open: Float, a: Float) {
    val y = cy + cut.c * h
    glow(cx, y, (cut.b * 2.6f + 0.03f) * w * open, cut.hh * 1.25f * h, a)
    glow(cx, y, cut.reach * 1.15f * w * open, cut.hh * 0.45f * h, a * 0.8f)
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

    DisposableEffect(Unit) { onDispose { sound.release() } }
    LaunchedEffect(Unit) {
        if (roverIntroSoundEnabled) {
            withContext(Dispatchers.IO) { sound.prepare(context) }
            sound.start()
        }
        time.animateTo(TOTAL, tween((TOTAL * 1000).toInt(), easing = LinearEasing))
        onFinished()
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .graphicsLayer { alpha = 1f - seg(time.value, 4.35f, TOTAL) }
            .background(Night)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onFinished
            )
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) { drawIntro(time.value, model, measurer, tagline) }
    }
}

@OptIn(ExperimentalTextApi::class)
private fun DrawScope.drawIntro(t0: Float, m: IntroModel, measurer: TextMeasurer, tagline: String) {
    val t = t0 - 0.5f // del destello en adelante
    val w = size.width
    val h = size.height
    val u = min(w, h * 0.6f)
    val cx = w / 2
    val cy = h * 0.44f
    drawRect(
        Brush.radialGradient(
            listOf(Color(60, 44, 20).a(0.85f), Color.Transparent), Offset(cx, cy), max(w, h) * 0.7f
        )
    )

    val skyA = seg(t0, 0.05f, 0.9f)
    for (q in m.sky) {
        val tw = 0.5f + 0.5f * sin(t0 * q[4] * 2 + q[3])
        sparkle(q[0] * w, q[1] * h, q[2] * u * 0.0045f, GoldLight, skyA * tw * 0.7f)
    }

    val close = easeInOut(seg(t0, 1.80f, 2.04f))
    if (close < 1f) {
        val quake = bell(t0, 0.72f, 0.80f, 1.25f) * u * 0.012f
        translate(sin(t0 * 97) * quake, cos(t0 * 83) * quake) { drawCrack(t0, close, m, u, cx) }
    }

    // 3. destello con rayos
    val flash = bell(t, 1.38f, 1.55f, 2.0f)
    if (flash > 0f) {
        for (ray in m.rays) {
            val len = u * ray[1] * (0.3f + flash)
            drawLine(
                GoldLight.a(0.55f * flash * ray[2] / 1.5f), Offset(cx, cy),
                Offset(cx + cos(ray[0]) * len, cy + sin(ray[0]) * len), strokeWidth = u * 0.004f * ray[2]
            )
        }
        drawRect(
            Brush.radialGradient(
                0f to GoldWhite.a(flash), 0.3f to Gold.a(0.6f * flash), 1f to GoldDeep.a(0f),
                center = Offset(cx, cy), radius = u * 0.6f * (0.4f + flash)
            )
        )
    }

    // 4. las partículas forman la marca
    val mark = u * 0.80f
    val by = cy - u * 0.10f * easeInOut(seg(t, 2.85f, 3.5f))
    val form = seg(t, 1.5f, 2.55f)
    val solid = easeOut(seg(t, 2.3f, 2.85f))
    if (form > 0f && solid < 1f) for (d in m.dots) {
        val k = easeInOut(clamp01((form - d[2] * 0.25f) / 0.75f))
        val ang = d[3] * 6.283f
        val far = u * (0.25f + 0.45f * d[4]) * (1 - k) * min(1f, form * 4f)
        val x = (cx + cos(ang) * far) * (1 - k) + (cx + d[0] * mark * MARK_W) * k
        val y = (cy + sin(ang) * far) * (1 - k) + (by + d[1] * mark) * k
        drawCircle(
            (if (d[4] > 0.7f) GoldWhite else Gold).a((0.35f + 0.65f * d[4]) * (1 - solid) * min(1f, form * 3f)),
            u * 0.0028f * (0.6f + d[2]), Offset(x, y)
        )
    }
    val ring = easeOut(seg(t, 2.2f, 3.0f))
    if (ring > 0f) {
        val rr = mark * 0.56f
        drawArc(
            GoldLight.a(0.4f * ring), -171f, 342f * ring, false,
            Offset(cx - rr, by - rr), Size(rr * 2, rr * 2), style = Stroke(u * 0.0016f)
        )
        val sa = -PI_F * 0.95f + PI_F * 1.9f * ring
        sparkle(cx + cos(sa) * rr, by + sin(sa) * rr, u * 0.012f, GoldWhite, ring)
        sparkle(cx + cos(-2.2f) * rr, by + sin(-2.2f) * rr, u * 0.008f, GoldLight, ring * 0.8f)
    }
    if (solid > 0f) {
        val pulse = 1 + 0.04f * sin((t - 2.3f) * 7) * (1 - seg(t, 2.9f, 3.4f))
        val mh = mark * (0.94f + 0.06f * solid) * pulse
        for (cut in Cuts) cutGlow(cut, cx, by, mh * MARK_W, mh, 1f, 0.9f * solid)
        val p = Path().apply { for (cut in Cuts) addCut(cut, cx, by, mh * MARK_W, mh, 1f) }
        drawPath(
            p, Brush.linearGradient(
                0f to GoldDeep.a(solid), 0.45f to GoldWhite.a(solid), 1f to GoldDeep.a(solid),
                start = Offset(cx - mark * 0.3f, by - mark * 0.5f), end = Offset(cx + mark * 0.3f, by + mark * 0.5f)
            )
        )
    }
    val fly = seg(t, 2.75f, 4.0f)
    if (fly > 0f) for (kd in m.kids) {
        val dist = easeOut(fly) * u * kd[1]
        val tw = 0.6f + 0.4f * abs(cos(t * 9 + kd[3]))
        sparkle(
            cx + cos(kd[0]) * dist, by + sin(kd[0]) * dist - fly * u * 0.12f,
            u * 0.010f * kd[2] * tw, GoldWhite, min(1f, fly * 3) * (1 - fly * 0.7f)
        )
    }

    // 5. el nombre se descubre de izquierda a derecha, con un brillo que lo recorre
    val name = seg(t, 2.7f, 3.45f)
    if (name > 0f) {
        val fs = u * 0.17f
        val lay = measurer.measure(
            "ROVER",
            TextStyle(
                fontFamily = RoverSerif, fontWeight = FontWeight.Bold, fontSize = fs.toSp(),
                letterSpacing = 0.12.em, shadow = Shadow(Gold.a(0.7f), Offset.Zero, u * 0.033f)
            )
        )
        val tw = lay.size.width - fs * 0.12f // sin el espacio después de la última letra
        val left = cx - tw / 2
        val ty = by + mark * 0.5f + u * 0.24f
        val top = ty - lay.firstBaseline
        val sh = -0.4f + 1.8f * seg(t, 3.1f, 3.85f)
        clipRect(left - fs * 0.2f, ty - fs * 1.3f, left - fs * 0.2f + (tw + fs * 0.4f) * easeInOut(name), ty + fs * 0.45f) {
            drawText(
                lay, topLeft = Offset(left, top), brush = Brush.linearGradient(
                    0f to GoldDeep,
                    clamp01(sh - 0.14f) to Gold,
                    clamp01(sh) to GoldWhite,
                    clamp01(sh + 0.14f) to Gold,
                    1f to GoldDeep,
                    start = Offset.Zero, end = Offset(tw, fs)
                )
            )
        }
        val sub = seg(t, 3.15f, 3.6f)
        if (sub > 0f) {
            val ss = u * 0.030f
            val sl = measurer.measure(
                tagline,
                TextStyle(fontWeight = FontWeight.SemiBold, fontSize = ss.toSp(), letterSpacing = 0.35.em, color = GoldLight)
            )
            drawText(
                sl, topLeft = Offset(cx - (sl.size.width - ss * 0.35f) / 2, ty + u * 0.08f - sl.firstBaseline),
                alpha = 0.8f * sub
            )
        }
    }
}

/** Partes 1 y 2: la fisura que cruza la pantalla y los cinco cortes que se abren. */
private fun DrawScope.drawCrack(t0: Float, close: Float, m: IntroModel, u: Float, cx: Float) {
    val w = size.width
    val cy = size.height * 0.5f
    val ch = size.height * 1.03f
    val cw = u * 1.2f
    val run = easeOut(seg(t0, 0.12f, 0.72f))
    val fis = min(1f, run * 4) * (1 - close)
    if (fis > 0.01f) {
        val p = Path()
        var on = false
        for (q in m.fissure) if (abs(q.y) <= 0.5f * run + 0.01f) {
            if (on) p.lineTo(cx + q.x * u, cy + q.y * ch) else p.moveTo(cx + q.x * u, cy + q.y * ch)
            on = true
        }
        drawPath(p, Gold.a(0.10f * fis), style = Stroke(u * 0.030f))
        drawPath(p, Gold.a(0.25f * fis), style = Stroke(u * 0.012f))
        drawPath(p, GoldWhite.a(0.95f * fis), style = Stroke(u * 0.004f))
        if (run < 1f) for (s in floatArrayOf(-1f, 1f))
            sparkle(cx, cy + s * 0.5f * run * ch, u * 0.02f, GoldWhite, 1 - run * 0.5f)
    }
    val br = easeOut(seg(t0, 0.70f, 1.15f)) * (1 - close)
    if (br > 0.01f) for ((line, ph) in m.branches) {
        val k = clamp01(br * 1.3f - ph * 0.3f)
        val p = Path()
        line.forEachIndexed { i, q ->
            if (i == 0) p.moveTo(cx, cy + q.y * ch) else p.lineTo(cx + q.x * k * w * 1.5f, cy + q.y * ch)
        }
        drawPath(p, Gold.a(0.55f * k), style = Stroke(u * 0.0028f))
    }
    Cuts.forEachIndexed { i, cut ->
        val q = seg(t0, CutStart[i], CutStart[i] + 0.42f)
        if (q <= 0f) return@forEachIndexed
        // dos tirones: se rompe un poco y luego se abre de golpe
        val base = if (q < 0.4f) 0.30f * easeOut(q / 0.4f) else 0.30f + 0.70f * easeOut((q - 0.4f) / 0.6f)
        val open = base * (1 + 0.025f * sin(t0 * 22 + i)) * (1 - close)
        if (open < 0.01f) return@forEachIndexed
        cutGlow(cut, cx, cy, cw, ch, open, 1f)
        val mid = Offset(cx, cy + cut.c * ch)
        drawPath(
            Path().apply { addCut(cut, cx, cy, cw, ch, open) },
            Brush.radialGradient(
                0f to GoldWhite, 0.35f to GoldLight, 0.75f to Gold, 1f to GoldDeep,
                center = mid, radius = cw * (if (i == 2) 0.30f else 0.16f)
            )
        )
        // esquirlas que saltan al abrirse
        val f = seg(t0, CutStart[i] + 0.15f, CutStart[i] + 0.85f)
        if (f > 0f && f < 1f) {
            val r = Lcg(400L + i * 17)
            repeat(14) {
                val dir = if (r.next() < 0.5f) -1f else 1f
                val x = cx + dir * (0.03f + easeOut(f) * (0.10f + 0.38f * r.next())) * w
                val y = cy + (cut.c + (r.next() * 2 - 1) * cut.hh) * ch + (r.next() * 2 - 1) * f * u * 0.12f + f * f * u * 0.08f
                val z = u * (0.004f + 0.010f * r.next())
                val an = r.next() * 6.28f + f * 6
                drawPath(Path().apply {
                    moveTo(x + cos(an) * z * 1.8f, y + sin(an) * z * 1.8f)
                    lineTo(x + cos(an + 2.3f) * z * 0.7f, y + sin(an + 2.3f) * z * 0.7f)
                    lineTo(x + cos(an - 2.3f) * z * 0.7f, y + sin(an - 2.3f) * z * 0.7f)
                    close()
                }, GoldLight.a((1 - f) * (1 - close)))
            }
        }
    }
}
