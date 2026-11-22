package com.kuzeai.galeriatelegram

import android.content.Context
import android.provider.MediaStore
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.foundation.layout.size
import androidx.compose.ui.res.painterResource
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.work.CoroutineWorker
import androidx.work.Constraints
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withTimeoutOrNull

object Automatico {
    private const val UNICO = "auto_disparo"
    private const val PERIODICO = "auto_periodico"
    const val MAX_AUTO = 100L * 1024 * 1024

    private fun prefs(ctx: Context) = ctx.getSharedPreferences("galeria", Context.MODE_PRIVATE)

    fun activo(ctx: Context) = prefs(ctx).getBoolean("auto", false)
    fun soloWifi(ctx: Context) = prefs(ctx).getBoolean("solo_wifi", true)

    private fun red(ctx: Context) =
        if (soloWifi(ctx)) NetworkType.UNMETERED else NetworkType.CONNECTED

    fun activar(ctx: Context, valor: Boolean) {
        prefs(ctx).edit().putBoolean("auto", valor).apply()
        if (valor) {
            disparo(ctx, ExistingWorkPolicy.REPLACE)
            periodico(ctx)
        } else {
            val wm = WorkManager.getInstance(ctx)
            wm.cancelUniqueWork(UNICO)
            wm.cancelUniqueWork(PERIODICO)
        }
    }

    fun fijarWifi(ctx: Context, valor: Boolean) {
        prefs(ctx).edit().putBoolean("solo_wifi", valor).apply()
        if (activo(ctx)) {
            disparo(ctx, ExistingWorkPolicy.REPLACE)
            periodico(ctx)
        }
    }

    fun asegurar(ctx: Context) {
        if (activo(ctx)) {
            disparo(ctx, ExistingWorkPolicy.KEEP)
            periodico(ctx)
        }
    }

    fun reprogramarDisparo(ctx: Context) {
        disparo(ctx, ExistingWorkPolicy.APPEND_OR_REPLACE)
    }

    private fun disparo(ctx: Context, politica: ExistingWorkPolicy) {
        val condiciones = Constraints.Builder()
            .setRequiredNetworkType(red(ctx))
            .addContentUriTrigger(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, true)
            .addContentUriTrigger(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, true)
            .setTriggerContentUpdateDelay(15, TimeUnit.SECONDS)
            .setTriggerContentMaxDelay(1, TimeUnit.MINUTES)
            .build()
        val pedido = OneTimeWorkRequestBuilder<TrabajoSubida>()
            .setConstraints(condiciones)
            .addTag("disparo")
            .build()
        WorkManager.getInstance(ctx).enqueueUniqueWork(UNICO, politica, pedido)
    }

    private fun periodico(ctx: Context) {
        val condiciones = Constraints.Builder().setRequiredNetworkType(red(ctx)).build()
        val pedido = PeriodicWorkRequestBuilder<TrabajoSubida>(15, TimeUnit.MINUTES)
            .setConstraints(condiciones)
            .build()
        WorkManager.getInstance(ctx)
            .enqueueUniquePeriodicWork(PERIODICO, ExistingPeriodicWorkPolicy.UPDATE, pedido)
    }
}

class TrabajoSubida(ctx: Context, params: WorkerParameters) : CoroutineWorker(ctx, params) {
    override suspend fun doWork(): Result {
        val app = applicationContext
        if (!Automatico.activo(app)) return Result.success()
        TelegramAuth.iniciar(app)
        val listo = withTimeoutOrNull(60_000) {
            TelegramAuth.estado.first { it is TelegramAuth.Estado.Listo }
        }
        if (listo == null) return Result.retry()
        Subidor.iniciar(app, 50, Automatico.MAX_AUTO)
        Subidor.esperar()
        if ("disparo" in tags) Automatico.reprogramarDisparo(app)
        return Result.success()
    }
}

@OptIn(androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun PanelAutomatico() {
    val ctx = LocalContext.current
    var auto by remember { mutableStateOf(Automatico.activo(ctx)) }
    var wifi by remember { mutableStateOf(Automatico.soloWifi(ctx)) }

    Column(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                "Subir automáticamente lo nuevo",
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.weight(1f)
            )
            Switch(
                checked = auto,
                onCheckedChange = { auto = it; Automatico.activar(ctx, it) },
                thumbContent = if (auto) {
                    { androidx.compose.material3.Icon(painterResource(R.drawable.ic_check), null, Modifier.size(SwitchDefaults.IconSize)) }
                } else null
            )
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                "Solo con Wi-Fi",
                style = MaterialTheme.typography.bodyLarge,
                modifier = Modifier.weight(1f)
            )
            Switch(
                checked = wifi,
                onCheckedChange = { wifi = it; Automatico.fijarWifi(ctx, it) },
                thumbContent = if (wifi) {
                    { androidx.compose.material3.Icon(painterResource(R.drawable.ic_check), null, Modifier.size(SwitchDefaults.IconSize)) }
                } else null
            )
        }
        Text(
            "Detecta fotos y videos nuevos y los sube solo, sin abrir la app. En automático se suben archivos de hasta 100 MB; los más grandes, con «Subir todo».",
            style = MaterialTheme.typography.bodySmall
        )
    }
}
