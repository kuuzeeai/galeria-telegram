package com.theveloper.pixelplay.presentation.viewmodel

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** Versión propia: sin colores por álbum todavía (siempre null = tema normal). */
class ThemeStateHolder {
    private val sinColores = MutableStateFlow<ColorSchemePair?>(null)

    fun getAlbumColorSchemeFlow(uriString: String, eager: Boolean = true): StateFlow<ColorSchemePair?> =
        sinColores.asStateFlow()

    fun ensureAlbumColorScheme(uriString: String) { /* sin colores por álbum todavía */ }
}
