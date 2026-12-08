@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)

package com.kuzeai.galeriatelegram

import android.content.Context
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsTopHeight
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import dev.g000sha256.tdl.TdlResult
import kotlin.math.ceil
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch

/**
 * Papelera: lo que se "elimina" desde la galería deja de verse en todas las pantallas pero sigue
 * en tu canal de Telegram. A los 30 días se borra de verdad del canal. Antes de eso se puede
 * restaurar o borrar definitivamente desde Ajustes > Papelera.
 * En el teléfono solo se guarda qué mensajes están en la papelera y desde cuándo.
 */
object Papelera {
    const val DIAS = 30
    private const val VIDA_MS = DIAS * 24L * 60L * 60L * 1000L
    private const val DIA_MS = 24L * 60L * 60L * 1000L

    private val _estado = MutableStateFlow<Map<Long, Long>>(emptyMap())

    /** id del mensaje -> momento (en milisegundos) en que se mandó a la papelera. */
    val estado: StateFlow<Map<Long, Long>> = _estado
    private var cargada = false

    private fun prefs(ctx: Context) = ctx.getSharedPreferences("galeria", Context.MODE_PRIVATE)

    fun iniciar(ctx: Context) {
        if (cargada) return
        cargada = true
        _estado.value = prefs(ctx).getStringSet("papelera", emptySet())!!.mapNotNull {
            val p = it.split(":")
            val id = p.getOrNull(0)?.toLongOrNull()
            val t = p.getOrNull(1)?.toLongOrNull()
            if (id != null && t != null) id to t else null
        }.toMap()
    }

    private fun guardar(ctx: Context, nuevo: Map<Long, Long>) {
        prefs(ctx).edit().putStringSet("papelera", nuevo.map { "${it.key}:${it.value}" }.toSet()).apply()
        _estado.value = nuevo
    }

    fun enviar(ctx: Context, ids: Collection<Long>) {
        iniciar(ctx)
        val ahora = System.currentTimeMillis()
        guardar(ctx, _estado.value + ids.associateWith { ahora })
    }

    fun quitar(ctx: Context, ids: Collection<Long>) {
        iniciar(ctx)
        guardar(ctx, _estado.value - ids.toSet())
    }

    /** Los que ya cumplieron los 30 días. */
    fun vencidos(): Set<Long> {
        val limite = System.currentTimeMillis() - VIDA_MS
        return _estado.value.filter { it.value <= limite }.keys
    }

    fun diasRestantes(desde: Long): Int =
        ceil((desde + VIDA_MS - System.currentTimeMillis()).toDouble() / DIA_MS).toInt().coerceIn(0, DIAS)

    /** Borra de verdad los mensajes del canal. Devuelve los que sí se pudieron borrar. */
    suspend fun borrarDeTelegram(ctx: Context, ids: Collection<Long>): Set<Long> {
        val c = TelegramAuth.cliente ?: return emptySet()
        val canal = prefs(ctx).getLong("canal_id", 0L)
        if (canal == 0L) return emptySet()
        val borrados = HashSet<Long>()
        for (grupo in ids.toList().chunked(100)) {
            val r = c.deleteMessages(chatId = canal, messageIds = grupo.toLongArray(), revoke = true)
            if (r !is TdlResult.Success) break
            borrados.addAll(grupo)
        }
        return borrados
    }
}

