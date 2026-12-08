@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)

package com.kuzeai.galeriatelegram

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp

/** Las capturas de pantalla se reconocen por el nombre que les pone Android (Screenshot_...). */
internal fun esCaptura(x: ItemGaleria): Boolean {
    if (x.esVideo) return false
    val n = x.nombre.lowercase()
    return "screenshot" in n || "captura de pantalla" in n || "screen_shot" in n ||
        "screen shot" in n || "pantallazo" in n
}

/** Pantalla completa con solo las capturas de pantalla. */
@Composable
fun PantallaCapturas(
    modifier: Modifier = Modifier,
    elementos: List<ItemGaleria>?,
    alCargar: (List<ItemGaleria>) -> Unit,
    favoritos: Set<Long>,
    alFavorito: (ItemGaleria) -> Unit,
    albumes: Map<String, Set<Long>>,
    guardarAlbumes: (Map<String, Set<Long>>) -> Unit,
    alCerrar: () -> Unit
) {
    BackHandler { alCerrar() }
    val estado = rememberLazyGridState()
    var abierto by remember { mutableStateOf<ItemGaleria?>(null) }
    var navegables by remember { mutableStateOf<List<ItemGaleria>>(emptyList()) }
    val lista = remember(elementos) { elementos?.filter { esCaptura(it) } ?: emptyList() }

    Box(modifier.fillMaxSize().background(MaterialTheme.colorScheme.surface).pointerInput(Unit) {}) {
        Column(Modifier.fillMaxSize()) {
            Spacer(Modifier.fillMaxWidth().windowInsetsTopHeight(WindowInsets.statusBars))
            val cabecera: @Composable () -> Unit = {
                Row(
                    Modifier.fillMaxWidth().padding(start = 0.dp, end = 12.dp, top = 24.dp, bottom = 12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    FilledTonalIconButton(onClick = alCerrar, modifier = Modifier.size(52.dp)) {
                        Icon(painterResource(R.drawable.ic_atras), contentDescription = "Atrás")
                    }
                    Column(Modifier.padding(start = 12.dp)) {
                        Text("Capturas", style = MaterialTheme.typography.headlineLargeEmphasized)
                        Text(
                            textoCantidad(lista.size),
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
            Box(Modifier.fillMaxSize()) {
                if (lista.isEmpty()) {
                    Column(Modifier.fillMaxSize()) {
                        cabecera()
                        Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                            Column(
                                Modifier.padding(32.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Text("No hay capturas", style = MaterialTheme.typography.titleLargeEmphasized)
                                Text(
                                    "Aquí salen las imágenes cuyo nombre empieza con Screenshot.",
                                    style = MaterialTheme.typography.bodyMedium,
                                    textAlign = TextAlign.Center
                                )
                            }
                        }
                    }
                } else {
                    CuadriculaSeleccionable(
                        lista = lista,
                        estado = estado,
                        conCarrusel = false,
                        favoritos = favoritos,
                        elementos = elementos,
                        alCargar = alCargar,
                        albumes = albumes,
                        guardarAlbumes = guardarAlbumes,
                        cabecera = cabecera
                    ) { navegables = lista; abierto = it }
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
}
