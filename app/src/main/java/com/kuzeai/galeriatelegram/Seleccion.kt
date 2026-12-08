@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)

package com.kuzeai.galeriatelegram

import android.content.Context
import android.os.Build
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.imePadding
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.g000sha256.tdl.TdlResult
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

/**
 * La misma cuadrícula de siempre, pero con selección múltiple: se mantiene presionada una foto o
 * video para empezar a elegir; luego cada toque marca o desmarca. Arriba aparecen las acciones
 * (descargar, agregar a un álbum, eliminar).
 */
@Composable
internal fun CuadriculaSeleccionable(
    lista: List<ItemGaleria>,
    estado: LazyGridState,
    conCarrusel: Boolean,
    favoritos: Set<Long>,
    listaCarrusel: List<ItemGaleria>? = null,
    elementos: List<ItemGaleria>?,
    alCargar: (List<ItemGaleria>) -> Unit,
    albumes: Map<String, Set<Long>>,
    guardarAlbumes: (Map<String, Set<Long>>) -> Unit,
    albumActual: String? = null,
    cabecera: (@Composable () -> Unit)? = null,
    alSacar: ((List<ItemGaleria>) -> Unit)? = null,
    alPortada: ((ItemGaleria) -> Unit)? = null,
    alTocar: (ItemGaleria) -> Unit
) {
    var marcados by remember { mutableStateOf<Set<Long>>(emptySet()) }
    // Solo cuentan los marcados que siguen en esta lista
    val elegidos = remember(lista, marcados) { lista.filter { it.id in marcados } }
    val ids = remember(elegidos) { elegidos.map { it.id }.toSet() }
    BackHandler(enabled = ids.isNotEmpty()) { marcados = emptySet() }

    Box(Modifier.fillMaxSize()) {
        Cuadricula(
            lista = lista,
            estado = estado,
            conCarrusel = conCarrusel,
            favoritos = favoritos,
            listaCarrusel = listaCarrusel,
            cabecera = cabecera,
            seleccion = ids,
            alSeleccionar = { x -> marcados = if (x.id in marcados) marcados - x.id else marcados + x.id },
            alTocar = alTocar
        )
        if (ids.isNotEmpty()) {
            DisposableEffect(Unit) {
                Apariencia.seleccionando++
                onDispose { Apariencia.seleccionando-- }
            }
            BarraSeleccion(
                modifier = Modifier.align(Alignment.BottomCenter).navigationBarsPadding().imePadding(),
                elegidos = elegidos,
                elementos = elementos,
                alCargar = alCargar,
                albumes = albumes,
                guardarAlbumes = guardarAlbumes,
                albumActual = albumActual,
                alSacar = alSacar,
                alPortada = alPortada,
                alTodo = { marcados = lista.map { it.id }.toSet() },
                alSalir = { marcados = emptySet() }
            )
        }
    }
}

