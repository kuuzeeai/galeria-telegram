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
import com.theveloper.pixelplay.presentation.viewmodel.PlaybackAudioMetadata
import com.theveloper.pixelplay.data.media.CoverArtUpdate
import com.theveloper.pixelplay.data.model.Album
import com.theveloper.pixelplay.data.model.Artist
import com.theveloper.pixelplay.data.model.FolderSource
import com.theveloper.pixelplay.data.model.LibraryTabId
import com.theveloper.pixelplay.data.model.SortOption
import com.theveloper.pixelplay.data.model.toLibraryTabIdOrNull
import com.theveloper.pixelplay.data.preferences.LibraryNavigationMode
import com.theveloper.pixelplay.data.worker.SyncManager
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.toImmutableList
import kotlinx.coroutines.flow.distinctUntilChanged

/**
 * Versión propia con los mismos nombres y firmas que PixelPlayer. Lee las canciones de CancionesCanal.
 * Solo trae lo que usan las hojas inferiores; el resto se añade en los pasos siguientes.
 */
class PlayerViewModel : ViewModel() {

    val multiSelectionStateHolder = MultiSelectionStateHolder()

    // Se conecta con el reproductor real en el paso 6.
    // PASO-5G0: refleja lo que suena de verdad (ControlMusica)
    val stablePlayerState: StateFlow<StablePlayerState> = com.kuzeai.galeriatelegram.ControlMusica.estado.map { e ->
        StablePlayerState(
            currentSong = e.id?.let { id -> CancionesCanal.canciones.value.firstOrNull { it.id == id } },
            isPlaying = e.sonando,
            playWhenReady = e.sonando,
            totalDuration = e.duracion,
            currentMediaItemIndex = e.indice,
            isShuffleEnabled = e.aleatorio,
            repeatMode = e.repetir
        )
    }.stateIn(viewModelScope, SharingStarted.Eagerly, StablePlayerState())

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

    // ===== 5e-1: biblioteca (marcador: PASO-5E1) =====
    val syncManager = SyncManager()

    private fun ui(cambio: (PlayerUiState) -> PlayerUiState) {
        LibraryStore.playerUiState.value = cambio(LibraryStore.playerUiState.value)
    }

    private fun pendiente() = sendToast("La reproducción llega en el paso 6")

    val playerUiState: StateFlow<PlayerUiState> = LibraryStore.playerUiState.asStateFlow()

    // Pestañas (sin Carpetas: el canal de Telegram no tiene carpetas)
    private val pestanasPorDefecto = listOf(
        LibraryTabId.SONGS, LibraryTabId.ALBUMS, LibraryTabId.ARTISTS,
        LibraryTabId.PLAYLISTS, LibraryTabId.LIKED
    ).map { it.storageKey }
    private val _libraryTabs = MutableStateFlow(pestanasPorDefecto)
    val libraryTabsFlow: StateFlow<List<String>> = _libraryTabs.asStateFlow()
    private val _lastTabIndex = MutableStateFlow(0)
    val lastLibraryTabIndexFlow: StateFlow<Int> = _lastTabIndex.asStateFlow()
    private val _currentTabId = MutableStateFlow(LibraryTabId.SONGS)
    val currentLibraryTabId: StateFlow<LibraryTabId> = _currentTabId.asStateFlow()

    fun onLibraryTabSelected(tabIndex: Int) {
        _lastTabIndex.value = tabIndex
        _libraryTabs.value.getOrNull(tabIndex)?.toLibraryTabIdOrNull()?.let { _currentTabId.value = it }
    }

    fun saveLibraryTabsOrder(tabs: List<String>) {
        _libraryTabs.value = tabs
        onLibraryTabSelected(_lastTabIndex.value.coerceIn(0, (tabs.size - 1).coerceAtLeast(0)))
    }

    fun resetLibraryTabsOrder() = saveLibraryTabsOrder(pestanasPorDefecto)

    val libraryNavigationMode: StateFlow<String> =
        MutableStateFlow(LibraryNavigationMode.TAB_ROW).asStateFlow()
    val navBarCompactMode: StateFlow<Boolean> = MutableStateFlow(false).asStateFlow()

    // Hoja de orden
    private val _isSortingSheetVisible = MutableStateFlow(false)
    val isSortingSheetVisible: StateFlow<Boolean> = _isSortingSheetVisible.asStateFlow()
    fun showSortingSheet() { _isSortingSheetVisible.value = true }
    fun hideSortingSheet() { _isSortingSheetVisible.value = false }

