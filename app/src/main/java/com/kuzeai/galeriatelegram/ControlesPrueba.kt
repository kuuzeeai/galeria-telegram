package com.kuzeai.galeriatelegram

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay

private fun tiempo(ms: Long): String {
    val s = (ms / 1000).coerceAtLeast(0)
    return "%d:%02d".format(s / 60, s % 60)
}

/** Solo para comprobar el paso 4 (reproducción). Se quita cuando llegue el reproductor de PixelPlayer. */
@Composable
fun ControlesPrueba() {
    val ctx = LocalContext.current
    val e by ControlMusica.estado.collectAsState()
    LaunchedEffect(e.sonando) {
        if (e.sonando) while (true) { delay(500); ControlMusica.refrescar() }
    }
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(
            if (e.id == null) "Toca una canción para reproducirla" else "${e.titulo} — ${e.artista}",
            style = MaterialTheme.typography.titleSmall, maxLines = 1
        )
        if (e.id != null) {
            Text("${tiempo(e.posicion)} / ${tiempo(e.duracion)}", style = MaterialTheme.typography.bodySmall)
        }
        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            TextButton(onClick = { ControlMusica.anterior(ctx) }) { Text("Anterior") }
            TextButton(onClick = { ControlMusica.alternar(ctx) }) { Text(if (e.sonando) "Pausa" else "Play") }
            TextButton(onClick = { ControlMusica.siguiente(ctx) }) { Text("Siguiente") }
        }
    }
}
