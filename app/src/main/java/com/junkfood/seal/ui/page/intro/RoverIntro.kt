package com.junkfood.seal.ui.page.intro

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PointMode
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.junkfood.seal.ui.theme.RoverSerif
import com.junkfood.seal.util.PreferenceUtil.getBoolean
import com.junkfood.seal.util.PreferenceUtil.updateBoolean
import java.util.Random
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

const val ROVER_INTRO = "rover_intro_animation"

var roverIntroEnabled: Boolean
    get() = ROVER_INTRO.getBoolean(true)
    set(value) {
        ROVER_INTRO.updateBoolean(value)
    }

private val Night = Color(0xFF050506)
private val GoldWhite = Color(0xFFFFF6E6)
private val GoldLight = Color(0xFFF6E3C6)
private val Gold = Color(0xFFD9B98A)
private val GoldDeep = Color(0xFF9A7442)
private val GoldDim = Color(0xFF4A3A24)

private const val TOTAL = 3600f
private const val BURST = 1450f
private const val PI_F = Math.PI.toFloat()

private fun seg(t: Float, a: Float, b: Float): Float {
    val x = ((t - a) / (b - a)).coerceIn(0f, 1f)
    return x * x * (3 - 2 * x)
}

private fun lerp(a: Float, b: Float, f: Float) = a + (b - a) * f

/**
 * Marca de Rover: estrellas de cuatro puntas con lados cóncavos (espinas) apiladas en vertical.
 * y = posición vertical, hw/hh = medio ancho/alto, todo relativo a la altura total de la marca.
 */
private class Thorn(val y: Float, val hw: Float, val hh: Float)

private val MarkThorns = listOf(
    Thorn(-0.47f, 0.012f, 0.03f),
    Thorn(-0.36f, 0.05f, 0.075f),
    Thorn(-0.20f, 0.11f, 0.09f),
    Thorn(0f, 0.44f, 0.15f),
    Thorn(0.20f, 0.11f, 0.09f),
    Thorn(0.36f, 0.05f, 0.075f),
    Thorn(0.47f, 0.012f, 0.03f),
)

/** ¿El punto (x, y) — relativo a la altura de la marca — cae dentro de alguna espina? */
private fun insideMark(x: Float, y: Float): Boolean {
    if (abs(x) < 0.006f && abs(y) < 0.5f) return true // eje
    for (th in MarkThorns) {
        val dx = abs(x) / th.hw
        val dy = abs(y - th.y) / th.hh
        if (dx <= 1f && dy <= 1f && sqrt(dx) + sqrt(dy) <= 1f) return true
    }
    return false
}

/** Contorno de una espina: astroide |x|^½ + |y|^½ = 1 (puntas muy afiladas). */
private fun Path.addThorn(cx: Float, cy: Float, hw: Float, hh: Float) {
    val n = 48
    for (i in 0..n) {
        val a = i / n.toFloat() * 2f * PI_F
        val ca = cos(a)
        val sa = sin(a)
        val x = cx + hw * ca * ca * ca * ca * (if (ca < 0) -1f else 1f)
        val y = cy + hh * sa * sa * sa * sa * (if (sa < 0) -1f else 1f)
        if (i == 0) moveTo(x, y) else lineTo(x, y)
    }
    close()
}

private fun markPath(c: Offset, height: Float, spread: Float = 1f): Path = Path().apply {
    for (th in MarkThorns) {
        addThorn(c.x, c.y + th.y * height * spread, th.hw * height, th.hh * height)
    }
}

private class IntroSeeds {
    private val rnd = Random(0x50F3L)
    val sparkCount = 90
    val sparkAngle = FloatArray(sparkCount) { rnd.nextFloat() * 2f * PI_F }
    val sparkSpeed = FloatArray(sparkCount) { 0.2f + 0.8f * rnd.nextFloat() }
    val sparkDelay = FloatArray(sparkCount) { rnd.nextFloat() * 280f }
    val sparkSize = FloatArray(sparkCount) { 0.5f + rnd.nextFloat() }
    val sparkStar = BooleanArray(sparkCount) { rnd.nextFloat() < 0.4f }

    val glintCount = 40
    val glintX = FloatArray(glintCount) { rnd.nextFloat() * 2f - 1f }
    val glintY = FloatArray(glintCount) { rnd.nextFloat() * 2f - 1f }
    val glintRate = FloatArray(glintCount) { 0.006f + 0.012f * rnd.nextFloat() }
    val glintPhase = FloatArray(glintCount) { rnd.nextFloat() * 2f * PI_F }
    val glintSize = FloatArray(glintCount) { 0.6f + rnd.nextFloat() }

