package com.kuzeai.galeriatelegram

import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.snapshots.SnapshotStateMap
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp

internal object Apariencia {
    var seleccionando by mutableIntStateOf(0)
    private var estado: MutableState<Boolean>? = null

    private fun prefs(ctx: Context) = ctx.getSharedPreferences("galeria", Context.MODE_PRIVATE)
    private fun estado(ctx: Context) =
        estado ?: mutableStateOf(prefs(ctx).getBoolean("negro_puro", false)).also { estado = it }

    fun negro(ctx: Context): Boolean = estado(ctx).value
    fun fijarNegro(ctx: Context, valor: Boolean) {
        estado(ctx).value = valor
        prefs(ctx).edit().putBoolean("negro_puro", valor).apply()
    }
}

internal fun ColorScheme.negroPuro() = copy(
    background = Color.Black,
    surface = Color.Black,
    surfaceContainerLowest = Color.Black,
    surfaceContainerLow = Color(0xFF0A0A0A),
    surfaceContainer = Color(0xFF101010),
    surfaceContainerHigh = Color(0xFF181818),
    surfaceContainerHighest = Color(0xFF222222)
)

/** Duración de cada video; se aprende la primera vez que se abre. */
internal object Duraciones {
    private var mapa: SnapshotStateMap<Long, Int>? = null

    private fun prefs(ctx: Context) = ctx.getSharedPreferences("duraciones", Context.MODE_PRIVATE)
    private fun mapa(ctx: Context) = mapa ?: mutableStateMapOf<Long, Int>().also { m ->
        prefs(ctx).all.forEach { (k, v) ->
            val id = k.toLongOrNull()
            if (id != null && v is Int) m[id] = v
        }
        mapa = m
    }

    fun leer(ctx: Context, id: Long): Int? = mapa(ctx)[id]
    fun guardar(ctx: Context, id: Long, ms: Int) {
        if (ms <= 0) return
        mapa(ctx)[id] = ms
        prefs(ctx).edit().putInt(id.toString(), ms).apply()
    }
}

private fun formato(ms: Int): String {
    val s = (ms + 500) / 1000
    val dos = { n: Int -> n.toString().padStart(2, '0') }
    return if (s >= 3600) "${s / 3600}:${dos(s % 3600 / 60)}:${dos(s % 60)}"
    else "${s / 60}:${dos(s % 60)}"
}

@Composable
internal fun DuracionVideo(id: Long, modifier: Modifier = Modifier) {
    val ms = Duraciones.leer(LocalContext.current, id)
    Row(
        modifier.background(Color.Black.copy(alpha = 0.55f), CircleShape)
            .padding(horizontal = 5.dp, vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        Icon(painterResource(R.drawable.ic_play), "Video", Modifier.size(10.dp), tint = Color.White)
        if (ms != null) Text(formato(ms), style = MaterialTheme.typography.labelSmall, color = Color.White)
    }
}

@Composable
internal fun PanelApariencia() {
    val ctx = LocalContext.current
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text("Negro puro", style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
        Switch(checked = Apariencia.negro(ctx), onCheckedChange = { Apariencia.fijarNegro(ctx, it) })
    }
    Text(
        "Se aplica cuando el teléfono está en modo oscuro. Los colores siguen tu fondo de pantalla (Android 12 o más).",
        style = MaterialTheme.typography.bodySmall
    )
}
