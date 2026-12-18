package com.junkfood.seal.ui.page.intro

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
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
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.sin

const val ROVER_INTRO = "rover_intro_animation"

var roverIntroEnabled: Boolean
    get() = ROVER_INTRO.getBoolean(true)
    set(value) {
        ROVER_INTRO.updateBoolean(value)
    }

private val Night = Color(0xFF08080A)
private val GoldLight = Color(0xFFF6E3C6)
private val Gold = Color(0xFFD9B98A)
private val GoldDeep = Color(0xFF9A7442)

private const val TOTAL = 2900f

/** 0→1 entre [a] y [b] ms, suavizado. */
private fun seg(t: Float, a: Float, b: Float): Float {
    val x = ((t - a) / (b - a)).coerceIn(0f, 1f)
    return x * x * (3 - 2 * x)
}

/**
 * Rover · animación de entrada: una línea dorada que «resuena», estalla en anillos y
 * deja el nombre ROVER en oro sobre negro. Toque para saltar.
 */
@Composable
fun RoverIntro(onFinished: () -> Unit) {
    val time = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        time.animateTo(TOTAL, tween(TOTAL.toInt(), easing = LinearEasing))
        onFinished()
    }
    val t = time.value
    val fadeOut = 1f - seg(t, 2450f, TOTAL)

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
        Canvas(modifier = Modifier.fillMaxSize()) {
            drawResonance(t)
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            val reveal = seg(t, 1250f, 1950f)
            val shimmerX = -0.4f + 1.8f * seg(t, 1750f, 2450f)
            Text(
                text = "ROVER",
                modifier = Modifier
                    .offset(y = 92.dp)
                    .graphicsLayer {
                        alpha = reveal
                        val s = 0.92f + 0.08f * reveal
                        scaleX = s
                        scaleY = s
                    },
                style = TextStyle(
                    fontFamily = RoverSerif,
                    fontWeight = FontWeight.Bold,
                    fontSize = 44.sp,
                    letterSpacing = (22f - 12f * reveal).sp,
                    brush = Brush.linearGradient(
                        colorStops = arrayOf(
                            0f to GoldDeep,
                            (shimmerX - 0.15f).coerceIn(0f, 1f) to Gold,
                            shimmerX.coerceIn(0f, 1f) to GoldLight,
                            (shimmerX + 0.15f).coerceIn(0f, 1f) to Gold,
                            1f to GoldDeep,
                        ),
                        start = Offset(0f, 0f),
                        end = Offset(700f, 120f)
                    )
                )
            )
        }
    }
}

