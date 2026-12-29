package com.junkfood.seal.ui.theme

import androidx.compose.foundation.shape.CutCornerShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Shapes
import androidx.compose.ui.unit.dp

/** Rover: dos esquinas cortadas en diagonal en vez de redondeadas. */
val Shapes = Shapes(
    extraSmall = RoundedCornerShape(2.dp),
    small = CutCornerShape(topEnd = 7.dp, bottomStart = 7.dp),
    medium = CutCornerShape(topEnd = 12.dp, bottomStart = 12.dp),
    large = CutCornerShape(topEnd = 14.dp, bottomStart = 14.dp),
    extraLarge = CutCornerShape(topEnd = 24.dp, bottomStart = 24.dp),
)
