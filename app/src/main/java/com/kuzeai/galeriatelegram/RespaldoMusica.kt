package com.kuzeai.galeriatelegram

import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.os.Build
import android.provider.MediaStore
import android.webkit.MimeTypeMap
import dev.g000sha256.tdl.TdlClient
import dev.g000sha256.tdl.TdlResult
import dev.g000sha256.tdl.dto.MessageAudio
import dev.g000sha256.tdl.dto.MessageDocument
import java.io.File
import java.io.IOException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Descarga TODA la música de tu canal a la carpeta Music/TeleGalería del teléfono. */
object RespaldoMusica {

    private class Cancion(val nombre: String, val fileId: Int, val bytes: Long)

    private val EXT_AUDIO = listOf("mp3", "m4a", "aac", "flac", "wav", "ogg", "opus", "wma")
    private const val CARPETA = "Music/TeleGalería/"

    val estado = MutableStateFlow(Respaldo.Estado())
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var trabajo: Job? = null

    fun activo() = trabajo?.isActive == true
    fun detener() { trabajo?.cancel() }
    suspend fun esperar() { trabajo?.join() }
    private fun aviso(texto: String) { estado.update { it.copy(mensaje = texto) } }

    fun iniciar(ctx: Context) {
        if (activo()) return
        val app = ctx.applicationContext
        estado.value = Respaldo.Estado(corriendo = true, mensaje = "Leyendo tu canal…")
        trabajo = scope.launch {
            try {
                ejecutar(app)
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

    private suspend fun ejecutar(ctx: Context) {
        val c = TelegramAuth.cliente
        if (c == null) { aviso("Telegram no está listo"); return }
        val canal = buscarCanalExistente(ctx, c)
        if (canal == null) { aviso("No encontré tu canal «Mi Galería»"); return }
        val items = listar(c, canal)
        if (items.isEmpty()) { aviso("Tu canal no tiene música"); return }
        estado.update { it.copy(total = items.size, mensaje = null) }
        bajar(ctx, c, items)
    }

    /** Todas las canciones del canal (como audio o como archivo con extensión de audio). */
    private suspend fun listar(c: TdlClient, canal: Long): List<Cancion> {
        c.getChat(chatId = canal)
        val lista = ArrayList<Cancion>()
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
                if (cont is MessageAudio) {
                    val a = cont.audio
                    lista.add(Cancion(a.fileName.ifBlank { "cancion_${m.id}.mp3" }, a.audio.id, a.audio.size))
                } else if (cont is MessageDocument) {
                    val d = cont.document
                    val ext = d.fileName.substringAfterLast('.', "").lowercase()
                    if (d.mimeType.startsWith("audio/") || ext in EXT_AUDIO) {
                        lista.add(Cancion(d.fileName.ifBlank { "cancion_${m.id}.mp3" }, d.document.id, d.document.size))
                    }
                }
            }
            ultimo = msgs.last().id
        }
        return lista
    }

    private fun coleccion() = MediaStore.Audio.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)

    private fun mime(e: Cancion): String {
        val m = MimeTypeMap.getSingleton()
            .getMimeTypeFromExtension(e.nombre.substringAfterLast('.', "").lowercase())
        return if (m != null && m.startsWith("audio/")) m else "audio/mpeg"
    }

    /** Mismo nombre y mismo tamaño en Music/TeleGalería: ya está descargada, se salta. */
    private fun yaEsta(ctx: Context, e: Cancion): Boolean = try {
        ctx.contentResolver.query(
            coleccion(),
            arrayOf(MediaStore.MediaColumns._ID),
            "${MediaStore.MediaColumns.DISPLAY_NAME}=? AND ${MediaStore.MediaColumns.RELATIVE_PATH}=? AND ${MediaStore.MediaColumns.SIZE}=?",
            arrayOf(e.nombre, CARPETA, e.bytes.toString()),
            null
        )?.use { it.moveToFirst() } ?: false
    } catch (x: Exception) {
        false
    }

    private suspend fun guardar(ctx: Context, e: Cancion, ruta: String): Boolean =
        withContext(Dispatchers.IO) {
            var creado: android.net.Uri? = null
            try {
                val valores = ContentValues().apply {
                    put(MediaStore.MediaColumns.DISPLAY_NAME, e.nombre)
                    put(MediaStore.MediaColumns.MIME_TYPE, mime(e))
                    put(MediaStore.MediaColumns.RELATIVE_PATH, CARPETA)
                    put(MediaStore.MediaColumns.IS_PENDING, 1)
                }
                val uri = ctx.contentResolver.insert(coleccion(), valores) ?: return@withContext false
                creado = uri
                val salida = ctx.contentResolver.openOutputStream(uri) ?: throw IOException("sin salida")
                salida.use { out -> File(ruta).inputStream().use { it.copyTo(out, 256 * 1024) } }
                // Queda registrada como ya subida: no se vuelve a subir
                SubidorMusica.registrarDescargada(ctx, ContentUris.parseId(uri), ruta)
                valores.clear()
                valores.put(MediaStore.MediaColumns.IS_PENDING, 0)
                ctx.contentResolver.update(uri, valores, null, null)
                true
            } catch (x: Exception) {
                creado?.let { try { ctx.contentResolver.delete(it, null, null) } catch (_: Exception) {} }
                false
            }
        }

    private suspend fun bajar(ctx: Context, c: TdlClient, items: List<Cancion>) {
        if (Build.VERSION.SDK_INT < 29) {
            aviso("Necesita Android 10 o superior")
            return
        }
        var ok = 0
        var omitidos = 0
        var errores = 0
        var seguidos = 0
        for (e in items) {
            currentCoroutineContext().ensureActive()
            estado.update { it.copy(actual = e.nombre) }
            if (yaEsta(ctx, e)) {
                omitidos++
            } else {
                val ruta = Miniaturas.rutaArchivo(c, e.fileId)
                if (ruta != null && guardar(ctx, e, ruta)) {
                    ok++
                    seguidos = 0
                } else {
                    errores++
                    seguidos++
                }
                Limpieza.borrarSeguro(c, e.fileId)
            }
            estado.update { it.copy(hechos = ok + omitidos, errores = errores) }
            if (seguidos >= 5) {
                aviso("Se detuvo: demasiados errores seguidos (¿sin espacio o sin red?)")
                return
            }
        }
        aviso("Terminado: $ok descargadas, $omitidos ya estaban, $errores con error")
    }
}
