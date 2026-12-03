package com.theveloper.pixelplay.presentation.viewmodel

import android.widget.Toast
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.paging.PagingData
import com.theveloper.pixelplay.PixelPlayApplication
import com.theveloper.pixelplay.data.model.Song
import com.theveloper.pixelplay.data.model.StorageFilter
import com.kuzeai.galeriatelegram.CancionesCanal
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/**
 * Versión propia con los mismos nombres y firmas que PixelPlayer. Lee las canciones de CancionesCanal.
 * Solo trae lo que usan las hojas inferiores; el resto se añade en los pasos siguientes.
 */
class PlayerViewModel : ViewModel() {

    val multiSelectionStateHolder = MultiSelectionStateHolder()

    // Se conecta con el reproductor real en el paso 6.
    val stablePlayerState: StateFlow<StablePlayerState> = MutableStateFlow(StablePlayerState()).asStateFlow()

    val favoriteSongIds: StateFlow<Set<String>> = CancionesCanal.canciones
        .map { lista -> lista.filter { it.isFavorite }.map { it.id }.toSet() }
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptySet())

    val hasActiveAiProviderApiKey: StateFlow<Boolean> = MutableStateFlow(false).asStateFlow()

    // false: el selector de canciones no muestra el filtro local/nube (todas salen del mismo canal).
    val hasCloudSongsFlow: StateFlow<Boolean?> = MutableStateFlow<Boolean?>(false).asStateFlow()

    val showAiPlaylistSheet: StateFlow<Boolean> = MutableStateFlow(false).asStateFlow()

    private val _playlistPickerStorageFilter = MutableStateFlow(StorageFilter.ALL)
    val playlistPickerStorageFilter: StateFlow<StorageFilter> = _playlistPickerStorageFilter.asStateFlow()

    val playlistPickerSongs: Flow<PagingData<Song>> = CancionesCanal.canciones
        .map { PagingData.from(it) }

    val playlistPickerFavoriteSongs: Flow<PagingData<Song>> = CancionesCanal.canciones
        .map { lista -> PagingData.from(lista.filter { it.isFavorite }) }

    fun setPlaylistPickerStorageFilter(filter: StorageFilter) {
        _playlistPickerStorageFilter.value = filter
    }

    fun showAiPlaylistSheet() { /* sin IA en esta app */ }

    fun observeSongs(songIds: List<String>): Flow<List<Song>> =
        CancionesCanal.canciones.map { lista ->
            val porId = lista.associateBy { it.id }
            songIds.mapNotNull { porId[it] }
        }

    fun searchSongs(query: String): Flow<List<Song>> =
        CancionesCanal.canciones.map { lista ->
            if (query.isBlank()) lista
            else lista.filter {
                it.title.contains(query, ignoreCase = true) ||
                    it.artist.contains(query, ignoreCase = true) ||
                    it.album.contains(query, ignoreCase = true)
            }
        }

    fun sendToast(message: String) {
        viewModelScope.launch {
            Toast.makeText(PixelPlayApplication.instance, message, Toast.LENGTH_SHORT).show()
        }
    }
}
