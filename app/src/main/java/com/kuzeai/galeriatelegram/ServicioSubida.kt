package com.kuzeai.galeriatelegram

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.content.ContextCompat
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

class ServicioSubida : Service() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private var vigilante: Job? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val musica = intent?.getBooleanExtra(EXTRA_MUSICA, false) == true
        crearCanal()
        val inicial = construir("Preparando…", 0, 0, true)
        if (Build.VERSION.SDK_INT >= 34) {
            startForeground(ID, inicial, ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC)
        } else {
            startForeground(ID, inicial)
        }
        if (musica) SubidorMusica.iniciar(this) else Subidor.iniciar(this, Int.MAX_VALUE)
        if (vigilante?.isActive != true) {
            vigilante = scope.launch {
                val progreso = if (musica) SubidorMusica.progreso else Subidor.progreso
                val actualizar = launch {
                    progreso.collect { p ->
                        val texto = if (p.total > 0) {
                            "Subidos ${p.subidos} de ${p.total}"
                        } else {
                            p.mensaje ?: "Preparando…"
                        }
                        notificar(construir(texto, p.total, p.subidos, true))
                    }
                }
                if (musica) SubidorMusica.esperar() else Subidor.esperar()
                actualizar.cancel()
                val fin = progreso.value
                notificar(construir(fin.mensaje ?: "Terminado", 0, 0, false))
                stopForeground(STOP_FOREGROUND_DETACH)
                stopSelf()
            }
        }
        return START_STICKY
    }

    override fun onTimeout(startId: Int, fgsType: Int) {
        Subidor.detener()
        SubidorMusica.detener()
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
        val m = getSystemService(NotificationManager::class.java)
        m.createNotificationChannel(
            NotificationChannel(CANAL, "Subida a Telegram", NotificationManager.IMPORTANCE_LOW)
        )
    }

    private fun construir(texto: String, total: Int, subidos: Int, activa: Boolean): Notification {
        val abrir = PendingIntent.getActivity(
            this, 0,
            Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_IMMUTABLE
        )
        val b = Notification.Builder(this, CANAL)
            .setSmallIcon(android.R.drawable.stat_sys_upload)
            .setContentTitle("TeleGalería")
            .setContentText(texto)
            .setContentIntent(abrir)
            .setOngoing(activa)
            .setOnlyAlertOnce(true)
        if (activa && total > 0) b.setProgress(total, subidos, false)
        return b.build()
    }

    companion object {
        private const val ID = 1
        private const val CANAL = "subida"
        private const val EXTRA_MUSICA = "musica"

        fun arrancar(ctx: Context, musica: Boolean = false) {
            ContextCompat.startForegroundService(
                ctx,
                Intent(ctx, ServicioSubida::class.java).putExtra(EXTRA_MUSICA, musica)
            )
        }

        fun parar(ctx: Context) {
            Subidor.detener()
            SubidorMusica.detener()
            ctx.stopService(Intent(ctx, ServicioSubida::class.java))
        }
    }
}
