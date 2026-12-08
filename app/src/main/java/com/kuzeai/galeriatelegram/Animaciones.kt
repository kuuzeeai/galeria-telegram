package com.kuzeai.galeriatelegram

import androidx.compose.animation.core.*
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay

/** Posición en pantalla de cada miniatura visible. */
internal object Origen {
    val celdas = HashMap<Long, Rect>()
}

/** Corazón que aparece y se desvanece cada vez que cambia [veces]. */
@Composable
internal fun CorazonGrande(veces: Int, modifier: Modifier) {
    val escala = remember { Animatable(0f) }
    val alfa = remember { Animatable(0f) }
    LaunchedEffect(veces) {
        if (veces == 0) return@LaunchedEffect
        escala.snapTo(0.4f)
        alfa.snapTo(1f)
        escala.animateTo(1f, spring(Spring.DampingRatioMediumBouncy, Spring.StiffnessMediumLow))
        delay(250)
        alfa.animateTo(0f, tween(300))
    }
    Icon(
        painterResource(R.drawable.ic_corazon_lleno), null,
        modifier.size(120.dp).graphicsLayer {
            scaleX = escala.value
            scaleY = escala.value
            alpha = alfa.value
        },
        tint = Color.White
    )
}
