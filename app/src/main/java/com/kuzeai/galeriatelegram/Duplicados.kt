@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)

package com.kuzeai.galeriatelegram

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext

/**
 * Busca fotos y videos casi idénticos usando solo la miniatura que Telegram ya trae con cada
 * archivo (no descarga nada): se compara una versión de 16x16 en grises.
 */
object Duplicados {
    private class Firma(val hash: Long, val gris: ByteArray)

    private val cache = java.util.concurrent.ConcurrentHashMap<Long, Firma>()

    private fun firma(x: ItemGaleria): Firma? {
        cache[x.id]?.let { return it }
        val datos = x.mini ?: return null
        val b = BitmapFactory.decodeByteArray(datos, 0, datos.size) ?: return null
        val chico = Bitmap.createScaledBitmap(b, 16, 16, true)
        if (chico !== b) b.recycle()
        val px = IntArray(256)
        chico.getPixels(px, 0, 16, 0, 0, 16, 16)
        chico.recycle()
        val gris = ByteArray(256)
        for (i in 0 until 256) {
            val c = px[i]
            val l = 0.299 * ((c shr 16) and 0xFF) + 0.587 * ((c shr 8) and 0xFF) + 0.114 * (c and 0xFF)
            gris[i] = l.toInt().toByte()
        }
        // Huella de 64 bits: cada bloque de 2x2 contra el promedio
        val medias = IntArray(64)
        var suma = 0
        for (fila in 0 until 8) {
            for (col in 0 until 8) {
                var s = 0
                for (dy in 0..1) {
                    for (dx in 0..1) s += gris[(fila * 2 + dy) * 16 + col * 2 + dx].toInt() and 0xFF
                }
                medias[fila * 8 + col] = s / 4
                suma += s / 4
            }
        }
        val promedio = suma / 64
        var h = 0L
        for (i in 0 until 64) if (medias[i] > promedio) h = h or (1L shl i)
        val f = Firma(h, gris)
        cache[x.id] = f
        return f
    }

    /** Grupos de 2 o más casi idénticos; dentro de cada grupo, el más viejo va primero. */
    suspend fun buscar(lista: List<ItemGaleria>): List<List<ItemGaleria>> =
        withContext(Dispatchers.Default) {
            val validos = ArrayList<ItemGaleria>()
            val firmas = ArrayList<Firma>()
            for (x in lista) {
                val f = firma(x) ?: continue
                validos.add(x)
                firmas.add(f)
            }
            val n = validos.size
            val padre = IntArray(n) { it }
            fun raiz(i: Int): Int {
                var r = i
                while (padre[r] != r) {
                    padre[r] = padre[padre[r]]
                    r = padre[r]
                }
                return r
            }
            for (i in 0 until n) {
                if (i % 100 == 0) ensureActive()
                val a = firmas[i]
                for (j in i + 1 until n) {
                    val b = firmas[j]
                    if ((a.hash xor b.hash).countOneBits() > 6) continue
                    if (validos[i].esVideo != validos[j].esVideo || validos[i].vertical != validos[j].vertical) continue
                    var d = 0
                    for (k in 0 until 256) {
                        d += Math.abs((a.gris[k].toInt() and 0xFF) - (b.gris[k].toInt() and 0xFF))
                    }
                    // diferencia promedio de 6 niveles de gris por punto o menos
                    if (d <= 256 * 6) {
                        val ra = raiz(i)
                        val rb = raiz(j)
                        if (ra != rb) padre[ra] = rb
                    }
                }
            }
            val grupos = HashMap<Int, MutableList<ItemGaleria>>()
            for (i in 0 until n) grupos.getOrPut(raiz(i)) { mutableListOf() }.add(validos[i])
            grupos.values
                .filter { it.size >= 2 }
                .map { g -> g.sortedBy { it.fecha } }
                .sortedByDescending { it.size }
        }
}

