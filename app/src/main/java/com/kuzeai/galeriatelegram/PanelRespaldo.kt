package com.kuzeai.galeriatelegram

import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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

@OptIn(androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun PanelRespaldo() {
    val ctx = LocalContext.current
    val p by Respaldo.estado.collectAsState()
    var confirmar by remember { mutableStateOf(false) }
    val elegirCarpeta = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocumentTree()
    ) { uri ->
        if (uri != null) {
            try {
                ctx.contentResolver.takePersistableUriPermission(
                    uri,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
                )
            } catch (_: Exception) {}
            ServicioRespaldo.arrancar(ctx, uri)
        }
    }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.fillMaxWidth()) {
        if (p.corriendo) {
            if (p.total > 0) {
                LinearProgressIndicator(
                    progress = { p.hechos.toFloat() / p.total },
                    modifier = Modifier.fillMaxWidth()
                )
                Text("Descargados ${p.hechos} de ${p.total}", style = MaterialTheme.typography.titleMedium)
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
                "Baja a tu teléfono todas las fotos y videos de tu canal, por si algún día pierdes el acceso a tu cuenta de Telegram. Lo descargado no se vuelve a subir.",
                style = MaterialTheme.typography.bodyLarge
            )
            FilledTonalButton(
                onClick = { confirmar = true },
                shapes = androidx.compose.material3.ButtonDefaults.shapes(),
                modifier = Modifier.fillMaxWidth().height(androidx.compose.material3.ButtonDefaults.MediumContainerHeight)
            ) { Text("Descargar todo a la galería") }
            FilledTonalButton(
                onClick = { elegirCarpeta.launch(null) },
                shapes = androidx.compose.material3.ButtonDefaults.shapes(),
                modifier = Modifier.fillMaxWidth().height(androidx.compose.material3.ButtonDefaults.MediumContainerHeight)
            ) { Text("Descargar todo en .zip") }
            Text(
                p.mensaje ?: "El .zip se guarda en la carpeta que elijas; si es muy grande se parte en varios de unos 3.5 GB.",
                style = MaterialTheme.typography.bodyMedium
            )
        }
    }
    if (confirmar) {
        AlertDialog(
            onDismissRequest = { confirmar = false },
            title = { Text("¿Descargar todo?") },
            text = {
                Text(
                    "Se bajarán todas las fotos y videos de tu canal a Pictures/TeleGalería y Movies/TeleGalería. " +
                        "Puede ocupar mucho espacio. Los que ya estén ahí se saltan. " +
                        "No se vuelven a subir y «Liberar espacio» no los borra."
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    confirmar = false
                    ServicioRespaldo.arrancar(ctx, null)
                }) { Text("Descargar") }
            },
            dismissButton = { TextButton(onClick = { confirmar = false }) { Text("Cancelar") } }
        )
    }
}
