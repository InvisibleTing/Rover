package com.junkfood.seal.ui.rover

import android.graphics.RecordingCanvas
import android.graphics.RenderEffect
import android.graphics.RenderNode
import android.graphics.RuntimeShader
import android.graphics.Shader
import android.os.Build
import android.util.Log
import androidx.annotation.RequiresApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.shape.CutCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.asAndroidPath
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.draw
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.junkfood.seal.ui.common.LocalDarkTheme
import com.junkfood.seal.util.PreferenceUtil.getBoolean
import com.junkfood.seal.util.PreferenceUtil.updateBoolean

/*
 * Rover · cristal líquido (Android 13 o más nuevo). Un panel difumina lo que tiene detrás, lo deforma en el borde como
 * una lente tallada y lo ilumina. La idea viene de Shorekeeper (AETHER y Backdrop de Kyant0); esta versión es propia y
 * corta las esquinas en faceta. En teléfonos anteriores, o apagado en Ajustes → Tema, queda un panel translúcido.
 */

private const val ROVER_GLASS = "rover_liquid_glass"

object RoverGlass {
    val supported = Build.VERSION.SDK_INT >= 33
    private var state by mutableStateOf(ROVER_GLASS.getBoolean(true))
    var enabled: Boolean
        get() = state
        set(value) {
            state = value
            ROVER_GLASS.updateBoolean(value)
        }

    /** Si el efecto falla en algún teléfono, se apaga solo durante esta sesión en vez de cerrar la app. */
    internal var broken by mutableStateOf(false)
    val active get() = supported && enabled && !broken

    internal fun fail(e: Throwable) {
        Log.e("RoverGlass", "Cristal líquido apagado", e)
        broken = true
    }
}

/** Lo que el cristal tiene detrás. Se graba al dibujarse y cada panel lee su trozo. */
class GlassSource {
    internal var node: Any? = null
    internal var origin by mutableStateOf(Offset.Zero)

    /** Cambia cuando hay algo nuevo grabado con otro tamaño, para que los paneles se redibujen. */
    internal var version by mutableIntStateOf(0)
}

val LocalGlassSource = compositionLocalOf<GlassSource?> { null }

/** Espacio que ocupa la barra flotante: lo dejan libre al final las pantallas que pasan por debajo. */
val LocalDockSpace = compositionLocalOf { 0.dp }

/** Marca el contenido que se verá a través del cristal. */
fun Modifier.glassSource(source: GlassSource): Modifier =
    if (!RoverGlass.supported) this
    else this
        .onGloballyPositioned { source.origin = it.positionInRoot() }
        .drawWithContent {
            val canvas = drawContext.canvas.nativeCanvas
            if (!RoverGlass.active || !canvas.isHardwareAccelerated || Build.VERSION.SDK_INT < 33) drawContent()
            else {
                val content = this
                val node = source.node as? RenderNode ?: RenderNode("rover-fondo").also { source.node = it }
                val w = size.width.toInt()
                val h = size.height.toInt()
                if (node.width != w || node.height != h) {
                    node.setPosition(0, 0, w, h)
                    source.version++
                }
                val recording = node.beginRecording(w, h)
                try {
                    draw(this, layoutDirection, Canvas(recording), size) { content.drawContent() }
                } finally {
                    node.endRecording()
                }
                canvas.drawRenderNode(node)
            }
        }

/**
 * Panel de cristal con las esquinas de arriba a la derecha y abajo a la izquierda cortadas.
 * Lee el fondo de [LocalGlassSource].
 */
@Composable
fun Modifier.glass(cut: Dp = 16.dp): Modifier {
    val scheme = MaterialTheme.colorScheme
    val dark = LocalDarkTheme.current.isDarkTheme()
    val source = LocalGlassSource.current
    if (source == null || !RoverGlass.active) {
        val shape = remember(cut) { CutCornerShape(topEnd = cut, bottomStart = cut) }
        return this
            .clip(shape)
            .background(scheme.surfaceContainer.copy(alpha = if (dark) 0.78f else 0.80f))
            .border(1.dp, scheme.outlineVariant, shape)
    }
    val fill = if (dark) scheme.background.copy(alpha = 0.34f) else Color.White.copy(alpha = 0.46f)
    return glassLayer(source, fill, scheme.primary, dark, topOnly = false, cut = cut) { cutPath(size.width, size.height, cut.toPx()) }
}

/** Cristal con la silueta que diga [outline]. Con [topOnly] la lente va solo en el borde de arriba (la barra). */
@Composable
internal fun Modifier.glassLayer(
    source: GlassSource, fill: Color, tint: Color, dark: Boolean, topOnly: Boolean, cut: Dp = 0.dp, outline: DrawScope.() -> Path,
): Modifier {
    var at by remember { mutableStateOf(Offset.Zero) }
    val lens = remember { if (Build.VERSION.SDK_INT >= 33) runCatching { GlassLens() }.onFailure(RoverGlass::fail).getOrNull() else null }
    return this
        .onGloballyPositioned { at = it.positionInRoot() }
        .drawWithContent {
            val path = outline()
            if (lens != null && Build.VERSION.SDK_INT >= 33 && RoverGlass.active) {
                source.version
                RoverBackdrop.frame // con el fondo en movimiento, el cristal lo sigue
                runCatching { lens.draw(this, source, at - source.origin, path, cut.toPx(), topOnly) }.onFailure(RoverGlass::fail)
            }
            drawPath(path, fill)
            if (!topOnly) {
                // El canto: luz que entra por arriba a la izquierda y sale por abajo a la derecha
                val light = if (dark) Color.White else Color.White.copy(alpha = 0.95f)
                drawPath(path, Brush.linearGradient(
                    0f to light.copy(alpha = if (dark) 0.50f else 0.95f), 0.32f to tint.copy(alpha = 0.22f),
                    0.68f to tint.copy(alpha = 0.16f), 1f to (if (dark) light else tint).copy(alpha = 0.38f),
                    start = Offset.Zero, end = Offset(size.width, size.height)
                ), style = Stroke(1.2.dp.toPx()))
            }
            drawContent()
        }
}

