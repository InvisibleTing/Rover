package com.junkfood.seal.ui.theme

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.view.Window
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ProvideTextStyle
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.style.LineBreak
import androidx.compose.ui.text.style.TextDirection
import androidx.core.view.WindowCompat
import com.google.accompanist.systemuicontroller.rememberSystemUiController
import com.google.android.material.color.MaterialColors
import com.kyant.monet.dynamicColorScheme

fun Color.applyOpacity(enabled: Boolean): Color {
    return if (enabled) this else this.copy(alpha = 0.62f)
}

@Composable
fun Color.harmonizeWith(other: Color) =
    Color(MaterialColors.harmonize(this.toArgb(), other.toArgb()))

@Composable
fun Color.harmonizeWithPrimary(): Color =
    this.harmonizeWith(other = MaterialTheme.colorScheme.primary)


private tailrec fun Context.findWindow(): Window? =
    when (this) {
        is Activity -> window
        is ContextWrapper -> baseContext.findWindow()
        else -> null
    }

/** Superficies nocturnas de Rover: carbón del ícono con bordes dorados tenues. */
private object QuetzalNight {
    val background = Color(0xFF0E0E11)
    val lowest = Color(0xFF08080A)
    val low = Color(0xFF131316)
    val container = Color(0xFF18181C)
    val high = Color(0xFF1F1F24)
    val highest = Color(0xFF27272D)
    val outline = Color(0xFF3B3327)
}

/** Superficies de día: pergamino cálido que combina con el dorado. */
private object QuetzalDay {
    val background = Color(0xFFFAF6EE)
    val lowest = Color(0xFFFFFFFF)
    val low = Color(0xFFF5EFE3)
    val container = Color(0xFFF0E8DA)
    val high = Color(0xFFEAE1D0)
    val highest = Color(0xFFE3D9C6)
    val outline = Color(0xFFD6C7A8)
}

@OptIn(ExperimentalTextApi::class)
@Composable
fun SealTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    isHighContrastModeEnabled: Boolean = false,
    isDynamicColorEnabled: Boolean = false,
    content: @Composable () -> Unit
) {
    val colorScheme =
        dynamicColorScheme(!darkTheme).run {
            if (isHighContrastModeEnabled && darkTheme) copy(
                surface = Color.Black,
                background = Color.Black,
            )
            // Quetzal: la noche es violeta casi negro, nunca negro puro.
            else if (darkTheme && !isDynamicColorEnabled) copy(
                background = QuetzalNight.background,
                surface = QuetzalNight.background,
                surfaceContainerLowest = QuetzalNight.lowest,
                surfaceContainerLow = QuetzalNight.low,
                surfaceContainer = QuetzalNight.container,
                surfaceContainerHigh = QuetzalNight.high,
                surfaceContainerHighest = QuetzalNight.highest,
                outlineVariant = QuetzalNight.outline,
            )
            else if (!darkTheme && !isDynamicColorEnabled) copy(
                background = QuetzalDay.background,
                surface = QuetzalDay.background,
                surfaceContainerLowest = QuetzalDay.lowest,
                surfaceContainerLow = QuetzalDay.low,
                surfaceContainer = QuetzalDay.container,
                surfaceContainerHigh = QuetzalDay.high,
                surfaceContainerHighest = QuetzalDay.highest,
                outlineVariant = QuetzalDay.outline,
            )
            else this
        }
    val window = LocalView.current.context.findWindow()
    val view = LocalView.current

    window?.let {
        WindowCompat.getInsetsController(it, view).isAppearanceLightStatusBars = darkTheme
    }

    rememberSystemUiController(window).setSystemBarsColor(Color.Transparent, !darkTheme)

    ProvideTextStyle(
        value = LocalTextStyle.current.copy(
            lineBreak = LineBreak.Paragraph,
            textDirection = TextDirection.Content
        )
    ) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = Typography,
            shapes = Shapes,
            content = content
        )
    }
}

@Composable
fun PreviewThemeLight(
    content: @Composable () -> Unit
) {
    MaterialTheme(
        colorScheme = dynamicColorScheme(),
        typography = Typography,
        shapes = Shapes,
        content = content
    )
}