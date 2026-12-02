@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)

package com.kuzeai.galeriatelegram

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat

private fun permisoMusica(): Array<String> =
    if (Build.VERSION.SDK_INT >= 33) arrayOf(Manifest.permission.READ_MEDIA_AUDIO)
    else arrayOf(Manifest.permission.READ_EXTERNAL_STORAGE)

private fun permisosMusicaAPedir(): Array<String> =
    if (Build.VERSION.SDK_INT >= 33) permisoMusica() + Manifest.permission.POST_NOTIFICATIONS
    else permisoMusica()

private fun tienePermisoMusica(ctx: Context): Boolean =
    permisoMusica().all {
        ContextCompat.checkSelfPermission(ctx, it) == PackageManager.PERMISSION_GRANTED
    }

private fun textoTam(bytes: Long): String {
    val gb = bytes / 1_073_741_824.0
    return if (gb >= 1.0) "%.1f GB".format(gb) else "%.0f MB".format(bytes / 1_048_576.0)
}

private fun textoCanciones(n: Int): String = if (n == 1) "1 canción" else "$n canciones"

/** Pestaña Música: sube a Telegram la música del teléfono que pesa más de 2 MB. */
@Composable
fun PantallaMusica(modifier: Modifier = Modifier, activa: Boolean) {
    Column(modifier.fillMaxSize()) {
        Spacer(
            Modifier.fillMaxWidth()
                .windowInsetsTopHeight(WindowInsets.statusBars)
                .background(MaterialTheme.colorScheme.surface)
        )
        Column(
            Modifier.fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(start = 20.dp, end = 20.dp, bottom = 120.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Column(Modifier.fillMaxWidth().padding(top = 40.dp, bottom = 4.dp)) {
                Text("Música", style = MaterialTheme.typography.headlineLargeEmphasized)
                Text(
                    "Canciones de más de 2 MB",
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            PanelSubidaMusica(activa)
            ListaCancionesPrueba(activa)
        }
    }
}

/** Resumen, progreso y botón para subir la música. Se usa en la pestaña y en Ajustes. */
@Composable
fun PanelSubidaMusica(activa: Boolean) {
    val ctx = LocalContext.current
    val p by SubidorMusica.progreso.collectAsState()
    val fotos by Subidor.progreso.collectAsState()
    var permiso by remember { mutableStateOf(tienePermisoMusica(ctx)) }
    val pedir = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { permiso = tienePermisoMusica(ctx) }
    var resumen by remember { mutableStateOf<SubidorMusica.Resumen?>(null) }

    LaunchedEffect(activa, permiso, p.corriendo, p.subidos) {
        if (activa && permiso) resumen = SubidorMusica.resumen(ctx)
    }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.fillMaxWidth()) {
        if (!permiso) {
            Text(
                "Para subir tu música, la app necesita ver los archivos de audio del teléfono " +
                    "y mostrar una notificación. Elige «Permitir».",
                style = MaterialTheme.typography.bodyLarge
            )
            Button(
                onClick = { pedir.launch(permisosMusicaAPedir()) },
                shapes = ButtonDefaults.shapes(),
                modifier = Modifier.fillMaxWidth().height(ButtonDefaults.MediumContainerHeight)
            ) { Text("Dar permiso") }
        } else {
            resumen?.let { r ->
                Text(
                    "${textoCanciones(r.canciones)} de más de 2 MB (${textoTam(r.bytes)})",
                    style = MaterialTheme.typography.titleMedium
                )
                Text(
                    if (r.pendientes == 0) "Todo está subido" else "Faltan por subir: ${r.pendientes}",
                    style = MaterialTheme.typography.bodyLarge
                )
            }
            if (p.total > 0) {
                LinearWavyProgressIndicator(
                    progress = { p.subidos.toFloat() / p.total },
                    modifier = Modifier.fillMaxWidth()
                )
                Text("Subidas ${p.subidos} de ${p.total}", style = MaterialTheme.typography.titleMedium)
            }
            if (p.errores > 0) {
                Text("Con error: ${p.errores}", style = MaterialTheme.typography.bodyMedium)
            }
            if (p.actual.isNotEmpty()) {
                Text("Subiendo: ${p.actual}", style = MaterialTheme.typography.bodyMedium)
            }
            p.mensaje?.let { Text(it, style = MaterialTheme.typography.bodyMedium) }
            if (fotos.corriendo && !p.corriendo) {
                Text(
                    "Hay una subida de fotos y videos en curso. Espera a que termine.",
                    style = MaterialTheme.typography.bodyMedium
                )
            }
            Button(
                onClick = {
                    if (p.corriendo) ServicioSubida.parar(ctx) else ServicioSubida.arrancar(ctx, musica = true)
                },
                enabled = p.corriendo || !fotos.corriendo,
                shapes = ButtonDefaults.shapes(),
                modifier = Modifier.fillMaxWidth().height(ButtonDefaults.MediumContainerHeight)
            ) { Text(if (p.corriendo) "Pausar" else "Subir música") }
            Text(
                "Se suben al mismo canal de Telegram que tus fotos y videos; la galería no las muestra. " +
                    "Sigue subiendo aunque salgas de la app. Mejor con Wi-Fi.",
                style = MaterialTheme.typography.bodySmall
            )
        }
    }
}
