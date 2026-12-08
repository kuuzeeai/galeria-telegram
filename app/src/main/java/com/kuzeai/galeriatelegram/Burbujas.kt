@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)

package com.kuzeai.galeriatelegram

import androidx.compose.foundation.interaction.collectIsPressedAsState
import android.content.Context
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.animateOffsetAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import kotlin.math.roundToInt

/** Una burbuja de la parrilla de colecciones (Favoritos, Capturas, Privada...). */
internal class DatosBurbuja(val icono: Int, val texto: String, val alTocar: () -> Unit)

/** Orden de las burbujas, guardado en el teléfono. */
object OrdenBurbujas {
    val porDefecto = listOf("favoritos", "capturas", "privada", "papelera", "ajustes")

    private fun prefs(ctx: Context) = ctx.getSharedPreferences("galeria", Context.MODE_PRIVATE)

    fun leer(ctx: Context): List<String> {
        val guardado = (prefs(ctx).getString("orden_burbujas", null) ?: "")
            .split(',').filter { it in porDefecto }.distinct()
        return guardado + porDefecto.filter { it !in guardado }
    }

    fun guardar(ctx: Context, orden: List<String>) {
        prefs(ctx).edit().putString("orden_burbujas", orden.joinToString(",")).apply()
    }
}

/** Portada elegida de cada álbum (nombre del álbum -> id de la foto), guardada en el teléfono. */
object Portadas {
    private fun prefs(ctx: Context) = ctx.getSharedPreferences("galeria", Context.MODE_PRIVATE)

    fun leer(ctx: Context): Map<String, Long> {
        val txt = prefs(ctx).getString("portadas_albumes", null) ?: return emptyMap()
        return try {
            val o = org.json.JSONObject(txt)
            val m = LinkedHashMap<String, Long>()
            for (k in o.keys()) m[k] = o.getLong(k)
            m
        } catch (e: Exception) {
            emptyMap()
        }
    }

    fun guardar(ctx: Context, portadas: Map<String, Long>) {
        val o = org.json.JSONObject()
        for ((k, v) in portadas) o.put(k, v)
        prefs(ctx).edit().putString("portadas_albumes", o.toString()).apply()
    }
}

/**
 * Parrilla de burbujas de dos columnas. Se toca para abrir; si mantienes presionada una y la
 * mueves, las demás se acomodan y el nuevo orden se guarda.
 */
