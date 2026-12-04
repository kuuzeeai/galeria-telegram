package com.theveloper.pixelplay.presentation.viewmodel

import androidx.core.graphics.drawable.toBitmap
import coil.imageLoader
import coil.request.ImageRequest
import coil.request.SuccessResult
import com.kuzeai.galeriatelegram.CancionesCanal
import com.kuzeai.galeriatelegram.ControlMusica
import com.theveloper.pixelplay.PixelPlayApplication
import com.theveloper.pixelplay.data.preferences.AlbumArtPaletteStyle
import com.theveloper.pixelplay.ui.theme.extractSeedColor
import com.theveloper.pixelplay.ui.theme.generateColorSchemeFromSeed
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/** Versión propia: colores a partir de la portada (paleta de la carátula). THEME-6B */
@OptIn(ExperimentalCoroutinesApi::class)
class ThemeStateHolder {
    private val alcance = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val cache = HashMap<String, MutableStateFlow<ColorSchemePair?>>()

    private fun flujo(uri: String): MutableStateFlow<ColorSchemePair?> = synchronized(cache) {
        cache.getOrPut(uri) {
            MutableStateFlow<ColorSchemePair?>(null).also { f -> alcance.launch { f.value = generar(uri) } }
        }
    }

    private suspend fun generar(uri: String): ColorSchemePair? = runCatching {
        val ctx = PixelPlayApplication.instance
        val peticion = ImageRequest.Builder(ctx).data(uri).allowHardware(false).size(256).build()
        val resultado = ctx.imageLoader.execute(peticion)
        val dibujo = (resultado as? SuccessResult)?.drawable ?: return@runCatching null
        val semilla = extractSeedColor(dibujo.toBitmap())
        generateColorSchemeFromSeed(semilla, AlbumArtPaletteStyle.default)
    }.getOrNull()

    fun getAlbumColorSchemeFlow(uriString: String, eager: Boolean = true): StateFlow<ColorSchemePair?> =
        flujo(uriString)

    fun ensureAlbumColorScheme(uriString: String) { flujo(uriString) }

    suspend fun getOrGenerateColorScheme(uriString: String): ColorSchemePair? =
        flujo(uriString).value ?: generar(uriString)

    /** Portada de lo que suena ahora. */
    val currentAlbumArtUri: StateFlow<String?> = combine(ControlMusica.estado, CancionesCanal.canciones) { e, lista ->
        e.id?.let { id -> lista.firstOrNull { it.id == id }?.albumArtUriString }
    }.stateIn(alcance, SharingStarted.WhileSubscribed(5000), null)

    /** Colores del reproductor según la portada actual. */
    val activePlayerColorSchemePair: StateFlow<ColorSchemePair?> = currentAlbumArtUri
        .flatMapLatest { uri -> if (uri == null) flowOf(null) else flujo(uri) }
        .stateIn(alcance, SharingStarted.WhileSubscribed(5000), null)
}
