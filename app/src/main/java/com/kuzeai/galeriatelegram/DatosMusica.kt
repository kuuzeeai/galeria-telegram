package com.kuzeai.galeriatelegram

import android.content.Context
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import com.theveloper.pixelplay.data.model.ArtistRef
import com.theveloper.pixelplay.data.model.Song
import java.io.File
import java.security.MessageDigest
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import org.json.JSONObject

/**
 * Saca de cada canción sus etiquetas reales (título, artista, álbum, duración, año, portada).
 * Baja solo el principio del archivo. Lo leído se guarda en el teléfono y no se repite.
 */
object DatosMusica {
    class Progreso(val leidas: Int = 0, val total: Int = 0, val corriendo: Boolean = false)

    private class Meta(
        val titulo: String, val artistas: List<String>, val album: String, val albumArtista: String?,
        val genero: String?, val duracion: Long, val pista: Int, val disco: Int?, val anio: Int,
        val bitrate: Int?, val muestreo: Int?, val mime: String?, val portada: String?
    )

    private val _progreso = MutableStateFlow(Progreso())
    val progreso: StateFlow<Progreso> = _progreso

    private val alcance = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val meta = ConcurrentHashMap<String, Meta>()
    @Volatile private var trabajo: Job? = null
    @Volatile private var cacheLeida = false
    private var sinGuardar = 0

    /** Aplica lo ya guardado y lee en segundo plano las canciones que faltan. */
    fun iniciar(ctx: Context) {
        val app = ctx.applicationContext
        if (trabajo?.isActive == true) {
            alcance.launch { reaplicar(app) }
            return
        }
        trabajo = alcance.launch {
            try {
                ejecutar(app)
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
            } finally {
                _progreso.update { Progreso(meta.size.coerceAtMost(it.total), it.total, false) }
            }
        }
    }

    private fun reaplicar(ctx: Context) {
        leerCache(ctx)
        CancionesCanal.actualizar { l -> l.map { s -> meta[s.id]?.let { aplicar(ctx, s, it) } ?: s } }
        _progreso.update { Progreso(CancionesCanal.canciones.value.count { s -> meta.containsKey(s.id) }, it.total, it.corriendo) }
    }

    private suspend fun ejecutar(ctx: Context) {
        val c = TelegramAuth.cliente ?: return
        reaplicar(ctx)
        val todas = CancionesCanal.canciones.value
        val pendientes = todas.filter { !meta.containsKey(it.id) && it.telegramFileId != null }
        _progreso.value = Progreso(todas.size - pendientes.size, todas.size, pendientes.isNotEmpty())
        if (pendientes.isEmpty()) return
        val cola = Channel<Song>(Channel.UNLIMITED)
        pendientes.forEach { cola.trySend(it) }
        cola.close()
        coroutineScope {
            repeat(3) {
                launch {
                    for (s in cola) {
                        leerUna(ctx, c, s)
                        _progreso.update { Progreso(it.leidas + 1, it.total, true) }
                    }
                }
            }
        }
        guardar(ctx)
    }

    private suspend fun leerUna(ctx: Context, c: dev.g000sha256.tdl.TdlClient, s: Song) {
        val fid = s.telegramFileId ?: return
        val info = c.getFile(fileId = fid)
        if (info !is dev.g000sha256.tdl.TdlResult.Success) return
        val total = maxOf(info.result.size, info.result.expectedSize)
        if (total <= 0L) return
        val fuente = FuenteTelegram(c, fid, total)
        var m: Meta? = null
        val r = MediaMetadataRetriever()
        try {
            r.setDataSource(fuente)
            m = extraer(ctx, s, r)
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
        } finally {
            try { r.release() } catch (_: Exception) {}
        }
        // Si falló la red no se guarda nada (se reintenta la próxima vez)
        if (!fuente.falloRed) {
            val fin = m ?: desdeNombre(s)
            meta[s.id] = fin
            CancionesCanal.actualizar { l -> l.map { if (it.id == s.id) aplicar(ctx, it, fin) else it } }
            synchronized(this) {
                sinGuardar++
                if (sinGuardar >= 25) { sinGuardar = 0; guardar(ctx) }
            }
        }
        Limpieza.borrarSeguro(c, fid)
    }

    /** «Canción - Artista» (como están nombrados tus archivos) cuando el archivo no trae etiquetas. */
    private fun partirNombre(nombre: String): Pair<String, String> {
        val i = nombre.lastIndexOf(" - ")
        return if (i > 0) nombre.substring(0, i).trim() to nombre.substring(i + 3).trim()
        else nombre to CancionesCanal.ARTISTA_DESCONOCIDO
    }

    private fun desdeNombre(s: Song): Meta {
        val (t, a) = partirNombre(s.title)
        return Meta(t, listOf(a), CancionesCanal.ALBUM_DESCONOCIDO, null, null, 0L, 0, null, 0, null, null, s.mimeType, null)
    }

