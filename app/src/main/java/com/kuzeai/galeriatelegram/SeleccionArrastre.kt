package com.kuzeai.galeriatelegram

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventTimeoutCancellationException
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.flow.collectLatest

/**
 * Selección por arrastre en la cuadrícula: mantén presionada una foto y, sin soltar,
 * desliza el dedo sobre las demás para ir marcándolas. Si llegas al borde de arriba o
 * de abajo de la pantalla, la galería se desplaza sola y sigue marcando.
 * Un toque corto o un desplazamiento normal funcionan como siempre.
 */
@Composable
internal fun rememberArrastreSeleccion(
    lista: List<ItemGaleria>,
    estado: LazyGridState,
    seleccion: Set<Long>,
    alSeleccionar: ((ItemGaleria) -> Unit)?
): Modifier {
    val mapa = remember(lista) { lista.associateBy { it.id } }
    val mapaAct by rememberUpdatedState(mapa)
    val seleccionAct by rememberUpdatedState(seleccion)
    val alSelAct by rememberUpdatedState(alSeleccionar)
    val visitados = remember { HashSet<Long>() }
    val vibrar = LocalHapticFeedback.current
    var velocidad by remember { mutableFloatStateOf(0f) }
    var dedo by remember { mutableStateOf<Offset?>(null) }

    fun itemEn(pos: Offset): ItemGaleria? {
        val info = estado.layoutInfo.visibleItemsInfo.firstOrNull { i ->
            pos.x >= i.offset.x && pos.x < i.offset.x + i.size.width &&
                pos.y >= i.offset.y && pos.y < i.offset.y + i.size.height
        } ?: return null
        val id = info.key as? Long ?: return null
        return mapaAct[id]
    }

    fun marcarEn(pos: Offset) {
        val x = itemEn(pos) ?: return
        if (!visitados.add(x.id)) return
        if (x.id !in seleccionAct) alSelAct?.invoke(x)
    }

    // Desplazamiento automático mientras el dedo está en el borde
    LaunchedEffect(Unit) {
        snapshotFlow { velocidad }.collectLatest { v ->
            if (v != 0f) {
                while (true) {
                    withFrameNanos { }
                    estado.scrollBy(v)
                    dedo?.let { marcarEn(it) }
                }
            }
        }
    }

    if (alSeleccionar == null) return Modifier

    return Modifier.pointerInput(Unit) {
        val zona = 110.dp.toPx()
        val maxPaso = 26.dp.toPx()
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)

            // ¿Mantiene presionado sin moverse?
            var largo = false
            try {
                withTimeout(viewConfiguration.longPressTimeoutMillis) {
                    while (true) {
                        val ev = awaitPointerEvent(PointerEventPass.Initial)
                        val c = ev.changes.firstOrNull { it.id == down.id }
                        if (c == null || !c.pressed ||
                            (c.position - down.position).getDistance() > viewConfiguration.touchSlop
                        ) break
                    }
                }
            } catch (e: PointerEventTimeoutCancellationException) {
                largo = true
            }
            if (!largo) return@awaitEachGesture

            val primero = itemEn(down.position) ?: return@awaitEachGesture
            visitados.clear()
            visitados.add(primero.id)
            alSelAct?.invoke(primero)
            vibrar.performHapticFeedback(HapticFeedbackType.LongPress)
            dedo = down.position
            try {
                while (true) {
                    val ev = awaitPointerEvent(PointerEventPass.Initial)
                    val c = ev.changes.firstOrNull { it.id == down.id } ?: break
                    c.consume()
                    if (!c.pressed) break
                    dedo = c.position
                    marcarEn(c.position)
                    val alto = size.height.toFloat()
                    velocidad = when {
                        c.position.y > alto - zona ->
                            maxPaso * ((c.position.y - (alto - zona)) / zona).coerceIn(0f, 1f)
                        c.position.y < zona ->
                            -maxPaso * ((zona - c.position.y) / zona).coerceIn(0f, 1f)
                        else -> 0f
                    }
                }
            } finally {
                velocidad = 0f
                dedo = null
            }
        }
    }
}
