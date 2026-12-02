package com.kuzeai.galeriatelegram

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.os.StatFs
import android.text.format.Formatter
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Espacio del almacenamiento interno del teléfono. */
object Espacio {
    class Datos(val total: Long, val libre: Long)

    fun leer(): Datos = try {
        val st = StatFs(Environment.getDataDirectory().path)
        Datos(st.totalBytes, st.availableBytes)
    } catch (e: Exception) {
        Datos(1L, 0L)
    }
}

/** Barra segmentada del almacenamiento: ocupado, por liberar y disponible. */
@Composable
fun BarraAlmacenamiento() {
    val ctx = LocalContext.current
    val c = MaterialTheme.colorScheme
    var datos by remember { mutableStateOf(Espacio.leer()) }
    var liberable by remember { mutableStateOf<Long?>(null) }
    val cambios = Liberar.cambios.intValue

    LaunchedEffect(cambios) {
        datos = withContext(Dispatchers.IO) { Espacio.leer() }
        liberable = withContext(Dispatchers.IO) {
            if (!Liberar.puedeBorrar()) 0L
            else try { Liberar.buscar(ctx).sumOf { it.bytes } } catch (e: Exception) { 0L }
        }
    }

    val total = datos.total.coerceAtLeast(1L)
    val libre = datos.libre.coerceIn(0L, total)
    val usado = total - libre
    val lib = (liberable ?: 0L).coerceIn(0L, usado)
    val ocupado = usado - lib

    val resorte = spring<Float>(Spring.DampingRatioLowBouncy, Spring.StiffnessLow)
    val fOcupado by animateFloatAsState(ocupado.toFloat() / total, resorte, label = "ocupado")
    val fLiberable by animateFloatAsState(lib.toFloat() / total, resorte, label = "liberable")
    val fLibre by animateFloatAsState(libre.toFloat() / total, resorte, label = "libre")

    val colorOcupado = c.primary
    val colorLiberable = c.tertiary
    val colorLibre = c.secondaryContainer

    val segmentos = buildList {
        if (fOcupado > 0.002f) add(fOcupado to colorOcupado)
        if (fLiberable > 0.002f) add(fLiberable to colorLiberable)
        if (fLibre > 0.002f) add(fLibre to colorLibre)
    }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.fillMaxWidth()) {
        Row(
            Modifier.fillMaxWidth().height(24.dp),
            horizontalArrangement = Arrangement.spacedBy(3.dp)
        ) {
            segmentos.forEachIndexed { i, (peso, color) ->
                val primero = i == 0
                val ultimo = i == segmentos.lastIndex
                val borde = 12.dp
                val medio = 4.dp
                Box(
                    Modifier.weight(peso).height(24.dp)
                        .clip(
                            RoundedCornerShape(
                                topStart = if (primero) borde else medio,
                                bottomStart = if (primero) borde else medio,
                                topEnd = if (ultimo) borde else medio,
                                bottomEnd = if (ultimo) borde else medio
                            )
                        )
                        .background(color)
                )
            }
        }
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Leyenda(colorLibre, Formatter.formatShortFileSize(ctx, libre) + " disponibles")
            if (lib > 0L) {
                Leyenda(colorLiberable, Formatter.formatShortFileSize(ctx, lib) + " por liberar")
            }
        }
    }
}

@Composable
private fun Leyenda(color: Color, texto: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(12.dp).background(color, CircleShape))
        Text(
            texto,
            style = MaterialTheme.typography.labelLarge,
            modifier = Modifier.padding(start = 8.dp)
        )
    }
}

private class UsoMedios(val fotos: Long, val videos: Long, val musica: Long?)

private fun sumarTamanos(ctx: Context, uri: Uri, filtro: String? = null): Long {
    var total = 0L
    try {
        ctx.contentResolver.query(uri, arrayOf(MediaStore.MediaColumns.SIZE), filtro, null, null)?.use { c ->
            while (c.moveToNext()) total += c.getLong(0)
        }
    } catch (_: Exception) {
    }
    return total
}

private fun leerUso(ctx: Context): UsoMedios {
    val permisoAudio = if (Build.VERSION.SDK_INT >= 33) Manifest.permission.READ_MEDIA_AUDIO
    else Manifest.permission.READ_EXTERNAL_STORAGE
    val tieneAudio = ContextCompat.checkSelfPermission(ctx, permisoAudio) == PackageManager.PERMISSION_GRANTED
    val musica = if (tieneAudio) {
        // Sin tonos de llamada, alarmas ni notificaciones
        sumarTamanos(
            ctx, MediaStore.Audio.Media.EXTERNAL_CONTENT_URI,
            "${MediaStore.Audio.Media.IS_RINGTONE} = 0 AND ${MediaStore.Audio.Media.IS_ALARM} = 0 AND " +
                "${MediaStore.Audio.Media.IS_NOTIFICATION} = 0"
        )
    } else null
    return UsoMedios(
        sumarTamanos(ctx, MediaStore.Images.Media.EXTERNAL_CONTENT_URI),
        sumarTamanos(ctx, MediaStore.Video.Media.EXTERNAL_CONTENT_URI),
        musica
    )
}

/** Cuánto espacio ocupan en el teléfono las fotos, los videos y la música. */
@Composable
fun UsoPorTipo() {
    val ctx = LocalContext.current
    val c = MaterialTheme.colorScheme
    var uso by remember { mutableStateOf<UsoMedios?>(null) }
    val cambios = Liberar.cambios.intValue

    LaunchedEffect(cambios) {
        uso = withContext(Dispatchers.IO) { leerUso(ctx) }
    }

    uso?.let { u ->
        Column(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
            Leyenda(c.primary, "Fotos: " + Formatter.formatShortFileSize(ctx, u.fotos))
            Leyenda(c.tertiary, "Videos: " + Formatter.formatShortFileSize(ctx, u.videos))
            Leyenda(
                c.secondary,
                "Música: " + (u.musica?.let { Formatter.formatShortFileSize(ctx, it) }
                    ?: "da permiso en la pestaña Música")
            )
        }
    }
}
