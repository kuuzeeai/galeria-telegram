package com.kuzeai.galeriatelegram

import android.graphics.BitmapFactory
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private fun textoDuracion(ms: Long): String {
    if (ms <= 0) return "--:--"
    val s = ms / 1000
    return "%d:%02d".format(s / 60, s % 60)
}

@Composable
private fun MiniPortada(uri: String?) {
    val img by produceState<ImageBitmap?>(null, uri) {
        value = if (uri == null) null else withContext(Dispatchers.IO) {
            try {
                val ruta = android.net.Uri.parse(uri).path ?: return@withContext null
                val o = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                BitmapFactory.decodeFile(ruta, o)
                var m = 1
                while (o.outWidth / (m * 2) >= 160) m *= 2
                BitmapFactory.decodeFile(ruta, BitmapFactory.Options().apply { inSampleSize = m })?.asImageBitmap()
            } catch (_: Exception) { null }
        }
    }
    val b = img
    if (b != null) Image(b, null, Modifier.size(48.dp), contentScale = ContentScale.Crop)
    else Spacer(Modifier.size(48.dp))
}

/** Solo para comprobar el paso 3 (datos y portadas reales). Se quita cuando llegue la biblioteca. */
@Composable
fun ListaCancionesPrueba(activa: Boolean) {
    val ctx = LocalContext.current
    val canciones by CancionesCanal.canciones.collectAsState()
    val prog by DatosMusica.progreso.collectAsState()
    var estado by remember { mutableStateOf("Leyendo tu canal…") }
    LaunchedEffect(activa) {
        if (activa) {
            estado = withContext(Dispatchers.IO) { CancionesCanal.cargar(ctx) }
            DatosMusica.iniciar(ctx)
        }
    }
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("Biblioteca (prueba del paso 3)", style = MaterialTheme.typography.titleMedium)
        Text(estado, style = MaterialTheme.typography.bodyMedium)
        if (prog.total > 0) {
            Text(
                if (prog.corriendo) "Leyendo datos de las canciones: ${prog.leidas} de ${prog.total}"
                else "Datos leídos: ${prog.leidas} de ${prog.total}",
                style = MaterialTheme.typography.bodyMedium
            )
        }
        ControlesPrueba()
        canciones.take(30).forEachIndexed { i, s ->
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth().clickable { ControlMusica.reproducir(ctx, canciones, i) }
            ) {
                MiniPortada(s.albumArtUriString)
                Spacer(Modifier.width(10.dp))
                Column {
                    Text(s.title, style = MaterialTheme.typography.bodyMedium, maxLines = 1)
                    Text(
                        "${s.displayArtist} · ${s.album} · ${textoDuracion(s.duration)}",
                        style = MaterialTheme.typography.bodySmall, maxLines = 1
                    )
                }
            }
        }
        if (canciones.size > 30) {
            Text("… y ${canciones.size - 30} más", style = MaterialTheme.typography.bodySmall)
        }
    }
}
