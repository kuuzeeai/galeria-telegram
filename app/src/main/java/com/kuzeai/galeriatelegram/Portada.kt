package com.kuzeai.galeriatelegram

import android.graphics.Bitmap
import android.media.MediaMetadataRetriever
import java.io.File
import java.io.FileOutputStream

class PortadaVideo(val archivo: File, val ancho: Int, val alto: Int)

object Portada {
    private val EXT = setOf("mp4", "mov", "mkv", "3gp", "webm", "avi", "m4v")

    fun esVideo(nombre: String): Boolean =
        nombre.substringAfterLast('.', "").lowercase() in EXT

    fun crear(ruta: String): PortadaVideo? {
        val r = MediaMetadataRetriever()
        try {
            r.setDataSource(ruta)
            val cuadro = r.getFrameAtTime(
                1_000_000L, MediaMetadataRetriever.OPTION_CLOSEST_SYNC
            ) ?: r.getFrameAtTime(0L) ?: return null
            val mayor = maxOf(cuadro.width, cuadro.height)
            val bmp = if (mayor > 320) {
                val e = 320f / mayor
                Bitmap.createScaledBitmap(
                    cuadro,
                    (cuadro.width * e).toInt().coerceAtLeast(1),
                    (cuadro.height * e).toInt().coerceAtLeast(1),
                    true
                )
            } else cuadro
            val f = File.createTempFile("portada", ".jpg")
            FileOutputStream(f).use { bmp.compress(Bitmap.CompressFormat.JPEG, 80, it) }
            return PortadaVideo(f, bmp.width, bmp.height)
        } catch (e: Exception) {
            return null
        } finally {
            try { r.release() } catch (_: Exception) {}
        }
    }
}