    val availableSortOptions: StateFlow<List<SortOption>> = _currentTabId.map { tab ->
        when (tab) {
            LibraryTabId.SONGS -> SortOption.SONGS
            LibraryTabId.ALBUMS -> SortOption.ALBUMS
            LibraryTabId.ARTISTS -> SortOption.ARTISTS
            LibraryTabId.PLAYLISTS -> SortOption.PLAYLISTS
            LibraryTabId.FOLDERS -> SortOption.FOLDERS
            LibraryTabId.LIKED -> SortOption.LIKED
        }
    }.stateIn(viewModelScope, SharingStarted.Eagerly, SortOption.SONGS)

    fun sortSongs(sortOption: SortOption, persist: Boolean = true) =
        ui { it.copy(currentSongSortOption = sortOption) }
    fun sortAlbums(sortOption: SortOption, persist: Boolean = true) =
        ui { it.copy(currentAlbumSortOption = sortOption) }
    fun sortArtists(sortOption: SortOption, persist: Boolean = true) =
        ui { it.copy(currentArtistSortOption = sortOption) }
    fun sortFavoriteSongs(sortOption: SortOption, persist: Boolean = true) =
        ui { it.copy(currentFavoriteSortOption = sortOption) }
    fun sortFolders(sortOption: SortOption, persist: Boolean = true) =
        ui { it.copy(currentFolderSortOption = sortOption) }

    // Vistas
    fun setAlbumsListView(isList: Boolean) = ui { it.copy(isAlbumsListView = isList) }
    fun setFoldersPlaylistView(isPlaylistView: Boolean) = ui { it.copy(isFoldersPlaylistView = isPlaylistView) }
    fun setFoldersSource(source: FolderSource) = ui { it.copy(folderSource = source) }
    fun setHideLocalMedia(hide: Boolean) = ui { it.copy(hideLocalMedia = hide) }
    fun toggleStorageFilter() { /* sin filtro local/nube: todo viene del mismo canal */ }
    fun navigateToFolder(path: String) { /* sin carpetas */ }
    fun navigateBackFolder() { /* sin carpetas */ }

    // Datos derivados del canal
    val songCountFlow: StateFlow<Int> = CancionesCanal.canciones
        .map { it.size }
        .stateIn(viewModelScope, SharingStarted.Eagerly, 0)
    val albumsFlow: StateFlow<ImmutableList<Album>> = CancionesCanal.canciones
        .map { derivarAlbumes(it).toImmutableList() }
        .stateIn(viewModelScope, SharingStarted.Eagerly, derivarAlbumes(emptyList()).toImmutableList())
    val artistsFlow: StateFlow<ImmutableList<Artist>> = CancionesCanal.canciones
        .map { derivarArtistas(it).toImmutableList() }
        .stateIn(viewModelScope, SharingStarted.Eagerly, derivarArtistas(emptyList()).toImmutableList())

    // Información de canción
    private val _selectedSongForInfo = MutableStateFlow<Song?>(null)
    val selectedSongForInfo: StateFlow<Song?> = _selectedSongForInfo.asStateFlow()
    fun selectSongForInfo(song: Song) { _selectedSongForInfo.value = song }

    // Selección
    val playlistSelectionStateHolder = PlaylistSelectionStateHolder()

    suspend fun getSongsForAlbums(albums: List<Album>): List<Song> {
        val ids = albums.map { it.id }.toSet()
        return CancionesCanal.canciones.value.filter { it.albumId in ids }
    }

    suspend fun getSongsForCurrentLibrarySelection(): List<Song> =
        ordenarCanciones(CancionesCanal.canciones.value, LibraryStore.playerUiState.value.currentSongSortOption)

    suspend fun getSongsForCurrentFavoriteSelection(): List<Song> =
        ordenarCanciones(
            CancionesCanal.canciones.value.filter { it.isFavorite },
            LibraryStore.playerUiState.value.currentFavoriteSortOption
        )

    // Favoritos (en memoria)
    private fun marcarFavoritas(ids: Set<String>, valor: Boolean?) {
        CancionesCanal.actualizar { lista ->
            lista.map { s -> if (s.id in ids) s.copy(isFavorite = valor ?: !s.isFavorite) else s }
        }
        com.kuzeai.galeriatelegram.AlmacenMusica.guardarFavoritos(
            CancionesCanal.canciones.value.filter { it.isFavorite }.map { it.id }.toSet()
        )
    }
    fun toggleFavoriteSpecificSong(song: Song, removing: Boolean = false) =
        marcarFavoritas(setOf(song.id), if (removing) false else null)
    fun likeSelectedSongs(songs: List<Song>) = marcarFavoritas(songs.map { it.id }.toSet(), true)
    fun unlikeSelectedSongs(songs: List<Song>) = marcarFavoritas(songs.map { it.id }.toSet(), false)

