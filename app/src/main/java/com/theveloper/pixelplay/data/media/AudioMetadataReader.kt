package com.theveloper.pixelplay.data.media

import android.content.Context
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import java.io.File

data class AudioMetadata(
    val title: String?,
    val artist: String?,
    val albumArtist: String?,
    val album: String?,
    val genre: String?,
    val composer: String?,
    val lyrics: String?,
    val durationMs: Long?,
    val trackNumber: Int?,
    val discNumber: Int?,
    val year: Int?,
    val bitrate: Int?,
    val sampleRate: Int?,
    val artwork: AudioMetadataArtwork?,
    val replayGainTrackGainDb: Float? = null,
    val replayGainAlbumGainDb: Float? = null
)

data class AudioMetadataArtwork(
    val bytes: ByteArray,
    val mimeType: String?
)

/** Versión ligera: usa MediaMetadataRetriever de Android (sin TagLib ni JAudiotagger). */
object AudioMetadataReader {

    fun read(context: Context, uri: Uri): AudioMetadata? =
        readWith(true) { it.setDataSource(context, uri) }

    fun read(file: File, readArtwork: Boolean = true): AudioMetadata? =
        readWith(readArtwork) { it.setDataSource(file.absolutePath) }

    private fun readWith(readArtwork: Boolean, source: (MediaMetadataRetriever) -> Unit): AudioMetadata? {
        val r = MediaMetadataRetriever()
        return try {
            source(r)
            fun s(key: Int): String? = r.extractMetadata(key)?.takeIf { it.isNotBlank() }
            val art = if (readArtwork) r.embeddedPicture?.let { AudioMetadataArtwork(it, null) } else null
            AudioMetadata(
                title = s(MediaMetadataRetriever.METADATA_KEY_TITLE),
                artist = s(MediaMetadataRetriever.METADATA_KEY_ARTIST),
                albumArtist = s(MediaMetadataRetriever.METADATA_KEY_ALBUMARTIST),
                album = s(MediaMetadataRetriever.METADATA_KEY_ALBUM),
                genre = s(MediaMetadataRetriever.METADATA_KEY_GENRE),
                composer = s(MediaMetadataRetriever.METADATA_KEY_COMPOSER),
                lyrics = null,
                durationMs = s(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull(),
                trackNumber = s(MediaMetadataRetriever.METADATA_KEY_CD_TRACK_NUMBER)?.substringBefore('/')?.trim()?.toIntOrNull(),
                discNumber = s(MediaMetadataRetriever.METADATA_KEY_DISC_NUMBER)?.substringBefore('/')?.trim()?.toIntOrNull(),
                year = s(MediaMetadataRetriever.METADATA_KEY_YEAR)?.take(4)?.toIntOrNull(),
                bitrate = s(MediaMetadataRetriever.METADATA_KEY_BITRATE)?.toIntOrNull(),
                sampleRate = if (Build.VERSION.SDK_INT >= 31) s(MediaMetadataRetriever.METADATA_KEY_SAMPLERATE)?.toIntOrNull() else null,
                artwork = art
            )
        } catch (e: Exception) {
            null
        } finally {
            try { r.release() } catch (_: Exception) {}
        }
    }
}
