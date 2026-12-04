package com.kuzeai.galeriatelegram

import android.content.Context
import com.theveloper.pixelplay.data.model.Song
import dev.g000sha256.tdl.TdlResult
import dev.g000sha256.tdl.dto.MessageAudio
import dev.g000sha256.tdl.dto.MessageDocument
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update

/**
 * Canciones de tu canal «Mi Galería» en el formato (Song) que usa la biblioteca de PixelPlayer.
 * Telegram solo da título, artista y duración; álbum y portada se leen del propio archivo en un paso posterior.
 */
object CancionesCanal {
    private val EXT_AUDIO = listOf("mp3", "m4a", "aac", "flac", "wav", "ogg", "opus", "wma")
    const val ARTISTA_DESCONOCIDO = "Artista desconocido"
    const val ALBUM_DESCONOCIDO = "Álbum desconocido"

    private val _canciones = MutableStateFlow<List<Song>>(emptyList())
    val canciones: StateFlow<List<Song>> = _canciones

    fun actualizar(cambio: (List<Song>) -> List<Song>) { _canciones.update(cambio) }

    /** Lee todo el canal. Devuelve un texto con el resultado (para mostrarlo). */
    suspend fun cargar(ctx: Context): String {
        val c = TelegramAuth.cliente ?: return "Telegram todavía no está listo"
        try {
            val canal = buscarCanalExistente(ctx, c) ?: return "No encontré tu canal «Mi Galería»"
            c.getChat(chatId = canal)
            val lista = ArrayList<Song>()
            var ultimo = 0L
            while (true) {
                val r = c.getChatHistory(
                    chatId = canal, fromMessageId = ultimo, offset = 0, limit = 100, onlyLocal = false
                )
                if (r !is TdlResult.Success) return "No se pudo leer el canal"
                val msgs = r.result.messages.filterNotNull()
                if (msgs.isEmpty()) break
                for (m in msgs) {
                    val cont = m.content
                    if (cont is MessageAudio) {
                        val a = cont.audio
                        val nombre = a.fileName.ifBlank { "cancion_${m.id}.mp3" }
                        lista.add(
                            crear(
                                canal, m.id, m.date, a.audio.id,
                                a.title.ifBlank { nombre.substringBeforeLast('.') },
                                a.performer.ifBlank { ARTISTA_DESCONOCIDO },
                                a.duration * 1000L, a.mimeType.ifBlank { "audio/mpeg" }
                            )
                        )
                    } else if (cont is MessageDocument) {
                        val d = cont.document
                        val ext = d.fileName.substringAfterLast('.', "").lowercase()
                        if (d.mimeType.startsWith("audio/") || ext in EXT_AUDIO) {
                            val nombre = d.fileName.ifBlank { "cancion_${m.id}.mp3" }
                            lista.add(
                                crear(
                                    canal, m.id, m.date, d.document.id,
                                    nombre.substringBeforeLast('.'), ARTISTA_DESCONOCIDO,
                                    0L, d.mimeType.ifBlank { "audio/mpeg" }
                                )
                            )
                        }
                    }
                }
                ultimo = msgs.last().id
            }
            _canciones.value = AlmacenMusica.aplicarFavoritos(lista)
            return if (lista.isEmpty()) "Tu canal no tiene música" else "${lista.size} canciones leídas de tu canal"
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            return "Error al leer el canal: ${e.message}"
        }
    }

    private fun crear(
        canal: Long, mensaje: Long, fecha: Int, archivo: Int,
        titulo: String, artista: String, duracionMs: Long, mime: String
    ) = Song(
        id = "telegram_${canal}_$mensaje",
        title = titulo,
        artist = artista,
        artistId = artista.lowercase().hashCode().toLong(),
        album = ALBUM_DESCONOCIDO,
        albumId = ALBUM_DESCONOCIDO.hashCode().toLong(),
        path = "",
        contentUriString = "telegram://$canal/$archivo",
        albumArtUriString = null,
        duration = duracionMs,
        dateAdded = fecha.toLong(),
        mimeType = mime,
        bitrate = null,
        sampleRate = null,
        telegramFileId = archivo,
        telegramChatId = canal
    )
}
