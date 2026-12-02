package com.theveloper.pixelplay

import android.app.Application

/** Reemplazo mínimo: PixelPlayer guarda aquí la aplicación; MainActivity la asigna al iniciar. */
class PixelPlayApplication {
    companion object {
        lateinit var instance: Application
    }
}