    // Reproducción: se conecta en el paso 6
    fun showAndPlaySong(
        song: Song,
        contextSongs: List<Song>,
        queueName: String = "Current Context",
        isVoluntaryPlay: Boolean = true,
        cancelPendingQueueBuild: Boolean = true,
        playlistId: String? = null,
        indexInQueue: Int? = null
    ) = reproducirLista(contextSongs, song)
    fun showAndPlaySong(song: Song) = pendiente()
    fun addSelectedToQueue(songs: List<Song>) = pendiente()
    fun addSelectedAsNext(songs: List<Song>) = pendiente()
    fun addSelectedAlbumsToQueue(albums: List<Album>) = pendiente()
    fun addSelectedAlbumsAsNext(albums: List<Album>) = pendiente()
    fun addSongToQueue(song: Song) = pendiente()
    fun addSongNextToQueue(song: Song) = pendiente()

    // No disponibles en esta app
    fun deleteSelectedFromDevice(activity: android.app.Activity, songs: List<Song>, onComplete: () -> Unit) {
        sendToast("Borrar del dispositivo no está disponible")
        onComplete()
    }
    fun shareSelectedAsZip(songs: List<Song>) = sendToast("Compartir en ZIP no está disponible")
    fun editSongMetadata(
        song: Song,
        newTitle: String,
        newArtist: String,
        newAlbum: String,
        newAlbumArtist: String,
        newComposer: String,
        newGenre: String,
        newLyrics: String,
        newTrackNumber: Int,
        newDiscNumber: Int?,
        newReplayGainTrackGainDb: String? = null,
        newReplayGainAlbumGainDb: String? = null,
        coverArtUpdate: CoverArtUpdate?,
    ) = sendToast("Editar metadatos no está disponible")
    fun saveBatchMetadata(
        songs: List<Song>,
        title: String?,
        artist: String?,
        album: String?,
        albumArtist: String?,
        composer: String?,
        genre: String?,
        lyrics: String?,
        trackNumber: Int?,
        discNumber: Int?,
        replayGainTrackGainDb: String?,
        replayGainAlbumGainDb: String?,
        coverArtUpdate: CoverArtUpdate?
    ) = sendToast("Editar metadatos no está disponible")

    // IA: no existe en esta app
    val isGeneratingAiPlaylist: StateFlow<Boolean> = MutableStateFlow(false).asStateFlow()
    val aiError: StateFlow<String?> = MutableStateFlow<String?>(null).asStateFlow()
    fun generateAiPlaylist(
        prompt: String,
        minLength: Int,
        maxLength: Int,
        saveAsPlaylist: Boolean = false,
        playlistName: String? = null
    ) { /* sin IA */ }
    fun clearAiPlaylistError() { /* sin IA */ }
    fun deleteFromDevice(activity: android.app.Activity, song: Song, onResult: (Boolean) -> Unit = {}) {
        sendToast("Borrar del dispositivo no está disponible")
        onResult(false)
    }
    // ===== fin 5e-1 =====

    // ===== 5e-2: pestañas de la biblioteca (marcador: PASO-5E2) =====
    val themeStateHolder = ThemeStateHolder()

    private val _scrollToIndexEvent = kotlinx.coroutines.flow.MutableSharedFlow<Int>(extraBufferCapacity = 1)
    val scrollToIndexEvent: kotlinx.coroutines.flow.SharedFlow<Int> = _scrollToIndexEvent

    fun requestLocateCurrentSong() { /* se conecta con el reproductor en el paso 6 */ }

    private fun reproducirLista(lista: List<Song>, song: Song) {
        val indice = lista.indexOfFirst { it.id == song.id }
        if (indice >= 0) com.kuzeai.galeriatelegram.ControlMusica.reproducir(PixelPlayApplication.instance, lista, indice)
    }

    fun showAndPlaySongFromLibrary(
        song: Song,
        queueName: String = "Library",
        isVoluntaryPlay: Boolean = true
    ) = reproducirLista(
        ordenarCanciones(CancionesCanal.canciones.value, LibraryStore.playerUiState.value.currentSongSortOption),
        song
    )

    fun showAndPlaySongFromFavorites(
        song: Song,
        queueName: String = "Liked Songs",
        isVoluntaryPlay: Boolean = true
    ) = reproducirLista(
        ordenarCanciones(
            CancionesCanal.canciones.value.filter { it.isFavorite },
            LibraryStore.playerUiState.value.currentFavoriteSortOption
        ),
        song
    )
    // ===== fin 5e-2 =====

