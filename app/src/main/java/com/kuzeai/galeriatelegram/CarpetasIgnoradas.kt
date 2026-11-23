package com.kuzeai.galeriatelegram

import android.content.Context
import android.provider.MediaStore
import android.provider.MediaStore.Files.FileColumns
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Carpetas del teléfono que la subida automática debe saltarse. */
object CarpetasIgnoradas {
    class Carpeta(val ruta: String, val cantidad: Int)

    private fun prefs(ctx: Context) = ctx.getSharedPreferences("galeria", Context.MODE_PRIVATE)

    fun leer(ctx: Context): Set<String> =
        prefs(ctx).getStringSet("carpetas_ignoradas", emptySet())!!.toSet()

    fun fijar(ctx: Context, ruta: String, ignorar: Boolean) {
        val nuevo = leer(ctx).toMutableSet()
        if (ignorar) nuevo.add(ruta) else nuevo.remove(ruta)
        prefs(ctx).edit().putStringSet("carpetas_ignoradas", nuevo).apply()
    }

    /** Todas las carpetas que tienen fotos o videos, con cuántos archivos hay en cada una. */
    fun listar(ctx: Context): List<Carpeta> {
        val cuentas = HashMap<String, Int>()
        val uri = MediaStore.Files.getContentUri("external")
        val filtro = "${FileColumns.MEDIA_TYPE} IN (${FileColumns.MEDIA_TYPE_IMAGE}, ${FileColumns.MEDIA_TYPE_VIDEO})"
        ctx.contentResolver.query(uri, arrayOf(FileColumns.DATA), filtro, null, null)?.use { c ->
            val iRuta = c.getColumnIndexOrThrow(FileColumns.DATA)
            while (c.moveToNext()) {
                val ruta = c.getString(iRuta) ?: continue
                val padre = File(ruta).parent ?: continue
                cuentas[padre] = (cuentas[padre] ?: 0) + 1
            }
        }
        return cuentas.map { Carpeta(it.key, it.value) }
            .sortedWith(compareByDescending<Carpeta> { it.cantidad }.thenBy { it.ruta.lowercase() })
    }
}

@OptIn(androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun PanelCarpetas() {
    val ctx = LocalContext.current
    val alcance = rememberCoroutineScope()
    var lista by remember { mutableStateOf<List<CarpetasIgnoradas.Carpeta>?>(null) }
    var ignoradas by remember { mutableStateOf(CarpetasIgnoradas.leer(ctx)) }
    var buscando by remember { mutableStateOf(false) }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.fillMaxWidth()) {
        Text(
            "Elige qué carpetas del teléfono NO se suben nunca de forma automática.",
            style = MaterialTheme.typography.bodyLarge
        )
        FilledTonalButton(
            onClick = {
                buscando = true
                alcance.launch {
                    lista = withContext(Dispatchers.IO) { CarpetasIgnoradas.listar(ctx) }
                    ignoradas = CarpetasIgnoradas.leer(ctx)
                    buscando = false
                }
            },
            enabled = !buscando,
            shapes = androidx.compose.material3.ButtonDefaults.shapes(),
            modifier = Modifier.fillMaxWidth().height(androidx.compose.material3.ButtonDefaults.MediumContainerHeight)
        ) { Text(if (buscando) "Buscando…" else if (lista == null) "Ver mis carpetas" else "Actualizar lista") }

        val l = lista
        if (l != null) {
            if (l.isEmpty()) {
                Text(
                    "No encontré carpetas con fotos o videos. Revisa que la app tenga permiso para ver tu galería.",
                    style = MaterialTheme.typography.bodyMedium
                )
            }
            l.forEach { f ->
                val ignorada = f.ruta in ignoradas
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(File(f.ruta).name, style = MaterialTheme.typography.titleMedium)
                        Text(
                            (if (f.cantidad == 1) "1 archivo" else "${f.cantidad} archivos") +
                                " · " + f.ruta.removePrefix("/storage/emulated/0/") +
                                if (ignorada) " · Ignorada" else "",
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                    Switch(
                        checked = ignorada,
                        onCheckedChange = {
                            CarpetasIgnoradas.fijar(ctx, f.ruta, it)
                            ignoradas = CarpetasIgnoradas.leer(ctx)
                        },
                        thumbContent = if (ignorada) {
                            { androidx.compose.material3.Icon(painterResource(R.drawable.ic_check), null, Modifier.size(SwitchDefaults.IconSize)) }
                        } else null
                    )
                }
            }
            Text(
                "Interruptor activado = esa carpeta se ignora. Lo que ya se subió antes se queda en tu canal.",
                style = MaterialTheme.typography.bodySmall
            )
        }
    }
}
