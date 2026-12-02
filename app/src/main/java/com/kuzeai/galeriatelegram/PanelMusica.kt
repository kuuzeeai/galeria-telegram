package com.kuzeai.galeriatelegram

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp

/** Interruptor de Ajustes: enciende o apaga la música (pestaña y apartado de copia). */
object AjusteMusica {
    private fun prefs(ctx: android.content.Context) =
        ctx.getSharedPreferences("galeria", android.content.Context.MODE_PRIVATE)

    fun activa(ctx: android.content.Context): Boolean = prefs(ctx).getBoolean("musica_activa", false)

    fun fijar(ctx: android.content.Context, valor: Boolean) {
        prefs(ctx).edit().putBoolean("musica_activa", valor).apply()
    }
}

/** Baja a tu teléfono toda la música de tu canal (parecido a «Descargar todo» de las fotos). */
@OptIn(androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun PanelRespaldoMusica() {
    val ctx = LocalContext.current
    val p by RespaldoMusica.estado.collectAsState()
    var confirmar by remember { mutableStateOf(false) }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.fillMaxWidth()) {
        if (p.corriendo) {
            if (p.total > 0) {
                LinearProgressIndicator(
                    progress = { p.hechos.toFloat() / p.total },
                    modifier = Modifier.fillMaxWidth()
                )
                Text("Descargadas ${p.hechos} de ${p.total}", style = MaterialTheme.typography.titleMedium)
            } else {
                LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
            }
            if (p.errores > 0) Text("Con error: ${p.errores}", style = MaterialTheme.typography.bodyMedium)
            if (p.actual.isNotEmpty()) Text("Ahora: ${p.actual}", style = MaterialTheme.typography.bodyMedium)
            p.mensaje?.let { Text(it, style = MaterialTheme.typography.bodyMedium) }
            FilledTonalButton(
                onClick = { ServicioRespaldo.parar(ctx) },
                shapes = androidx.compose.material3.ButtonDefaults.shapes(),
                modifier = Modifier.fillMaxWidth().height(androidx.compose.material3.ButtonDefaults.MediumContainerHeight)
            ) { Text("Cancelar") }
        } else {
            Text(
                "Baja a tu teléfono toda la música de tu canal, por si algún día pierdes el acceso a tu cuenta de Telegram. " +
                    "Lo descargado no se vuelve a subir.",
                style = MaterialTheme.typography.bodyLarge
            )
            FilledTonalButton(
                onClick = { confirmar = true },
                shapes = androidx.compose.material3.ButtonDefaults.shapes(),
                modifier = Modifier.fillMaxWidth().height(androidx.compose.material3.ButtonDefaults.MediumContainerHeight)
            ) { Text("Descargar toda la música") }
            p.mensaje?.let { Text(it, style = MaterialTheme.typography.bodyMedium) }
        }
    }
    if (confirmar) {
        AlertDialog(
            onDismissRequest = { confirmar = false },
            title = { Text("¿Descargar toda la música?") },
            text = {
                Text(
                    "Se bajará toda la música de tu canal a Music/TeleGalería. " +
                        "Puede ocupar mucho espacio. Las canciones que ya estén ahí se saltan y no se vuelven a subir."
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    confirmar = false
                    ServicioRespaldo.arrancar(ctx, null, musica = true)
                }) { Text("Descargar") }
            },
            dismissButton = { TextButton(onClick = { confirmar = false }) { Text("Cancelar") } }
        )
    }
}
