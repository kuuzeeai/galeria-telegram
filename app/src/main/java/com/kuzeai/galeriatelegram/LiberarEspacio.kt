package com.kuzeai.galeriatelegram

import android.app.Activity
import android.content.ContentUris
import android.content.Context
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import android.provider.MediaStore.Files.FileColumns
import android.text.format.Formatter
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class Candidato(val uri: Uri, val bytes: Long)

object Liberar {
    const val TANDA = 300

    /** Sube cuando cambia el espacio (borrado o limpieza) para que la barra se actualice. */
    val cambios = androidx.compose.runtime.mutableIntStateOf(0)

    private fun idsSubidos(ctx: Context): Set<Long> {
        val f = File(ctx.filesDir, "subidos.txt")
        if (!f.exists()) return emptySet()
        return f.readLines().mapNotNull { it.trim().toLongOrNull() }.toHashSet() - Respaldo.protegidos(ctx)
    }

    fun buscar(ctx: Context): List<Candidato> {
        val ids = idsSubidos(ctx)
        if (ids.isEmpty()) return emptyList()
        val lista = ArrayList<Candidato>()
        val base = MediaStore.Files.getContentUri("external")
        val imgs = MediaStore.Images.Media.getContentUri("external")
        val vids = MediaStore.Video.Media.getContentUri("external")
        val proyeccion = arrayOf(FileColumns._ID, FileColumns.SIZE, FileColumns.MEDIA_TYPE)
        val filtro = "${FileColumns.MEDIA_TYPE} IN (${FileColumns.MEDIA_TYPE_IMAGE}, ${FileColumns.MEDIA_TYPE_VIDEO})"
        ctx.contentResolver.query(base, proyeccion, filtro, null, null)?.use { c ->
            val iId = c.getColumnIndexOrThrow(FileColumns._ID)
            val iTam = c.getColumnIndexOrThrow(FileColumns.SIZE)
            val iTipo = c.getColumnIndexOrThrow(FileColumns.MEDIA_TYPE)
            while (c.moveToNext()) {
                val id = c.getLong(iId)
                if (id !in ids) continue
                val raiz = if (c.getInt(iTipo) == FileColumns.MEDIA_TYPE_VIDEO) vids else imgs
                lista.add(Candidato(ContentUris.withAppendedId(raiz, id), c.getLong(iTam)))
            }
        }
        return lista
    }

    fun puedeBorrar(): Boolean = Build.VERSION.SDK_INT >= 30

    fun pedirBorrado(ctx: Context, lote: List<Candidato>): android.app.PendingIntent? {
        if (Build.VERSION.SDK_INT < 30) return null
        return MediaStore.createDeleteRequest(ctx.contentResolver, lote.map { it.uri })
    }
}

@OptIn(androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun PanelLiberar() {
    val ctx = LocalContext.current
    val alcance = rememberCoroutineScope()
    var buscando by remember { mutableStateOf(false) }
    var lista by remember { mutableStateOf<List<Candidato>?>(null) }
    var lote by remember { mutableStateOf<List<Candidato>>(emptyList()) }
    var mensaje by remember { mutableStateOf<String?>(null) }
    val lanzador = rememberLauncherForActivityResult(
        ActivityResultContracts.StartIntentSenderForResult()
    ) { r ->
        mensaje = if (r.resultCode == Activity.RESULT_OK) {
            "Listo: se liberaron " + Formatter.formatShortFileSize(ctx, lote.sumOf { it.bytes }) +
                " (" + lote.size + " archivos). Si quedan más, pulsa otra vez."
        } else "No se borró nada."
        Liberar.cambios.intValue++
    }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        FilledTonalButton(
            onClick = {
                if (!Liberar.puedeBorrar()) {
                    mensaje = "Esta función necesita Android 11 o superior."
                } else {
                    buscando = true
                    mensaje = null
                    alcance.launch {
                        val r = withContext(Dispatchers.IO) { Liberar.buscar(ctx) }
                        buscando = false
                        if (r.isEmpty()) mensaje = "No hay archivos subidos que liberar." else lista = r
                    }
                }
            },
            enabled = !buscando,
            shapes = androidx.compose.material3.ButtonDefaults.shapes(),
            modifier = Modifier.fillMaxWidth().height(androidx.compose.material3.ButtonDefaults.MediumContainerHeight)
        ) { Text(if (buscando) "Buscando…" else "Liberar espacio") }
        Text(
            mensaje ?: "Borra del celular solo lo que Telegram ya confirmó. Android te pedirá permiso.",
            style = MaterialTheme.typography.bodyMedium
        )
    }
    val pendientes = lista
    if (pendientes != null) {
        val tanda = pendientes.take(Liberar.TANDA)
        AlertDialog(
            onDismissRequest = { lista = null },
            title = { Text("¿Liberar espacio?") },
            text = {
                Text(
                    "Se borrarán de tu celular " + tanda.size + " archivos (" +
                        Formatter.formatShortFileSize(ctx, tanda.sumOf { it.bytes }) +
                        ") que ya están guardados en Telegram. " +
                        "El borrado en el celular es definitivo. " +
                        "Si alguno ya no está en tu canal, ya no quedaría ninguna copia. " +
                        "Hay " + pendientes.size + " en total; se borran en tandas de " + Liberar.TANDA + "."
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    lista = null
                    lote = tanda
                    val pi = Liberar.pedirBorrado(ctx, tanda)
                    if (pi != null) lanzador.launch(IntentSenderRequest.Builder(pi.intentSender).build())
                }) { Text("Borrar") }
            },
            dismissButton = { TextButton(onClick = { lista = null }) { Text("Cancelar") } }
        )
    }
}
