@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)

package com.kuzeai.galeriatelegram

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp

private val OPCIONES_VISTA = listOf("Todo", "Fotos", "Videos", "Álbumes", "Favoritos")

/**
 * Una sola burbuja arriba de la Galería: muestra la vista actual y, al tocarla, se despliega
 * con Todo, Fotos, Videos, Álbumes y Favoritos. 0 = Todo (por defecto), 1 = Fotos, 2 = Videos,
 * 3 = Álbumes, 4 = Favoritos.
 */
@Composable
fun BurbujaVista(vista: Int, alElegir: (Int) -> Unit, modifier: Modifier = Modifier) {
    var abierto by remember { mutableStateOf(false) }
    val giro by animateFloatAsState(if (abierto) 90f else -90f, label = "flechaBurbuja")
    Box(modifier) {
        FilterChip(
            selected = true,
            onClick = { abierto = !abierto },
            shape = CircleShape,
            label = { Text(OPCIONES_VISTA.getOrElse(vista) { "Todo" }) },
            trailingIcon = {
                Icon(
                    painterResource(R.drawable.ic_atras), null,
                    Modifier.size(18.dp).graphicsLayer { rotationZ = giro }
                )
            }
        )
        DropdownMenu(expanded = abierto, onDismissRequest = { abierto = false }) {
            OPCIONES_VISTA.forEachIndexed { i, texto ->
                DropdownMenuItem(
                    text = { Text(texto) },
                    trailingIcon = if (i == vista) {
                        { Icon(painterResource(R.drawable.ic_check), null, Modifier.size(20.dp)) }
                    } else null,
                    onClick = { abierto = false; alElegir(i) }
                )
            }
        }
    }
}
