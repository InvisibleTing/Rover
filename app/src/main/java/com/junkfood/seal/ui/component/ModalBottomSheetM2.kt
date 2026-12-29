package com.junkfood.seal.ui.component

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material.ExperimentalMaterialApi
import androidx.compose.material.ModalBottomSheetState
import androidx.compose.material.ModalBottomSheetValue
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp


@OptIn(ExperimentalMaterialApi::class)
@Composable
fun SealModalBottomSheetM2(
    modifier: Modifier = Modifier,
    sheetState: ModalBottomSheetState = androidx.compose.material.rememberModalBottomSheetState(
        ModalBottomSheetValue.Hidden
    ),
    sheetContent: @Composable ColumnScope.() -> Unit = {},
    horizontalPadding: PaddingValues = PaddingValues(horizontal = 28.dp),
) {
    androidx.compose.material.ModalBottomSheetLayout(
        modifier = modifier,
        sheetShape = androidx.compose.ui.graphics.RectangleShape,
        sheetState = sheetState,
        sheetBackgroundColor = androidx.compose.ui.graphics.Color.Transparent,
        sheetContentColor = MaterialTheme.colorScheme.onSurface,
        sheetElevation = 0.dp,
        sheetContent = {
            Column {
                val sheetColor = MaterialTheme.colorScheme.surfaceContainerLow
                com.junkfood.seal.ui.rover.RiftEdge(sheetColor)
                Surface(color = sheetColor) {
                    Column(Modifier.padding(horizontalPadding)) {
                        Spacer(modifier = Modifier.height(10.dp))
                        sheetContent()
                        Spacer(modifier = Modifier.height(24.dp))
                    }
                }
                // La barra flotante queda por encima de esta hoja: se le deja su lugar
                Spacer(
                    Modifier
                        .fillMaxWidth()
                        .background(sheetColor)
                        .height(com.junkfood.seal.ui.rover.LocalDockSpace.current)
                )
                NavigationBarSpacer(
                    modifier = Modifier
                        .background(MaterialTheme.colorScheme.surfaceContainerLow)
                        .fillMaxWidth()
                )
            }
        },
    ){}
}