/** Pantalla completa de la papelera: se eligen elementos para restaurarlos o borrarlos para siempre. */
@Composable
fun PantallaPapelera(
    modifier: Modifier = Modifier,
    elementos: List<ItemGaleria>?,
    papelera: Map<Long, Long>,
    favoritos: Set<Long>,
    alBorrarDefinitivo: (Set<Long>) -> Unit,
    alCerrar: () -> Unit
) {
    val ctx = LocalContext.current
    val alcance = rememberCoroutineScope()
    val estado = rememberLazyGridState()
    val lista = remember(elementos, papelera) {
        elementos?.filter { it.id in papelera } ?: emptyList()
    }
    var marcados by remember { mutableStateOf<Set<Long>>(emptySet()) }
    val elegidos = remember(lista, marcados) { lista.filter { it.id in marcados }.map { it.id }.toSet() }
    var confirmar by remember { mutableStateOf<Set<Long>?>(null) }
    var trabajando by remember { mutableStateOf(false) }
    val masProximo = remember(lista, papelera) {
        lista.minOfOrNull { Papelera.diasRestantes(papelera[it.id] ?: 0L) }
    }
    val insignias = remember(lista, papelera) {
        lista.associate {
            val d = Papelera.diasRestantes(papelera[it.id] ?: 0L)
            it.id to (if (d == 0) "Hoy" else "$d d")
        }
    }
    BackHandler { if (marcados.isNotEmpty()) marcados = emptySet() else alCerrar() }

    val alternar = { x: ItemGaleria ->
        marcados = if (x.id in marcados) marcados - x.id else marcados + x.id
    }

    Box(modifier.fillMaxSize().background(MaterialTheme.colorScheme.surface).pointerInput(Unit) {}) {
        Column(Modifier.fillMaxSize()) {
            Spacer(
                Modifier.fillMaxWidth()
                    .windowInsetsTopHeight(WindowInsets.statusBars)
                    .background(MaterialTheme.colorScheme.surface)
            )
            Box(Modifier.fillMaxSize()) {
                if (lista.isEmpty()) {
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Column(
                            Modifier.padding(32.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Text("La papelera está vacía", style = MaterialTheme.typography.titleLargeEmphasized)
                            Text(
                                "Lo que elimines de la galería aparecerá aquí durante ${Papelera.DIAS} días.",
                                style = MaterialTheme.typography.bodyMedium
                            )
                        }
                    }
                } else {
                    Cuadricula(
                        lista = lista,
                        estado = estado,
                        conCarrusel = false,
                        favoritos = favoritos,
                        insignias = insignias,
                        cabecera = {
                            Column(Modifier.fillMaxWidth().padding(start = 4.dp, top = 72.dp, bottom = 12.dp)) {
                                Text("Papelera", style = MaterialTheme.typography.headlineLargeEmphasized)
                                Text(
                                    textoCantidad(lista.size),
                                    style = MaterialTheme.typography.bodyLarge,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Text(
                                    "Se borran solos de Telegram a los ${Papelera.DIAS} días." +
                                        (masProximo?.let { " El más próximo, en $it " + if (it == 1) "día." else "días." } ?: ""),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        },
                        seleccion = elegidos,
                        alSeleccionar = alternar,
                        alTocar = alternar
                    )
                }
                Surface(
                    modifier = Modifier.align(Alignment.TopCenter).fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    shape = RoundedCornerShape(36.dp),
                    color = MaterialTheme.colorScheme.secondaryContainer,
                    shadowElevation = 6.dp
                ) {
                    Row(
                        Modifier.padding(horizontal = 4.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        IconButton(onClick = alCerrar) {
                            Icon(painterResource(R.drawable.ic_cerrar), contentDescription = "Cerrar papelera")
                        }
                        Text(
                            if (elegidos.isEmpty()) "Papelera" else "${elegidos.size}",
                            style = MaterialTheme.typography.titleLarge,
                            modifier = Modifier.weight(1f).padding(start = 4.dp)
                        )
                        TextButton(
                            enabled = lista.isNotEmpty(),
                            onClick = { marcados = lista.map { it.id }.toSet() }
                        ) { Text("Todo") }
                        FilledTonalButton(
                            enabled = elegidos.isNotEmpty(),
                            onClick = {
                                Papelera.quitar(ctx, elegidos)
                                Toast.makeText(
                                    ctx,
                                    if (elegidos.size == 1) "Restaurado" else "${elegidos.size} restaurados",
                                    Toast.LENGTH_SHORT
                                ).show()
                                marcados = emptySet()
                            }
                        ) { Text("Restaurar") }
                        IconButton(
                            enabled = lista.isNotEmpty() && !trabajando,
                            onClick = { confirmar = if (elegidos.isEmpty()) lista.map { it.id }.toSet() else elegidos }
                        ) {
                            Icon(
                                painterResource(R.drawable.ic_borrar),
                                contentDescription = if (elegidos.isEmpty()) "Vaciar papelera" else "Borrar definitivamente"
                            )
                        }
                    }
                }
            }
        }
    }

    confirmar?.let { ids ->
        AlertDialog(
            onDismissRequest = { confirmar = null },
            title = {
                Text(
                    if (ids.size == 1) "¿Borrar 1 elemento para siempre?"
                    else "¿Borrar ${ids.size} elementos para siempre?"
                )
            },
            text = {
                Text(
                    "Se borrarán de tu canal de Telegram. No se puede deshacer. " +
                        "Las copias que tengas en el celular no se tocan."
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    confirmar = null
                    trabajando = true
                    alcance.launch {
                        val borrados = Papelera.borrarDeTelegram(ctx, ids)
                        trabajando = false
                        if (borrados.isNotEmpty()) {
                            alBorrarDefinitivo(borrados)
                            marcados = marcados - borrados
                        }
                        Toast.makeText(
                            ctx,
                            when {
                                borrados.isEmpty() -> "No se pudo borrar"
                                borrados.size == ids.size -> "Borrado definitivamente"
                                else -> "Se borraron ${borrados.size} de ${ids.size}"
                            },
                            Toast.LENGTH_SHORT
                        ).show()
                    }
                }) { Text("Borrar") }
            },
            dismissButton = { TextButton(onClick = { confirmar = null }) { Text("Cancelar") } }
        )
    }

    if (trabajando) {
        AlertDialog(
            onDismissRequest = {},
            title = { Text("Borrando") },
            text = { LinearProgressIndicator(modifier = Modifier.fillMaxWidth()) },
            confirmButton = {}
        )
    }
}
