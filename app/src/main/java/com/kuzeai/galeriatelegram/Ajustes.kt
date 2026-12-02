@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)

package com.kuzeai.galeriatelegram

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Spacer
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.LargeFlexibleTopAppBar
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.toShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp

/** Pantalla de Ajustes: aquí vive lo que antes estaba en la pantalla de inicio. */
@Composable
fun Ajustes(
    modifier: Modifier = Modifier,
    alVolver: () -> Unit = {},
    favoritos: Set<Long> = emptySet(),
    albumes: Map<String, Set<Long>> = emptyMap(),
    alRestaurar: (DatosGuardados) -> Unit = {},
    musicaActiva: Boolean = false,
    alMusica: (Boolean) -> Unit = {}
) {
    val scroll = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()
    Column(modifier.fillMaxSize().nestedScroll(scroll.nestedScrollConnection)) {
        LargeFlexibleTopAppBar(
            title = { Text("Ajustes", style = MaterialTheme.typography.headlineLargeEmphasized) },
            navigationIcon = {
                FilledTonalIconButton(
                    onClick = alVolver,
                    modifier = Modifier.padding(start = 8.dp).size(52.dp)
                ) {
                    Icon(painterResource(R.drawable.ic_atras), contentDescription = "Atrás")
                }
            },
            scrollBehavior = scroll
        )
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 140.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            TarjetaAjuste(
                tonoFuerte = true
            ) {
                PerfilCuenta()
            }
            TarjetaAjuste(
                titulo = "Copia de seguridad",
                icono = R.drawable.ic_nube,
                forma = MaterialShapes.Cookie9Sided.toShape(),
                desplegable = true
            ) {
                PanelSubida()
                PanelAutomatico()
                SubSeccion("Favoritos y álbumes") { PanelDatos(favoritos, albumes, alRestaurar) }
                SubSeccion("Descargar todo") { PanelRespaldo() }
            }
            TarjetaAjuste(
                titulo = "Reproducción",
                icono = R.drawable.ic_play,
                forma = MaterialShapes.Cookie12Sided.toShape(),
                desplegable = true
            ) {
                PanelReproduccion()
            }
            TarjetaAjuste(
                titulo = "Música",
                icono = R.drawable.ic_musica,
                forma = MaterialShapes.Cookie12Sided.toShape(),
                desplegable = true
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        "Activar música",
                        style = MaterialTheme.typography.titleMedium,
                        modifier = Modifier.weight(1f)
                    )
                    Switch(
                        checked = musicaActiva,
                        onCheckedChange = alMusica,
                        thumbContent = if (musicaActiva) {
                            { Icon(painterResource(R.drawable.ic_check), null, Modifier.size(SwitchDefaults.IconSize)) }
                        } else null
                    )
                }
                Text(
                    "Activado: aparece la pestaña Música en la barra de abajo y un apartado de copia de " +
                        "seguridad para tu música.",
                    style = MaterialTheme.typography.bodySmall
                )
                if (musicaActiva) PanelAutomaticoMusica()
            }
            if (musicaActiva) {
                TarjetaAjuste(
                    titulo = "Copia de música",
                    icono = R.drawable.ic_nube,
                    forma = MaterialShapes.Cookie9Sided.toShape(),
                    desplegable = true
                ) {
                    PanelSubidaMusica(activa = true)
                    SubSeccion("Descargar todo") { PanelRespaldoMusica() }
                }
            }
            TarjetaAjuste(
                titulo = "Almacenamiento",
                icono = R.drawable.ic_almacen,
                forma = MaterialShapes.Sunny.toShape(),
                desplegable = true
            ) {
                BarraAlmacenamiento()
                UsoPorTipo()
                BotonLimpiar()
                PanelLiberar()
                SubSeccion("Carpetas del dispositivo") { PanelCarpetas() }
            }
        }
    }
}

/** Sección plegable dentro de una burbuja de ajustes. */
@Composable
private fun SubSeccion(titulo: String, contenido: @Composable () -> Unit) {
    var abierta by remember { mutableStateOf(false) }
    val giro by animateFloatAsState(if (abierta) 90f else -90f, label = "flechaSub")
    Surface(
        shape = RoundedCornerShape(24.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHighest,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(Modifier.padding(horizontal = 20.dp, vertical = 16.dp)) {
            Row(
                Modifier.fillMaxWidth().clickable { abierta = !abierta },
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    titulo,
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.weight(1f)
                )
                Icon(
                    painterResource(R.drawable.ic_atras), null,
                    Modifier.size(24.dp).graphicsLayer { rotationZ = giro }
                )
            }
            AnimatedVisibility(visible = abierta) {
                Column(
                    modifier = Modifier.padding(top = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) { contenido() }
            }
        }
    }
}

@Composable
private fun TarjetaAjuste(
    titulo: String? = null,
    icono: Int? = null,
    forma: Shape = MaterialShapes.Cookie12Sided.toShape(),
    tonoFuerte: Boolean = false,
    desplegable: Boolean = false,
    contenido: @Composable () -> Unit
) {
    val c = MaterialTheme.colorScheme
    var abierto by remember { mutableStateOf(!desplegable) }
    Surface(
        shape = RoundedCornerShape(32.dp),
        color = if (tonoFuerte) c.primaryContainer else c.surfaceContainerHigh,
        contentColor = if (tonoFuerte) c.onPrimaryContainer else c.onSurface,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(24.dp),
            verticalArrangement = if (desplegable) Arrangement.Top else Arrangement.spacedBy(16.dp)
        ) {
            if (titulo != null && icono != null) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = if (desplegable) Modifier.fillMaxWidth().clickable { abierto = !abierto } else Modifier
                ) {
                    Box(
                        Modifier.size(52.dp).background(
                            if (tonoFuerte) c.primary else c.secondaryContainer, forma
                        ),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            painterResource(icono), null,
                            Modifier.size(26.dp),
                            tint = if (tonoFuerte) c.onPrimary else c.onSecondaryContainer
                        )
                    }
                    Text(
                        titulo,
                        style = MaterialTheme.typography.titleLargeEmphasized,
                        modifier = Modifier.padding(start = 16.dp)
                    )
                }
            }
            if (desplegable) {
                AnimatedVisibility(visible = abierto) {
                    Column(
                        modifier = Modifier.padding(top = 16.dp),
                        verticalArrangement = Arrangement.spacedBy(16.dp)
                    ) { contenido() }
                }
            } else {
                contenido()
            }
        }
    }
}
