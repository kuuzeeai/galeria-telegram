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
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/** Manda órdenes al servicio de reproducción y expone qué está sonando. Todo en el hilo principal. (PASO-6A) */
object ControlMusica {
    class Estado(
        val id: String? = null,
        val titulo: String = "",
        val artista: String = "",
        val sonando: Boolean = false,
        val posicion: Long = 0L,
        val duracion: Long = 0L,
        val aleatorio: Boolean = false,
        val repetir: Int = Player.REPEAT_MODE_OFF,
        val indice: Int = -1,
        val cola: List<String> = emptyList()
    )

    private val _estado = MutableStateFlow(Estado())
    val estado: StateFlow<Estado> = _estado

    /** Posición actual en milisegundos; avanza sola mientras suena. */
    private val _posicion = MutableStateFlow(0L)
    val posicion: StateFlow<Long> = _posicion

    /** Ids (mediaId) de las canciones en la cola, en orden. */
    private val _cola = MutableStateFlow<List<String>>(emptyList())
    val cola: StateFlow<List<String>> = _cola

    private val alcance = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private var ticker: Job? = null

    private var controlador: MediaController? = null
    private var conectando = false
    private val esperando = ArrayList<(MediaController) -> Unit>()

    private fun iniciarTicker() {
        if (ticker?.isActive == true) return
        ticker = alcance.launch {
            while (isActive) {
                delay(250)
                val c = controlador
                if (c != null && c.isPlaying) _posicion.value = c.currentPosition.coerceAtLeast(0L)
            }
        }
    }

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
                iniciarTicker()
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

    fun buscar(ctx: Context, milisegundos: Long) = conectar(ctx) {
        it.seekTo(milisegundos)
        _posicion.value = milisegundos
    }

    fun alternarAleatorio(ctx: Context) = conectar(ctx) { it.shuffleModeEnabled = !it.shuffleModeEnabled }

    /** Sin repetir, repetir todo, repetir una. */
    fun ciclarRepetir(ctx: Context) = conectar(ctx) {
        it.repeatMode = when (it.repeatMode) {
            Player.REPEAT_MODE_OFF -> Player.REPEAT_MODE_ALL
            Player.REPEAT_MODE_ALL -> Player.REPEAT_MODE_ONE
            else -> Player.REPEAT_MODE_OFF
        }
    }

    fun irA(ctx: Context, indice: Int) = conectar(ctx) {
        if (indice in 0 until it.mediaItemCount) {
            it.seekTo(indice, 0L)
            it.play()
        }
    }

    fun quitarDeCola(ctx: Context, indice: Int) = conectar(ctx) {
        if (indice in 0 until it.mediaItemCount) it.removeMediaItem(indice)
    }

    fun moverEnCola(ctx: Context, desde: Int, hasta: Int) = conectar(ctx) {
        val n = it.mediaItemCount
        if (desde in 0 until n && hasta in 0 until n) it.moveMediaItem(desde, hasta)
    }

    fun insertarEnCola(ctx: Context, cancion: Song, indice: Int) = conectar(ctx) {
        it.addMediaItem(indice.coerceIn(0, it.mediaItemCount), aItem(cancion))
    }

    fun limpiarColaMenosActual(ctx: Context) = conectar(ctx) { c ->
        val actual = c.currentMediaItemIndex
        if (actual >= 0) {
            if (actual + 1 < c.mediaItemCount) c.removeMediaItems(actual + 1, c.mediaItemCount)
            if (actual > 0) c.removeMediaItems(0, actual)
        }
    }

    fun refrescar() {
        val c = controlador ?: return
        val m = c.currentMediaItem
        val posicion = c.currentPosition.coerceAtLeast(0L)
        val ids = List(c.mediaItemCount) { c.getMediaItemAt(it).mediaId }
        _cola.value = ids
        _estado.value = Estado(
            id = m?.mediaId,
            titulo = m?.mediaMetadata?.title?.toString().orEmpty(),
            artista = m?.mediaMetadata?.artist?.toString().orEmpty(),
            sonando = c.isPlaying,
            posicion = posicion,
            duracion = c.duration.takeIf { it != C.TIME_UNSET } ?: 0L,
            aleatorio = c.shuffleModeEnabled,
            repetir = c.repeatMode,
            indice = c.currentMediaItemIndex,
            cola = ids
        )
        _posicion.value = posicion
    }
}
