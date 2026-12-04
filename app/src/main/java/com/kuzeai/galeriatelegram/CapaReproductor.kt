package com.kuzeai.galeriatelegram

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.viewmodel.compose.viewModel
import com.theveloper.pixelplay.presentation.components.ReproductorCompleto
import com.theveloper.pixelplay.presentation.viewmodel.PlayerViewModel

/** Capa que muestra el reproductor completo encima de todo cuando se toca la burbuja. */
@Composable
fun CapaReproductor(modifier: Modifier = Modifier) {
    val abierto by EstadoReproductor.abierto.collectAsState()
    val playerViewModel: PlayerViewModel = viewModel()
    AnimatedVisibility(
        visible = abierto,
        enter = slideInVertically { it },
        exit = slideOutVertically { it },
        modifier = modifier.fillMaxSize()
    ) {
        ReproductorCompleto(
            playerViewModel = playerViewModel,
            onCollapse = { EstadoReproductor.abierto.value = false }
        )
    }
}