    val rayCount = 20
    val rayAngle = FloatArray(rayCount) { rnd.nextFloat() * 2f * PI_F }
    val rayLength = FloatArray(rayCount) { 0.45f + 0.55f * rnd.nextFloat() }
    val rayWidth = FloatArray(rayCount) { 0.5f + 0.9f * rnd.nextFloat() }

    val dotNoise = FloatArray(4096) { rnd.nextFloat() }
}

/**
 * Rover · animación de entrada (≈3,6 s, toque para saltar):
 * esfera de puntos dorados → marco de cristal con la marca de espinas → resonancia y estallido
 * de chispas → la marca se condensa y aparece ROVER en oro sobre negro.
 */
@Composable
fun RoverIntro(onFinished: () -> Unit) {
    val time = remember { Animatable(0f) }
    val seeds = remember { IntroSeeds() }
    LaunchedEffect(Unit) {
        time.animateTo(TOTAL, tween(TOTAL.toInt(), easing = LinearEasing))
        onFinished()
    }
    val t = time.value
    val fadeOut = 1f - seg(t, 3150f, TOTAL)

    Box(
        modifier = Modifier
            .fillMaxSize()
            .graphicsLayer { alpha = fadeOut }
            .background(Night)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onFinished
            ),
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) { drawIntro(t, seeds) }

        // Nombre: aparece con un temblor de distorsión dorado y luego queda nítido con un brillo
        val reveal = seg(t, 1850f, 2450f)
        val glitch = (1f - seg(t, 1850f, 2350f)) * reveal
        val jitter = if (glitch > 0.02f) sin(t * 0.21f) * 6f * glitch else 0f
        val shimmerX = -0.4f + 1.8f * seg(t, 2350f, 3100f)
        val nameStyle = TextStyle(
            fontFamily = RoverSerif,
            fontWeight = FontWeight.Bold,
            fontSize = 46.sp,
            letterSpacing = (22f - 11f * reveal).sp,
        )
        if (glitch > 0.02f) {
            Text(
                "ROVER",
                modifier = Modifier
                    .offset(x = (jitter - 3f).dp, y = 96.dp)
                    .graphicsLayer { alpha = 0.6f * glitch },
                style = nameStyle.copy(color = GoldDeep)
            )
            Text(
                "ROVER",
                modifier = Modifier
                    .offset(x = (-jitter + 3f).dp, y = 96.dp)
                    .graphicsLayer { alpha = 0.5f * glitch },
                style = nameStyle.copy(color = GoldWhite)
            )
        }
        Text(
            text = "ROVER",
            modifier = Modifier
                .offset(y = 96.dp)
                .graphicsLayer {
                    alpha = reveal
                    val s = 0.92f + 0.08f * reveal
                    scaleX = s
                    scaleY = s
                },
            style = nameStyle.copy(
                brush = Brush.linearGradient(
                    colorStops = arrayOf(
                        0f to GoldDeep,
                        (shimmerX - 0.14f).coerceIn(0f, 1f) to Gold,
                        shimmerX.coerceIn(0f, 1f) to GoldWhite,
                        (shimmerX + 0.14f).coerceIn(0f, 1f) to Gold,
                        1f to GoldDeep,
                    ),
                    start = Offset(0f, 0f),
                    end = Offset(720f, 140f)
                )
            )
        )
    }
}

