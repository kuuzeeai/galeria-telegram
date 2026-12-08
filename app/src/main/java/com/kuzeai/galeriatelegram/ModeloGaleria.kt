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

class ItemGaleria(
    val id: Long,
    val nombre: String,
    val esVideo: Boolean,
    val miniId: Int?,
    val archivoId: Int,
    val fecha: Int,
    val mini: ByteArray?,
    /** true si la foto es vertical según su miniatura de Telegram; null si no se sabe. */
    val vertical: Boolean? = null,
    /** Peso del archivo en bytes (0 si no se sabe). */
    val tamano: Long = 0L
)

private val EXT_IMG = listOf("jpg", "jpeg", "png", "webp", "gif", "heic", "heif", "bmp")

private val EXT_VID = listOf("mp4", "mov", "mkv", "webm", "3gp", "avi")

/** Telegram no respondió bien al leer el canal (red cortada, canal sin sincronizar...). */
internal class FalloCarga(mensaje: String) : Exception(mensaje)

internal suspend fun cargarItems(canal: Long, c: TdlClient): List<ItemGaleria> =
    leerCanal(canal, c, estricto = false)

/** Igual que cargarItems, pero si Telegram falla lanza FalloCarga en vez de devolver una lista vacía o a medias. */
internal suspend fun cargarItemsEstricto(canal: Long, c: TdlClient): List<ItemGaleria> =
    leerCanal(canal, c, estricto = true)

private suspend fun leerCanal(canal: Long, c: TdlClient, estricto: Boolean): List<ItemGaleria> {
    val abierto = c.getChat(chatId = canal)
    if (estricto && abierto !is TdlResult.Success) throw FalloCarga("No se pudo abrir el canal")
    val lista = ArrayList<ItemGaleria>()
    var ultimo = 0L
    while (lista.size < 5000) {
        val r = c.getChatHistory(
            chatId = canal, fromMessageId = ultimo, offset = 0, limit = 100, onlyLocal = false
        )
        if (r !is TdlResult.Success) {
            if (estricto) throw FalloCarga("No se pudo leer el canal")
            break
        }
        val msgs = r.result.messages.filterNotNull()
        if (msgs.isEmpty()) break
        for (m in msgs) {
            val cont = m.content
            if (cont is MessageDocument) {
                val d = cont.document
                val ext = d.fileName.substringAfterLast('.', "").lowercase()
                val vid = d.mimeType.startsWith("video/") || ext in EXT_VID
                val img = d.mimeType.startsWith("image/") || ext in EXT_IMG
                if (vid || img) {
                    val an = d.thumbnail?.width ?: d.minithumbnail?.width ?: 0
                    val al = d.thumbnail?.height ?: d.minithumbnail?.height ?: 0
                    lista.add(
                        ItemGaleria(
                            m.id, d.fileName, vid, d.thumbnail?.file?.id,
                            d.document.id, m.date, d.minithumbnail?.data,
                            if (an > 0 && al > 0) al > an else null,
                            tamano = d.document.size.toLong()
                        )
                    )
                }
            }
        }
        ultimo = msgs.last().id
    }
    return lista
}

/** Favoritos guardados en el teléfono (solo marca visual, no toca Telegram). */
object Favoritos {
    private fun prefs(ctx: Context) = ctx.getSharedPreferences("galeria", Context.MODE_PRIVATE)

    fun leer(ctx: Context): Set<Long> =
        prefs(ctx).getStringSet("favoritos", emptySet())!!.mapNotNull { it.toLongOrNull() }.toSet()

    fun guardar(ctx: Context, ids: Set<Long>) {
        prefs(ctx).edit().putStringSet("favoritos", ids.map { it.toString() }.toSet()).apply()
    }
}

/** Carpetas propias de la app (solo en el teléfono): nombre -> ids de los mensajes dentro. */
object Carpetas {
    private fun prefs(ctx: Context) = ctx.getSharedPreferences("galeria", Context.MODE_PRIVATE)

    fun leer(ctx: Context): Map<String, Set<Long>> {
        val txt = prefs(ctx).getString("carpetas", null) ?: return emptyMap()
        return try {
            val o = JSONObject(txt)
            val m = LinkedHashMap<String, Set<Long>>()
            for (k in o.keys()) {
                val a = o.getJSONArray(k)
                val ids = HashSet<Long>()
                for (i in 0 until a.length()) ids.add(a.getLong(i))
                m[k] = ids
            }
            m
        } catch (e: Exception) {
            emptyMap()
        }
    }

    fun guardar(ctx: Context, carpetas: Map<String, Set<Long>>) {
        val o = JSONObject()
        for ((k, v) in carpetas) {
            val a = JSONArray()
            v.forEach { a.put(it) }
            o.put(k, a)
        }
        prefs(ctx).edit().putString("carpetas", o.toString()).apply()
    }
}
