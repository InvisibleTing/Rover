@file:OptIn(ExperimentalTextApi::class, ExperimentalTextApi::class, ExperimentalTextApi::class)

package com.junkfood.seal.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.LineBreak
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.unit.sp


/** Serif incluida en la app (DejaVu Serif Condensed Bold): algunas capas de fabricante reemplazan FontFamily.Serif. */
val RoverSerif = FontFamily(Font(com.junkfood.seal.R.font.rover_serif_bold, FontWeight.Bold))

/** Instrument Sans (OFL): todo el texto de la interfaz. La serif queda solo para el nombre ROVER. */
val RoverSans = FontFamily(
    Font(com.junkfood.seal.R.font.rover_sans, FontWeight.Normal),
    Font(com.junkfood.seal.R.font.rover_sans_bold, FontWeight.Bold)
)

val Typography =
    Typography().run {
        copy(
            bodyLarge = bodyLarge.sans().applyLinebreak().applyTextDirection(),
            bodyMedium = bodyMedium.sans().applyLinebreak().applyTextDirection(),
            bodySmall = bodySmall.sans().applyLinebreak().applyTextDirection(),
            titleLarge = titleLarge.strong().applyTextDirection(),
            titleMedium = titleMedium.strong().applyTextDirection(),
            titleSmall = titleSmall.strong().applyTextDirection(),
            headlineSmall = headlineSmall.strong().applyTextDirection(),
            headlineMedium = headlineMedium.strong().applyTextDirection(),
            headlineLarge = headlineLarge.strong().applyTextDirection(),
            displaySmall = displaySmall.strong().applyTextDirection(),
            displayMedium = displayMedium.strong().applyTextDirection(),
            displayLarge = displayLarge.strong().applyTextDirection(),
            labelLarge = labelLarge.sans().applyTextDirection(),
            labelMedium = labelMedium.sans().applyTextDirection(),
            labelSmall = labelSmall.sans().applyTextDirection(),
        )
    }

private fun TextStyle.sans(): TextStyle = this.copy(fontFamily = RoverSans, letterSpacing = 0.sp)

private fun TextStyle.strong(): TextStyle = this.copy(
    fontFamily = RoverSans, fontWeight = FontWeight.Bold,
    letterSpacing = if (fontSize.value >= 22f) (-0.4).sp else 0.sp
)

private fun TextStyle.applyLinebreak(): TextStyle = this.copy(lineBreak = LineBreak.Paragraph)
private fun TextStyle.applyTextDirection(): TextStyle =
    this.copy(textDirection = TextDirection.Content)


val preferenceTitle = TextStyle(
    fontFamily = RoverSans,
    fontWeight = FontWeight.Normal,
    fontSize = 17.sp, lineHeight = 22.sp,
    lineBreak = LineBreak.Paragraph,
)
