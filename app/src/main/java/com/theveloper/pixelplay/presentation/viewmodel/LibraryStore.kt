package com.theveloper.pixelplay.presentation.viewmodel

import kotlinx.coroutines.flow.MutableStateFlow

/** Estado compartido entre PlayerViewModel y LibraryViewModel (orden elegido, vista de álbumes, etc.). */
object LibraryStore {
    val playerUiState = MutableStateFlow(
        PlayerUiState(
            isLoadingInitialSongs = false,
            isLoadingLibrary = false,
            isLoadingLibraryCategories = false
        )
    )
}
