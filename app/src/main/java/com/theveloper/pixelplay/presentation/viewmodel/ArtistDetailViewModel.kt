package com.theveloper.pixelplay.presentation.viewmodel

import android.net.Uri
import androidx.compose.runtime.Immutable
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.kuzeai.galeriatelegram.CancionesCanal
import com.kuzeai.galeriatelegram.R
import com.theveloper.pixelplay.PixelPlayApplication
import com.theveloper.pixelplay.data.model.Artist
import com.theveloper.pixelplay.data.model.Song
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class ArtistDetailUiState(
    val artist: Artist? = null,
    val songs: List<Song> = emptyList(),
    val albumSections: List<ArtistAlbumSection> = emptyList(),
    val effectiveImageUrl: String? = null,
    val isLoading: Boolean = false,
    val error: String? = null
)

@Immutable
data class ArtistAlbumSection(
    val albumId: Long,
    val title: String,
    val year: Int?,
    val albumArtUriString: String?,
    val songs: List<Song>
)

/** Versión propia: lee el artista de CancionesCanal. Sin foto de artista ni colores por ahora. */
class ArtistDetailViewModel(savedStateHandle: SavedStateHandle) : ViewModel() {

    val themeStateHolder = ThemeStateHolder()

    private val _uiState = MutableStateFlow(ArtistDetailUiState(isLoading = true))
    val uiState: StateFlow<ArtistDetailUiState> = _uiState.asStateFlow()

    private val _artistColorScheme = MutableStateFlow<ColorSchemePair?>(null)
    val artistColorScheme: StateFlow<ColorSchemePair?> = _artistColorScheme.asStateFlow()

    init {
        val ctx = PixelPlayApplication.instance
        val artistId = savedStateHandle.get<String>("artistId")?.toLongOrNull()
        if (artistId == null) {
            _uiState.value = ArtistDetailUiState(error = ctx.getString(R.string.artist_detail_invalid_id))
        } else {
            viewModelScope.launch {
                CancionesCanal.canciones.collect { lista ->
                    val canciones = lista.filter { it.artistId == artistId }
                    if (canciones.isEmpty()) {
                        _uiState.value = ArtistDetailUiState(error = ctx.getString(R.string.artist_detail_not_found))
                    } else {
                        val secciones = construirSecciones(canciones)
                        _uiState.value = ArtistDetailUiState(
                            artist = derivarArtistas(canciones).first(),
                            songs = secciones.flatMap { it.songs },
                            albumSections = secciones
                        )
                    }
                }
            }
        }
    }

    fun setCustomImage(sourceUri: Uri) { /* sin foto personalizada */ }

    fun clearCustomImage() { /* sin foto personalizada */ }

    fun removeSongFromAlbumSection(songId: String) {
        _uiState.update { estado ->
            val secciones = estado.albumSections.map { s -> s.copy(songs = s.songs.filterNot { it.id == songId }) }
                .filter { it.songs.isNotEmpty() }
            estado.copy(albumSections = secciones, songs = estado.songs.filterNot { it.id == songId })
        }
    }
}

private val ordenCanciones = compareBy<Song> { it.discNumber ?: 1 }
    .thenBy { if (it.trackNumber > 0) it.trackNumber else Int.MAX_VALUE }
    .thenBy { it.title.lowercase() }

private fun construirSecciones(canciones: List<Song>): List<ArtistAlbumSection> {
    val secciones = canciones.groupBy { it.albumId to it.album }.map { (clave, lista) ->
        ArtistAlbumSection(
            albumId = clave.first,
            title = clave.second.takeIf { it.isNotBlank() } ?: "Unknown Album",
            year = lista.mapNotNull { s -> s.year.takeIf { it > 0 } }.maxOrNull(),
            albumArtUriString = lista.firstNotNullOfOrNull { it.albumArtUriString },
            songs = lista.sortedWith(ordenCanciones)
        )
    }
    val (conAnio, sinAnio) = secciones.partition { it.year != null }
    return conAnio.sortedWith(
        compareByDescending<ArtistAlbumSection> { it.year ?: Int.MIN_VALUE }.thenBy { it.title.lowercase() }
    ) + sinAnio.sortedBy { it.title.lowercase() }
}