@Composable
private fun BarraSeleccion(
    modifier: Modifier,
    elegidos: List<ItemGaleria>,
    elementos: List<ItemGaleria>?,
    alCargar: (List<ItemGaleria>) -> Unit,
    albumes: Map<String, Set<Long>>,
    guardarAlbumes: (Map<String, Set<Long>>) -> Unit,
    albumActual: String?,
    alSacar: ((List<ItemGaleria>) -> Unit)?,
    alPortada: ((ItemGaleria) -> Unit)?,
    alTodo: () -> Unit,
    alSalir: () -> Unit
) {
    val ctx = LocalContext.current
    val alcance = rememberCoroutineScope()
    var dialogo by remember { mutableIntStateOf(0) } // 1 = álbum, 2 = eliminar
    var tarea by remember { mutableStateOf<String?>(null) }
    var detalle by remember { mutableStateOf("") }
    var avance by remember { mutableFloatStateOf(-1f) }
    var trabajo by remember { mutableStateOf<Job?>(null) }
    var nueva by remember { mutableStateOf("") }
    val ocupado = tarea != null

    fun descargar() {
        val items = elegidos
        trabajo = alcance.launch {
            tarea = "Descargando"
            avance = 0f
            var ok = 0
            try {
                for ((i, x) in items.withIndex()) {
                    detalle = "Archivo ${i + 1} de ${items.size}"
                    if (guardarEnTelefono(ctx, x) { avance = (i + it) / items.size }) ok++
                    Limpieza.borrar(x.archivoId)
                }
            } finally {
                tarea = null
                val mensaje = when {
                    Build.VERSION.SDK_INT < 29 -> "Necesita Android 10 o superior"
                    ok == items.size && ok == 1 -> "Guardado en el teléfono (TeleGalería)"
                    ok == items.size -> "$ok guardados en el teléfono (TeleGalería)"
                    else -> "Se guardaron $ok de ${items.size}"
                }
                Toast.makeText(ctx, mensaje, Toast.LENGTH_SHORT).show()
            }
            alSalir()
        }
    }

    fun eliminar() {
        val ids = elegidos.map { it.id }
        Papelera.enviar(ctx, ids)
        Toast.makeText(
            ctx,
            if (ids.size == 1) "Movido a la papelera" else "${ids.size} movidos a la papelera",
            Toast.LENGTH_SHORT
        ).show()
        alSalir()
    }

    fun agregar(nombre: String) {
        val ids = elegidos.map { it.id }
        guardarAlbumes(albumes + (nombre to ((albumes[nombre] ?: emptySet()) + ids)))
        dialogo = 0
        Toast.makeText(
            ctx,
            if (ids.size == 1) "Agregado a «$nombre»" else "${ids.size} agregados a «$nombre»",
            Toast.LENGTH_SHORT
        ).show()
        alSalir()
    }

    fun quitar() {
        val a = albumActual
        val ids = elegidos.map { it.id }.toSet()
        if (a != null) guardarAlbumes(albumes + (a to ((albumes[a] ?: emptySet()) - ids)))
        dialogo = 0
        alSalir()
    }

    Surface(
        modifier = modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
        shape = RoundedCornerShape(36.dp),
        color = MaterialTheme.colorScheme.secondaryContainer,
        shadowElevation = 6.dp
    ) {
        Row(
            Modifier.padding(horizontal = 4.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = alSalir, enabled = !ocupado) {
                Icon(painterResource(R.drawable.ic_cerrar), contentDescription = "Salir de la selección")
            }
            Text(
                "${elegidos.size}",
                style = MaterialTheme.typography.titleLarge,
                modifier = Modifier.weight(1f).padding(start = 4.dp)
            )
            TextButton(onClick = alTodo, enabled = !ocupado) { Text("Todo") }
            IconButton(onClick = { descargar() }, enabled = !ocupado) {
                Icon(painterResource(R.drawable.ic_descargar), contentDescription = "Descargar")
            }
            IconButton(onClick = { nueva = ""; dialogo = 1 }, enabled = !ocupado) {
                Icon(painterResource(R.drawable.ic_almacen), contentDescription = "Agregar al álbum")
            }
            if (alPortada != null && elegidos.size == 1) {
                TextButton(
                    onClick = {
                        alPortada(elegidos[0])
                        Toast.makeText(ctx, "Portada del álbum cambiada", Toast.LENGTH_SHORT).show()
                        alSalir()
                    },
                    enabled = !ocupado
                ) { Text("Portada") }
            }
            if (alSacar != null) {
                IconButton(onClick = { alSacar(elegidos); alSalir() }, enabled = !ocupado) {
                    Icon(
                        painterResource(R.drawable.ic_candado_abierto),
                        contentDescription = "Sacar de la carpeta privada"
                    )
                }
            }
            IconButton(onClick = { dialogo = 2 }, enabled = !ocupado) {
                Icon(painterResource(R.drawable.ic_borrar), contentDescription = "Eliminar")
            }
        }
    }

    if (dialogo == 1) {
        AlertDialog(
            onDismissRequest = { dialogo = 0 },
            title = { Text("Agregar al álbum") },
            text = {
                Column(
                    Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    if (albumActual != null) {
                        TextButton(onClick = { quitar() }) {
                            Text("Quitar de «$albumActual»", color = MaterialTheme.colorScheme.error)
                        }
                    }
                    if (albumes.isEmpty()) {
                        Text("Aún no tienes álbumes. Crea el primero aquí abajo.")
                    }
                    albumes.keys.forEach { nombre ->
                        Row(
                            Modifier.fillMaxWidth().clickable { agregar(nombre) }.padding(vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(painterResource(R.drawable.ic_almacen), contentDescription = null)
                            Text(
                                nombre,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.padding(start = 12.dp)
                            )
                        }
                    }
                    OutlinedTextField(
                        value = nueva,
                        onValueChange = { nueva = it },
                        singleLine = true,
                        label = { Text("Crear álbum") },
                        modifier = Modifier.fillMaxWidth().padding(top = 8.dp)
                    )
                }
            },
            confirmButton = {
                TextButton(
                    enabled = nueva.isNotBlank(),
                    onClick = { agregar(nueva.trim()) }
                ) { Text("Crear y agregar") }
            },
            dismissButton = { TextButton(onClick = { dialogo = 0 }) { Text("Cancelar") } }
        )
    }

    if (dialogo == 2) {
        AlertDialog(
            onDismissRequest = { dialogo = 0 },
            title = {
                Text(
                    if (elegidos.size == 1) "¿Mover 1 elemento a la papelera?"
                    else "¿Mover ${elegidos.size} elementos a la papelera?"
                )
            },
            text = {
                Text(
                    "Dejarán de verse en la galería. Puedes restaurarlos desde Ajustes > Papelera; " +
                        "a los 30 días se borran solos de tu canal de Telegram."
                )
            },
            confirmButton = {
                TextButton(onClick = { dialogo = 0; eliminar() }) { Text("Mover") }
            },
            dismissButton = { TextButton(onClick = { dialogo = 0 }) { Text("Cancelar") } }
        )
    }

    tarea?.let { t ->
        AlertDialog(
            onDismissRequest = {},
            title = { Text(t) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(detalle)
                    if (avance >= 0f) {
                        LinearProgressIndicator(
                            progress = { avance.coerceIn(0f, 1f) },
                            modifier = Modifier.fillMaxWidth()
                        )
                    } else {
                        LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                    }
                }
            },
            confirmButton = {
                if (t == "Descargando") {
                    TextButton(onClick = { trabajo?.cancel() }) { Text("Cancelar") }
                }
            }
        )
    }
}
