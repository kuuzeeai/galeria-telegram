package com.kuzeai.galeriatelegram

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat

private fun permisosNecesarios(): Array<String> =
    if (Build.VERSION.SDK_INT >= 33) {
        arrayOf(Manifest.permission.READ_MEDIA_IMAGES, Manifest.permission.READ_MEDIA_VIDEO)
    } else {
        arrayOf(Manifest.permission.READ_EXTERNAL_STORAGE)
    }

private fun permisosAPedir(): Array<String> =
    if (Build.VERSION.SDK_INT >= 33) {
        permisosNecesarios() + Manifest.permission.POST_NOTIFICATIONS
    } else {
        permisosNecesarios()
    }

private fun tienePermiso(ctx: Context): Boolean =
    permisosNecesarios().all {
        ContextCompat.checkSelfPermission(ctx, it) == PackageManager.PERMISSION_GRANTED
    }

@OptIn(androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun PanelSubida() {
    val ctx = LocalContext.current
    val p by Subidor.progreso.collectAsState()
    var permiso by remember { mutableStateOf(tienePermiso(ctx)) }
    val pedir = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { permiso = tienePermiso(ctx) }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        if (!permiso) {
            Text(
                "Para subir tus fotos y videos, la app necesita ver tu galería y mostrar una notificación. Elige «Permitir todo».",
                style = MaterialTheme.typography.bodyLarge
            )
            Button(
                onClick = { pedir.launch(permisosAPedir()) },
                shapes = androidx.compose.material3.ButtonDefaults.shapes(),
                modifier = Modifier.fillMaxWidth().height(androidx.compose.material3.ButtonDefaults.MediumContainerHeight)
            ) { Text("Dar permiso") }
        } else {
            if (p.total > 0) {
                androidx.compose.material3.LinearWavyProgressIndicator(
                    progress = { p.subidos.toFloat() / p.total },
                    modifier = Modifier.fillMaxWidth()
                )
                Text("Subidos ${p.subidos} de ${p.total}", style = MaterialTheme.typography.titleMedium)
            }
            if (p.errores > 0) {
                Text("Con error: ${p.errores}", style = MaterialTheme.typography.bodyMedium)
            }
            if (p.actual.isNotEmpty()) {
                Text("Subiendo: ${p.actual}", style = MaterialTheme.typography.bodyMedium)
            }
            p.mensaje?.let { Text(it, style = MaterialTheme.typography.bodyMedium) }
            Text(
                "Sigue subiendo aunque salgas de la app. Mejor con Wi-Fi.",
                style = MaterialTheme.typography.bodySmall
            )
            Button(
                onClick = {
                    if (p.corriendo) ServicioSubida.parar(ctx) else ServicioSubida.arrancar(ctx)
                },
                shapes = androidx.compose.material3.ButtonDefaults.shapes(),
                modifier = Modifier.fillMaxWidth().height(androidx.compose.material3.ButtonDefaults.MediumContainerHeight)
            ) { Text(if (p.corriendo) "Pausar" else "Subir todo") }
        }
    }
}
