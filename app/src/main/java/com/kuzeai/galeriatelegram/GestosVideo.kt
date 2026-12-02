package com.kuzeai.galeriatelegram

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.PointerInputScope
import androidx.compose.ui.input.pointer.positionChange
import kotlin.math.abs

internal class GestosVideo(
    val alIniciar: (Int) -> Unit,
    val alMoverVertical: (Int, Float) -> Unit,
    val alMoverHorizontal: (Float) -> Unit,
    val alTerminar: () -> Unit
)

private const val SIN_DECIDIR = 0
private const val VERTICAL = 1
private const val HORIZONTAL = 2
private const val IGNORAR = 3

internal suspend fun PointerInputScope.detectarGestosVideo(
    habilitado: () -> Boolean,
    anchoLateral: Float = 0.33f,
    alIniciar: (Int) -> Unit,
    alMoverVertical: (Int, Float) -> Unit,
    alMoverHorizontal: (Float) -> Unit,
    alTerminar: () -> Unit
) {
    awaitEachGesture {
        val abajo = awaitFirstDown(requireUnconsumed = false)
        if (!habilitado()) return@awaitEachGesture
        val ancho = size.width.toFloat().coerceAtLeast(1f)
        val alto = size.height.toFloat().coerceAtLeast(1f)
        val zona = when {
            abajo.position.x < ancho * anchoLateral -> 0
            abajo.position.x > ancho * (1f - anchoLateral) -> 2
            else -> 1
        }
        val umbral = viewConfiguration.touchSlop
        var acumulado = Offset.Zero
        var modo = SIN_DECIDIR
        try {
            while (true) {
                val ev = awaitPointerEvent()
                val c = ev.changes.firstOrNull { it.id == abajo.id } ?: break
                if (!c.pressed) break
                if (modo != IGNORAR && ev.changes.count { it.pressed } > 1) {
                    if (modo == VERTICAL || modo == HORIZONTAL) alTerminar()
                    modo = IGNORAR
                }
                if (modo == IGNORAR) continue
                val cambio = c.positionChange()
                if (modo == SIN_DECIDIR) {
                    acumulado += cambio
                    if (acumulado.getDistance() > umbral) {
                        val horizontal = abs(acumulado.x) > abs(acumulado.y)
                        modo = when {
                            horizontal && zona == 1 -> HORIZONTAL
                            !horizontal && zona != 1 -> VERTICAL
                            else -> IGNORAR
                        }
                        if (modo != IGNORAR) {
                            alIniciar(zona)
                            c.consume()
                        }
                    }
                } else {
                    if (modo == HORIZONTAL) alMoverHorizontal(cambio.x / ancho)
                    else alMoverVertical(zona, cambio.y / alto)
                    c.consume()
                }
            }
        } finally {
            if (modo == VERTICAL || modo == HORIZONTAL) alTerminar()
        }
    }
}
