package com.kuzeai.galeriatelegram

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.provider.MediaStore
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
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
import androidx.core.content.ContextCompat
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withTimeoutOrNull

/** Subida automática de la música. Apagada por defecto; se enciende en Ajustes > Música. */
object AutomaticoMusica {
    private const val UNICO = "auto_musica_disparo"
    private const val PERIODICO = "auto_musica_periodico"
    private const val YA = "auto_musica_ya"

    private fun prefs(ctx: Context) = ctx.getSharedPreferences("galeria", Context.MODE_PRIVATE)

    fun activo(ctx: Context) = prefs(ctx).getBoolean("auto_musica", false)

    fun tienePermiso(ctx: Context): Boolean {
        val permiso = if (Build.VERSION.SDK_INT >= 33) Manifest.permission.READ_MEDIA_AUDIO
        else Manifest.permission.READ_EXTERNAL_STORAGE
        return ContextCompat.checkSelfPermission(ctx, permiso) == PackageManager.PERMISSION_GRANTED
    }

    // Usa la misma opción «Solo con Wi-Fi» que las fotos
    private fun red(ctx: Context) =
        if (Automatico.soloWifi(ctx)) NetworkType.UNMETERED else NetworkType.CONNECTED

    fun activar(ctx: Context, valor: Boolean) {
        prefs(ctx).edit().putBoolean("auto_musica", valor).apply()
        if (valor) {
            disparo(ctx, ExistingWorkPolicy.REPLACE)
            periodico(ctx)
            ya(ctx)
        } else {
            val wm = WorkManager.getInstance(ctx)
            wm.cancelUniqueWork(UNICO)
            wm.cancelUniqueWork(PERIODICO)
            wm.cancelUniqueWork(YA)
        }
    }

    fun asegurar(ctx: Context) {
        if (activo(ctx)) {
            disparo(ctx, ExistingWorkPolicy.KEEP)
            periodico(ctx)
        }
    }

    /** Cambió «Solo con Wi-Fi»: se vuelven a programar las tareas con la nueva regla de red. */
    fun reprogramar(ctx: Context) {
        if (activo(ctx)) {
            disparo(ctx, ExistingWorkPolicy.REPLACE)
            periodico(ctx)
        }
    }

    fun reprogramarDisparo(ctx: Context) {
        disparo(ctx, ExistingWorkPolicy.APPEND_OR_REPLACE)
    }

    private fun ya(ctx: Context) {
        val condiciones = Constraints.Builder().setRequiredNetworkType(red(ctx)).build()
        val pedido = OneTimeWorkRequestBuilder<TrabajoSubidaMusica>()
            .setConstraints(condiciones)
            .build()
        WorkManager.getInstance(ctx).enqueueUniqueWork(YA, ExistingWorkPolicy.REPLACE, pedido)
    }

    private fun disparo(ctx: Context, politica: ExistingWorkPolicy) {
        val condiciones = Constraints.Builder()
            .setRequiredNetworkType(red(ctx))
            .addContentUriTrigger(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, true)
            .setTriggerContentUpdateDelay(15, TimeUnit.SECONDS)
            .setTriggerContentMaxDelay(1, TimeUnit.MINUTES)
            .build()
        val pedido = OneTimeWorkRequestBuilder<TrabajoSubidaMusica>()
            .setConstraints(condiciones)
            .addTag("disparo_musica")
            .build()
        WorkManager.getInstance(ctx).enqueueUniqueWork(UNICO, politica, pedido)
    }

    private fun periodico(ctx: Context) {
        val condiciones = Constraints.Builder().setRequiredNetworkType(red(ctx)).build()
        val pedido = PeriodicWorkRequestBuilder<TrabajoSubidaMusica>(15, TimeUnit.MINUTES)
            .setConstraints(condiciones)
            .build()
        WorkManager.getInstance(ctx)
            .enqueueUniquePeriodicWork(PERIODICO, ExistingPeriodicWorkPolicy.UPDATE, pedido)
    }
}

class TrabajoSubidaMusica(ctx: Context, params: WorkerParameters) : CoroutineWorker(ctx, params) {

    private fun terminar(esDisparo: Boolean): Result {
        if (esDisparo && AutomaticoMusica.activo(applicationContext)) {
            AutomaticoMusica.reprogramarDisparo(applicationContext)
        }
        return Result.success()
    }

    override suspend fun doWork(): Result {
        val app = applicationContext
        val esDisparo = "disparo_musica" in tags
        if (!AutomaticoMusica.activo(app) || !AjusteMusica.activa(app)) return Result.success()
        if (!AutomaticoMusica.tienePermiso(app)) return terminar(esDisparo)
        TelegramAuth.iniciar(app)
        val listo = withTimeoutOrNull(60_000) {
            TelegramAuth.estado.first { it is TelegramAuth.Estado.Listo }
        }
        if (listo == null) return Result.retry()
        reconectarTelegram()
        delay(1_500)
        // Fotos y música no se suben a la vez: si hay una subida de fotos, se espera un rato
        var espera = 0
        while (Subidor.progreso.value.corriendo && espera < 120) {
            delay(5_000)
            espera++
        }
        if (Subidor.progreso.value.corriendo) return Result.retry()
        SubidorMusica.iniciar(app)
        SubidorMusica.esperar()
        val conErrores = SubidorMusica.progreso.value.errores > 0
        if (conErrores && !esDisparo && runAttemptCount < 3) return Result.retry()
        return terminar(esDisparo)
    }
}

/** Interruptor de Ajustes > Música para la subida automática (apagado por defecto). */
@Composable
fun PanelAutomaticoMusica() {
    val ctx = LocalContext.current
    var auto by remember { mutableStateOf(AutomaticoMusica.activo(ctx)) }

    Column(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                "Subida automática",
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.weight(1f)
            )
            Switch(
                checked = auto,
                onCheckedChange = { auto = it; AutomaticoMusica.activar(ctx, it) },
                thumbContent = if (auto) {
                    { Icon(painterResource(R.drawable.ic_check), null, Modifier.size(SwitchDefaults.IconSize)) }
                } else null
            )
        }
        Text(
            "Encendida: sube sola la música de más de 2 MB (primero la que falta y después la nueva), " +
                "sin abrir la app. Usa la misma opción «Solo con Wi-Fi» de las fotos. " +
                "Apagada: solo se sube cuando tú lo pides.",
            style = MaterialTheme.typography.bodySmall
        )
        if (auto && !AutomaticoMusica.tienePermiso(ctx)) {
            Text(
                "Falta el permiso de música: dalo en «Copia de música» con el botón «Dar permiso».",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error
            )
        }
    }
}