private fun DrawScope.drawResonance(t: Float) {
    val c = center
    val w = size.width

    // 1. Línea horizontal que nace del centro
    val lineGrow = seg(t, 0f, 380f)
    val lineFade = 1f - 0.75f * seg(t, 1300f, 1900f)
    val half = w * 0.46f * lineGrow
    if (lineGrow > 0f) {
        for ((width, alpha) in listOf(10f to 0.10f, 4f to 0.25f, 1.6f to 1f)) {
            drawLine(
                brush = Brush.horizontalGradient(
                    listOf(Color.Transparent, Gold.copy(alpha = alpha * lineFade), Color.Transparent),
                    startX = c.x - half, endX = c.x + half
                ),
                start = Offset(c.x - half, c.y),
                end = Offset(c.x + half, c.y),
                strokeWidth = width.dp.toPx() / 3f * 2f,
                cap = StrokeCap.Round
            )
        }
    }

    // 2. Onda de resonancia: sube, vibra y se recoge
    val amp = seg(t, 300f, 900f) * (1f - seg(t, 1150f, 1600f))
    if (amp > 0.001f) {
        val maxAmp = size.minDimension * 0.16f * amp
        val phase = t / 1000f * 9f
        val path = Path()
        val steps = 220
        val span = w * 0.42f
        for (i in 0..steps) {
            val u = i / steps.toFloat() * 2f - 1f            // -1..1
            val x = c.x + u * span
            val envelope = exp(-(u * u) * 9f)
            val carrier = sin(u * 38f + phase) * 0.65f + sin(u * 91f - phase * 1.7f) * 0.35f
            val spikes = 1f + 0.8f * abs(sin(u * 13f + phase * 0.5f))
            val y = c.y - carrier * spikes * envelope * maxAmp
            if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
        }
        drawPath(path, Gold.copy(alpha = 0.18f * amp), style = Stroke(width = 9.dp.toPx()), blendMode = BlendMode.Plus)
        drawPath(path, Gold.copy(alpha = 0.45f * amp), style = Stroke(width = 3.dp.toPx()), blendMode = BlendMode.Plus)
        drawPath(path, GoldLight.copy(alpha = amp), style = Stroke(width = 1.2.dp.toPx()))
    }

    // 3. Anillos que resuenan hacia afuera
    val maxR = size.maxDimension * 0.62f
    for (k in 0 until 3) {
        val start = 820f + k * 170f
        val p = seg(t, start, start + 1100f)
        if (p <= 0f || p >= 1f) continue
        val r = 24.dp.toPx() + maxR * p
        val a = (1f - p) * 0.75f
        drawCircle(
            color = Gold.copy(alpha = a * 0.25f),
            radius = r,
            center = c,
            style = Stroke(width = (8f * (1f - p) + 2f).dp.toPx())
        )
        drawCircle(
            color = GoldLight.copy(alpha = a),
            radius = r,
            center = c,
            style = Stroke(width = 1.dp.toPx())
        )
    }

    // 4. Destello de cuatro puntas (como el del ícono)
    val flare = seg(t, 900f, 1080f) * (1f - seg(t, 1080f, 1500f))
    if (flare > 0f) {
        val len = size.minDimension * 0.42f * flare
        val thin = 3.dp.toPx() * flare + 0.5f
        val star = Path().apply {
            moveTo(c.x, c.y - len)
            quadraticBezierTo(c.x + thin, c.y - thin, c.x + len, c.y)
            quadraticBezierTo(c.x + thin, c.y + thin, c.x, c.y + len)
            quadraticBezierTo(c.x - thin, c.y + thin, c.x - len, c.y)
            quadraticBezierTo(c.x - thin, c.y - thin, c.x, c.y - len)
            close()
        }
        drawCircle(
            brush = Brush.radialGradient(
                listOf(GoldLight.copy(alpha = 0.55f * flare), Color.Transparent),
                center = c, radius = len * 0.6f
            ),
            radius = len * 0.6f, center = c
        )
        drawPath(star, GoldLight.copy(alpha = flare))
    }

    // 5. Brillo residual detrás del nombre
    val glow = seg(t, 1250f, 1900f) * (1f - 0.4f * seg(t, 2100f, 2600f))
    if (glow > 0f) {
        drawCircle(
            brush = Brush.radialGradient(
                listOf(GoldDeep.copy(alpha = 0.22f * glow), Color.Transparent),
                center = Offset(c.x, c.y + 92.dp.toPx()), radius = size.minDimension * 0.5f
            ),
            radius = size.minDimension * 0.5f,
            center = Offset(c.x, c.y + 92.dp.toPx())
        )
        // pequeño sello: anillo fino con estrella (marca de Rover)
        val markR = 34.dp.toPx()
        drawCircle(Gold.copy(alpha = 0.9f * glow), radius = markR, center = c, style = Stroke(1.5.dp.toPx()))
        val s = markR * 0.55f
        val mark = Path().apply {
            val th = 2.dp.toPx()
            moveTo(c.x, c.y - s)
            quadraticBezierTo(c.x + th, c.y - th, c.x + s, c.y)
            quadraticBezierTo(c.x + th, c.y + th, c.x, c.y + s)
            quadraticBezierTo(c.x - th, c.y + th, c.x - s, c.y)
            quadraticBezierTo(c.x - th, c.y - th, c.x, c.y - s)
            close()
        }
        drawPath(mark, GoldLight.copy(alpha = glow))
        // marcas de onda a los lados del sello
        for (side in listOf(-1f, 1f)) {
            for (j in 1..4) {
                val x = c.x + side * (markR + 10.dp.toPx() + j * 7.dp.toPx())
                val h = (14 - j * 3).dp.toPx() * glow
                drawLine(
                    Gold.copy(alpha = 0.8f * glow * (1f - j * 0.18f)),
                    Offset(x, c.y - h), Offset(x, c.y + h),
                    strokeWidth = 1.6.dp.toPx(), cap = StrokeCap.Round
                )
            }
        }
    }
}