    // ===== 5f: reproducción básica y detalle (marcador: PASO-5F) =====
    private fun reproducirTodas(lista: List<Song>, mezclar: Boolean) {
        val l = if (mezclar) lista.shuffled() else lista
        if (l.isNotEmpty()) com.kuzeai.galeriatelegram.ControlMusica.reproducir(PixelPlayApplication.instance, l, 0)
    }

    fun collapsePlayerSheet(resetPredictiveState: Boolean = true) { /* sin hoja del reproductor todavía */ }

    fun playSongsShuffled(
        songsToPlay: List<Song>,
        queueName: String = "None",
        playlistId: String? = null,
        startAtZero: Boolean = false
    ) = reproducirTodas(songsToPlay, true)

    fun shuffleAllSongs(queueName: String = "All Songs (Shuffled)") =
        reproducirTodas(CancionesCanal.canciones.value, true)
    fun shuffleFavoriteSongs() =
        reproducirTodas(CancionesCanal.canciones.value.filter { it.isFavorite }, true)
    fun shuffleRandomAlbum() {
        val lista = CancionesCanal.canciones.value
        derivarAlbumes(lista).randomOrNull()?.let { a -> reproducirTodas(lista.filter { it.albumId == a.id }, false) }
    }
    fun shuffleRandomArtist() {
        val lista = CancionesCanal.canciones.value
        derivarArtistas(lista).randomOrNull()?.let { a -> reproducirTodas(lista.filter { it.artistId == a.id }, true) }
    }
    fun playSelectedSongs(songs: List<Song>) = reproducirTodas(songs, false)
    fun playSelectedAlbums(albums: List<Album>) {
        val ids = albums.map { it.id }.toSet()
        reproducirTodas(CancionesCanal.canciones.value.filter { it.albumId in ids }, false)
    }
    // ===== fin 5f =====

    // ===== 6a: motor de reproducción real (marcador: PASO-6A) =====
    val currentPlaybackPosition: StateFlow<Long> = com.kuzeai.galeriatelegram.ControlMusica.posicion

    fun playPause() = com.kuzeai.galeriatelegram.ControlMusica.alternar(PixelPlayApplication.instance)
    fun nextSong() = com.kuzeai.galeriatelegram.ControlMusica.siguiente(PixelPlayApplication.instance)
    fun previousSong() = com.kuzeai.galeriatelegram.ControlMusica.anterior(PixelPlayApplication.instance)
    fun seekTo(position: Long) = com.kuzeai.galeriatelegram.ControlMusica.buscar(PixelPlayApplication.instance, position)
    fun toggleShuffle(currentSongOverride: Song? = null) =
        com.kuzeai.galeriatelegram.ControlMusica.alternarAleatorio(PixelPlayApplication.instance)
    fun cycleRepeatMode() = com.kuzeai.galeriatelegram.ControlMusica.ciclarRepetir(PixelPlayApplication.instance)

    val queueFlow: StateFlow<ImmutableList<Song>> = kotlinx.coroutines.flow.combine(
        com.kuzeai.galeriatelegram.ControlMusica.estado.map { it.cola }.distinctUntilChanged(),
        CancionesCanal.canciones
    ) { ids, lista ->
        val porId = lista.associateBy { it.id }
        ids.mapNotNull { porId[it] }.toImmutableList()
    }.stateIn(viewModelScope, SharingStarted.Eagerly, emptyList<Song>().toImmutableList())

    private var ultimaQuitada: Pair<Song, Int>? = null

    fun removeSongFromQueue(songId: String) {
        val indice = com.kuzeai.galeriatelegram.ControlMusica.cola.value.indexOf(songId)
        if (indice < 0) return
        CancionesCanal.canciones.value.firstOrNull { it.id == songId }?.let { ultimaQuitada = it to indice }
        com.kuzeai.galeriatelegram.ControlMusica.quitarDeCola(PixelPlayApplication.instance, indice)
    }

    fun undoRemoveSongFromQueue() {
        val (cancion, indice) = ultimaQuitada ?: return
        ultimaQuitada = null
        com.kuzeai.galeriatelegram.ControlMusica.insertarEnCola(PixelPlayApplication.instance, cancion, indice)
    }

    fun reorderQueueItem(fromIndex: Int, toIndex: Int) =
        com.kuzeai.galeriatelegram.ControlMusica.moverEnCola(PixelPlayApplication.instance, fromIndex, toIndex)

    fun clearQueueExceptCurrent() =
        com.kuzeai.galeriatelegram.ControlMusica.limpiarColaMenosActual(PixelPlayApplication.instance)

