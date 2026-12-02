package com.kuzeai.galeriatelegram

import android.content.ComponentName
import android.content.Context
import android.net.Uri
import androidx.core.content.ContextCompat
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.Player
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import com.theveloper.pixelplay.data.model.Song
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/** Manda órdenes al servicio de reproducción y expone qué está sonando. Todo en el hilo principal. */
object ControlMusica {
    class Estado(
        val id: String? = null,
        val titulo: String = "",
        val artista: String = "",
        val sonando: Boolean = false,
        val posicion: Long = 0L,
        val duracion: Long = 0L
    )

    private val _estado = MutableStateFlow(Estado())
    val estado: StateFlow<Estado> = _estado

    private var controlador: MediaController? = null
    private var conectando = false
    private val esperando = ArrayList<(MediaController) -> Unit>()

    private fun conectar(ctx: Context, accion: (MediaController) -> Unit) {
        val app = ctx.applicationContext
        controlador?.let { if (it.isConnected) { accion(it); return } }
        esperando.add(accion)
        if (conectando) return
        conectando = true
        val token = SessionToken(app, ComponentName(app, ServicioReproductor::class.java))
        val futuro = MediaController.Builder(app, token).buildAsync()
        futuro.addListener({
            conectando = false
            try {
                val c = futuro.get()
                c.addListener(object : Player.Listener {
                    override fun onEvents(player: Player, events: Player.Events) { refrescar() }
                })
                controlador = c
                val lista = ArrayList(esperando)
                esperando.clear()
                lista.forEach { it(c) }
                refrescar()
            } catch (_: Exception) {
                esperando.clear()
            }
        }, ContextCompat.getMainExecutor(app))
    }

    private fun aItem(s: Song): MediaItem = MediaItem.Builder()
        .setMediaId(s.id)
        .setUri(s.contentUriString)
        .setMediaMetadata(
            MediaMetadata.Builder()
                .setTitle(s.title)
                .setArtist(s.displayArtist)
                .setAlbumTitle(s.album)
                .setArtworkUri(s.albumArtUriString?.let { Uri.parse(it) })
                .build()
        )
        .build()

    /** Reproduce [canciones] empezando por [indice] (queda toda la lista en cola). */
    fun reproducir(ctx: Context, canciones: List<Song>, indice: Int) {
        val items = canciones.map { aItem(it) }
        conectar(ctx) { c ->
            c.setMediaItems(items, indice, 0L)
            c.prepare()
            c.play()
        }
    }

    fun alternar(ctx: Context) = conectar(ctx) { if (it.isPlaying) it.pause() else it.play() }
    fun siguiente(ctx: Context) = conectar(ctx) { it.seekToNextMediaItem() }
    fun anterior(ctx: Context) = conectar(ctx) { it.seekToPreviousMediaItem() }

    fun refrescar() {
        val c = controlador ?: return
        val m = c.currentMediaItem
        _estado.value = Estado(
            id = m?.mediaId,
            titulo = m?.mediaMetadata?.title?.toString().orEmpty(),
            artista = m?.mediaMetadata?.artist?.toString().orEmpty(),
            sonando = c.isPlaying,
            posicion = c.currentPosition.coerceAtLeast(0L),
            duracion = c.duration.takeIf { it != C.TIME_UNSET } ?: 0L
        )
    }
}
