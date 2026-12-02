package com.kuzeai.galeriatelegram

import android.media.MediaDataSource
import dev.g000sha256.tdl.TdlClient
import dev.g000sha256.tdl.TdlResult
import java.io.RandomAccessFile
import kotlinx.coroutines.runBlocking

/** Deja leer un archivo de Telegram por tramos (sin bajarlo entero) para sacar sus etiquetas. */
class FuenteTelegram(
    private val c: TdlClient,
    private val fileId: Int,
    private val total: Long
) : MediaDataSource() {

    @Volatile var falloRed = false

    private class Bloque(val ini: Long, val datos: ByteArray)

    private val cache = object : LinkedHashMap<Long, Bloque>(8, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<Long, Bloque>?) = size > 6
    }

    @Synchronized
    override fun readAt(position: Long, buffer: ByteArray, offset: Int, size: Int): Int {
        if (position < 0 || position >= total) return -1
        if (size == 0) return 0
        var copiados = 0
        var pos = position
        while (copiados < size && pos < total) {
            val b = bloque(pos) ?: break
            val desde = (pos - b.ini).toInt()
            val n = minOf(size - copiados, b.datos.size - desde)
            System.arraycopy(b.datos, desde, buffer, offset + copiados, n)
            copiados += n
            pos += n
        }
        return if (copiados == 0) -1 else copiados
    }

    override fun getSize(): Long = total

    override fun close() {}

    private fun bloque(pos: Long): Bloque? {
        for (b in cache.values) if (pos >= b.ini && pos < b.ini + b.datos.size) return b
        val nuevo = traer(pos) ?: return null
        cache[nuevo.ini] = nuevo
        return nuevo
    }

    private fun traer(desde: Long): Bloque? = runBlocking<Bloque?> {
        val n = minOf(BLOQUE, total - desde)
        val r = c.downloadFile(
            fileId = fileId, priority = 32, offset = desde, limit = n, synchronous = true
        )
        if (r !is TdlResult.Success) { falloRed = true; return@runBlocking null }
        val f = r.result
        val l = f.local
        if (l.path.isEmpty()) { falloRed = true; return@runBlocking null }
        val ini = if (l.isDownloadingCompleted) 0L else l.downloadOffset
        val fin = if (l.isDownloadingCompleted) maxOf(f.size, f.expectedSize)
        else l.downloadOffset + l.downloadedPrefixSize
        if (desde < ini || desde >= fin) { falloRed = true; return@runBlocking null }
        val largo = minOf(n, fin - desde).toInt()
        val datos = RandomAccessFile(l.path, "r").use { raf ->
            raf.seek(desde)
            ByteArray(largo).also { raf.readFully(it) }
        }
        Bloque(desde, datos)
    }

    private companion object {
        const val BLOQUE = 256L * 1024
    }
}