@Composable
internal fun BurbujasColeccion(
    orden: List<String>,
    burbujas: Map<String, DatosBurbuja>,
    alOrdenar: (List<String>) -> Unit,
    modifier: Modifier = Modifier
) {
    val densidad = LocalDensity.current
    val tacto = LocalHapticFeedback.current
    val sepPx = with(densidad) { 8.dp.toPx() }
    val altoPx = with(densidad) { 52.dp.toPx() }
    var ancho by remember { mutableIntStateOf(0) }
    var lista by remember(orden) { mutableStateOf(orden.filter { it in burbujas }) }
    var arrastrado by remember { mutableStateOf<String?>(null) }
    var movimiento by remember { mutableStateOf(Offset.Zero) }
    val avisar by rememberUpdatedState(alOrdenar)
    val filas = (lista.size + 1) / 2

    fun anchoCelda(): Float = if (ancho > 0) (ancho - sepPx) / 2f else 0f
    // Si sobra una burbuja sola en la última fila, esa burbuja se alarga de lado a lado
    fun esAncha(i: Int): Boolean = lista.size % 2 == 1 && i == lista.size - 1
    fun anchoDe(i: Int): Float = if (esAncha(i)) ancho.toFloat() else anchoCelda()
    fun posicion(i: Int): Offset =
        Offset((i % 2) * (anchoCelda() + sepPx), (i / 2) * (altoPx + sepPx))

    Box(
        modifier.fillMaxWidth()
            .height(with(densidad) { (altoPx * filas + sepPx * (filas - 1).coerceAtLeast(0)).toDp() })
            .onSizeChanged { ancho = it.width }
    ) {
        lista.forEachIndexed { i, clave ->
            key(clave) {
                val datos = burbujas[clave]
                if (datos != null) {
                    val activo = arrastrado == clave
                    val destino = posicion(i)
                    val animado by animateOffsetAsState(
                        destino, spring<Offset>(stiffness = Spring.StiffnessMediumLow), label = "burbuja"
                    )
                    val escala by animateFloatAsState(if (activo) 1.06f else 1f, label = "escala")
                    val pos = if (activo) destino + movimiento else animado
                    Box(
                        Modifier
                            .offset { IntOffset(pos.x.roundToInt(), pos.y.roundToInt()) }
                            .size(
                                with(densidad) { anchoDe(i).toDp() },
                                with(densidad) { altoPx.toDp() }
                            )
                            .zIndex(if (activo) 1f else 0f)
                            .pointerInput(clave) {
                                detectDragGesturesAfterLongPress(
                                    onDragStart = {
                                        tacto.performHapticFeedback(HapticFeedbackType.LongPress)
                                        arrastrado = clave
                                        movimiento = Offset.Zero
                                    },
                                    onDragEnd = {
                                        arrastrado = null
                                        movimiento = Offset.Zero
                                        avisar(lista)
                                    },
                                    onDragCancel = {
                                        arrastrado = null
                                        movimiento = Offset.Zero
                                        avisar(lista)
                                    },
                                    onDrag = { cambio, delta ->
                                        cambio.consume()
                                        movimiento += delta
                                        val actual = lista.indexOf(clave)
                                        if (actual >= 0) {
                                            val centro = posicion(actual) + movimiento +
                                                Offset(anchoDe(actual) / 2f, altoPx / 2f)
                                            val col = if (centro.x < ancho / 2f) 0 else 1
                                            val fila = (centro.y / (altoPx + sepPx)).toInt()
                                                .coerceIn(0, filas - 1)
                                            val nuevo = (fila * 2 + col).coerceIn(0, lista.size - 1)
                                            if (nuevo != actual) {
                                                val antes = posicion(actual)
                                                lista = lista.toMutableList().apply {
                                                    removeAt(actual)
                                                    add(nuevo, clave)
                                                }
                                                movimiento += antes - posicion(nuevo)
                                            }
                                        }
                                    }
                                )
                            }
                            .graphicsLayer { scaleX = escala; scaleY = escala }
                    ) {
                        Burbuja(datos, activo, esAncha(i)) { if (arrastrado == null) datos.alTocar() }
                    }
                }
            }
        }
    }
}

@Composable
private fun Burbuja(datos: DatosBurbuja, activo: Boolean, ancha: Boolean, alTocar: () -> Unit) {
    val fuente = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }
    val presionada by fuente.collectIsPressedAsState()
    val hundida by animateFloatAsState(
        if (presionada) 0.9f else 1f,
        spring(Spring.DampingRatioMediumBouncy, Spring.StiffnessMediumLow), label = "hundida"
    )
    Surface(
        onClick = alTocar,
        interactionSource = fuente,
        shape = CircleShape,
        color = if (activo) MaterialTheme.colorScheme.surfaceContainerHighest
        else MaterialTheme.colorScheme.surfaceContainerHigh,
        shadowElevation = if (activo) 8.dp else 0.dp,
        modifier = Modifier.graphicsLayer { scaleX = hundida; scaleY = hundida }.fillMaxSize()
    ) {
        Box(Modifier.fillMaxSize()) {
            if (ancha) {
                // Burbuja alargada: icono y título juntos, centrados
                Row(
                    Modifier.align(Alignment.Center),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(
                        painterResource(datos.icono), null,
                        Modifier.size(22.dp),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        datos.texto,
                        style = MaterialTheme.typography.titleSmall,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            } else {
                Icon(
                    painterResource(datos.icono), null,
                    Modifier.align(Alignment.CenterStart).padding(start = 18.dp).size(22.dp),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    datos.texto,
                    style = MaterialTheme.typography.titleSmall,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.align(Alignment.Center).padding(horizontal = 44.dp)
                )
            }
        }
    }
}
