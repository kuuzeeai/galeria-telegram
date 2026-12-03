package com.theveloper.pixelplay.presentation.viewmodel

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.kuzeai.galeriatelegram.CancionesCanal
import com.kuzeai.galeriatelegram.R
import com.theveloper.pixelplay.PixelPlayApplication
import com.theveloper.pixelplay.data.model.Album
import com.theveloper.pixelplay.data.model.Song
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class AlbumDetailUiState(
    val album: Album? = null,
    val songs: List<Song> = emptyList(),
    val isLoading: Boolean = false,
    val error: String? = null
)

/** Versión propia: lee el álbum de CancionesCanal. */
class AlbumDetailViewModel(savedStateHandle: SavedStateHandle) : ViewModel() {

    private val _uiState = MutableStateFlow(AlbumDetailUiState(isLoading = true))
    val uiState: StateFlow<AlbumDetailUiState> = _uiState.asStateFlow()

    init {
        val ctx = PixelPlayApplication.instance
        val albumId = savedStateHandle.get<String>("albumId")?.toLongOrNull()
        if (albumId == null) {
            _uiState.value = AlbumDetailUiState(error = ctx.getString(R.string.album_detail_invalid_id))
        } else {
            viewModelScope.launch {
                CancionesCanal.canciones.collect { lista ->
                    val canciones = lista.filter { it.albumId == albumId }
                    _uiState.value = if (canciones.isEmpty()) {
                        AlbumDetailUiState(error = ctx.getString(R.string.album_detail_not_found))
                    } else {
                        AlbumDetailUiState(
                            album = derivarAlbumes(canciones).first(),
                            songs = canciones.sortedWith(
                                compareBy<Song> { it.discNumber ?: 1 }
                                    .thenBy { if (it.trackNumber > 0) it.trackNumber else Int.MAX_VALUE }
                                    .thenBy { it.title.lowercase() }
                            )
                        )
                    }
                }
            }
        }
    }

    fun update(songs: List<Song>) {
        _uiState.update { it.copy(isLoading = false, songs = songs) }
    }
}
