package com.junkfood.seal.ui.rover

import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.res.imageResource
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.material3.LocalContentColor
import androidx.compose.runtime.CompositionLocalProvider
import android.os.Build
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CutCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ArrowBack
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.junkfood.seal.R
import com.junkfood.seal.ui.common.LocalDarkTheme
import com.junkfood.seal.ui.common.LocalDynamicColorSwitch
import com.junkfood.seal.ui.common.LocalSeedColor
import com.junkfood.seal.ui.theme.DEFAULT_SEED_COLOR

/*
 * Las piezas propias de la interfaz de Rover. Todo sale de la grieta: la línea con púa (barra, progreso y hojas),
 * el rombo (interruptores y sitios) y la esquina cortada (botones y tarjetas).
 */

/** Esquina cortada en diagonal, como una esquirla. */
val RoverCut = CutCornerShape(topEnd = 12.dp, bottomStart = 12.dp)
val RoverCutSmall = CutCornerShape(topEnd = 8.dp)

// ── La línea con púa ──────────────────────────────────────────────────────────────────────────────

private val Spike = floatArrayOf(
    -44f, 0f, -30f, -1.5f, -27f, 1f, -13f, -2f, -9f, 0.5f, -3f, -6f, 0f, -20f,
    3f, -5f, 5f, 9f, 8f, -1f, 17f, -2.5f, 20f, 1.5f, 34f, -0.5f, 44f, 0f
)

/** Línea horizontal de [from] a [to] en la altura [y], con la púa en [x]. [k] = tamaño en px de una unidad. */
private fun Path.spikeLine(from: Float, to: Float, x: Float, y: Float, k: Float) {
    moveTo(from, y)
    for (i in Spike.indices step 2) {
        val px = x + Spike[i] * k
        if (px > from && px < to) lineTo(px, y + Spike[i + 1] * k)
    }
    lineTo(to, y)
}

/** Progreso de una descarga: la grieta avanza por la línea. [progress] < 0 = todavía sin porcentaje. */
@Composable
fun RiftProgress(progress: Float, modifier: Modifier = Modifier) {
    val scheme = MaterialTheme.colorScheme
    val shown by animateFloatAsState(progress.coerceIn(0f, 1f), tween(500), label = "progreso")
    val sweep = if (progress < 0f) rememberInfiniteTransition(label = "buscando").animateFloat(
        0f, 1f, infiniteRepeatable(tween(1400, easing = FastOutSlowInEasing), RepeatMode.Reverse), label = "vaivén"
    ).value else null
    Canvas(modifier.fillMaxWidth().height(20.dp)) {
        val y = size.height * 0.62f
        val k = 0.42.dp.toPx()
        drawLine(scheme.outlineVariant, Offset(0f, y), Offset(size.width, y), 1.5.dp.toPx())
        val x = 10 * k + (size.width - 20 * k) * (sweep ?: shown)
        val from = if (sweep == null) 0f else (x - 46 * k).coerceAtLeast(0f)
        val to = (x + 46 * k).coerceAtMost(size.width)
        drawPath(Path().apply { spikeLine(from, to, x, y, k) }, scheme.primary, style = Stroke(2.dp.toPx()))
    }
}

/** Borde de arriba de las hojas: relleno con la línea y la púa al centro. */
@Composable
fun RiftEdge(color: Color, modifier: Modifier = Modifier) {
    val line = MaterialTheme.colorScheme.primary
    Canvas(modifier.fillMaxWidth().height(30.dp)) {
        val y = 22.dp.toPx()
        val p = Path().apply { spikeLine(0f, size.width, size.width / 2, y, 1.dp.toPx()) }
        drawPath(Path().apply {
            spikeLine(0f, size.width, size.width / 2, y, 1.dp.toPx())
            lineTo(size.width, size.height + 1f); lineTo(0f, size.height + 1f); close()
        }, color)
        drawPath(p, line, style = Stroke(1.6.dp.toPx()))
    }
}

data class DockTab(val route: String, val label: String, val icon: ImageVector)

