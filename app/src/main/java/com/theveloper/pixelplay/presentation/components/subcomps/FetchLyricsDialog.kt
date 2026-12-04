package com.theveloper.pixelplay.presentation.components.subcomps

import androidx.compose.runtime.Composable
import com.theveloper.pixelplay.data.model.Song
import com.theveloper.pixelplay.data.repository.LyricsSearchResult
import com.theveloper.pixelplay.presentation.viewmodel.LyricsSearchUiState

/** PROVISIONAL (6b): se reemplaza por el diálogo real en el 6d. STUB-6B */
@Suppress("UNUSED_PARAMETER")
@Composable
fun FetchLyricsDialog(
    uiState: LyricsSearchUiState,
    currentSong: Song?,
    onConfirm: (Boolean) -> Unit,
    onPickResult: (LyricsSearchResult) -> Unit,
    onManualSearch: (String, String?) -> Unit,
    onDismiss: () -> Unit,
    onImport: () -> Unit
) {
    // Sin diálogo hasta el 6d
}
