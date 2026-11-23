@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)

package com.kuzeai.galeriatelegram

import androidx.compose.foundation.background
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
fun Ajustes(modifier: Modifier = Modifier, alVolver: () -> Unit = {}) {
    val scroll = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()
    Column(modifier.fillMaxSize().nestedScroll(scroll.nestedScrollConnection)) {
        LargeFlexibleTopAppBar(
            title = { Text("Ajustes", style = MaterialTheme.typography.headlineLargeEmphasized) },
            subtitle = { Text("Conectado a Telegram") },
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
                titulo = "Tu cuenta",
                icono = R.drawable.ic_enviar,
                forma = MaterialShapes.Cookie12Sided.toShape(),
                tonoFuerte = true
            ) {
                Text(
                    "¡Conectado a Telegram!",
                    style = MaterialTheme.typography.headlineSmallEmphasized
                )
                Text(
                    "Tus archivos se guardan en tu canal privado.",
                    style = MaterialTheme.typography.bodyLarge
                )
            }
            TarjetaAjuste(
                titulo = "Copia de seguridad",
                icono = R.drawable.ic_nube,
                forma = MaterialShapes.Cookie9Sided.toShape()
            ) {
                PanelSubida()
                PanelAutomatico()
            }
            TarjetaAjuste(
                titulo = "Carpetas del dispositivo",
                icono = R.drawable.ic_galeria,
                forma = MaterialShapes.Cookie12Sided.toShape()
            ) {
                PanelCarpetas()
            }
            TarjetaAjuste(
                titulo = "Almacenamiento",
                icono = R.drawable.ic_almacen,
                forma = MaterialShapes.Sunny.toShape()
            ) {
                BotonLimpiar()
                PanelLiberar()
            }
            TarjetaAjuste(
                titulo = "Descargar todo",
                icono = R.drawable.ic_descargar,
                forma = MaterialShapes.Cookie9Sided.toShape()
            ) {
                PanelRespaldo()
            }
        }
    }
}

@Composable
private fun TarjetaAjuste(
    titulo: String,
    icono: Int,
    forma: Shape,
    tonoFuerte: Boolean = false,
    contenido: @Composable () -> Unit
) {
    val c = MaterialTheme.colorScheme
    Surface(
        shape = RoundedCornerShape(32.dp),
        color = if (tonoFuerte) c.primaryContainer else c.surfaceContainerHigh,
        contentColor = if (tonoFuerte) c.onPrimaryContainer else c.onSurface,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(24.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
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
            contenido()
        }
    }
}