/** Barra inferior: una sola línea cuya púa se corre a la pestaña activa. */
@Composable
fun RoverDock(tabs: List<DockTab>, current: String?, behind: GlassSource, onSelect: (String) -> Unit) {
    val scheme = MaterialTheme.colorScheme
    val dark = LocalDarkTheme.current.isDarkTheme()
    var last by remember { mutableIntStateOf(0) }
    val index = tabs.indexOfFirst { it.route == current }.takeIf { it >= 0 } ?: last
    last = index
    val at by animateFloatAsState(index.toFloat(), spring(0.72f, 260f), label = "púa")
    Row(
        Modifier
            .fillMaxWidth()
            .glassLayer(
                behind, scheme.background.copy(alpha = if (RoverGlass.active) (if (dark) 0.52f else 0.58f) else 0.97f),
                scheme.primary, dark, topOnly = true
            ) {
                Path().apply {
                    spikeLine(0f, size.width, size.width * (at + 0.5f) / tabs.size, 0f, 1.dp.toPx())
                    lineTo(size.width, size.height)
                    lineTo(0f, size.height)
                    close()
                }
            }
            .drawBehind {
                val x = size.width * (at + 0.5f) / tabs.size
                val p = Path().apply { spikeLine(0f, size.width, x, 0f, 1.dp.toPx()) }
                drawPath(p, scheme.primary, style = Stroke(1.6.dp.toPx()))
            }
            .navigationBarsPadding()
            .height(70.dp)
            .selectableGroup()
    ) {
        tabs.forEachIndexed { i, tab ->
            val on = i == index
            val tint = if (on) scheme.primary else scheme.onSurfaceVariant
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
                modifier = Modifier
                    .weight(1f)
                    .fillMaxSize()
                    .selectable(on, role = Role.Tab, interactionSource = remember { MutableInteractionSource() }, indication = null) {
                        onSelect(tab.route)
                    }
                    .padding(top = 6.dp)
            ) {
                Icon(tab.icon, null, tint = tint, modifier = Modifier.size(24.dp))
                Text(
                    tab.label, color = tint, maxLines = 1, overflow = TextOverflow.Ellipsis,
                    style = MaterialTheme.typography.run { if (on) labelMedium.copy(fontWeight = titleSmall.fontWeight) else labelMedium },
                    modifier = Modifier.padding(top = 3.dp)
                )
            }
        }
    }
}

// ── La grieta ─────────────────────────────────────────────────────────────────────────────────────

/** Dónde está la grieta de la portada, para que la entrada termine justo ahí. */
object RiftSpot {
    /** Mientras la marca de la entrada viene volando, la de la portada no se dibuja (se verían dos). */
    var flying by mutableStateOf(false)

    var center: Offset? = null
    var height: Float = 0f
}

class RiftColors(
    val core: Color, val inner: Color, val body: Color, val tip: Color, val glow: Color, val edge: Color, val halo: ImageBitmap,
) {
    /** Mezcla con otros colores: la marca de la entrada pasa del oro a la paleta elegida. */
    fun towards(o: RiftColors, k: Float) = RiftColors(
        lerp(core, o.core, k), lerp(inner, o.inner, k), lerp(body, o.body, k), lerp(tip, o.tip, k),
        lerp(glow, o.glow, k), lerp(edge, o.edge, k), halo
    )
}

@Composable
fun riftColors(): RiftColors {
    val p = MaterialTheme.colorScheme.primary
    val halo = ImageBitmap.imageResource(R.drawable.rover_glow)
    return if (LocalDarkTheme.current.isDarkTheme()) RiftColors(
        core = lerp(p, Color.White, 0.88f), inner = lerp(p, Color.White, 0.60f), body = p,
        tip = lerp(p, Color.Black, 0.34f), glow = p, edge = lerp(p, Color.White, 0.85f), halo = halo
    ) else {
        // De día: oro encendido con el canto oscuro, para que resalte sobre el pergamino
        val warm = lerp(p, Color(0xFFFFC65C), 0.82f)
        RiftColors(
            core = lerp(warm, Color.White, 0.62f), inner = lerp(warm, Color.White, 0.18f), body = lerp(p, warm, 0.62f),
            tip = p, glow = warm, edge = lerp(p, Color.Black, 0.10f), halo = halo
        )
    }
}

fun DrawScope.drawRift(center: Offset, height: Float, c: RiftColors, glow: Float = 1f, open: (Float) -> Float = { 1f }) {
    if (height < 1f) return
    val heart = Offset(center.x, center.y + RoverMark.HEART * height)
    val path = RoverMark.path(center, height, open)
    val r = height * 0.42f
    drawCircle(Brush.radialGradient(listOf(c.glow.copy(alpha = 0.26f * glow), Color.Transparent), heart, r), r, heart)
    drawHalo(c.halo, center, height, open(RoverMark.HEART), c.glow, 0.62f * glow)
    drawPath(path, Brush.radialGradient(
        0f to c.core, 0.28f to c.inner, 0.64f to c.body, 1f to c.tip, center = heart, radius = height * 0.52f
    ))
    drawPath(path, c.edge, style = Stroke(1.2.dp.toPx()))
}