private fun DrawScope.drawIntro(t: Float, s: IntroSeeds) {
    val c = center
    val minD = size.minDimension

    // Tamaños de las fases
    val orb = seg(t, 150f, 650f)                    // esfera de puntos
    val toSquare = seg(t, 650f, 1050f)              // esfera → marco redondeado
    val collapse = seg(t, 1750f, 2150f)             // marco → se recoge
    val markReveal = seg(t, 850f, 1350f)            // la marca se forma con puntos
    val solid = seg(t, 1300f, 1550f)                // la marca se vuelve sólida
    val frameSize = lerp(minD * 0.18f, minD * 0.62f, toSquare) * orb * (1f - 0.55f * collapse)
    val corner = lerp(frameSize / 2f, frameSize * 0.24f, toSquare)
    val markH = frameSize * 0.82f
    val markCenter = Offset(c.x, c.y - 18.dp.toPx() * collapse)
    val resonance = seg(t, 1100f, 1400f) * (1f - seg(t, 1650f, 2000f))

    // 1. Campo de puntos dorados (semitono) dentro del marco
    if (orb > 0f && t < 2300f) {
        val pitch = max(3.dp.toPx(), frameSize / 58f)
        val half = frameSize / 2f
        val cols = (frameSize / pitch).toInt()
        val bright = ArrayList<Offset>()
        val mid = ArrayList<Offset>()
        val dim = ArrayList<Offset>()
        val fieldFade = 1f - seg(t, 1500f, 2100f)
        for (i in 0..cols) for (j in 0..cols) {
            val px = -half + i * pitch
            val py = -half + j * pitch
            // ¿Dentro del marco (redondeado/esfera)?
            val qx = max(abs(px) - (half - corner), 0f)
            val qy = max(abs(py) - (half - corner), 0f)
            if (qx * qx + qy * qy > corner * corner) continue
            val n = s.dotNoise[(i * 61 + j * 17) and 4095]
            val inMark = markReveal > 0f && insideMark(px / markH, py / markH)
            val wave = if (inMark) sin(t * 0.03f + py * 0.05f) * resonance * 3.dp.toPx() else 0f
            val pos = Offset(markCenter.x + px + wave, markCenter.y + py)
            when {
                inMark && n < markReveal + 0.05f -> bright.add(pos)
                n < 0.18f + 0.12f * sin(t * 0.008f + n * 20f) -> mid.add(pos)
                else -> dim.add(pos)
            }
        }
        val dot = max(1.6f, pitch * 0.42f)
        drawPoints(dim, PointMode.Points, GoldDim.copy(alpha = 0.45f * fieldFade), dot, StrokeCap.Round)
        drawPoints(mid, PointMode.Points, GoldDeep.copy(alpha = 0.7f * fieldFade), dot, StrokeCap.Round)
        drawPoints(bright, PointMode.Points, GoldLight.copy(alpha = (1f - solid * 0.6f)), dot * 1.15f, StrokeCap.Round)

        // Marco de cristal (doble borde) cuando es cuadrado
        if (toSquare > 0f) {
            val a = toSquare * (1f - collapse)
            val tl = Offset(markCenter.x - half, markCenter.y - half)
            drawRoundRect(
                color = GoldDeep.copy(alpha = 0.55f * a),
                topLeft = tl, size = Size(frameSize, frameSize),
                cornerRadius = CornerRadius(corner, corner),
                style = Stroke(2.dp.toPx())
            )
            val pad = 10.dp.toPx()
            drawRoundRect(
                brush = Brush.linearGradient(
                    listOf(GoldLight.copy(alpha = 0.7f * a), Color.Transparent, Gold.copy(alpha = 0.5f * a)),
                    start = tl, end = Offset(tl.x + frameSize, tl.y + frameSize)
                ),
                topLeft = Offset(tl.x - pad, tl.y - pad), size = Size(frameSize + pad * 2, frameSize + pad * 2),
                cornerRadius = CornerRadius(corner + pad, corner + pad),
                style = Stroke(1.dp.toPx())
            )
        }
    }

    // 2. Marca sólida de espinas (oro) con resplandor; vibra al resonar
    val markAlpha = solid
    if (markAlpha > 0f) {
        val h = lerp(markH, minD * 0.30f, collapse)
        val spread = 1f + 0.06f * resonance * sin(t * 0.04f)
        val path = markPath(markCenter, h, spread)
        drawCircle(
            brush = Brush.radialGradient(
                listOf(Gold.copy(alpha = 0.28f * markAlpha), Color.Transparent),
                center = markCenter, radius = h * 0.7f
            ),
            radius = h * 0.7f, center = markCenter
        )
        drawPath(path, Gold.copy(alpha = 0.3f * markAlpha), style = Stroke(6.dp.toPx()), blendMode = BlendMode.Plus)
        drawPath(
            path,
            brush = Brush.horizontalGradient(
                listOf(GoldDeep, GoldLight, GoldWhite, GoldLight, GoldDeep).map { it.copy(alpha = markAlpha) },
                startX = markCenter.x - h * 0.44f, endX = markCenter.x + h * 0.44f
            )
        )
        drawLine(
            GoldWhite.copy(alpha = markAlpha),
            Offset(markCenter.x, markCenter.y - h * 0.5f * spread),
            Offset(markCenter.x, markCenter.y + h * 0.5f * spread),
            strokeWidth = 1.dp.toPx()
        )
    }

    // 3. Estallido: rayos, anillos, estrella de espinas y chispas
    val maxR = size.maxDimension * 0.62f
    val rays = seg(t, BURST, BURST + 140f) * (1f - seg(t, BURST + 220f, BURST + 900f))
    if (rays > 0f) {
        for (i in 0 until s.rayCount) {
            val a = s.rayAngle[i] + t * 0.0004f
            val len = size.maxDimension * 0.7f * s.rayLength[i] * seg(t, BURST, BURST + 280f)
            val halfW = s.rayWidth[i] * 4.dp.toPx()
            val dir = Offset(cos(a), sin(a))
            val nrm = Offset(-dir.y, dir.x)
            val tip = markCenter + dir * len
            val ray = Path().apply {
                moveTo(markCenter.x + nrm.x * halfW, markCenter.y + nrm.y * halfW)
                lineTo(tip.x, tip.y)
                lineTo(markCenter.x - nrm.x * halfW, markCenter.y - nrm.y * halfW)
                close()
            }
            drawPath(
                ray,
                brush = Brush.linearGradient(
                    listOf(GoldLight.copy(alpha = 0.5f * rays), Color.Transparent),
                    start = markCenter, end = tip
                ),
                blendMode = BlendMode.Plus
            )
        }
    }
    for (k in 0 until 3) {
        val start = BURST + 30f + k * 150f
        val p = seg(t, start, start + 1150f)
        if (p <= 0f || p >= 1f) continue
        val r = 24.dp.toPx() + maxR * p
        val a = (1f - p) * 0.8f
        drawCircle(Gold.copy(alpha = a * 0.2f), r, markCenter, style = Stroke((9f * (1f - p) + 2f).dp.toPx()))
        drawCircle(GoldLight.copy(alpha = a), r, markCenter, style = Stroke(1.dp.toPx()))
    }
    val flare = seg(t, BURST - 70f, BURST + 70f) * (1f - seg(t, BURST + 70f, BURST + 600f))
    if (flare > 0f) {
        val len = minD * 0.55f * flare
        drawCircle(
            brush = Brush.radialGradient(
                listOf(GoldWhite.copy(alpha = 0.75f * flare), Gold.copy(alpha = 0.15f * flare), Color.Transparent),
                center = markCenter, radius = len * 0.5f
            ),
            radius = len * 0.5f, center = markCenter
        )
        drawPath(Path().apply { addThorn(markCenter.x, markCenter.y, len, len * 0.32f) }, GoldWhite.copy(alpha = flare))
        drawPath(Path().apply { addThorn(markCenter.x, markCenter.y, len * 0.18f, len * 0.75f) }, GoldWhite.copy(alpha = flare))
    }
    for (i in 0 until s.sparkCount) {
        val start = BURST + s.sparkDelay[i]
        val p = (t - start) / 1100f
        if (p <= 0f || p >= 1f) continue
        val ease = 1f - (1f - p).pow(2)
        val dir = Offset(cos(s.sparkAngle[i]), sin(s.sparkAngle[i]))
        val dist = maxR * 0.95f * s.sparkSpeed[i] * ease
        val pos = markCenter + dir * dist
        val alpha = 1f - p
        if (s.sparkStar[i]) {
            val l = 7.dp.toPx() * s.sparkSize[i] * alpha + 1f
            drawPath(Path().apply { addThorn(pos.x, pos.y, l, l) }, GoldWhite.copy(alpha = alpha))
        } else {
            val tail = markCenter + dir * (dist * (0.8f - 0.1f * p))
            drawLine(
                brush = Brush.linearGradient(listOf(Color.Transparent, GoldLight.copy(alpha = alpha)), start = tail, end = pos),
                start = tail, end = pos,
                strokeWidth = 1.6.dp.toPx() * s.sparkSize[i], cap = StrokeCap.Round
            )
        }
    }

    // 4. Destellos que parpadean alrededor (toda la animación)
    val glintOn = seg(t, 500f, 900f) * (1f - seg(t, 2900f, 3300f))
    if (glintOn > 0f) {
        for (i in 0 until s.glintCount) {
            val tw = max(0f, sin(t * s.glintRate[i] + s.glintPhase[i]))
            val a = glintOn * tw * tw
            if (a < 0.03f) continue
            val pos = Offset(c.x + s.glintX[i] * size.width * 0.46f, c.y + 30.dp.toPx() + s.glintY[i] * minD * 0.42f)
            val l = 6.dp.toPx() * s.glintSize[i] * (0.6f + 0.4f * tw)
            drawCircle(
                brush = Brush.radialGradient(listOf(GoldLight.copy(alpha = 0.35f * a), Color.Transparent), center = pos, radius = l),
                radius = l, center = pos
            )
            drawPath(Path().apply { addThorn(pos.x, pos.y, l, l) }, GoldWhite.copy(alpha = a))
        }
    }

    // 5. Halo cálido detrás del nombre
    val glow = seg(t, 1850f, 2450f)
    if (glow > 0f) {
        val gc = Offset(c.x, c.y + 96.dp.toPx())
        drawCircle(
            brush = Brush.radialGradient(listOf(GoldDeep.copy(alpha = 0.2f * glow), Color.Transparent), center = gc, radius = minD * 0.45f),
            radius = minD * 0.45f, center = gc
        )
    }
}
