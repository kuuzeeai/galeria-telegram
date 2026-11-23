package com.kuzeai.galeriatelegram

import android.content.Context
import android.net.Uri
import dev.g000sha256.tdl.TdlClient
import dev.g000sha256.tdl.TdlResult
import dev.g000sha256.tdl.dto.MessageDocument
import java.io.File
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

internal class Elemento(
    val nombre: String,
    val esVideo: Boolean,
    val fileId: Int,
    val bytes: Long,
    val fecha: Int
)

/** Descarga TODO lo que hay en tu canal (a la galería del teléfono o en archivos .zip). */
object Respaldo {
    data class Estado(
        val corriendo: Boolean = false,
        val total: Int = 0,
        val hechos: Int = 0,
        val errores: Int = 0,
        val actual: String = "",
        val mensaje: String? = null
    )

    val estado = MutableStateFlow(Estado())
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var trabajo: Job? = null

    fun activo() = trabajo?.isActive == true
    fun detener() { trabajo?.cancel() }
    suspend fun esperar() { trabajo?.join() }
    internal fun aviso(texto: String) { estado.update { it.copy(mensaje = texto) } }

    // Lo descargado como respaldo no se ofrece en «Liberar espacio»
    private fun archivoProtegidos(ctx: Context) = File(ctx.filesDir, "protegidos.txt")

    fun protegidos(ctx: Context): Set<Long> {
        val f = archivoProtegidos(ctx)
        if (!f.exists()) return emptySet()
        return f.readLines().mapNotNull { it.trim().toLongOrNull() }.toHashSet()
    }

    internal fun proteger(ctx: Context, id: Long) {
        archivoProtegidos(ctx).appendText("$id\n")
    }

    /** carpetaZip == null: a la galería del teléfono. Con carpeta: archivos .zip dentro de ella. */
    fun iniciar(ctx: Context, carpetaZip: Uri?) {
        if (activo()) return
        val app = ctx.applicationContext
        estado.value = Estado(corriendo = true, mensaje = "Leyendo tu canal…")
        trabajo = scope.launch {
            try {
                ejecutar(app, carpetaZip)
            } catch (e: CancellationException) {
                aviso("Cancelado")
                throw e
            } catch (e: Exception) {
                aviso("Error: ${e.message}")
            } finally {
                estado.update { it.copy(corriendo = false, actual = "") }
            }
        }
    }

    private suspend fun ejecutar(ctx: Context, carpetaZip: Uri?) {
        val c = TelegramAuth.cliente
        if (c == null) { aviso("Telegram no está listo"); return }
        val canal = buscarCanalExistente(ctx, c)
        if (canal == null) { aviso("No encontré tu canal «Mi Galería»"); return }
        val items = listar(c, canal)
        if (items.isEmpty()) { aviso("Tu canal no tiene archivos"); return }
        estado.update { it.copy(total = items.size, mensaje = null) }
        if (carpetaZip == null) bajarAGaleria(ctx, c, items) else bajarAZip(ctx, c, items, carpetaZip)
    }

    /** Todos los archivos del canal, sin el límite de 5000 de la galería. */
    private suspend fun listar(c: TdlClient, canal: Long): List<Elemento> {
        c.getChat(chatId = canal)
        val lista = ArrayList<Elemento>()
        var ultimo = 0L
        while (true) {
            val r = c.getChatHistory(
                chatId = canal, fromMessageId = ultimo, offset = 0, limit = 100, onlyLocal = false
            )
            if (r !is TdlResult.Success) break
            val msgs = r.result.messages.filterNotNull()
            if (msgs.isEmpty()) break
            for (m in msgs) {
                val cont = m.content
                if (cont is MessageDocument) {
                    val d = cont.document
                    val ext = d.fileName.substringAfterLast('.', "").lowercase()
                    val vid = d.mimeType.startsWith("video/") || ext in listOf("mp4", "mov", "mkv", "webm", "3gp", "avi")
                    val img = d.mimeType.startsWith("image/") || ext in listOf("jpg", "jpeg", "png", "webp", "gif", "heic", "heif", "bmp")
                    if (vid || img) {
                        lista.add(Elemento(d.fileName.ifBlank { "archivo_${m.id}" }, vid, d.document.id, d.document.size, m.date))
                    }
                }
            }
            ultimo = msgs.last().id
        }
        return lista
    }
}
