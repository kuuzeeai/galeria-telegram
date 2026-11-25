package com.kuzeai.galeriatelegram

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch

@OptIn(androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun BotonLimpiar() {
    val alcance = rememberCoroutineScope()
    var trabajando by remember { mutableStateOf(false) }
    var resultado by remember { mutableStateOf<String?>(null) }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        FilledTonalButton(
            onClick = {
                trabajando = true
                resultado = null
                alcance.launch {
                    val ok = Limpieza.todo()
                    resultado = if (ok) "Caché limpia. Ya puedes cerrar la app." else "No se pudo limpiar"
                    Liberar.cambios.intValue++
                    trabajando = false
                }
            },
            enabled = !trabajando,
            shapes = androidx.compose.material3.ButtonDefaults.shapes(),
            modifier = Modifier.fillMaxWidth().height(androidx.compose.material3.ButtonDefaults.MediumContainerHeight)
        ) { Text(if (trabajando) "Limpiando…" else "Limpiar caché") }
        Text(
            resultado ?: "Úsalo antes de cerrar la app. Borra portadas y archivos temporales; tus fotos originales no se tocan.",
            style = MaterialTheme.typography.bodyMedium
        )
    }
}
