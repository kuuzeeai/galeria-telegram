package com.kuzeai.galeriatelegram

import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import android.webkit.MimeTypeMap
import dev.g000sha256.tdl.TdlClient
import java.io.File
import java.io.IOException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.withContext

private fun relativa(e: Elemento) = (if (e.esVideo) "Movies" else "Pictures") + "/TeleGalería/"

private fun coleccion(e: Elemento): Uri =
    if (e.esVideo) MediaStore.Video.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
    else MediaStore.Images.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)

private fun mime(e: Elemento): String {
    val m = MimeTypeMap.getSingleton()
        .getMimeTypeFromExtension(e.nombre.substringAfterLast('.', "").lowercase())
    return if (e.esVideo) {
        if (m != null && m.startsWith("video/")) m else "video/mp4"
    } else {
        if (m != null && m.startsWith("image/")) m else "image/jpeg"
    }
}

/** Mismo nombre y mismo tamaño en TeleGalería: ya está descargado, se salta. */
private fun yaEsta(ctx: Context, e: Elemento): Boolean = try {
    ctx.contentResolver.query(
        coleccion(e),
        arrayOf(MediaStore.MediaColumns._ID),
        "${MediaStore.MediaColumns.DISPLAY_NAME}=? AND ${MediaStore.MediaColumns.RELATIVE_PATH}=? AND ${MediaStore.MediaColumns.SIZE}=?",
        arrayOf(e.nombre, relativa(e), e.bytes.toString()),
        null
    )?.use { it.moveToFirst() } ?: false
} catch (x: Exception) {
    false
}

private suspend fun guardar(ctx: Context, e: Elemento, ruta: String): Boolean =
    withContext(Dispatchers.IO) {
        var creado: Uri? = null
        try {
            val valores = ContentValues().apply {
                put(MediaStore.MediaColumns.DISPLAY_NAME, e.nombre)
                put(MediaStore.MediaColumns.MIME_TYPE, mime(e))
                put(MediaStore.MediaColumns.RELATIVE_PATH, relativa(e))
                put(MediaStore.MediaColumns.IS_PENDING, 1)
            }
            val uri = ctx.contentResolver.insert(coleccion(e), valores) ?: return@withContext false
            creado = uri
            val salida = ctx.contentResolver.openOutputStream(uri) ?: throw IOException("sin salida")
            salida.use { out -> File(ruta).inputStream().use { it.copyTo(out, 256 * 1024) } }
            // Se registra como ya subido (no se vuelve a subir) y protegido de «Liberar espacio»
            val id = ContentUris.parseId(uri)
            Subidor.registrarDescargado(ctx, id, ruta)
            Respaldo.proteger(ctx, id)
            valores.clear()
            valores.put(MediaStore.MediaColumns.IS_PENDING, 0)
            ctx.contentResolver.update(uri, valores, null, null)
            true
        } catch (x: Exception) {
            creado?.let { try { ctx.contentResolver.delete(it, null, null) } catch (_: Exception) {} }
            false
        }
    }

internal suspend fun bajarAGaleria(ctx: Context, c: TdlClient, items: List<Elemento>) {
    if (Build.VERSION.SDK_INT < 29) {
        Respaldo.aviso("Necesita Android 10 o superior. Usa la opción .zip")
        return
    }
    var ok = 0
    var omitidos = 0
    var errores = 0
    var seguidos = 0
    for (e in items) {
        currentCoroutineContext().ensureActive()
        Respaldo.estado.update { it.copy(actual = e.nombre) }
        if (yaEsta(ctx, e)) {
            omitidos++
        } else {
            val ruta = Miniaturas.rutaArchivo(c, e.fileId)
            if (ruta != null && guardar(ctx, e, ruta)) {
                ok++
                seguidos = 0
            } else {
                errores++
                seguidos++
            }
            Limpieza.borrarSeguro(c, e.fileId)
        }
        Respaldo.estado.update { it.copy(hechos = ok + omitidos, errores = errores) }
        if (seguidos >= 5) {
            Respaldo.aviso("Se detuvo: demasiados errores seguidos (¿sin espacio o sin red?)")
            return
        }
    }
    Respaldo.aviso("Terminado: $ok descargados, $omitidos ya estaban, $errores con error")
}
