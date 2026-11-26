@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)

package com.kuzeai.galeriatelegram

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ColorMatrixColorFilter
import android.graphics.DashPathEffect
import android.graphics.RectF
import android.graphics.Typeface
import android.widget.Toast
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.drag
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearWavyProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import dev.g000sha256.tdl.TdlResult
import dev.g000sha256.tdl.dto.InputDocument
import dev.g000sha256.tdl.dto.InputFileLocal
import dev.g000sha256.tdl.dto.InputMessageDocument
import java.io.File
import java.io.FileOutputStream
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import android.graphics.Canvas as LienzoAndroid
import android.graphics.ColorMatrix as ColorMatrixAndroid
import android.graphics.Matrix as MatrizAndroid
import android.graphics.Paint as PinturaAndroid
import android.graphics.Path as TrazoAndroid

// ---------- Carga, exportación y subida ----------

internal fun edCargar(ctx: Context, ruta: String): EdCarga? {
    // Se trabaja sobre una copia para que nadie borre el archivo mientras se decodifica
    val copia = File(ctx.cacheDir, "editor_origen")
    return try {
        File(ruta).copyTo(copia, overwrite = true)
        val o = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(copia.path, o)
        var s = 1
        while (maxOf(o.outWidth, o.outHeight) / s > 4096) s *= 2
        val base = BitmapFactory.decodeFile(copia.path, BitmapFactory.Options().apply { inSampleSize = s })
            ?: return null
        val orientacion = try {
            android.media.ExifInterface(copia.path).getAttributeInt(
                android.media.ExifInterface.TAG_ORIENTATION,
                android.media.ExifInterface.ORIENTATION_NORMAL
            )
        } catch (e: Exception) {
            android.media.ExifInterface.ORIENTATION_NORMAL
        }
        val inicial = when (orientacion) {
            android.media.ExifInterface.ORIENTATION_ROTATE_90 -> EdEstado(rot = 1)
            android.media.ExifInterface.ORIENTATION_ROTATE_180 -> EdEstado(rot = 2)
            android.media.ExifInterface.ORIENTATION_ROTATE_270 -> EdEstado(rot = 3)
            android.media.ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> EdEstado(flip = true)
            android.media.ExifInterface.ORIENTATION_FLIP_VERTICAL -> EdEstado(rot = 2, flip = true)
            android.media.ExifInterface.ORIENTATION_TRANSPOSE -> EdEstado(rot = 1, flip = true)
            android.media.ExifInterface.ORIENTATION_TRANSVERSE -> EdEstado(rot = 3, flip = true)
            else -> EdEstado()
        }
        val mayor = maxOf(base.width, base.height)
        val previa = if (mayor > 1600) {
            val f = 1600f / mayor
            Bitmap.createScaledBitmap(
                base,
                (base.width * f).roundToInt().coerceAtLeast(1),
                (base.height * f).roundToInt().coerceAtLeast(1),
                true
            )
        } else base
        // Miniatura ya orientada para la tira de filtros
        val impar = inicial.rot % 2 == 1
        val ow = (if (impar) previa.height else previa.width).toFloat()
        val oh = (if (impar) previa.width else previa.height).toFloat()
        val f = 160f / maxOf(ow, oh)
        val mw = (ow * f).roundToInt().coerceAtLeast(1)
        val mh = (oh * f).roundToInt().coerceAtLeast(1)
        val mini = Bitmap.createBitmap(mw, mh, Bitmap.Config.ARGB_8888)
        val lm = LienzoAndroid(mini)
        lm.drawColor(0xFFFFFFFF.toInt())
        edRender(lm, previa, EdEstado(rot = inicial.rot, flip = inicial.flip), 0f, 0f, 1f, 1f, mw.toFloat(), mh.toFloat(), false, -1)
        EdCarga(base, previa, mini, inicial)
    } catch (t: Throwable) {
        null
    } finally {
        copia.delete()
    }
}

internal suspend fun edExportar(base: Bitmap, e: EdEstado, destino: File): Boolean =
    withContext(Dispatchers.Default) {
        try {
            val impar = e.rot % 2 == 1
            val w = if (impar) base.height else base.width
            val h = if (impar) base.width else base.height
            val ow = ((e.rr - e.rl) * w).roundToInt().coerceAtLeast(1)
            val oh = ((e.rb - e.rt) * h).roundToInt().coerceAtLeast(1)
            val salida = Bitmap.createBitmap(ow, oh, Bitmap.Config.ARGB_8888)
            val lienzo = LienzoAndroid(salida)
            lienzo.drawColor(0xFFFFFFFF.toInt())
            edRender(lienzo, base, e, e.rl, e.rt, e.rr, e.rb, ow.toFloat(), oh.toFloat(), false, -1)
            FileOutputStream(destino).use { salida.compress(Bitmap.CompressFormat.JPEG, 95, it) }
            salida.recycle()
            true
        } catch (t: Throwable) {
            false
        }
    }

/** Sube la foto editada al canal "Mi Galería". Devuelve null si salió bien, o el motivo del error. */
internal suspend fun edSubir(ctx: Context, ruta: String): String? {
    val c = TelegramAuth.cliente ?: return "Telegram no está listo"
    val canal = buscarCanalExistente(ctx, c) ?: return "No se encontró el canal Mi Galería"
    repeat(3) {
        val r = c.sendMessage(
            chatId = canal,
            inputMessageContent = InputMessageDocument(
                document = InputDocument(
                    document = InputFileLocal(path = ruta),
                    thumbnail = null,
                    disableContentTypeDetection = true
                ),
                caption = null
            )
        )
        when (r) {
            is TdlResult.Failure -> {
                if (r.code != 429) return "Error ${r.code}: ${r.message}"
                delay(30_000)
            }
            is TdlResult.Success -> {
                val id = r.result.id
                for (i in 1..1200) {
                    val res = Subidor.resultados.remove(id)
                    if (res != null) return if (res.isEmpty()) null else res
                    delay(500)
                }
                return "Sin confirmación de Telegram (tiempo agotado)"
            }
        }
    }
    return "Telegram pidió esperar demasiado"
}