/** Resplandor suave alrededor de la marca: una imagen ya difuminada, sin escalones y barata de dibujar. */
fun DrawScope.drawHalo(halo: ImageBitmap, center: Offset, height: Float, wide: Float, color: Color, alpha: Float) {
    if (wide <= 0.01f || alpha <= 0.01f) return
    val sy = height * 1.3f / halo.height
    translate(center.x, center.y) {
        scale(sy * wide, sy, Offset.Zero) {
            drawImage(
                halo, Offset(-halo.width / 2f, -halo.height / 2f), alpha = alpha.coerceIn(0f, 1f),
                colorFilter = ColorFilter.tint(color)
            )
        }
    }
}

/**
 * El botón principal de Rover. Quieta mientras no hay nada; cuando hay un enlace [ready] se abre más y late.
 * Al tocarla se cierra y vuelve a rasgarse desde el centro.
 */
@Composable
fun RiftButton(ready: Boolean, busy: Boolean, label: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val source = remember { MutableInteractionSource() }
    val pressed by source.collectIsPressedAsState()
    val wide by animateFloatAsState(
        if (pressed) 0.55f else if (ready || busy) 1.28f else 1f, spring(0.45f, 320f), label = "abertura"
    )
    val beat = if (ready || busy) rememberInfiniteTransition(label = "latido").animateFloat(
        0f, 1f, infiniteRepeatable(tween(if (busy) 520 else 1100, easing = FastOutSlowInEasing), RepeatMode.Reverse), label = "latido"
    ).value else 0f
    val tear = remember { Animatable(1f) }
    var taps by remember { mutableIntStateOf(0) }
    LaunchedEffect(taps) {
        if (taps > 0) { tear.snapTo(0f); tear.animateTo(1f, tween(420)) }
    }
    val colors = riftColors()
    Canvas(
        modifier
            .semantics { contentDescription = label }
            .clickable(source, indication = null, role = Role.Button) { taps++; onClick() }
            .onGloballyPositioned {
                val h = it.size.height * RIFT_FILL
                RiftSpot.center = it.positionInRoot() + Offset(it.size.width / 2f, it.size.height / 2f)
                RiftSpot.height = h
            }
    ) {
        if (RiftSpot.flying) return@Canvas
        val t = tear.value
        drawRift(Offset(size.width / 2, size.height / 2), size.height * RIFT_FILL, colors, 1f + 0.7f * beat) { y ->
            val q = if (t >= 1f) 1f else ((t - kotlin.math.abs(y) * 0.9f) / 0.55f).coerceIn(0f, 1f)
            wide * (1f + 0.05f * beat) * (1f - (1f - q) * (1f - q))
        }
    }
}

private const val RIFT_FILL = 0.94f

/** La marca quieta, para las pantallas vacías. */
@Composable
fun RiftMark(modifier: Modifier = Modifier) {
    val colors = riftColors()
    Canvas(modifier) { drawRift(Offset(size.width / 2, size.height / 2), size.height * RIFT_FILL, colors, 0.6f) }
}

// ── El cielo ──────────────────────────────────────────────────────────────────────────────────────

/** Con otra paleta (o colores del sistema) la nebulosa toma ese color; con la de Rover queda en oro. */
@Composable
fun skyFilter(): ColorFilter? {
    val own = LocalSeedColor.current == DEFAULT_SEED_COLOR && !LocalDynamicColorSwitch.current
    if (own || Build.VERSION.SDK_INT < 29) return null
    return ColorFilter.tint(MaterialTheme.colorScheme.primary, BlendMode.Color)
}

