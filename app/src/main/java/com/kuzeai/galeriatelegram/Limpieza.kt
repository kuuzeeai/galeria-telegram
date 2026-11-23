package com.kuzeai.galeriatelegram

import dev.g000sha256.tdl.TdlResult
import dev.g000sha256.tdl.dto.FileType
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

object Limpieza {
    private val alcance = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    suspend fun todo(): Boolean {
        Miniaturas.vaciar()
        val c = TelegramAuth.cliente ?: return false
        val r = c.optimizeStorage(
            size = 0L,
            ttl = 0,
            count = 0,
            immunityDelay = 0,
            fileTypes = emptyArray<FileType>(),
            chatIds = longArrayOf(),
            excludeChatIds = longArrayOf(),
            returnDeletedFileStatistics = false,
            chatLimit = 0
        )
        return r is TdlResult.Success
    }

    /** Borra solo copias de la caché de la app; nunca un archivo original del celular. */
    suspend fun borrarSeguro(c: dev.g000sha256.tdl.TdlClient, fileId: Int) {
        val r = c.getFile(fileId = fileId)
        val ruta = if (r is TdlResult.Success) r.result.local.path else ""
        if (ruta.isEmpty() || "/tdlib_files/" in ruta) c.deleteFile(fileId = fileId)
    }

    fun borrar(fileId: Int) {
        val c = TelegramAuth.cliente ?: return
        alcance.launch { borrarSeguro(c, fileId) }
    }
}
