package com.kuzeai.galeriatelegram

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

/** Al reiniciar el teléfono, reactiva la subida automática sin abrir la app. */
class ArranqueReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action == Intent.ACTION_BOOT_COMPLETED) {
            Automatico.asegurar(context.applicationContext)
        }
    }
}
