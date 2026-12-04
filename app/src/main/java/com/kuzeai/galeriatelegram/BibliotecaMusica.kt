@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)

package com.kuzeai.galeriatelegram

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.theveloper.pixelplay.presentation.navigation.Screen
import com.theveloper.pixelplay.presentation.screens.AlbumDetailScreen
import com.theveloper.pixelplay.presentation.screens.ArtistDetailScreen
import com.theveloper.pixelplay.presentation.screens.LibraryScreen
import com.theveloper.pixelplay.presentation.screens.PlaylistDetailScreen
import com.theveloper.pixelplay.presentation.viewmodel.PlayerViewModel
import com.theveloper.pixelplay.presentation.viewmodel.PlaylistViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Biblioteca de PixelPlayer con navegación a Álbum y Artista. El engranaje abre "Subir música". */
@Composable
fun BibliotecaMusica(activa: Boolean) {
    val ctx = LocalContext.current
    val navController = rememberNavController()
    val playerViewModel: PlayerViewModel = viewModel()
    val playlistViewModel: PlaylistViewModel = viewModel()

    LaunchedEffect(activa) {
        if (activa) {
            withContext(Dispatchers.IO) { CancionesCanal.cargar(ctx) }
            DatosMusica.iniciar(ctx)
        }
    }

    LaunchedEffect(Unit) {
        playerViewModel.albumNavigationRequests.collect { id ->
            EstadoReproductor.abierto.value = false
            navController.navigate(Screen.AlbumDetail.createRoute(id))
        }
    }
    LaunchedEffect(Unit) {
        playerViewModel.artistNavigationRequests.collect { id ->
            EstadoReproductor.abierto.value = false
            navController.navigate(Screen.ArtistDetail.createRoute(id))
        }
    }

    NavHost(navController = navController, startDestination = Screen.Library.route) {
        composable(Screen.Library.route) {
            LibraryScreen(
                navController = navController,
                playerViewModel = playerViewModel,
                playlistViewModel = playlistViewModel
            )
        }
        composable(
            route = Screen.AlbumDetail.route,
            arguments = listOf(navArgument("albumId") { type = NavType.StringType })
        ) { entrada ->
            AlbumDetailScreen(
                albumId = entrada.arguments?.getString("albumId") ?: "",
                navController = navController,
                playerViewModel = playerViewModel,
                playlistViewModel = playlistViewModel
            )
        }
        composable(
            route = Screen.ArtistDetail.route,
            arguments = listOf(navArgument("artistId") { type = NavType.StringType })
        ) { entrada ->
            ArtistDetailScreen(
                artistId = entrada.arguments?.getString("artistId") ?: "",
                navController = navController,
                playerViewModel = playerViewModel,
                playlistViewModel = playlistViewModel
            )
        }
        composable(
            route = Screen.PlaylistDetail.route,
            arguments = listOf(navArgument("playlistId") { type = NavType.StringType })
        ) { entrada ->
            PlaylistDetailScreen(
                playlistId = entrada.arguments?.getString("playlistId") ?: "",
                navController = navController,
                playerViewModel = playerViewModel,
                playlistViewModel = playlistViewModel
            )
        }
        for (ruta in listOf(
            Screen.GenreDetail.route,
            Screen.SettingsCategory.route
        )) {
            composable(ruta) { Proximamente(onBack = { navController.popBackStack() }) }
        }
        composable(Screen.Settings.route) {
            Column(
                Modifier.fillMaxSize()
                    .windowInsetsPadding(WindowInsets.statusBars)
                    .padding(horizontal = 20.dp)
                    .verticalScroll(rememberScrollState())
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = { navController.popBackStack() }) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Volver")
                    }
                    Text("Subir música", style = MaterialTheme.typography.titleLarge)
                }
                Spacer(Modifier.height(16.dp))
                PanelSubidaMusica(activa)
                Spacer(Modifier.height(120.dp))
            }
        }
    }
}

@Composable
private fun Proximamente(onBack: () -> Unit) {
    Column(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.statusBars).padding(horizontal = 20.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Volver")
            }
            Text("Próximamente", style = MaterialTheme.typography.titleLarge)
        }
        Spacer(Modifier.height(16.dp))
        Text("Esta pantalla llega en un paso posterior.", style = MaterialTheme.typography.bodyLarge)
    }
}
