package com.theveloper.pixelplay.presentation.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import com.theveloper.pixelplay.data.model.Playlist
import java.util.UUID
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

data class PlaylistUiState(
    val playlists: List<Playlist> = emptyList(),
    val isLoading: Boolean = false,
    val showTelegramCloudPlaylists: Boolean = true,
    val telegramTopicDisplayMode: com.theveloper.pixelplay.data.preferences.TelegramTopicDisplayMode =
        com.theveloper.pixelplay.data.preferences.TelegramTopicDisplayMode.CHANNELS_AND_TOPICS,
    val currentPlaylistSortOption: com.theveloper.pixelplay.data.model.SortOption =
        com.theveloper.pixelplay.data.model.SortOption.PlaylistNameAZ
)

/** Versión propia: las playlists viven en memoria. El guardado en disco llega en un paso posterior. */
class PlaylistViewModel : ViewModel() {

    // PASO-6E1: las playlists se leen del teléfono al abrir y se guardan en cada cambio
    private val _uiState = MutableStateFlow(
        PlaylistUiState(playlists = com.kuzeai.galeriatelegram.AlmacenMusica.leerPlaylists())
    )
    val uiState: StateFlow<PlaylistUiState> = _uiState.asStateFlow()

    init {
        viewModelScope.launch(kotlinx.coroutines.Dispatchers.IO) {
            _uiState.map { it.playlists }.distinctUntilChanged().collect { lista ->
                com.kuzeai.galeriatelegram.AlmacenMusica.guardarPlaylists(lista)
            }
        }
    }

    fun createPlaylist(
        name: String,
        coverImageUri: String? = null,
        coverColor: Int? = null,
        coverIcon: String? = null,
        songIds: List<String> = emptyList(),
        cropScale: Float = 1f,
        cropPanX: Float = 0f,
        cropPanY: Float = 0f,
        isAiGenerated: Boolean = false,
        isQueueGenerated: Boolean = false,
        coverShapeType: String? = null,
        coverShapeDetail1: Float? = null,
        coverShapeDetail2: Float? = null,
        coverShapeDetail3: Float? = null,
        coverShapeDetail4: Float? = null,
        source: String = "LOCAL",
        smartRuleKey: String? = null
    ) {
        val nueva = Playlist(
            id = UUID.randomUUID().toString(),
            name = name,
            songIds = songIds,
            isAiGenerated = isAiGenerated,
            isQueueGenerated = isQueueGenerated,
            coverImageUri = coverImageUri,
            coverColorArgb = coverColor,
            coverIconName = coverIcon,
            coverShapeType = coverShapeType,
            coverShapeDetail1 = coverShapeDetail1,
            coverShapeDetail2 = coverShapeDetail2,
            coverShapeDetail3 = coverShapeDetail3,
            coverShapeDetail4 = coverShapeDetail4,
            source = source
        )
        _uiState.update { it.copy(playlists = it.playlists + nueva) }
        _playlistCreationEvent.tryEmit(true)
    }

    fun addOrRemoveSongFromPlaylists(songId: String, playlistIds: List<String>, currentPlaylistId: String?) {
        _uiState.update { state ->
            state.copy(playlists = state.playlists.map { p ->
                if (p.id !in playlistIds) p
                else if (songId in p.songIds) p.copy(songIds = p.songIds - songId, lastModified = System.currentTimeMillis())
                else p.copy(songIds = p.songIds + songId, lastModified = System.currentTimeMillis())
            })
        }
    }

    fun addSongsToPlaylists(songIds: List<String>, playlistIds: List<String>) {
        _uiState.update { state ->
            state.copy(playlists = state.playlists.map { p ->
                if (p.id !in playlistIds) p
                else p.copy(songIds = (p.songIds + songIds).distinct(), lastModified = System.currentTimeMillis())
            })
        }
    }

    fun removeSongFromPlaylist(playlistId: String, songId: String) {
        _uiState.update { state ->
            state.copy(playlists = state.playlists.map { p ->
                if (p.id == playlistId) p.copy(songIds = p.songIds - songId, lastModified = System.currentTimeMillis())
                else p
            })
        }
    }

    fun renamePlaylist(playlistId: String, name: String) {
        _uiState.update { state ->
            state.copy(playlists = state.playlists.map { p ->
                if (p.id == playlistId) p.copy(name = name, lastModified = System.currentTimeMillis())
                else p
            })
        }
    }

    companion object {
        const val FOLDER_PLAYLIST_PREFIX = "folder_playlist:"
    }

    // ===== 5e-1: biblioteca (marcador: PASO-5E1) =====
    private val _playlistCreationEvent = kotlinx.coroutines.flow.MutableSharedFlow<Boolean>(
        extraBufferCapacity = 1,
        onBufferOverflow = kotlinx.coroutines.channels.BufferOverflow.DROP_OLDEST
    )
    val playlistCreationEvent: kotlinx.coroutines.flow.SharedFlow<Boolean> = _playlistCreationEvent

    private fun aviso(texto: String) {
        android.widget.Toast.makeText(
            com.theveloper.pixelplay.PixelPlayApplication.instance, texto, android.widget.Toast.LENGTH_SHORT
        ).show()
    }

    fun setShowTelegramCloudPlaylists(show: Boolean) =
        _uiState.update { it.copy(showTelegramCloudPlaylists = show) }

    fun setTelegramTopicDisplayMode(mode: com.theveloper.pixelplay.data.preferences.TelegramTopicDisplayMode) =
        _uiState.update { it.copy(telegramTopicDisplayMode = mode) }

    fun sortPlaylists(sortOption: com.theveloper.pixelplay.data.model.SortOption) {
        _uiState.update { estado ->
            val ordenadas = when (sortOption) {
                com.theveloper.pixelplay.data.model.SortOption.PlaylistNameAZ -> estado.playlists.sortedBy { it.name.lowercase() }
                com.theveloper.pixelplay.data.model.SortOption.PlaylistNameZA -> estado.playlists.sortedByDescending { it.name.lowercase() }
                com.theveloper.pixelplay.data.model.SortOption.PlaylistDateCreated -> estado.playlists.sortedByDescending { it.createdAt }
                com.theveloper.pixelplay.data.model.SortOption.PlaylistDateCreatedAsc -> estado.playlists.sortedBy { it.createdAt }
                else -> estado.playlists
            }
            estado.copy(playlists = ordenadas, currentPlaylistSortOption = sortOption)
        }
    }

    fun deletePlaylistsInBatch(playlistIds: List<String>) {
        _uiState.update { estado -> estado.copy(playlists = estado.playlists.filter { it.id !in playlistIds }) }
    }

    fun mergePlaylistsIntoOne(playlistIds: List<String>, name: String) {
        val ids = _uiState.value.playlists.filter { it.id in playlistIds }.flatMap { it.songIds }.distinct()
        createPlaylist(name = name, songIds = ids)
    }

    fun exportPlaylistsAsM3u(playlistIds: List<String>) = aviso("Exportar M3U no está disponible todavía")
    fun importM3u(uri: android.net.Uri) = aviso("Importar M3U no está disponible todavía")
    fun shareSelectedPlaylistsAsZip(playlistIds: List<String>, activity: android.app.Activity?) =
        aviso("Compartir en ZIP no está disponible todavía")
    // ===== fin 5e-1 =====
}