    private fun extraer(ctx: Context, s: Song, r: MediaMetadataRetriever): Meta {
        fun t(k: Int) = r.extractMetadata(k)?.trim()?.takeIf { it.isNotEmpty() }
        val (tituloNombre, artistaNombre) = partirNombre(s.title)
        val titulo = t(MediaMetadataRetriever.METADATA_KEY_TITLE) ?: tituloNombre
        val artistaTag = t(MediaMetadataRetriever.METADATA_KEY_ARTIST)
            ?: t(MediaMetadataRetriever.METADATA_KEY_ALBUMARTIST)
        val artistas = (artistaTag ?: artistaNombre).split(";").map { it.trim() }.filter { it.isNotEmpty() }
            .ifEmpty { listOf(CancionesCanal.ARTISTA_DESCONOCIDO) }
        val anioTxt = t(MediaMetadataRetriever.METADATA_KEY_YEAR) ?: t(MediaMetadataRetriever.METADATA_KEY_DATE) ?: ""
        val muestreo = if (Build.VERSION.SDK_INT >= 31) t(MediaMetadataRetriever.METADATA_KEY_SAMPLERATE)?.toIntOrNull() else null
        var portada: String? = null
        val bytes = r.embeddedPicture
        if (bytes != null && bytes.size > 100) {
            val ext = if (bytes[0] == 0x89.toByte() && bytes[1] == 'P'.code.toByte()) "png" else "jpg"
            val nombre = MessageDigest.getInstance("MD5").digest(bytes).joinToString("") { "%02x".format(it) } + "." + ext
            val f = File(carpetaPortadas(ctx), nombre)
            if (!f.exists()) {
                f.parentFile?.mkdirs()
                f.writeBytes(bytes) // bytes originales, sin recomprimir
            }
            portada = nombre
        }
        return Meta(
            titulo = titulo,
            artistas = artistas,
            album = t(MediaMetadataRetriever.METADATA_KEY_ALBUM) ?: CancionesCanal.ALBUM_DESCONOCIDO,
            albumArtista = t(MediaMetadataRetriever.METADATA_KEY_ALBUMARTIST),
            genero = t(MediaMetadataRetriever.METADATA_KEY_GENRE),
            duracion = t(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L,
            pista = t(MediaMetadataRetriever.METADATA_KEY_CD_TRACK_NUMBER)?.substringBefore('/')?.trim()?.toIntOrNull() ?: 0,
            disco = t(MediaMetadataRetriever.METADATA_KEY_DISC_NUMBER)?.substringBefore('/')?.trim()?.toIntOrNull(),
            anio = Regex("\\d{4}").find(anioTxt)?.value?.toIntOrNull() ?: 0,
            bitrate = t(MediaMetadataRetriever.METADATA_KEY_BITRATE)?.toIntOrNull(),
            muestreo = muestreo,
            mime = t(MediaMetadataRetriever.METADATA_KEY_MIMETYPE) ?: s.mimeType,
            portada = portada
        )
    }

    private fun aplicar(ctx: Context, s: Song, m: Meta): Song {
        val principal = m.artistas.first()
        val refs = m.artistas.mapIndexed { i, n -> ArtistRef(n.lowercase().hashCode().toLong(), n, i == 0) }
        val clave = (m.albumArtista ?: principal).lowercase() + "|" + m.album.lowercase()
        return s.copy(
            title = m.titulo,
            artist = principal,
            artistId = principal.lowercase().hashCode().toLong(),
            artists = refs,
            album = m.album,
            albumId = clave.hashCode().toLong(),
            albumArtist = m.albumArtista,
            albumArtUriString = m.portada?.let { Uri.fromFile(File(carpetaPortadas(ctx), it)).toString() },
            duration = m.duracion,
            genre = m.genero,
            trackNumber = m.pista,
            discNumber = m.disco,
            year = m.anio,
            mimeType = m.mime ?: s.mimeType,
            bitrate = m.bitrate,
            sampleRate = m.muestreo
        )
    }

    // ---- Guardado en el teléfono ----

    private fun carpetaPortadas(ctx: Context) = File(ctx.filesDir, "portadas")
    private fun archivoMeta(ctx: Context) = File(ctx.filesDir, "musica_datos.json")

    @Synchronized
    private fun leerCache(ctx: Context) {
        if (cacheLeida) return
        cacheLeida = true
        try {
            val f = archivoMeta(ctx)
            if (!f.exists()) return
            val raiz = JSONObject(f.readText())
            for (k in raiz.keys()) {
                val o = raiz.getJSONObject(k)
                val a = o.getJSONArray("ar")
                meta[k] = Meta(
                    titulo = o.getString("t"),
                    artistas = List(a.length()) { a.getString(it) },
                    album = o.getString("al"),
                    albumArtista = o.optString("aa").ifEmpty { null },
                    genero = o.optString("g").ifEmpty { null },
                    duracion = o.optLong("d"),
                    pista = o.optInt("tr"),
                    disco = if (o.has("di")) o.optInt("di") else null,
                    anio = o.optInt("y"),
                    bitrate = if (o.has("br")) o.optInt("br") else null,
                    muestreo = if (o.has("sr")) o.optInt("sr") else null,
                    mime = o.optString("mt").ifEmpty { null },
                    portada = o.optString("cv").ifEmpty { null }
                )
            }
        } catch (_: Exception) {
        }
    }

    @Synchronized
    private fun guardar(ctx: Context) {
        try {
            val raiz = JSONObject()
            for ((k, m) in meta) {
                val o = JSONObject()
                o.put("t", m.titulo)
                o.put("ar", org.json.JSONArray(m.artistas))
                o.put("al", m.album)
                m.albumArtista?.let { o.put("aa", it) }
                m.genero?.let { o.put("g", it) }
                o.put("d", m.duracion)
                o.put("tr", m.pista)
                m.disco?.let { o.put("di", it) }
                o.put("y", m.anio)
                m.bitrate?.let { o.put("br", it) }
                m.muestreo?.let { o.put("sr", it) }
                m.mime?.let { o.put("mt", it) }
                m.portada?.let { o.put("cv", it) }
                raiz.put(k, o)
            }
            val tmp = File(ctx.filesDir, "musica_datos.json.tmp")
            tmp.writeText(raiz.toString())
            tmp.renameTo(archivoMeta(ctx))
        } catch (_: Exception) {
        }
    }
}
