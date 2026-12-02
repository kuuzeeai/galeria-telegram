@file:OptIn(androidx.media3.common.util.UnstableApi::class)

package com.kuzeai.galeriatelegram

import android.content.Intent
import android.net.Uri
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.ResolvingDataSource
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.extractor.DefaultExtractorsFactory
import androidx.media3.extractor.flac.FlacExtractor
import androidx.media3.extractor.mp3.Mp3Extractor
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService
import java.io.IOException
import kotlinx.coroutines.runBlocking

/**
 * Reproduce la música en segundo plano (con notificación y controles).
 * Cada canción es telegram://canal/archivo; al reproducirla se convierte en la dirección del
 * servidor local de streaming, que baja solo los tramos que se van oyendo.
 */
class ServicioReproductor : MediaSessionService() {
    private var sesion: MediaSession? = null
    private var ultimoArchivo: Int? = null

    override fun onCreate() {
        super.onCreate()
        val resolutor = object : ResolvingDataSource.Resolver {
            override fun resolveDataSpec(dataSpec: DataSpec): DataSpec {
                val u = dataSpec.uri
                if (u.scheme != "telegram") return dataSpec
                val archivo = u.pathSegments.firstOrNull()?.toIntOrNull()
                    ?: throw IOException("Canción no válida")
                val c = TelegramAuth.cliente ?: throw IOException("Telegram no está listo")
                val url = runBlocking { Streaming.url(c, archivo, "application/octet-stream") }
                    ?: throw IOException("No se pudo abrir la canción")
                return dataSpec.buildUpon().setUri(Uri.parse(url)).build()
            }
        }
        // Mismos ajustes de lectura que PixelPlayer: MP3 VBR con su tabla de saltos, FLAC sin ID3
        val extractores = DefaultExtractorsFactory()
            .setMp3ExtractorFlags(Mp3Extractor.FLAG_ENABLE_CONSTANT_BITRATE_SEEKING)
            .setFlacExtractorFlags(FlacExtractor.FLAG_DISABLE_ID3_METADATA)
        val fuentes = ResolvingDataSource.Factory(DefaultDataSource.Factory(this), resolutor)
        val reproductor = ExoPlayer.Builder(this, DefaultRenderersFactory(this).setEnableDecoderFallback(true))
            .setMediaSourceFactory(DefaultMediaSourceFactory(fuentes, extractores))
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC)
                    .setUsage(C.USAGE_MEDIA)
                    .build(),
                true
            )
            .setHandleAudioBecomingNoisy(true)
            .setWakeMode(C.WAKE_MODE_NETWORK)
            .build()
        reproductor.addListener(object : Player.Listener {
            override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
                // Al pasar a otra canción se borra del teléfono lo que se bajó de la anterior
                val nuevo = mediaItem?.localConfiguration?.uri?.pathSegments?.firstOrNull()?.toIntOrNull()
                val anterior = ultimoArchivo
                if (anterior != null && anterior != nuevo) Streaming.liberar(anterior)
                ultimoArchivo = nuevo
            }
        })
        sesion = MediaSession.Builder(this, reproductor).build()
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaSession? = sesion

    override fun onTaskRemoved(rootIntent: Intent?) {
        val p = sesion?.player
        if (p == null || !p.playWhenReady || p.mediaItemCount == 0) stopSelf()
    }

    override fun onDestroy() {
        sesion?.run {
            player.release()
            release()
        }
        sesion = null
        super.onDestroy()
    }
}
