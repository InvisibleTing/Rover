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

val Typography =
    Typography().run {
        copy(
            bodyLarge = bodyLarge.applyLinebreak().applyTextDirection(),
            bodyMedium = bodyMedium.applyLinebreak().applyTextDirection(),
            bodySmall = bodySmall.applyLinebreak().applyTextDirection(),
            titleLarge = titleLarge.serif().applyTextDirection(),
            titleMedium = titleMedium.applyTextDirection(),
            titleSmall = titleSmall.applyTextDirection(),
            headlineSmall = headlineSmall.serif().applyTextDirection(),
            headlineMedium = headlineMedium.serif().applyTextDirection(),
            headlineLarge = headlineLarge.serif().applyTextDirection(),
            displaySmall = displaySmall.serif().applyTextDirection(),
            displayMedium = displayMedium.serif().applyTextDirection(),
            displayLarge = displayLarge.serif().applyTextDirection(),
            labelLarge = labelLarge.applyTextDirection(),
            labelMedium = labelMedium.applyTextDirection(),
            labelSmall = labelSmall.applyTextDirection(),
        )
    }

/** Quetzal: serif para la voz (títulos), sans para los datos. */
private fun TextStyle.serif(): TextStyle =
    this.copy(fontFamily = RoverSerif, fontWeight = FontWeight.Bold)

private fun TextStyle.applyLinebreak(): TextStyle = this.copy(lineBreak = LineBreak.Paragraph)
private fun TextStyle.applyTextDirection(): TextStyle =
    this.copy(textDirection = TextDirection.Content)


val preferenceTitle = TextStyle(
    fontFamily = FontFamily.Default,
    fontWeight = FontWeight.Normal,
    fontSize = 20.sp, lineHeight = 24.sp,
    lineBreak = LineBreak.Paragraph,
)
