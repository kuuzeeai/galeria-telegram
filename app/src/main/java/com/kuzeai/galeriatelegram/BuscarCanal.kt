package com.kuzeai.galeriatelegram

import android.content.Context
import dev.g000sha256.tdl.TdlClient
import dev.g000sha256.tdl.TdlResult
import dev.g000sha256.tdl.dto.*

/**
 * Devuelve el ID del canal "Mi Galería".
 * Si este teléfono todavía no lo conoce (celular nuevo), lo busca entre los chats
 * de la cuenta de Telegram y lo guarda. No crea ni borra nada en Telegram.
 */
suspend fun buscarCanalExistente(ctx: Context, c: TdlClient): Long? {
    val prefs = ctx.getSharedPreferences("galeria", Context.MODE_PRIVATE)
    val guardado = prefs.getLong("canal_id", 0L)
    if (guardado != 0L) return guardado
    for (i in 1..20) {
        val r = c.loadChats(chatList = ChatListMain(), limit = 100)
        if (r is TdlResult.Failure) break
    }
    val lista = c.getChats(chatList = ChatListMain(), limit = 500)
    if (lista !is TdlResult.Success) return null
    for (id in lista.result.chatIds) {
        val chat = c.getChat(chatId = id)
        if (chat !is TdlResult.Success) continue
        val tipo = chat.result.type
        if (chat.result.title == "Mi Galería" && tipo is ChatTypeSupergroup && tipo.isChannel) {
            prefs.edit().putLong("canal_id", id).apply()
            return id
        }
    }
    return null
}
