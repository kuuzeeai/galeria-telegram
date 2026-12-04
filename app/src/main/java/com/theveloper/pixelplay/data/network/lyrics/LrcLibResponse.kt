package com.theveloper.pixelplay.data.network.lyrics

/** Respuesta de LRCLIB (versión propia, sin gson). */
data class LrcLibResponse(
    val id: Int,
    val name: String,
    val artistName: String,
    val albumName: String,
    val duration: Double,
    val plainLyrics: String?,
    val syncedLyrics: String?
)
