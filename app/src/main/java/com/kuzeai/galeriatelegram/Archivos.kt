@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)

package com.kuzeai.galeriatelegram

import android.app.Activity
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import android.content.ClipData
import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.webkit.MimeTypeMap
import org.json.JSONArray
import org.json.JSONObject
import androidx.core.content.FileProvider
import java.io.File
import android.content.pm.ActivityInfo
import android.content.res.Configuration
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.AudioManager
import android.media.MediaPlayer
import android.provider.Settings
import android.view.Window
import android.util.LruCache
import android.widget.Toast
import android.widget.VideoView
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.material3.carousel.HorizontalMultiBrowseCarousel
import androidx.compose.material3.carousel.rememberCarouselState
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.*
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import androidx.compose.ui.platform.LocalView
import kotlin.math.abs
import kotlin.math.roundToInt
import dev.g000sha256.tdl.TdlClient
import dev.g000sha256.tdl.TdlResult
import dev.g000sha256.tdl.dto.MessageDocument
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.util.Locale
import kotlin.random.Random
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext

/** Copia el archivo a una carpeta temporal y abre el menú de compartir de Android. */
internal suspend fun compartirArchivo(ctx: Context, item: ItemGaleria, alAvance: (Float) -> Unit) {
    val c = TelegramAuth.cliente
    val ruta = if (c != null) bajarArchivo(c, item.archivoId, alAvance) else null
    if (ruta == null) {
        Toast.makeText(ctx, "No se pudo preparar el archivo", Toast.LENGTH_SHORT).show()
        return
    }
    val uri = try {
        withContext(Dispatchers.IO) {
            val dir = File(ctx.cacheDir, "compartir")
            dir.mkdirs()
            dir.listFiles()?.forEach { it.delete() }
            val nombre = item.nombre.replace(Regex("[^\\p{L}\\p{N}._ -]"), "_").ifBlank { "archivo" }
            val destino = File(dir, nombre)
            File(ruta).copyTo(destino, overwrite = true)
            FileProvider.getUriForFile(ctx, ctx.packageName + ".fileprovider", destino)
        }
    } catch (e: Exception) {
        Toast.makeText(ctx, "No se pudo preparar el archivo", Toast.LENGTH_SHORT).show()
        return
    }
    val envio = Intent(Intent.ACTION_SEND).apply {
        type = if (item.esVideo) "video/*" else "image/*"
        putExtra(Intent.EXTRA_STREAM, uri)
        clipData = ClipData.newRawUri("", uri)
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
    ctx.startActivity(Intent.createChooser(envio, "Compartir"))
}

internal suspend fun bajarArchivo(c: TdlClient, fileId: Int, alAvance: (Float) -> Unit): String? = coroutineScope {
    val colector = launch {
        c.fileUpdates.collect { u ->
            val f = u.file
            if (f.id == fileId) {
                val total = maxOf(f.size, f.expectedSize)
                if (total > 0L) alAvance((f.local.downloadedSize.toFloat() / total).coerceIn(0f, 1f))
            }
        }
    }
    try {
        Miniaturas.rutaArchivo(c, fileId)
    } finally {
        colector.cancel()
    }
}

private fun mimeDe(item: ItemGaleria): String {
    val ext = item.nombre.substringAfterLast('.', "").lowercase()
    val m = MimeTypeMap.getSingleton().getMimeTypeFromExtension(ext)
    return if (item.esVideo) {
        if (m != null && m.startsWith("video/")) m else "video/mp4"
    } else {
        if (m != null && m.startsWith("image/")) m else "image/jpeg"
    }
}

/** Copia el archivo de Telegram a la galería del teléfono (Pictures/TeleGalería o Movies/TeleGalería). */
internal suspend fun guardarEnTelefono(ctx: Context, item: ItemGaleria, alAvance: (Float) -> Unit): Boolean {
    if (Build.VERSION.SDK_INT < 29) return false
    val c = TelegramAuth.cliente ?: return false
    val ruta = bajarArchivo(c, item.archivoId) { alAvance(it * 0.9f) } ?: return false
    return withContext(Dispatchers.IO) {
        try {
            val origen = File(ruta)
            val coleccion = if (item.esVideo) {
                MediaStore.Video.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
            } else {
                MediaStore.Images.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
            }
            val valores = ContentValues().apply {
                put(MediaStore.MediaColumns.DISPLAY_NAME, item.nombre)
                put(MediaStore.MediaColumns.MIME_TYPE, mimeDe(item))
                put(
                    MediaStore.MediaColumns.RELATIVE_PATH,
                    (if (item.esVideo) Environment.DIRECTORY_MOVIES else Environment.DIRECTORY_PICTURES) + "/TeleGalería"
                )
                put(MediaStore.MediaColumns.IS_PENDING, 1)
            }
            val uri = ctx.contentResolver.insert(coleccion, valores) ?: return@withContext false
            val total = origen.length().coerceAtLeast(1L)
            val salida = ctx.contentResolver.openOutputStream(uri)
            if (salida == null) {
                ctx.contentResolver.delete(uri, null, null)
                return@withContext false
            }
            salida.use { out ->
                origen.inputStream().use { entrada ->
                    val buf = ByteArray(256 * 1024)
                    var copiado = 0L
                    while (true) {
                        val n = entrada.read(buf)
                        if (n < 0) break
                        out.write(buf, 0, n)
                        copiado += n
                        alAvance(0.9f + 0.1f * (copiado.toFloat() / total))
                    }
                }
            }
            // Se registra como ya subido para que la subida automática no lo vuelva a subir
            Subidor.registrarDescargado(ctx, ContentUris.parseId(uri), ruta)
            valores.clear()
            valores.put(MediaStore.MediaColumns.IS_PENDING, 0)
            ctx.contentResolver.update(uri, valores, null, null)
            true
        } catch (e: Exception) {
            false
        }
    }
}
