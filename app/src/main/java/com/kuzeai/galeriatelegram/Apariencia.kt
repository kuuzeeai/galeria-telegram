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

@Composable
internal fun PanelApariencia() {
    val ctx = LocalContext.current
    SelectorFondo()
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text("Negro puro", style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
        Switch(checked = Apariencia.negro(ctx), onCheckedChange = { Apariencia.fijarNegro(ctx, it) })
    }
    Text(
        "Se aplica cuando el teléfono está en modo oscuro. Los colores siguen tu fondo de pantalla (Android 12 o más).",
        style = MaterialTheme.typography.bodySmall
    )
}