private fun cutPath(w: Float, h: Float, cut: Float) = Path().apply {
    val c = cut.coerceAtMost(minOf(w, h) / 2)
    moveTo(0f, 0f); lineTo(w - c, 0f); lineTo(w, c); lineTo(w, h); lineTo(c, h); lineTo(0f, h - c); close()
}

@RequiresApi(33)
private class GlassLens {
    private val node = RenderNode("rover-cristal")
    private val shader = RuntimeShader(LENS)
    private var key: List<Any>? = null

    fun draw(scope: DrawScope, source: GlassSource, offset: Offset, outline: Path, cut: Float, topOnly: Boolean) {
        val behind = source.node as? RenderNode ?: return
        with(scope) { render(behind, offset, outline, cut, topOnly) }
    }

    private fun DrawScope.render(behind: RenderNode, offset: Offset, outline: Path, cut: Float, topOnly: Boolean) {
        val canvas = drawContext.canvas.nativeCanvas
        if (!canvas.isHardwareAccelerated || size.width < 2f || size.height < 2f || !behind.hasDisplayList()) return
        // Se trabaja a un tercio de la resolución: difuminado no se nota y cuesta la novena parte
        val s = 0.36f
        val margin = 26.dp.toPx()
        val w = ((size.width + 2 * margin) * s).toInt().coerceAtLeast(1)
        val h = ((size.height + 2 * margin) * s).toInt().coerceAtLeast(1)
        val now = listOf<Any>(w, h, cut, topOnly)
        if (now != key) {
            key = now
            node.setPosition(0, 0, w, h)
            val m = margin * s
            val wide = if (topOnly) 400f else 0f // la barra llega a los bordes: ahí no hay canto que doblar
            shader.setFloatUniform("org", m - wide, m)
            shader.setFloatUniform("size", size.width * s + 2 * wide, size.height * s + wide)
            shader.setFloatUniform("cut", cut * s)
            shader.setFloatUniform("band", minOf(18.dp.toPx() * s, size.height * s * 0.42f))
            shader.setFloatUniform("amount", 24.dp.toPx() * s)
            val r = (if (topOnly) 14.dp else 7.dp).toPx() * s
            node.setRenderEffect(
                RenderEffect.createChainEffect(
                    RenderEffect.createRuntimeShaderEffect(shader, "content"),
                    RenderEffect.createBlurEffect(r, r, Shader.TileMode.CLAMP)
                )
            )
        }
        val rec: RecordingCanvas = node.beginRecording(w, h)
        try {
            rec.scale(s, s)
            rec.translate(margin - offset.x, margin - offset.y)
            rec.drawRenderNode(behind)
        } finally {
            node.endRecording()
        }
        val saved = canvas.save()
        try {
            canvas.clipPath(outline.asAndroidPath())
            canvas.translate(-margin, -margin)
            canvas.scale(1f / s, 1f / s)
            canvas.drawRenderNode(node)
        } finally {
            canvas.restoreToCount(saved)
        }
    }
}

/** La lente: distancia al borde (con dos esquinas en faceta), refracción hacia dentro y un poco de aberración. */
private const val LENS = """
uniform shader content;
uniform float2 org;
uniform float2 size;
uniform float cut;
uniform float band;
uniform float amount;

float edge(float2 p) {
    float2 h = size * 0.5;
    float2 q = p - h;
    float2 d = abs(q) - h;
    float facet = (abs(q.x - q.y) - (h.x + h.y - cut)) * 0.70710678;
    return max(max(d.x, d.y), facet);
}

half4 rich(half4 c) {
    half l = dot(c.rgb, half3(0.2126, 0.7152, 0.0722));
    return half4(clamp(mix(half3(l), c.rgb, 1.45), 0.0, 1.0), c.a);
}

half4 main(float2 c) {
    float2 p = c - org;
    float d = -edge(p);
    if (d <= 0.0 || d >= band) return rich(content.eval(c));
    float2 g = float2(edge(p + float2(1.0, 0.0)) - edge(p - float2(1.0, 0.0)),
                      edge(p + float2(0.0, 1.0)) - edge(p - float2(0.0, 1.0)));
    g = g / max(length(g), 0.0001);
    float t = 1.0 - d / band;
    float k = (1.0 - sqrt(max(0.0, 1.0 - t * t))) * amount;
    half4 mid = content.eval(c - g * k);
    half4 red = content.eval(c - g * k * 1.18);
    half4 blue = content.eval(c - g * k * 0.82);
    return rich(half4(red.r, mid.g, blue.b, mid.a)) + half4(half3(0.10 * t * t), 0.0);
}
"""
