package com.kuzeai.galeriatelegram

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private fun textoDuracion(ms: Long): String {
    if (ms <= 0) return "--:--"
    val s = ms / 1000
    return "%d:%02d".format(s / 60, s % 60)
}

/** Solo para comprobar el paso 2 (que las canciones se leen del canal). Se quita en el paso 4. */
@Composable
fun ListaCancionesPrueba(activa: Boolean) {
    val ctx = LocalContext.current
    val canciones by CancionesCanal.canciones.collectAsState()
    var estado by remember { mutableStateOf("Leyendo tu canal…") }
    LaunchedEffect(activa) {
        if (activa) estado = withContext(Dispatchers.IO) { CancionesCanal.cargar(ctx) }
    }
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text("Biblioteca (prueba del paso 2)", style = MaterialTheme.typography.titleMedium)
        Text(estado, style = MaterialTheme.typography.bodyMedium)
        canciones.take(30).forEach { s ->
            Text(
                "${s.title} — ${s.artist} · ${textoDuracion(s.duration)}",
                style = MaterialTheme.typography.bodySmall
            )
        }
        if (canciones.size > 30) {
            Text("… y ${canciones.size - 30} más", style = MaterialTheme.typography.bodySmall)
        }
    }
}