    val isCurrentSongFavorite: StateFlow<Boolean> = kotlinx.coroutines.flow.combine(
        stablePlayerState,
        CancionesCanal.canciones
    ) { estado, lista ->
        val id = estado.currentSong?.id
        id != null && lista.firstOrNull { it.id == id }?.isFavorite == true
    }.stateIn(viewModelScope, SharingStarted.Eagerly, false)

    fun toggleFavorite() {
        com.kuzeai.galeriatelegram.ControlMusica.estado.value.id?.let { marcarFavoritas(setOf(it), null) }
    }

    fun observeSong(songId: String?): Flow<Song?> =
        CancionesCanal.canciones.map { lista -> lista.firstOrNull { it.id == songId } }
    // ===== fin 6a =====

    // ===== 6b: pantalla completa del reproductor (marcador: PASO-6B) =====
    data class FullPlayerSlice(
        val currentSongArtists: List<Artist> = emptyList(),
        val lyricsSyncOffset: Int = 0,
        val albumArtQuality: com.theveloper.pixelplay.data.preferences.AlbumArtQuality =
            com.theveloper.pixelplay.data.preferences.AlbumArtQuality.MEDIUM,
        val audioMetadata: PlaybackAudioMetadata = PlaybackAudioMetadata(),
        val showPlayerFileInfo: Boolean = true,
        val immersiveLyricsEnabled: Boolean = false,
        val immersiveLyricsTimeout: Long = 4000L,
        val isImmersiveTemporarilyDisabled: Boolean = false,
        val isRemotePlaybackActive: Boolean = false,
        val selectedRouteName: String? = null,
        val isBluetoothEnabled: Boolean = false,
        val bluetoothName: String? = null
    )

    val fullPlayerSlice: StateFlow<FullPlayerSlice> = stablePlayerState.map { st ->
        val s = st.currentSong
        FullPlayerSlice(
            currentSongArtists = if (s == null) emptyList() else listOf(Artist(id = s.artistId, name = s.artist, songCount = 0)),
            audioMetadata = PlaybackAudioMetadata(
                mediaId = s?.id, mimeType = s?.mimeType, bitrate = s?.bitrate, sampleRate = s?.sampleRate
            )
        )
    }.stateIn(viewModelScope, SharingStarted.Eagerly, FullPlayerSlice())

    // Navegación desde el reproductor (álbum / artista)
    private val _albumNavigationRequests = kotlinx.coroutines.flow.MutableSharedFlow<Long>(extraBufferCapacity = 1)
    val albumNavigationRequests: kotlinx.coroutines.flow.SharedFlow<Long> = _albumNavigationRequests
    private val _artistNavigationRequests = kotlinx.coroutines.flow.MutableSharedFlow<Long>(extraBufferCapacity = 1)
    val artistNavigationRequests: kotlinx.coroutines.flow.SharedFlow<Long> = _artistNavigationRequests
    fun triggerAlbumNavigationFromPlayer(albumId: Long) { _albumNavigationRequests.tryEmit(albumId) }
    fun triggerArtistNavigationFromPlayer(artistId: Long) { _artistNavigationRequests.tryEmit(artistId) }

    // Letras: provisional hasta el 6d
    private val _lyricsSearchUiState =
        MutableStateFlow<com.theveloper.pixelplay.presentation.viewmodel.LyricsSearchUiState>(
            com.theveloper.pixelplay.presentation.viewmodel.LyricsSearchUiState.Idle
        )
    val lyricsSearchUiState: StateFlow<com.theveloper.pixelplay.presentation.viewmodel.LyricsSearchUiState> =
        _lyricsSearchUiState.asStateFlow()
    fun fetchLyricsForCurrentSong(forcePickResults: Boolean = false) { }
    fun acceptLyricsSearchResultForCurrentSong(result: com.theveloper.pixelplay.data.repository.LyricsSearchResult) { }
    fun importLyricsFromFile(songId: Long, validatedImport: com.theveloper.pixelplay.utils.ValidatedLyricsImport) { }
    fun resetLyricsForCurrentSong() { }
    fun resetLyricsSearchState() {
        _lyricsSearchUiState.value = com.theveloper.pixelplay.presentation.viewmodel.LyricsSearchUiState.Idle
    }
    fun saveLyricsToFile(song: Song, lyrics: com.theveloper.pixelplay.data.model.Lyrics, preferSynced: Boolean) { }
    fun searchLyricsManually(title: String, artist: String? = null) { }
    fun translateLyricsViaAi() { }
    fun setImmersiveTemporarilyDisabled(disabled: Boolean) { }
    fun setLyricsSyncOffset(songId: String, offsetMs: Int) { }
    // ===== fin 6b =====
}
