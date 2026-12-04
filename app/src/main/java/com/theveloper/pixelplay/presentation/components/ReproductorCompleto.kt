package com.theveloper.pixelplay.presentation.components

import androidx.activity.compose.BackHandler
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.theveloper.pixelplay.data.preferences.CarouselStyle
import com.theveloper.pixelplay.data.preferences.FullPlayerLoadingTweaks
import com.theveloper.pixelplay.presentation.components.player.FullPlayerContent
import com.theveloper.pixelplay.presentation.viewmodel.PlayerSheetState
import com.theveloper.pixelplay.presentation.viewmodel.PlayerViewModel

/** Pantalla completa del reproductor (FullPlayerContent de PixelPlayer) con los colores de la portada. */
@Composable
fun ReproductorCompleto(
    playerViewModel: PlayerViewModel,
    onCollapse: () -> Unit,
    modifier: Modifier = Modifier
) {
    val estable by playerViewModel.stablePlayerState.collectAsStateWithLifecycle()
    val cola by playerViewModel.queueFlow.collectAsStateWithLifecycle()
    val posicion by playerViewModel.currentPlaybackPosition.collectAsStateWithLifecycle()
    val favorita by playerViewModel.isCurrentSongFavorite.collectAsStateWithLifecycle()
    val pareja by playerViewModel.themeStateHolder.activePlayerColorSchemePair.collectAsStateWithLifecycle()
    val oscuro = isSystemInDarkTheme()
    val esquema = pareja?.let { if (oscuro) it.dark else it.light } ?: MaterialTheme.colorScheme
    val fondoReproductor by animateColorAsState(esquema.primaryContainer, tween(400), label = "fondoReproductor")

    var mostrarCola by remember { mutableStateOf(false) }

    BackHandler(enabled = !mostrarCola, onBack = onCollapse)

    MaterialTheme(colorScheme = esquema, shapes = MaterialTheme.shapes, typography = MaterialTheme.typography) {
        CompositionLocalProvider(LocalMaterialTheme provides esquema) {
            Box(modifier.fillMaxSize().background(fondoReproductor)) {
                FullPlayerContent(
                    currentSong = estable.currentSong,
                    currentPlaybackQueue = cola,
                    currentQueueSourceName = "Biblioteca",
                    currentMediaItemIndex = estable.currentMediaItemIndex,
                    isShuffleEnabled = estable.isShuffleEnabled,
                    shuffleTransitionInProgress = false,
                    repeatMode = estable.repeatMode,
                    expansionFractionProvider = { 1f },
                    currentSheetState = PlayerSheetState.EXPANDED,
                    carouselStyle = CarouselStyle.NO_PEEK,
                    loadingTweaks = FullPlayerLoadingTweaks(),
                    playerViewModel = playerViewModel,
                    currentPositionProvider = { posicion },
                    isPlayingProvider = { estable.isPlaying },
                    playWhenReadyProvider = { estable.playWhenReady },
                    isFavoriteProvider = { favorita },
                    repeatModeProvider = { estable.repeatMode },
                    isShuffleEnabledProvider = { estable.isShuffleEnabled },
                    totalDurationProvider = { estable.totalDuration },
                    onPlayPause = { playerViewModel.playPause() },
                    onSeek = { playerViewModel.seekTo(it) },
                    onNext = { playerViewModel.nextSong() },
                    onPrevious = { playerViewModel.previousSong() },
                    onCollapse = onCollapse,
                    onShowQueueClicked = { mostrarCola = true },
                    onQueueDragStart = {},
                    onQueueDrag = {},
                    onQueueRelease = { _, _ -> },
                    onShowCastClicked = {},
                    onShuffleToggle = { playerViewModel.toggleShuffle() },
                    onRepeatToggle = { playerViewModel.cycleRepeatMode() },
                    onFavoriteToggle = { playerViewModel.toggleFavorite() }
                )
                ColaReproductor(
                    playerViewModel = playerViewModel,
                    visible = mostrarCola,
                    onDismiss = { mostrarCola = false }
                )
            }
        }
    }
}
