package com.kuzeai.galeriatelegram

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.net.Uri
import android.os.Build
import android.os.IBinder
import androidx.core.content.ContextCompat
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

/** Mantiene viva la descarga total aunque salgas de la app. */
class ServicioRespaldo : Service() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private var vigilante: Job? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val musica = intent?.getBooleanExtra("musica", false) == true
        crearCanal()
        val inicial = construir("Preparando…", 0, 0, true)
        if (Build.VERSION.SDK_INT >= 34) {
            startForeground(ID, inicial, ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC)
        } else {
            startForeground(ID, inicial)
        }
        val carpeta = intent?.getStringExtra("carpeta")?.let { Uri.parse(it) }
        if (musica) RespaldoMusica.iniciar(this) else Respaldo.iniciar(this, carpeta)
        if (vigilante?.isActive != true) {
            vigilante = scope.launch {
                val flujo = if (musica) RespaldoMusica.estado else Respaldo.estado
                val actualizar = launch {
                    flujo.collect { p ->
                        val texto = if (p.total > 0) {
                            "Descargados ${p.hechos} de ${p.total}"
                        } else {
                            p.mensaje ?: "Preparando…"
                        }
                        notificar(construir(texto, p.total, p.hechos, true))
                    }
                }
                if (musica) RespaldoMusica.esperar() else Respaldo.esperar()
                actualizar.cancel()
                val fin = flujo.value
                notificar(construir(fin.mensaje ?: "Terminado", 0, 0, false))
                stopForeground(STOP_FOREGROUND_DETACH)
                stopSelf()
            }
        }
        return START_NOT_STICKY
    }

    override fun onTimeout(startId: Int, fgsType: Int) {
        Respaldo.detener()
        RespaldoMusica.detener()
        stopSelf()
    }

    override fun onDestroy() {
        scope.cancel()
        super.onDestroy()
    }

    private fun notificar(n: Notification) {
        getSystemService(NotificationManager::class.java).notify(ID, n)
    }

    private fun crearCanal() {
        getSystemService(NotificationManager::class.java).createNotificationChannel(
            NotificationChannel(CANAL, "Descarga total", NotificationManager.IMPORTANCE_LOW)
        )
    }

    private fun construir(texto: String, total: Int, hechos: Int, activa: Boolean): Notification {
        val abrir = PendingIntent.getActivity(
            this, 0,
            Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_IMMUTABLE
        )
        val b = Notification.Builder(this, CANAL)
            .setSmallIcon(android.R.drawable.stat_sys_download)
            .setContentTitle("TeleGalería")
            .setContentText(texto)
            .setContentIntent(abrir)
            .setOngoing(activa)
            .setOnlyAlertOnce(true)
        if (activa && total > 0) b.setProgress(total, hechos, false)
        return b.build()
    }

    companion object {
        private const val ID = 2
        private const val CANAL = "respaldo"

        fun arrancar(ctx: Context, carpeta: Uri?, musica: Boolean = false) {
            val i = Intent(ctx, ServicioRespaldo::class.java)
            if (musica) i.putExtra("musica", true)
            if (carpeta != null) i.putExtra("carpeta", carpeta.toString())
            ContextCompat.startForegroundService(ctx, i)
        }

        fun parar(ctx: Context) {
            Respaldo.detener()
            RespaldoMusica.detener()
            ctx.stopService(Intent(ctx, ServicioRespaldo::class.java))
        }
    }
}