/** Fondo elegido en Tema (de día, en su versión clara). [animated] lo deja moverse. [veil] = cuánto se cubre de abajo para que el texto se lea. */
@Composable
fun RoverSky(modifier: Modifier = Modifier, veil: Float = 0.55f, animated: Boolean = false, content: @Composable () -> Unit) {
    val dark = LocalDarkTheme.current.isDarkTheme()
    val bg = MaterialTheme.colorScheme.background
    Box(modifier.fillMaxSize().background(bg)) {
        val source = remember { GlassSource() }
        Box(Modifier.fillMaxSize().glassSource(source).background(bg)) {
            val rain = RoverBackdrop.rain
            if (rain) {
                RainScene(animated && !RiftSpot.flying, dark)
                // En las pantallas con texto sobre la escena, un velo parejo para que se lea
                if (!animated) Box(Modifier.fillMaxSize().background(bg.copy(alpha = if (dark) 0.30f else 0.55f)))
            }
            else Image(
                painterResource(if (dark) R.drawable.rover_nebula else R.drawable.rover_nebula_day), null,
                contentScale = ContentScale.Crop, colorFilter = skyFilter(), modifier = Modifier.fillMaxSize()
            )
            Box(Modifier.fillMaxSize().background(
                Brush.verticalGradient(
                    0f to bg.copy(alpha = 0.60f), 0.16f to bg.copy(alpha = 0f),
                    (veil - 0.08f) to bg.copy(alpha = 0f), (veil + 0.16f).coerceAtMost(0.98f) to bg.copy(alpha = if (rain) 0.58f else if (dark) 0.42f else 0.55f), 1f to bg.copy(alpha = if (rain) 0.70f else if (dark) 0.50f else 0.62f)
                )
            ))
        }
        CompositionLocalProvider(
            LocalContentColor provides MaterialTheme.colorScheme.onBackground,
            LocalGlassSource provides source, content = content
        )
    }
}

// ── Controles ─────────────────────────────────────────────────────────────────────────────────────

/** Interruptor: un rombo que corre por la línea. */
@Composable
fun RoverSwitch(
    checked: Boolean,
    onCheckedChange: ((Boolean) -> Unit)?,
    modifier: Modifier = Modifier,
    thumbContent: (@Composable () -> Unit)? = null,
    enabled: Boolean = true,
    interactionSource: MutableInteractionSource = remember { MutableInteractionSource() },
) {
    val scheme = MaterialTheme.colorScheme
    val on by animateFloatAsState(if (checked) 1f else 0f, spring(0.6f, 500f), label = "rombo")
    val touch = if (onCheckedChange != null) Modifier
        .minimumInteractiveComponentSize()
        .toggleable(checked, interactionSource, null, enabled, Role.Switch, onCheckedChange) else Modifier
    Canvas(modifier.then(touch).size(46.dp, 24.dp).alpha(if (enabled) 1f else 0.4f)) {
        val y = size.height / 2
        val pad = 9.dp.toPx()
        val x = pad + (size.width - 2 * pad) * on
        drawLine(scheme.outline, Offset(0f, y), Offset(size.width, y), 1.8.dp.toPx())
        drawLine(scheme.primary, Offset(0f, y), Offset(x * on.coerceIn(0f, 1f), y), 2.4.dp.toPx())
        rhombus(Offset(x, y), 5.dp.toPx(), 11.dp.toPx(), lerp(scheme.onSurfaceVariant, scheme.primary, on.coerceIn(0f, 1f)))
    }
}

fun DrawScope.rhombus(c: Offset, rx: Float, ry: Float, color: Color) = drawPath(Path().apply {
    moveTo(c.x, c.y - ry); lineTo(c.x + rx, c.y); lineTo(c.x, c.y + ry); lineTo(c.x - rx, c.y); close()
}, color)

/** Rombo con el color de un sitio. */
@Composable
fun SiteShard(color: Color, modifier: Modifier = Modifier) {
    Canvas(modifier.size(12.dp, 26.dp)) { rhombus(Offset(size.width / 2, size.height / 2), size.width / 2, size.height / 2, color) }
}

/** Opción de texto: la elegida va en negrita y subrayada. */
@Composable
fun RoverTab(text: String, selected: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val scheme = MaterialTheme.colorScheme
    val line by animateFloatAsState(if (selected) 1f else 0f, tween(200), label = "subrayado")
    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .heightIn(min = 44.dp)
            .selectable(selected, role = Role.Tab, onClick = onClick)
            .padding(horizontal = 10.dp)
    ) {
        Text(
            text, maxLines = 1,
            style = if (selected) MaterialTheme.typography.titleSmall else MaterialTheme.typography.bodyMedium,
            color = if (selected) scheme.primary else scheme.onSurfaceVariant,
            modifier = Modifier.drawBehind {
                val y = size.height + 4.dp.toPx()
                drawLine(scheme.primary, Offset(0f, y), Offset(size.width * line, y), 2.dp.toPx())
            }
        )
    }
}

