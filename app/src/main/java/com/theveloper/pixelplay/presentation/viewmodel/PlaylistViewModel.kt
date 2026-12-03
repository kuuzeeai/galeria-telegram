package com.theveloper.pixelplay.presentation.viewmodel

import androidx.lifecycle.ViewModel
import com.theveloper.pixelplay.data.model.Playlist
import java.util.UUID
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

data class PlaylistUiState(
    val playlists: List<Playlist> = emptyList(),
    val isLoading: Boolean = false
)

/** Versión propia: las playlists viven en memoria. El guardado en disco llega en un paso posterior. */
class PlaylistViewModel : ViewModel() {

    private val _uiState = MutableStateFlow(PlaylistUiState())
    val uiState: StateFlow<PlaylistUiState> = _uiState.asStateFlow()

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
}
