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

    /** true = al abrir un video se pasa al siguiente deslizando hacia arriba (solo entre videos, en bucle). */
    fun reels(ctx: Context) = prefs(ctx).getBoolean("modo_reels", false)

    fun fijarReels(ctx: Context, valor: Boolean) {
        prefs(ctx).edit().putBoolean("modo_reels", valor).apply()
    }

    /** true = el video empieza solo al abrirlo (como hasta ahora); false = queda detenido con un botón de play. */
    fun automatica(ctx: Context) = prefs(ctx).getBoolean("reproduccion_automatica", true)

    fun fijarAutomatica(ctx: Context, valor: Boolean) {
        prefs(ctx).edit().putBoolean("reproduccion_automatica", valor).apply()
    }

    /** true = los videos largos se retoman donde se dejaron. */
    fun reanudar(ctx: Context) = prefs(ctx).getBoolean("reanudar_videos", true)

    fun fijarReanudar(ctx: Context, valor: Boolean) {
        prefs(ctx).edit().putBoolean("reanudar_videos", valor).apply()
    }

    /** Desde esta duración (ms) un video se considera largo y se recuerda dónde quedó. */
    const val MIN_LARGO = 5 * 60 * 1000

    fun posicionGuardada(ctx: Context, id: Long): Int = prefs(ctx).getInt("pos_video_$id", 0)

    fun guardarPosicion(ctx: Context, id: Long, pos: Int, duracion: Int) {
        val e = prefs(ctx).edit()
        if (pos > duracion - 10_000) e.remove("pos_video_$id")
        else if (pos >= 10_000) e.putInt("pos_video_$id", pos)
        e.apply()
    }

    /** true = en modo Reels los videos salen en orden aleatorio. */
    fun reelsAleatorio(ctx: Context) = prefs(ctx).getBoolean("reels_aleatorio", false)

    fun fijarReelsAleatorio(ctx: Context, valor: Boolean) {
        prefs(ctx).edit().putBoolean("reels_aleatorio", valor).apply()
    }
}

@OptIn(androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun PanelReproduccion() {
    val ctx = LocalContext.current
    var tactiles by remember { mutableStateOf(Reproduccion.tactiles(ctx)) }
    var automatica by remember { mutableStateOf(Reproduccion.automatica(ctx)) }
    var reels by remember { mutableStateOf(Reproduccion.reels(ctx)) }
    var aleatorio by remember { mutableStateOf(Reproduccion.reelsAleatorio(ctx)) }
    var reanudar by remember { mutableStateOf(Reproduccion.reanudar(ctx)) }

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
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 8.dp)) {
            Text(
                "Videos deslizando (estilo Reels)",
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.weight(1f)
            )
            Switch(
                checked = reels,
                onCheckedChange = { reels = it; Reproduccion.fijarReels(ctx, it) },
                thumbContent = if (reels) {
                    { Icon(painterResource(R.drawable.ic_check), null, Modifier.size(SwitchDefaults.IconSize)) }
                } else null
            )
        }
        Text(
            "Activado: al abrir un video, desliza hacia arriba o abajo desde el centro para pasar al " +
                "siguiente o al anterior (solo videos, y cada uno se repite hasta que cambies). El " +
                "volumen y el brillo siguen en los lados. Con los controles táctiles desactivados, el " +
                "deslizar funciona en toda la pantalla. Las fotos se ven como siempre.",
            style = MaterialTheme.typography.bodySmall
        )
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 8.dp)) {
            Text(
                "Reels en orden aleatorio",
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.weight(1f)
            )
            Switch(
                checked = aleatorio,
                enabled = reels,
                onCheckedChange = { aleatorio = it; Reproduccion.fijarReelsAleatorio(ctx, it) },
                thumbContent = if (aleatorio) {
                    { Icon(painterResource(R.drawable.ic_check), null, Modifier.size(SwitchDefaults.IconSize)) }
                } else null
            )
        }
        Text(
            "Solo con el modo Reels activado: el video que abres sale primero y los demás se mezclan.",
            style = MaterialTheme.typography.bodySmall
        )
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 8.dp)) {
            Text(
                "Retomar videos largos",
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.weight(1f)
            )
            Switch(
                checked = reanudar,
                onCheckedChange = { reanudar = it; Reproduccion.fijarReanudar(ctx, it) },
                thumbContent = if (reanudar) {
                    { Icon(painterResource(R.drawable.ic_check), null, Modifier.size(SwitchDefaults.IconSize)) }
                } else null
            )
        }
        Text(
            "Los videos de más de 5 minutos continúan donde los dejaste. Los videos de menos de 8 " +
                "segundos y los GIF se repiten solos.",
            style = MaterialTheme.typography.bodySmall
        )
        Text(
            "En cualquier video, mantén pulsado para verlo a 2× mientras lo sostienes.",
            style = MaterialTheme.typography.bodySmall,
            modifier = Modifier.padding(top = 8.dp)
        )
    }
}
