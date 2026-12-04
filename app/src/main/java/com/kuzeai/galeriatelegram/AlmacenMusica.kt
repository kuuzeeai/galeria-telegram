package com.kuzeai.galeriatelegram

import com.theveloper.pixelplay.PixelPlayApplication
import com.theveloper.pixelplay.data.model.Playlist
import com.theveloper.pixelplay.data.model.Song
import java.io.File
import org.json.JSONArray
import org.json.JSONObject

/** Guarda en el teléfono las playlists y los favoritos de la música. (PASO-6E1) */
object AlmacenMusica {
    private fun carpeta(): File = PixelPlayApplication.instance.filesDir
    private fun archivoListas() = File(carpeta(), "musica_playlists.json")
    private fun archivoFavoritos() = File(carpeta(), "musica_favoritos.json")

    // ---------- Playlists ----------

    @Synchronized
    fun leerPlaylists(): List<Playlist> {
        val f = archivoListas()
        if (!f.exists()) return emptyList()
        return try {
            val a = JSONArray(f.readText())
            List(a.length()) { i -> dePlaylist(a.getJSONObject(i)) }
        } catch (_: Exception) {
            // Si el archivo está dañado se conserva una copia antes de empezar de cero
            try { f.copyTo(File(carpeta(), "musica_playlists.json.bad"), overwrite = true) } catch (_: Exception) {}
            emptyList()
        }
    }

    @Synchronized
    fun guardarPlaylists(lista: List<Playlist>) {
        try {
            val a = JSONArray()
            lista.forEach { a.put(aJson(it)) }
            escribir(archivoListas(), a.toString())
        } catch (_: Exception) {
        }
    }

    private fun dePlaylist(o: JSONObject): Playlist {
        val ids = o.getJSONArray("songIds")
        fun texto(k: String): String? = if (o.has(k) && !o.isNull(k)) o.getString(k) else null
        fun decimal(k: String): Float? = if (o.has(k) && !o.isNull(k)) o.getDouble(k).toFloat() else null
        val ahora = System.currentTimeMillis()
        return Playlist(
            id = o.getString("id"),
            name = o.getString("name"),
            songIds = List(ids.length()) { ids.getString(it) },
            createdAt = o.optLong("createdAt", ahora),
            lastModified = o.optLong("lastModified", ahora),
            isAiGenerated = o.optBoolean("isAiGenerated", false),
            isQueueGenerated = o.optBoolean("isQueueGenerated", false),
            coverImageUri = texto("coverImageUri"),
            coverColorArgb = if (o.has("coverColorArgb") && !o.isNull("coverColorArgb")) o.getInt("coverColorArgb") else null,
            coverIconName = texto("coverIconName"),
            coverShapeType = texto("coverShapeType"),
            coverShapeDetail1 = decimal("coverShapeDetail1"),
            coverShapeDetail2 = decimal("coverShapeDetail2"),
            coverShapeDetail3 = decimal("coverShapeDetail3"),
            coverShapeDetail4 = decimal("coverShapeDetail4"),
            source = o.optString("source", "LOCAL")
        )
    }

    private fun aJson(p: Playlist): JSONObject {
        val o = JSONObject()
        o.put("id", p.id)
        o.put("name", p.name)
        o.put("songIds", JSONArray(p.songIds))
        o.put("createdAt", p.createdAt)
        o.put("lastModified", p.lastModified)
        o.put("isAiGenerated", p.isAiGenerated)
        o.put("isQueueGenerated", p.isQueueGenerated)
        p.coverImageUri?.let { o.put("coverImageUri", it) }
        p.coverColorArgb?.let { o.put("coverColorArgb", it) }
        p.coverIconName?.let { o.put("coverIconName", it) }
        p.coverShapeType?.let { o.put("coverShapeType", it) }
        p.coverShapeDetail1?.let { o.put("coverShapeDetail1", it.toDouble()) }
        p.coverShapeDetail2?.let { o.put("coverShapeDetail2", it.toDouble()) }
        p.coverShapeDetail3?.let { o.put("coverShapeDetail3", it.toDouble()) }
        p.coverShapeDetail4?.let { o.put("coverShapeDetail4", it.toDouble()) }
        o.put("source", p.source)
        return o
    }

    // ---------- Favoritos ----------

    @Synchronized
    fun leerFavoritos(): Set<String> {
        val f = archivoFavoritos()
        if (!f.exists()) return emptySet()
        return try {
            val a = JSONArray(f.readText())
            List(a.length()) { a.getString(it) }.toSet()
        } catch (_: Exception) {
            emptySet()
        }
    }

    @Synchronized
    fun guardarFavoritos(ids: Set<String>) {
        try {
            escribir(archivoFavoritos(), JSONArray(ids.toList()).toString())
        } catch (_: Exception) {
        }
    }

    /** Marca como favoritas las canciones guardadas como favoritas. */
    fun aplicarFavoritos(lista: List<Song>): List<Song> {
        val favoritas = leerFavoritos()
        if (favoritas.isEmpty()) return lista
        return lista.map { if (it.id in favoritas) it.copy(isFavorite = true) else it }
    }

    private fun escribir(destino: File, texto: String) {
        val tmp = File(destino.parentFile, destino.name + ".tmp")
        tmp.writeText(texto)
        tmp.renameTo(destino)
    }
}
