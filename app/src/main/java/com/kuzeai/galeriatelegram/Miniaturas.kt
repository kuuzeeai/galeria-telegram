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

object Miniaturas {
    private val cache = object : LruCache<Int, Bitmap>(50 * 1024 * 1024) {
        override fun sizeOf(key: Int, value: Bitmap): Int = value.byteCount
    }
    private val cacheGrandes = object : LruCache<Int, Bitmap>(40 * 1024 * 1024) {
        override fun sizeOf(key: Int, value: Bitmap): Int = value.byteCount
    }
    private val cacheMinis = LruCache<Long, ImageBitmap>(3000)
    private val limite = Semaphore(3)

    fun vaciar() { cache.evictAll(); cacheGrandes.evictAll(); cacheMinis.evictAll() }

    // Lo que se baja solo para mostrarlo se borra del disco apenas se decodifica
    private val usos = java.util.concurrent.ConcurrentHashMap<Int, Int>()

    private fun entrar(id: Int) { usos.merge(id, 1) { a, b -> a + b } }

    private fun salir(id: Int) {
        val quedan = usos.compute(id) { _, v -> if (v == null || v <= 1) null else v - 1 }
        if (quedan == null) Limpieza.borrar(id)
    }

    fun grandeGuardada(fileId: Int): Bitmap? = cacheGrandes.get(fileId)

    fun cacheado(fileId: Int): Bitmap? = cache.get(fileId)

    fun miniGuardada(id: Long): ImageBitmap? = cacheMinis.get(id)

    fun decodificarMini(id: Long, datos: ByteArray): ImageBitmap? {
        cacheMinis.get(id)?.let { return it }
        val b = BitmapFactory.decodeByteArray(datos, 0, datos.size)?.asImageBitmap()
        if (b != null) cacheMinis.put(id, b)
        return b
    }

    private fun leerOrientacion(ruta: String): Int = try {
        android.media.ExifInterface(ruta).getAttributeInt(
            android.media.ExifInterface.TAG_ORIENTATION,
            android.media.ExifInterface.ORIENTATION_NORMAL
        )
    } catch (e: Exception) {
        android.media.ExifInterface.ORIENTATION_NORMAL
    }

    private fun aplicarOrientacion(b: Bitmap, orientacion: Int): Bitmap {
        val m = android.graphics.Matrix()
        when (orientacion) {
            android.media.ExifInterface.ORIENTATION_ROTATE_90 -> m.postRotate(90f)
            android.media.ExifInterface.ORIENTATION_ROTATE_180 -> m.postRotate(180f)
            android.media.ExifInterface.ORIENTATION_ROTATE_270 -> m.postRotate(270f)
            android.media.ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> m.postScale(-1f, 1f)
            android.media.ExifInterface.ORIENTATION_FLIP_VERTICAL -> m.postScale(1f, -1f)
            android.media.ExifInterface.ORIENTATION_TRANSPOSE -> { m.postRotate(90f); m.postScale(-1f, 1f) }
            android.media.ExifInterface.ORIENTATION_TRANSVERSE -> { m.postRotate(270f); m.postScale(-1f, 1f) }
            else -> return b
        }
        val r = try {
            Bitmap.createBitmap(b, 0, 0, b.width, b.height, m, true)
        } catch (e: OutOfMemoryError) {
            return b
        }
        if (r !== b) b.recycle()
        return r
    }

    private fun decodificar(ruta: String, lado: Int, ajustar: Boolean = false): Bitmap? {
        val o = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(ruta, o)
        var s = 1
        while (o.outWidth / (s * 2) >= lado && o.outHeight / (s * 2) >= lado) s *= 2
        val o2 = BitmapFactory.Options().apply {
            inSampleSize = s
            if (ajustar) inPreferredConfig = Bitmap.Config.RGB_565
        }
        val crudo = BitmapFactory.decodeFile(ruta, o2) ?: return null
        // BitmapFactory ignora la orientación EXIF: hay que aplicarla a mano
        val b = aplicarOrientacion(crudo, leerOrientacion(ruta))
        if (!ajustar) return b
        // Miniatura de cuadrícula: se reduce al tamaño exacto de la celda (nunca se agranda)
        val menor = minOf(b.width, b.height)
        if (menor <= lado * 1.1f) return b
        val e = lado.toFloat() / menor
        val r = Bitmap.createScaledBitmap(
            b,
            (b.width * e).roundToInt().coerceAtLeast(1),
            (b.height * e).roundToInt().coerceAtLeast(1),
            true
        )
        if (r !== b) b.recycle()
        return r
    }

    suspend fun rutaArchivo(c: TdlClient, fileId: Int): String? {
        val r = c.downloadFile(
            fileId = fileId, priority = 1, offset = 0L, limit = 0L, synchronous = true
        )
        if (r !is TdlResult.Success) return null
        return r.result.local.path.ifEmpty { null }
    }

    /** Foto original reducida al tamaño de la pantalla (no se guarda ningún archivo reducido). */
    suspend fun grande(c: TdlClient, fileId: Int, lado: Int): Bitmap? {
        entrar(fileId)
        try { return grandeInterna(c, fileId, lado) } finally { salir(fileId) }
    }

    private suspend fun grandeInterna(c: TdlClient, fileId: Int, lado: Int): Bitmap? {
        cacheGrandes.get(fileId)?.let { return it }
        val ruta = rutaArchivo(c, fileId) ?: return null
        val b = limite.withPermit { withContext(Dispatchers.IO) { decodificar(ruta, lado) } }
        if (b != null) cacheGrandes.put(fileId, b)
        return b
    }

    suspend fun bitmap(c: TdlClient, fileId: Int, lado: Int, guardar: Boolean, ajustar: Boolean = false): Bitmap? {
        entrar(fileId)
        try { return bitmapInterna(c, fileId, lado, guardar, ajustar) } finally { salir(fileId) }
    }

    private suspend fun bitmapInterna(c: TdlClient, fileId: Int, lado: Int, guardar: Boolean, ajustar: Boolean): Bitmap? {
        if (guardar) cache.get(fileId)?.let { return it }
        val ruta = rutaArchivo(c, fileId) ?: return null
        val b = limite.withPermit { withContext(Dispatchers.IO) { decodificar(ruta, lado, ajustar) } }
        if (b != null && guardar) cache.put(fileId, b)
        return b
    }
}