/** Opción que se prende o apaga, con ícono. */
@Composable
fun RoverToggle(text: String, icon: ImageVector, checked: Boolean, onChange: (Boolean) -> Unit, modifier: Modifier = Modifier) {
    val scheme = MaterialTheme.colorScheme
    val tint = if (checked) scheme.primary else scheme.onSurfaceVariant
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier
            .heightIn(min = 44.dp)
            .toggleable(checked, role = Role.Checkbox, onValueChange = onChange)
            .padding(horizontal = 8.dp)
    ) {
        Icon(icon, null, tint = tint, modifier = Modifier.size(18.dp))
        Text(
            text, maxLines = 1, color = tint, modifier = Modifier.padding(start = 6.dp),
            style = if (checked) MaterialTheme.typography.titleSmall else MaterialTheme.typography.bodyMedium
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RoverButton(
    text: String, onClick: () -> Unit, modifier: Modifier = Modifier,
    enabled: Boolean = true, primary: Boolean = true, icon: ImageVector? = null,
) {
    val scheme = MaterialTheme.colorScheme
    Surface(
        onClick = onClick, enabled = enabled, shape = RoverCut,
        color = if (primary) scheme.primary else scheme.surfaceContainerHighest,
        contentColor = if (primary) scheme.onPrimary else scheme.onSurface,
        modifier = modifier.alpha(if (enabled) 1f else 0.4f)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center,
            modifier = Modifier.heightIn(min = 46.dp).padding(horizontal = 20.dp, vertical = 10.dp)
        ) {
            if (icon != null) {
                Icon(icon, null, Modifier.size(20.dp))
                Spacer(Modifier.width(8.dp))
            }
            Text(text, style = MaterialTheme.typography.titleSmall)
        }
    }
}

/** Fila «nombre … valor ›» de las hojas. */
@Composable
fun RoverOption(text: String, value: String, onClick: () -> Unit, enabled: Boolean = true) {
    val scheme = MaterialTheme.colorScheme
    RoverLine()
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.fillMaxWidth().alpha(if (enabled) 1f else 0.4f).clickable(enabled, onClick = onClick).heightIn(min = 52.dp)
    ) {
        Text(text, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
        Text(
            value, style = MaterialTheme.typography.bodyLarge, color = scheme.primary, maxLines = 1,
            overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(start = 16.dp)
        )
        Icon(Icons.Outlined.ChevronRight, null, tint = scheme.onSurfaceVariant, modifier = Modifier.padding(start = 4.dp).size(20.dp))
    }
}

/** Fila con interruptor. */
@Composable
fun RoverSwitchRow(
    text: String, checked: Boolean, onChange: (Boolean) -> Unit, modifier: Modifier = Modifier,
    description: String? = null, enabled: Boolean = true, strong: Boolean = false,
) {
    if (!strong) RoverLine()
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier
            .fillMaxWidth()
            .alpha(if (enabled) 1f else 0.4f)
            .toggleable(checked, enabled, Role.Switch, onChange)
            .heightIn(min = 52.dp)
            .padding(vertical = 6.dp)
    ) {
        Column(Modifier.weight(1f)) {
            Text(text, style = if (strong) MaterialTheme.typography.titleMedium else MaterialTheme.typography.bodyLarge)
            if (description != null) Text(
                description, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Spacer(Modifier.width(16.dp))
        RoverSwitch(checked, null)
    }
}

@Composable
fun RoverLine(modifier: Modifier = Modifier) {
    Box(modifier.fillMaxWidth().height(1.dp).background(MaterialTheme.colorScheme.outlineVariant))
}

/** Encabezado de pantalla: título grande a la izquierda y acciones a la derecha. */
@Composable
fun RoverHeader(title: String, onBack: (() -> Unit)? = null, actions: @Composable RowScope.() -> Unit = {}) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .statusBarsPadding()
            .padding(start = if (onBack == null) 22.dp else 6.dp, end = 6.dp, top = 8.dp, bottom = 4.dp)
            .heightIn(min = 56.dp)
    ) {
        if (onBack != null) IconButton(onBack) { Icon(Icons.Outlined.ArrowBack, stringResource(R.string.back)) }
        Text(
            title, style = MaterialTheme.typography.headlineMedium, maxLines = 1, overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f).padding(start = if (onBack == null) 0.dp else 4.dp)
        )
        actions()
    }
}

/** Panel de cristal: agrupa controles sobre el cielo. */
@Composable
fun RoverPanel(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    Column(modifier.fillMaxWidth().glass().padding(horizontal = 16.dp), content = content)
}

/** Pantalla con el cielo de fondo, título y contenido en paneles. */
@Composable
fun RoverSkyPage(title: String, onBack: (() -> Unit)?, actions: @Composable RowScope.() -> Unit = {}, content: @Composable () -> Unit) {
    RoverSky(veil = 0.62f) {
        Column(Modifier.fillMaxSize()) {
            RoverHeader(title, onBack, actions)
            Box(Modifier.weight(1f)) { content() }
        }
    }
}
