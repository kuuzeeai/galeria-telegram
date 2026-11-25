package com.kuzeai.galeriatelegram

import android.content.Context
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp

/** Ajustes de reproducción de video. */
object Reproduccion {
    private fun prefs(ctx: Context) = ctx.getSharedPreferences("galeria", Context.MODE_PRIVATE)

    /** true = gestos táctiles sobre el video (como hasta ahora); false = reproductor con botones. */
    fun tactiles(ctx: Context) = prefs(ctx).getBoolean("controles_tactiles", true)

    fun fijarTactiles(ctx: Context, valor: Boolean) {
        prefs(ctx).edit().putBoolean("controles_tactiles", valor).apply()
    }

    /** true = el video empieza solo al abrirlo (como hasta ahora); false = queda detenido con un botón de play. */
    fun automatica(ctx: Context) = prefs(ctx).getBoolean("reproduccion_automatica", true)

    fun fijarAutomatica(ctx: Context, valor: Boolean) {
        prefs(ctx).edit().putBoolean("reproduccion_automatica", valor).apply()
    }
}

@OptIn(androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun PanelReproduccion() {
    val ctx = LocalContext.current
    var tactiles by remember { mutableStateOf(Reproduccion.tactiles(ctx)) }
    var automatica by remember { mutableStateOf(Reproduccion.automatica(ctx)) }

    Column(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                "Controles táctiles en el video",
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.weight(1f)
            )
            Switch(
                checked = tactiles,
                onCheckedChange = { tactiles = it; Reproduccion.fijarTactiles(ctx, it) },
                thumbContent = if (tactiles) {
                    { Icon(painterResource(R.drawable.ic_check), null, Modifier.size(SwitchDefaults.IconSize)) }
                } else null
            )
        }
        Text(
            "Activados: se desliza sobre el video para volumen, brillo y adelantar, y con dos toques " +
                "a los lados se salta 10 segundos. Desactivados: aparece un reproductor con botón de " +
                "pausa, barra de avance y volumen, más fácil de usar.",
            style = MaterialTheme.typography.bodySmall
        )
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 8.dp)) {
            Text(
                "Reproducir al abrir un video",
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.weight(1f)
            )
            Switch(
                checked = automatica,
                onCheckedChange = { automatica = it; Reproduccion.fijarAutomatica(ctx, it) },
                thumbContent = if (automatica) {
                    { Icon(painterResource(R.drawable.ic_check), null, Modifier.size(SwitchDefaults.IconSize)) }
                } else null
            )
        }
        Text(
            "Activado: el video empieza solo al abrirlo. Desactivado: queda detenido con un botón de " +
                "play grande en el centro para iniciarlo cuando quieras.",
            style = MaterialTheme.typography.bodySmall
        )
    }
}
