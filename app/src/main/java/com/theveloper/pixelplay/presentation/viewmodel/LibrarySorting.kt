package com.theveloper.pixelplay.presentation.viewmodel

import com.theveloper.pixelplay.data.model.Album
import com.theveloper.pixelplay.data.model.Artist
import com.theveloper.pixelplay.data.model.Song
import com.theveloper.pixelplay.data.model.SortOption

internal fun derivarAlbumes(canciones: List<Song>): List<Album> =
    canciones.groupBy { it.albumId }.map { (id, lista) ->
        val primera = lista.first()
        Album(
            id = id,
            title = primera.album,
            artist = primera.albumArtist ?: primera.artist,
            year = lista.maxOf { it.year },
            dateAdded = lista.maxOf { it.dateAdded },
            albumArtUriString = lista.firstNotNullOfOrNull { it.albumArtUriString },
            songCount = lista.size,
            albumArtist = primera.albumArtist
        )
    }

internal fun derivarArtistas(canciones: List<Song>): List<Artist> =
    canciones.groupBy { it.artistId }.map { (id, lista) ->
        Artist(id = id, name = lista.first().artist, songCount = lista.size)
    }

internal fun ordenarCanciones(lista: List<Song>, opcion: SortOption): List<Song> = when (opcion) {
    SortOption.SongTitleAZ, SortOption.LikedSongTitleAZ -> lista.sortedBy { it.title.lowercase() }
    SortOption.SongTitleZA, SortOption.LikedSongTitleZA -> lista.sortedByDescending { it.title.lowercase() }
    SortOption.SongArtist, SortOption.LikedSongArtist -> lista.sortedBy { it.artist.lowercase() }
    SortOption.SongArtistDesc, SortOption.LikedSongArtistDesc -> lista.sortedByDescending { it.artist.lowercase() }
    SortOption.SongAlbum, SortOption.LikedSongAlbum -> lista.sortedBy { it.album.lowercase() }
    SortOption.SongAlbumDesc, SortOption.LikedSongAlbumDesc -> lista.sortedByDescending { it.album.lowercase() }
    SortOption.SongDateAdded, SortOption.LikedSongDateLiked -> lista.sortedByDescending { it.dateAdded }
    SortOption.SongDateAddedAsc, SortOption.LikedSongDateLikedAsc -> lista.sortedBy { it.dateAdded }
    SortOption.SongDuration -> lista.sortedByDescending { it.duration }
    SortOption.SongDurationAsc -> lista.sortedBy { it.duration }
    else -> lista
}

internal fun ordenarAlbumes(lista: List<Album>, opcion: SortOption): List<Album> = when (opcion) {
    SortOption.AlbumTitleAZ -> lista.sortedBy { it.title.lowercase() }
    SortOption.AlbumTitleZA -> lista.sortedByDescending { it.title.lowercase() }
    SortOption.AlbumArtist -> lista.sortedBy { it.artist.lowercase() }
    SortOption.AlbumArtistDesc -> lista.sortedByDescending { it.artist.lowercase() }
    SortOption.AlbumReleaseYear -> lista.sortedByDescending { it.year }
    SortOption.AlbumReleaseYearAsc -> lista.sortedBy { it.year }
    SortOption.AlbumDateAdded -> lista.sortedByDescending { it.dateAdded }
    SortOption.AlbumSizeAsc -> lista.sortedBy { it.songCount }
    SortOption.AlbumSizeDesc -> lista.sortedByDescending { it.songCount }
    else -> lista
}

internal fun ordenarArtistas(lista: List<Artist>, opcion: SortOption): List<Artist> = when (opcion) {
    SortOption.ArtistNameAZ -> lista.sortedBy { it.name.lowercase() }
    SortOption.ArtistNameZA -> lista.sortedByDescending { it.name.lowercase() }
    SortOption.ArtistNumSongsDesc -> lista.sortedByDescending { it.songCount }
    SortOption.ArtistNumSongsAsc -> lista.sortedBy { it.songCount }
    else -> lista
}
