package com.kuzeai.galeriatelegram

import kotlinx.coroutines.flow.MutableStateFlow

/** Si la pantalla completa del reproductor está abierta. */
object EstadoReproductor {
    val abierto = MutableStateFlow(false)
}