/** Pantalla para revisar los duplicados y mandar los que sobran a la papelera. */
@Composable
fun PantallaDuplicados(
    modifier: Modifier = Modifier,
    elementos: List<ItemGaleria>?,
    alCargar: (List<ItemGaleria>) -> Unit,
    favoritos: Set<Long>,
    alFavorito: (ItemGaleria) -> Unit,
    albumes: Map<String, Set<Long>>,
    guardarAlbumes: (Map<String, Set<Long>>) -> Unit,
    alCerrar: () -> Unit
) {
    val ctx = LocalContext.current
    BackHandler { alCerrar() }
    var grupos by remember { mutableStateOf<List<List<ItemGaleria>>?>(null) }
    var marcados by remember { mutableStateOf<Set<Long>>(emptySet()) }
    var confirmar by remember { mutableStateOf(false) }
    var abierto by remember { mutableStateOf<ItemGaleria?>(null) }
    var navegables by remember { mutableStateOf<List<ItemGaleria>>(emptyList()) }

    LaunchedEffect(elementos) {
        if (elementos == null) return@LaunchedEffect
        val nuevos = Duplicados.buscar(elementos)
        grupos = nuevos
        val vivos = nuevos.flatten().map { it.id }.toSet()
        marcados = marcados.filter { it in vivos }.toSet()
    }
    val lista = grupos
    val sobrantes = remember(lista) {
        lista?.flatMap { it.drop(1) }?.map { it.id }?.toSet() ?: emptySet()
    }

    Box(modifier.fillMaxSize().background(MaterialTheme.colorScheme.surface).pointerInput(Unit) {}) {
        Column(Modifier.fillMaxSize()) {
            Spacer(Modifier.fillMaxWidth().windowInsetsTopHeight(WindowInsets.statusBars))
            Row(
                Modifier.fillMaxWidth().padding(start = 8.dp, end = 12.dp, top = 24.dp, bottom = 12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                FilledTonalIconButton(onClick = alCerrar, modifier = Modifier.size(52.dp)) {
                    Icon(painterResource(R.drawable.ic_atras), contentDescription = "Atrás")
                }
                Column(Modifier.padding(start = 12.dp)) {
                    Text("Duplicados", style = MaterialTheme.typography.headlineLargeEmphasized)
                    Text(
                        when {
                            lista == null -> "Buscando…"
                            lista.isEmpty() -> "Sin duplicados"
                            else -> "${lista.size} grupos · ${sobrantes.size} de sobra"
                        },
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            Box(Modifier.weight(1f).fillMaxWidth()) {
                when {
                    lista == null -> ContainedLoadingIndicator(modifier = Modifier.align(Alignment.Center))
                    lista.isEmpty() -> Column(
                        Modifier.align(Alignment.Center).padding(32.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Text("No encontré duplicados", style = MaterialTheme.typography.titleLargeEmphasized)
                        Text(
                            "Aquí aparecen las fotos y videos casi idénticos para que borres los que sobran.",
                            style = MaterialTheme.typography.bodyMedium,
                            textAlign = TextAlign.Center
                        )
                    }
                    else -> LazyColumn(
                        Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(bottom = 160.dp)
                    ) {
                        item {
                            Text(
                                "Toca para marcar lo que quieras borrar. Mantén presionado para verlo en grande.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(horizontal = 20.dp)
                            )
                        }
                        items(lista, key = { it.first().id }) { g ->
                            GrupoDuplicados(
                                grupo = g,
                                marcados = marcados,
                                alMarcar = { x ->
                                    marcados = if (x.id in marcados) marcados - x.id else marcados + x.id
                                },
                                alVer = { x -> navegables = g; abierto = x }
                            )
                        }
                    }
                }
            }
        }

        if (lista != null && lista.isNotEmpty()) {
            Surface(
                modifier = Modifier.align(Alignment.BottomCenter)
                    .windowInsetsPadding(WindowInsets.navigationBars)
                    .padding(16.dp),
                shape = RoundedCornerShape(36.dp),
                color = MaterialTheme.colorScheme.secondaryContainer,
                shadowElevation = 6.dp
            ) {
                Row(
                    Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    TextButton(
                        onClick = { marcados = if (marcados == sobrantes) emptySet() else sobrantes }
                    ) { Text(if (marcados == sobrantes) "Quitar marcas" else "Marcar sobrantes") }
                    FilledTonalButton(
                        enabled = marcados.isNotEmpty(),
                        onClick = { confirmar = true }
                    ) { Text("Papelera (${marcados.size})") }
                }
            }
        }

        abierto?.let { item ->
            Visor(
                item = item,
                lista = navegables,
                alBorrado = { borrado ->
                    val i = navegables.indexOfFirst { it.id == borrado.id }
                    val resto = navegables.filter { it.id != borrado.id }
                    alCargar((elementos ?: emptyList()).filter { it.id != borrado.id })
                    navegables = resto
                    abierto = resto.getOrNull(minOf(i, resto.lastIndex))
                },
                favoritos = favoritos,
                alFavorito = alFavorito,
                carpetas = albumes,
                alAlternar = { n, x ->
                    val dentro = albumes[n] ?: emptySet()
                    guardarAlbumes(albumes + (n to (if (x.id in dentro) dentro - x.id else dentro + x.id)))
                },
                alNueva = { n, x ->
                    guardarAlbumes(albumes + (n to ((albumes[n] ?: emptySet()) + x.id)))
                }
            ) { abierto = null }
        }
    }

    if (confirmar) {
        AlertDialog(
            onDismissRequest = { confirmar = false },
            title = {
                Text(
                    if (marcados.size == 1) "¿Mover 1 elemento a la papelera?"
                    else "¿Mover ${marcados.size} elementos a la papelera?"
                )
            },
            text = {
                Text(
                    "Puedes restaurarlos desde Ajustes > Papelera; " +
                        "a los 30 días se borran solos de tu canal de Telegram."
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        val ids = marcados.toList()
                        confirmar = false
                        Papelera.enviar(ctx, ids)
                        marcados = emptySet()
                        Toast.makeText(
                            ctx,
                            if (ids.size == 1) "Movido a la papelera" else "${ids.size} movidos a la papelera",
                            Toast.LENGTH_SHORT
                        ).show()
                    }
                ) { Text("Mover") }
            },
            dismissButton = { TextButton(onClick = { confirmar = false }) { Text("Cancelar") } }
        )
    }
}

@Composable
private fun GrupoDuplicados(
    grupo: List<ItemGaleria>,
    marcados: Set<Long>,
    alMarcar: (ItemGaleria) -> Unit,
    alVer: (ItemGaleria) -> Unit
) {
    Column(Modifier.fillMaxWidth().padding(top = 12.dp)) {
        Text(
            "${grupo.size} " + (if (grupo.first().esVideo) "videos parecidos" else "fotos parecidas"),
            style = MaterialTheme.typography.titleMedium,
            modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp)
        )
        LazyRow(
            contentPadding = PaddingValues(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            items(grupo, key = { it.id }) { x ->
                CeldaDuplicado(
                    x = x,
                    original = x.id == grupo.first().id,
                    marcado = x.id in marcados,
                    alMarcar = { alMarcar(x) },
                    alVer = { alVer(x) }
                )
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun CeldaDuplicado(
    x: ItemGaleria,
    original: Boolean,
    marcado: Boolean,
    alMarcar: () -> Unit,
    alVer: () -> Unit
) {
    Box(
        Modifier.size(112.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(MaterialTheme.colorScheme.surfaceContainerHigh)
            .combinedClickable(onClick = alMarcar, onLongClick = alVer)
    ) {
        Miniatura(x, 256, true, Modifier.fillMaxSize())
        if (marcado) Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.35f)))
        if (original) {
            Surface(
                modifier = Modifier.align(Alignment.BottomStart).padding(6.dp),
                shape = CircleShape,
                color = MaterialTheme.colorScheme.secondaryContainer
            ) {
                Text(
                    "Original",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                )
            }
        }
        Box(
            Modifier.align(Alignment.TopEnd).padding(8.dp).size(22.dp)
                .background(
                    if (marcado) MaterialTheme.colorScheme.primary else Color.Black.copy(alpha = 0.25f),
                    CircleShape
                )
                .then(if (marcado) Modifier else Modifier.border(1.5.dp, Color.White, CircleShape)),
            contentAlignment = Alignment.Center
        ) {
            if (marcado) {
                Icon(
                    painterResource(R.drawable.ic_check), null,
                    Modifier.size(14.dp),
                    tint = MaterialTheme.colorScheme.onPrimary
                )
            }
        }
    }
}
