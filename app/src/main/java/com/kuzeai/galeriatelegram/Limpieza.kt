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

    fun borrar(fileId: Int) {
        val c = TelegramAuth.cliente ?: return
        alcance.launch { c.deleteFile(fileId = fileId) }
    }
}
