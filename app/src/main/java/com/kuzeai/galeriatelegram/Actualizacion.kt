package com.kuzeai.galeriatelegram

import android.content.Intent
import android.net.Uri
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import java.net.HttpURLConnection
import java.net.URL
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject

private const val URL_VERSION =
    "https://gist.githubusercontent.com/kuuzeeai/f359b6f120e2bacd78e8b10b93cac4c5/raw/version.json"

internal class NuevaVersion(val nombre: String, val notas: String, val enlace: String)

private suspend fun buscarNueva(): NuevaVersion? = withContext(Dispatchers.IO) {
    try {
        val con = URL(URL_VERSION).openConnection() as HttpURLConnection
        con.connectTimeout = 5000
        con.readTimeout = 5000
        try {
            if (con.responseCode != 200) return@withContext null
            val j = JSONObject(con.inputStream.bufferedReader().use { it.readText() })
            if (j.getInt("versionCode") <= BuildConfig.VERSION_CODE) return@withContext null
            NuevaVersion(j.optString("versionName"), j.optString("notas"), j.getString("enlace"))
        } finally {
            con.disconnect()
        }
    } catch (e: Exception) {
        null
    }
}

/** Al abrir la app: si hay una versión más nueva publicada, avisa. Sin red no hace nada. */
@Composable
fun AvisoActualizacion() {
    val ctx = LocalContext.current
    var nueva by remember { mutableStateOf<NuevaVersion?>(null) }
    LaunchedEffect(Unit) { nueva = buscarNueva() }
    val v = nueva ?: return
    AlertDialog(
        onDismissRequest = { nueva = null },
        title = { Text("Nueva versión " + v.nombre) },
        text = { Text(v.notas.ifBlank { "Hay una actualización disponible." }) },
        confirmButton = {
            TextButton(onClick = {
                try { ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(v.enlace))) } catch (_: Exception) {}
                nueva = null
            }) { Text("Descargar") }
        },
        dismissButton = { TextButton(onClick = { nueva = null }) { Text("Más tarde") } }
    )
}
