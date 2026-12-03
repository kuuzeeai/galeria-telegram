package com.theveloper.pixelplay.data.worker

import com.kuzeai.galeriatelegram.CancionesCanal
import com.theveloper.pixelplay.PixelPlayApplication
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

/** Versión propia: "sincronizar" = volver a leer las canciones del canal de Telegram. */
class SyncManager {
    private val _sincronizando = MutableStateFlow(false)

    val isSyncing: Flow<Boolean> = _sincronizando.asStateFlow()
    val isFetchingChanges: Flow<Boolean> = _sincronizando.asStateFlow()
    val syncProgress: Flow<SyncProgress> = _sincronizando.map { activo ->
        SyncProgress(
            isRunning = activo,
            phase = if (activo) SyncProgress.SyncPhase.SYNCING_CLOUD else SyncProgress.SyncPhase.IDLE
        )
    }

    fun incrementalSync() {
        if (_sincronizando.value) return
        _sincronizando.value = true
        CoroutineScope(Dispatchers.IO).launch {
            try {
                CancionesCanal.cargar(PixelPlayApplication.instance)
            } finally {
                _sincronizando.value = false
            }
        }
    }
}
