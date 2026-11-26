@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)

package com.kuzeai.galeriatelegram

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import kotlin.math.roundToInt
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Barra para saltar en el tiempo: aparece al desplazarte por la cuadrícula; agarra la pastilla y
 * arrástrala para saltar. Mientras la arrastras muestra el mes y el año de ese punto.
 *
 * [inicios] = posición (en elementos de la cuadrícula) del encabezado de cada día;
 * [etiquetas] = «Mes año» de cada día, en el mismo orden.
 */
@Composable
internal fun BarraTiempo(
    estado: LazyGridState,
    inicios: IntArray,
    etiquetas: List<String>,
    modifier: Modifier = Modifier
) {
    val alcance = rememberCoroutineScope()
    var alto by remember { mutableIntStateOf(0) }
    var arrastrando by remember { mutableStateOf(false) }
    var dedo by remember { mutableFloatStateOf(0f) }

    // Cuántos elementos se pueden saltar (total menos los que caben en pantalla)
    val maximo by remember {
        derivedStateOf {
            val info = estado.layoutInfo
            (info.totalItemsCount - info.visibleItemsInfo.size).coerceAtLeast(1)
        }
    }
    val fraccion by remember {
        derivedStateOf {
            when {
                !estado.canScrollBackward -> 0f
                !estado.canScrollForward -> 1f
                else -> (estado.firstVisibleItemIndex.toFloat() / maximo).coerceIn(0f, 1f)
            }
        }
    }

    var mostrar by remember { mutableStateOf(false) }
    LaunchedEffect(estado.isScrollInProgress, arrastrando) {
        if (estado.isScrollInProgress || arrastrando) {
            mostrar = true
        } else {
            delay(1500)
            mostrar = false
        }
    }
    val alfa by animateFloatAsState(if (mostrar) 1f else 0f, label = "barraTiempo")
    val ancho by animateDpAsState(if (arrastrando) 12.dp else 6.dp, label = "anchoPastilla")

    val densidad = androidx.compose.ui.platform.LocalDensity.current
    val pulgarPx = with(densidad) { 56.dp.toPx() }
    val recorrido = (alto - pulgarPx).coerceAtLeast(1f)
    val recorridoAct by rememberUpdatedState(recorrido)
    val maximoAct by rememberUpdatedState(maximo)
    val fraccionAct by rememberUpdatedState(fraccion)

    fun etiquetaEn(indice: Int): String {
        var k = 0
        for (i in inicios.indices) {
            if (inicios[i] <= indice) k = i else break
        }
        return etiquetas.getOrElse(k) { "" }
    }

    Box(
        modifier.fillMaxSize()
            .padding(top = 8.dp, bottom = 130.dp)
            .onSizeChanged { alto = it.height }
    ) {
        if (alfa > 0.01f) {
            val posicion = if (arrastrando) dedo else fraccion
            val y = (posicion * recorrido).roundToInt()
            val indiceObjetivo = (posicion * maximo).roundToInt()
            Row(
                Modifier.align(Alignment.TopEnd)
                    .offset { IntOffset(0, y) }
                    .height(56.dp)
                    .graphicsLayer { this.alpha = alfa },
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (arrastrando) {
                    Surface(
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.primaryContainer,
                        contentColor = MaterialTheme.colorScheme.onPrimaryContainer
                    ) {
                        Text(
                            etiquetaEn(indiceObjetivo),
                            style = MaterialTheme.typography.titleMedium,
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp)
                        )
                    }
                }
                Box(
                    Modifier.width(40.dp).height(56.dp).pointerInput(Unit) {
                        detectVerticalDragGestures(
                            onDragStart = {
                                dedo = fraccionAct
                                arrastrando = true
                            },
                            onDragEnd = { arrastrando = false },
                            onDragCancel = { arrastrando = false }
                        ) { cambio, dy ->
                            cambio.consume()
                            dedo = (dedo + dy / recorridoAct).coerceIn(0f, 1f)
                            val destino = (dedo * maximoAct).roundToInt()
                            alcance.launch { estado.scrollToItem(destino) }
                        }
                    }
                ) {
                    Box(
                        Modifier.align(Alignment.CenterEnd)
                            .padding(end = 4.dp)
                            .width(ancho)
                            .height(40.dp)
                            .background(MaterialTheme.colorScheme.primary, CircleShape)
                    )
                }
            }
        }
    }
}
