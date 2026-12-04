package com.theveloper.pixelplay.presentation.components

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntOffset
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.kuzeai.galeriatelegram.ControlMusica
import com.theveloper.pixelplay.data.model.Song
import com.theveloper.pixelplay.presentation.viewmodel.PlayerViewModel
import kotlin.math.roundToInt

private class DatosGuardarCola(
    val canciones: List<Song>,
    val nombre: String,
    val alConfirmar: (String, Set<String>) -> Unit
)

/** Cola de reproducción (QueueBottomSheet de PixelPlayer) conectada a ControlMusica. (PASO-6C2) */
@Composable
fun ColaReproductor(
    playerViewModel: PlayerViewModel,
    visible: Boolean,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    val ctx = LocalContext.current
    val estable by playerViewModel.stablePlayerState.collectAsStateWithLifecycle()
    val cola by playerViewModel.queueFlow.collectAsStateWithLifecycle()
    val desplazamiento = remember { Animatable(100000f) }
    val retrocesoProgreso = remember { Animatable(0f) }
    val retrocesoBorde = remember { mutableStateOf<Int?>(null) }
    var guardar by remember { mutableStateOf<DatosGuardarCola?>(null) }

    BoxWithConstraints(modifier.fillMaxSize()) {
        val altoPx = with(LocalDensity.current) { maxHeight.toPx() }
        LaunchedEffect(visible, altoPx) {
            if (desplazamiento.value > altoPx) desplazamiento.snapTo(altoPx)
            desplazamiento.animateTo(if (visible) 0f else altoPx, tween(300))
        }
        if (visible || desplazamiento.value < altoPx - 1f) {
            BackHandler(enabled = visible, onBack = onDismiss)
            QueueBottomSheet(
                modifier = Modifier
                    .fillMaxSize()
                    .offset { IntOffset(0, desplazamiento.value.roundToInt().coerceAtLeast(0)) },
                viewModel = playerViewModel,
                queue = cola,
                currentQueueSourceName = "Biblioteca",
                currentSongId = estable.currentSong?.id,
                currentMediaItemIndex = estable.currentMediaItemIndex,
                isVisible = visible,
                isPlaying = estable.isPlaying,
                repeatMode = estable.repeatMode,
                isShuffleOn = estable.isShuffleEnabled,
                onDismiss = onDismiss,
                onSongInfoClick = { playerViewModel.sendToast("La información de la canción llega más adelante") },
                onPlaySong = { _, indice -> ControlMusica.irA(ctx, indice) },
                onRemoveSong = { playerViewModel.removeSongFromQueue(it) },
                onReorder = { desde, hasta -> playerViewModel.reorderQueueItem(desde, hasta) },
                onToggleRepeat = { playerViewModel.cycleRepeatMode() },
                onToggleShuffle = { playerViewModel.toggleShuffle() },
                onClearQueue = { playerViewModel.clearQueueExceptCurrent() },
                onRequestSaveAsPlaylist = { canciones, nombre, alConfirmar ->
                    guardar = DatosGuardarCola(canciones, nombre, alConfirmar)
                },
                onQueueDragStart = {},
                onQueueDrag = {},
                onQueueRelease = { _, _ -> },
                predictiveBackProgress = retrocesoProgreso,
                predictiveBackSwipeEdge = retrocesoBorde,
                queueSheetOffset = desplazamiento
            )
        }
    }

    guardar?.let { datos ->
        SaveQueueAsPlaylistSheet(
            songs = datos.canciones,
            defaultName = datos.nombre,
            onDismiss = { guardar = null },
            onConfirm = { nombre, ids ->
                datos.alConfirmar(nombre, ids)
                guardar = null
            }
        )
    }
}
