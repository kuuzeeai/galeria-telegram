package com.theveloper.pixelplay.presentation.viewmodel

import androidx.lifecycle.ViewModel
import androidx.paging.PagingData
import com.kuzeai.galeriatelegram.CancionesCanal
import com.theveloper.pixelplay.data.model.Album
import com.theveloper.pixelplay.data.model.Artist
import com.theveloper.pixelplay.data.model.Song
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine

/** Versión propia con los mismos nombres que PixelPlayer. Lee de CancionesCanal y aplica el orden elegido. */
class LibraryViewModel : ViewModel() {

    val isLoadingLibrary: StateFlow<Boolean> = MutableStateFlow(false).asStateFlow()

    val songsPagingFlow: Flow<PagingData<Song>> =
        combine(CancionesCanal.canciones, LibraryStore.playerUiState) { lista, ui ->
            PagingData.from(ordenarCanciones(lista, ui.currentSongSortOption))
        }

    val albumsPagingFlow: Flow<PagingData<Album>> =
        combine(CancionesCanal.canciones, LibraryStore.playerUiState) { lista, ui ->
            PagingData.from(ordenarAlbumes(derivarAlbumes(lista), ui.currentAlbumSortOption))
        }

    val artistsPagingFlow: Flow<PagingData<Artist>> =
        combine(CancionesCanal.canciones, LibraryStore.playerUiState) { lista, ui ->
            PagingData.from(ordenarArtistas(derivarArtistas(lista), ui.currentArtistSortOption))
        }

    val favoritesPagingFlow: Flow<PagingData<Song>> =
        combine(CancionesCanal.canciones, LibraryStore.playerUiState) { lista, ui ->
            PagingData.from(ordenarCanciones(lista.filter { it.isFavorite }, ui.currentFavoriteSortOption))
        }
}
