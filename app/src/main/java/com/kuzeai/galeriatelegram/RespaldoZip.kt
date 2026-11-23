package com.kuzeai.galeriatelegram

import android.content.Context
import android.net.Uri
import android.provider.DocumentsContract
import dev.g000sha256.tdl.TdlClient
import java.io.BufferedOutputStream
import java.io.File
import java.io.IOException
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.zip.Deflater
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.update

// Android no maneja bien zips de más de 4 GB: se parte en varios archivos
private const val LIMITE_PARTE = 3_500_000_000L
private const val MAX_ENTRADAS = 60_000

private fun nombreUnico(e: Elemento, usados: MutableSet<String>): String {
    val limpio = e.nombre.replace('/', '_').replace('\\', '_').ifBlank { "archivo" }
    val dir = if (e.esVideo) "Videos" else "Fotos"
    val base = limpio.substringBeforeLast('.', limpio)
    val ext = limpio.substringAfterLast('.', "")
    var nombre = "$dir/$limpio"
    var n = 1
    while (!usados.add(nombre)) {
        n++
        nombre = "$dir/$base ($n)" + if (ext.isNotEmpty()) ".$ext" else ""
    }
    return nombre
}

internal suspend fun bajarAZip(ctx: Context, c: TdlClient, items: List<Elemento>, carpeta: Uri) {
    val cr = ctx.contentResolver
    val raiz = DocumentsContract.buildDocumentUriUsingTree(
        carpeta, DocumentsContract.getTreeDocumentId(carpeta)
    )
    val sello = SimpleDateFormat("yyyyMMdd_HHmm", Locale.US).format(Date())
    val usados = HashSet<String>()
    var zip: ZipOutputStream? = null
    var parte = 0
    var bytesParte = 0L
    var entradas = 0
    var ok = 0
    var errores = 0
    var seguidos = 0
    try {
        for (e in items) {
            currentCoroutineContext().ensureActive()
            Respaldo.estado.update { it.copy(actual = e.nombre) }
            val ruta = Miniaturas.rutaArchivo(c, e.fileId)
            if (ruta == null) {
                errores++
                seguidos++
            } else {
                val tam = File(ruta).length()
                if (zip == null || bytesParte + tam > LIMITE_PARTE || entradas >= MAX_ENTRADAS) {
                    zip?.close()
                    parte++
                    val doc = DocumentsContract.createDocument(
                        cr, raiz, "application/zip", "TeleGaleria_${sello}_parte$parte.zip"
                    ) ?: throw IOException("No se pudo crear el .zip en esa carpeta")
                    val out = cr.openOutputStream(doc)
                        ?: throw IOException("No se pudo escribir en esa carpeta")
                    val nuevo = ZipOutputStream(BufferedOutputStream(out, 256 * 1024))
                    nuevo.setLevel(Deflater.NO_COMPRESSION)
                    zip = nuevo
                    bytesParte = 0L
                    entradas = 0
                    usados.clear()
                }
                val z = checkNotNull(zip)
                val entrada = ZipEntry(nombreUnico(e, usados))
                entrada.time = e.fecha * 1000L
                z.putNextEntry(entrada)
                File(ruta).inputStream().use { it.copyTo(z, 256 * 1024) }
                z.closeEntry()
                bytesParte += tam
                entradas++
                // Si luego extraes el .zip en el teléfono, esos archivos no se vuelven a subir
                Subidor.registrarHuella(ctx, ruta)
                ok++
                seguidos = 0
            }
            Limpieza.borrarSeguro(c, e.fileId)
            Respaldo.estado.update { it.copy(hechos = ok, errores = errores) }
            if (seguidos >= 5) {
                Respaldo.aviso("Se detuvo: demasiados errores seguidos (¿sin red?)")
                return
            }
        }
    } finally {
        try { zip?.close() } catch (_: Exception) {}
    }
    Respaldo.aviso("Terminado: $ok guardados en $parte archivo(s) .zip, $errores con error")
}
