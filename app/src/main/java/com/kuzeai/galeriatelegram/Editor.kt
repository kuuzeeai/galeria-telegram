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

// ============================================================================
//  EDITOR DE FOTOS  ·  Recortar / Girar / Ajustes / Filtros / Dibujar / Texto
//  Al guardar, la foto editada se sube sola al canal "Mi Galería" de Telegram.
//  No usa librerías nuevas: todo es Compose + Canvas.
// ============================================================================

// ---------- Modelo (todo en coordenadas normalizadas 0..1 de la imagen ya girada) ----------

private data class EdPunto(val x: Float, val y: Float)

private data class EdTrazo(
    val puntos: List<EdPunto>,
    val color: Int,
    val grosor: Float,          // fracción del lado menor
    val resaltador: Boolean
)

private data class EdTexto(
    val texto: String,
    val x: Float,
    val y: Float,
    val color: Int,
    val tam: Float              // fracción del lado menor
)

private data class EdRect(val l: Float, val t: Float, val r: Float, val b: Float)

private data class EdEstado(
    val rot: Int = 0,           // giros de 90° en sentido horario
    val flip: Boolean = false,  // espejo horizontal (se aplica después de girar)
    val rl: Float = 0f, val rt: Float = 0f, val rr: Float = 1f, val rb: Float = 1f, // recorte
    val brillo: Float = 0f,
    val contraste: Float = 0f,
    val saturacion: Float = 0f,
    val calidez: Float = 0f,
    val filtro: Int = 0,
    val trazos: List<EdTrazo> = emptyList(),
    val textos: List<EdTexto> = emptyList()
)

private class EdCarga(val base: Bitmap, val previa: Bitmap, val mini: Bitmap, val estado: EdEstado)

private val EdColores: List<Int> = listOf(
    0xFFFFFFFF.toInt(), 0xFF000000.toInt(), 0xFFE53935.toInt(), 0xFFFB8C00.toInt(),
    0xFFFDD835.toInt(), 0xFF43A047.toInt(), 0xFF00ACC1.toInt(), 0xFF1E88E5.toInt(),
    0xFF8E24AA.toInt(), 0xFFEC407A.toInt()
)

private val EdFiltros = listOf(
    "Original", "B/N", "Sepia", "Vívido", "Cálido", "Frío", "Desvanecido", "Dramático", "Noir"
)

private const val EdMin = 0.06f

// ---------- Iconos (vectores propios, no hace falta tocar res/drawable) ----------

private fun edIcono(nombre: String, ruta: String): ImageVector =
    ImageVector.Builder(
        name = nombre,
        defaultWidth = 24.dp,
        defaultHeight = 24.dp,
        viewportWidth = 24f,
        viewportHeight = 24f
    ).addPath(pathData = addPathNodes(ruta), fill = SolidColor(Color.Black)).build()

private object EdIconos {
    val recortar = edIcono("recortar", "M17,15h2V7c0,-1.1 -0.9,-2 -2,-2H9v2h8v8zM7,17V1H5v4H1v2h4v10c0,1.1 0.9,2 2,2h10v4h2v-4h4v-2H7z")
    val ajustes = edIcono("ajustes", "M3,17v2h6v-2L3,17zM3,5v2h10L13,5L3,5zM13,21v-2h8v-2h-8v-2h-2v6h2zM7,9v2L3,11v2h4v2h2L9,9L7,9zM21,13v-2L11,11v2h10zM15,9h2L17,7h4L21,5h-4L17,3h-2v6z")
    val filtros = edIcono("filtros", "M11.99,18.54l-7.37,-5.73L3,14.07l9,7 9,-7 -1.63,-1.27 -7.38,5.74zM12,16l7.36,-5.73L21,9l-9,-7 -9,7 1.63,1.27L12,16z")
    val dibujar = edIcono("dibujar", "M7,14c-1.66,0 -3,1.34 -3,3 0,1.31 -1.16,2 -2,2 0.92,1.22 2.49,2 4,2 2.21,0 4,-1.79 4,-4 0,-1.66 -1.34,-3 -3,-3zM20.71,4.63l-1.34,-1.34c-0.39,-0.39 -1.02,-0.39 -1.41,0L9,12.25 11.75,15l8.96,-8.96c0.39,-0.39 0.39,-1.02 0,-1.41z")
    val texto = edIcono("texto", "M5,4v3h5.5v12h3V7H19V4z")
    val deshacer = edIcono("deshacer", "M12.5,8c-2.65,0 -5.05,0.99 -6.9,2.6L2,7v9h9l-3.62,-3.62c1.39,-1.16 3.16,-1.88 5.12,-1.88 3.54,0 6.55,2.31 7.6,5.5l2.37,-0.78C21.08,11.03 17.15,8 12.5,8z")
    val rehacer = edIcono("rehacer", "M18.4,10.6C16.55,8.99 14.15,8 11.5,8c-4.65,0 -8.58,3.03 -9.96,7.22L3.9,16c1.05,-3.19 4.05,-5.5 7.6,-5.5 1.95,0 3.73,0.72 5.12,1.88L13,16h9V7l-3.6,3.6z")
    val girar = edIcono("girar", "M15.55,5.55L11,1v3.07C7.06,4.56 4,7.92 4,12s3.05,7.44 7,7.93v-2.02c-2.84,-0.48 -5,-2.94 -5,-5.91s2.16,-5.43 5,-5.91V10l4.55,-4.45zM19.93,11c-0.17,-1.39 -0.72,-2.73 -1.62,-3.89l-1.42,1.42c0.54,0.75 0.88,1.6 1.02,2.47h2.02zM13,17.9v2.02c1.39,-0.17 2.74,-0.71 3.9,-1.61l-1.44,-1.44c-0.75,0.54 -1.59,0.89 -2.46,1.03zM16.89,15.48l1.42,1.41c0.9,-1.16 1.45,-2.5 1.62,-3.89h-2.02c-0.14,0.87 -0.48,1.72 -1.02,2.48z")
    val voltear = edIcono("voltear", "M3,19h8V5L3,19zM13,5v14h8L13,5z")
}

// ---------- Matemática de color ----------

private fun edContraste(c: Float) = ColorMatrixAndroid(
    floatArrayOf(
        c, 0f, 0f, 0f, (1f - c) * 127.5f,
        0f, c, 0f, 0f, (1f - c) * 127.5f,
        0f, 0f, c, 0f, (1f - c) * 127.5f,
        0f, 0f, 0f, 1f, 0f
    )
)

private fun edBrillo(b: Float) = ColorMatrixAndroid(
    floatArrayOf(
        1f, 0f, 0f, 0f, b,
        0f, 1f, 0f, 0f, b,
        0f, 0f, 1f, 0f, b,
        0f, 0f, 0f, 1f, 0f
    )
)

private fun edMatrizFiltro(i: Int): ColorMatrixAndroid = ColorMatrixAndroid().apply {
    when (i) {
        1 -> setSaturation(0f)
        2 -> set(
            floatArrayOf(
                0.393f, 0.769f, 0.189f, 0f, 0f,
                0.349f, 0.686f, 0.168f, 0f, 0f,
                0.272f, 0.534f, 0.131f, 0f, 0f,
                0f, 0f, 0f, 1f, 0f
            )
        )
        3 -> { setSaturation(1.5f); postConcat(edContraste(1.1f)) }
        4 -> set(
            floatArrayOf(
                1.1f, 0f, 0f, 0f, 10f,
                0f, 1.0f, 0f, 0f, 0f,
                0f, 0f, 0.85f, 0f, -5f,
                0f, 0f, 0f, 1f, 0f
            )
        )
        5 -> set(
            floatArrayOf(
                0.9f, 0f, 0f, 0f, -5f,
                0f, 1.0f, 0f, 0f, 0f,
                0f, 0f, 1.15f, 0f, 10f,
                0f, 0f, 0f, 1f, 0f
            )
        )
        6 -> { setSaturation(0.75f); postConcat(edContraste(0.85f)); postConcat(edBrillo(18f)) }
        7 -> { setSaturation(0.8f); postConcat(edContraste(1.35f)); postConcat(edBrillo(-12f)) }
        8 -> { setSaturation(0f); postConcat(edContraste(1.5f)) }
        else -> {}
    }
}

private fun edMatriz(e: EdEstado): ColorMatrixAndroid {
    val m = edMatrizFiltro(e.filtro)
    if (e.saturacion != 0f) m.postConcat(ColorMatrixAndroid().apply { setSaturation(1f + e.saturacion) })
    if (e.contraste != 0f) m.postConcat(edContraste(1f + e.contraste * 0.6f))
    if (e.brillo != 0f) m.postConcat(edBrillo(e.brillo * 80f))
    if (e.calidez != 0f) {
        val k = e.calidez * 25f
        m.postConcat(
            ColorMatrixAndroid(
                floatArrayOf(
                    1f, 0f, 0f, 0f, k,
                    0f, 1f, 0f, 0f, 0f,
                    0f, 0f, 1f, 0f, -k,
                    0f, 0f, 0f, 1f, 0f
                )
            )
        )
    }
    return m
}

// ---------- Geometría ----------

private class EdGeo(
    val ox: Float, val oy: Float, val s: Float,
    val w: Float, val h: Float,
    val rl: Float, val rt: Float
) {
    fun vx(n: Float) = ox + (n - rl) * w * s
    fun vy(n: Float) = oy + (n - rt) * h * s
    fun nx(p: Float) = rl + (p - ox) / (s * w)
    fun ny(p: Float) = rt + (p - oy) / (s * h)
}

private fun edGeo(
    bw: Int, bh: Int, rot: Int,
    rl: Float, rt: Float, rr: Float, rb: Float,
    outW: Float, outH: Float
): EdGeo {
    val impar = rot % 2 == 1
    val w = (if (impar) bh else bw).toFloat()
    val h = (if (impar) bw else bh).toFloat()
    val rw = (rr - rl) * w
    val rh = (rb - rt) * h
    val s = minOf(outW / rw, outH / rh)
    return EdGeo((outW - rw * s) / 2f, (outH - rh * s) / 2f, s, w, h, rl, rt)
}

private fun edGirar(e: EdEstado) = e.copy(
    rot = if (e.flip) (e.rot + 3) % 4 else (e.rot + 1) % 4,
    rl = 1f - e.rb, rt = e.rl, rr = 1f - e.rt, rb = e.rr,
    trazos = e.trazos.map { t -> t.copy(puntos = t.puntos.map { EdPunto(1f - it.y, it.x) }) },
    textos = e.textos.map { it.copy(x = 1f - it.y, y = it.x) }
)

private fun edVoltear(e: EdEstado) = e.copy(
    flip = !e.flip,
    rl = 1f - e.rr, rr = 1f - e.rl,
    trazos = e.trazos.map { t -> t.copy(puntos = t.puntos.map { EdPunto(1f - it.x, it.y) }) },
    textos = e.textos.map { it.copy(x = 1f - it.x) }
)

// ---------- Dibujo (sirve para la vista previa y para exportar) ----------

private fun edPaintTexto(t: EdTexto, lado: Float) = PinturaAndroid(PinturaAndroid.ANTI_ALIAS_FLAG).apply {
    color = t.color
    textSize = t.tam * lado
    textAlign = PinturaAndroid.Align.CENTER
    typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
}

private fun edRectTexto(t: EdTexto, w: Float, h: Float): RectF {
    val p = edPaintTexto(t, minOf(w, h))
    val lineas = t.texto.split("\n")
    val lh = p.textSize * 1.15f
    val ancho = lineas.maxOf { p.measureText(it) }
    val alto = lineas.size * lh
    val cx = t.x * w
    val cy = t.y * h
    return RectF(cx - ancho / 2f, cy - alto / 2f, cx + ancho / 2f, cy + alto / 2f)
}

private fun edRender(
    c: LienzoAndroid, bmp: Bitmap, e: EdEstado,
    rl: Float, rt: Float, rr: Float, rb: Float,
    outW: Float, outH: Float, guias: Boolean, seleccion: Int
) {
    val g = edGeo(bmp.width, bmp.height, e.rot, rl, rt, rr, rb, outW, outH)
    val w = g.w
    val h = g.h
    val lado = minOf(w, h)
    c.save()
    c.clipRect(g.ox, g.oy, g.ox + (rr - rl) * w * g.s, g.oy + (rb - rt) * h * g.s)
    c.translate(g.ox, g.oy)
    c.scale(g.s, g.s)
    c.translate(-rl * w, -rt * h)

    // Foto: girar y voltear
    val m = MatrizAndroid()
    m.postTranslate(-bmp.width / 2f, -bmp.height / 2f)
    m.postRotate(e.rot * 90f)
    m.postTranslate(w / 2f, h / 2f)
    if (e.flip) m.postScale(-1f, 1f, w / 2f, h / 2f)
    val pf = PinturaAndroid(PinturaAndroid.FILTER_BITMAP_FLAG or PinturaAndroid.ANTI_ALIAS_FLAG)
    pf.colorFilter = ColorMatrixColorFilter(edMatriz(e))
    c.drawBitmap(bmp, m, pf)

    // Trazos
    val pt = PinturaAndroid(PinturaAndroid.ANTI_ALIAS_FLAG).apply {
        style = PinturaAndroid.Style.STROKE
        strokeCap = PinturaAndroid.Cap.ROUND
        strokeJoin = PinturaAndroid.Join.ROUND
    }
    for (t in e.trazos) {
        val a = t.puntos
        if (a.isEmpty()) continue
        pt.color = t.color
        pt.alpha = if (t.resaltador) 105 else 255
        pt.strokeWidth = t.grosor * lado
        if (a.size == 1) {
            pt.style = PinturaAndroid.Style.FILL
            c.drawCircle(a[0].x * w, a[0].y * h, t.grosor * lado / 2f, pt)
            pt.style = PinturaAndroid.Style.STROKE
        } else {
            val p = TrazoAndroid()
            p.moveTo(a[0].x * w, a[0].y * h)
            for (i in 1 until a.size) {
                val mx = (a[i - 1].x + a[i].x) / 2f * w
                val my = (a[i - 1].y + a[i].y) / 2f * h
                p.quadTo(a[i - 1].x * w, a[i - 1].y * h, mx, my)
            }
            p.lineTo(a.last().x * w, a.last().y * h)
            c.drawPath(p, pt)
        }
    }

    // Textos
    for ((i, t) in e.textos.withIndex()) {
        val pnt = edPaintTexto(t, lado)
        val lineas = t.texto.split("\n")
        val lh = pnt.textSize * 1.15f
        val x = t.x * w
        var y = t.y * h - (lineas.size - 1) * lh / 2f + pnt.textSize * 0.35f
        val r = (t.color shr 16) and 255
        val gg = (t.color shr 8) and 255
        val b = t.color and 255
        val luz = 0.299f * r + 0.587f * gg + 0.114f * b
        val contorno = PinturaAndroid(pnt).apply {
            style = PinturaAndroid.Style.STROKE
            strokeJoin = PinturaAndroid.Join.ROUND
            strokeWidth = pnt.textSize * 0.14f
            color = if (luz > 140f) 0xFF000000.toInt() else 0xFFFFFFFF.toInt()
        }
        for (l in lineas) {
            c.drawText(l, x, y, contorno)
            c.drawText(l, x, y, pnt)
            y += lh
        }
        if (guias && i == seleccion) {
            val rc = edRectTexto(t, w, h)
            val pad = 10f / g.s
            val negro = PinturaAndroid(PinturaAndroid.ANTI_ALIAS_FLAG).apply {
                style = PinturaAndroid.Style.STROKE
                color = 0x88000000.toInt()
                strokeWidth = 5f / g.s
            }
            val blanco = PinturaAndroid(PinturaAndroid.ANTI_ALIAS_FLAG).apply {
                style = PinturaAndroid.Style.STROKE
                color = 0xFFFFFFFF.toInt()
                strokeWidth = 2.5f / g.s
                pathEffect = DashPathEffect(floatArrayOf(14f / g.s, 10f / g.s), 0f)
            }
            c.drawRoundRect(rc.left - pad, rc.top - pad, rc.right + pad, rc.bottom + pad, 12f / g.s, 12f / g.s, negro)
            c.drawRoundRect(rc.left - pad, rc.top - pad, rc.right + pad, rc.bottom + pad, 12f / g.s, 12f / g.s, blanco)
        }
    }
    c.restore()
}

// ---------- Recorte ----------

private fun edAspecto(r: EdRect, an: Float): EdRect {
    val cx = (r.l + r.r) / 2f
    val cy = (r.t + r.b) / 2f
    var w = r.r - r.l
    var h = r.b - r.t
    if (w / h > an) w = h * an else h = w / an
    return EdRect(cx - w / 2f, cy - h / 2f, cx + w / 2f, cy + h / 2f)
}

/** asa: 1 sup-izq, 2 sup-der, 3 inf-izq, 4 inf-der, 5 arriba, 6 abajo, 7 izquierda, 8 derecha, 9 mover. */
private fun edMover(r: EdRect, asa: Int, dx: Float, dy: Float, an: Float?): EdRect {
    if (asa == 9) {
        val w = r.r - r.l
        val h = r.b - r.t
        val l = (r.l + dx).coerceIn(0f, 1f - w)
        val t = (r.t + dy).coerceIn(0f, 1f - h)
        return EdRect(l, t, l + w, t + h)
    }
    if (an == null) {
        var l = r.l
        var t = r.t
        var rr = r.r
        var b = r.b
        if (asa == 1 || asa == 3 || asa == 7) l = (l + dx).coerceIn(0f, rr - EdMin)
        if (asa == 2 || asa == 4 || asa == 8) rr = (rr + dx).coerceIn(l + EdMin, 1f)
        if (asa == 1 || asa == 2 || asa == 5) t = (t + dy).coerceIn(0f, b - EdMin)
        if (asa == 3 || asa == 4 || asa == 6) b = (b + dy).coerceIn(t + EdMin, 1f)
        return EdRect(l, t, rr, b)
    }
    // Proporción fija: solo se arrastran las esquinas
    val izq = asa == 1 || asa == 3
    val arr = asa == 1 || asa == 2
    val ax = if (izq) r.r else r.l
    val ay = if (arr) r.b else r.t
    val cx = (if (izq) r.l else r.r) + dx
    val cy = (if (arr) r.t else r.b) + dy
    var w = maxOf(abs(cx - ax), abs(cy - ay) * an)
    val maxW = minOf(if (izq) ax else 1f - ax, (if (arr) ay else 1f - ay) * an)
    w = w.coerceIn(minOf(EdMin, maxW), maxW)
    val h = w / an
    val l = if (izq) ax - w else ax
    val t = if (arr) ay - h else ay
    return EdRect(l, t, l + w, t + h)
}

private fun DrawScope.edDibujarRecorte(g: EdGeo, r: EdRect, libre: Boolean) {
    val l = g.vx(r.l)
    val t = g.vy(r.t)
    val rr = g.vx(r.r)
    val b = g.vy(r.b)
    val sombra = Color.Black.copy(alpha = 0.6f)
    drawRect(sombra, Offset(0f, 0f), Size(size.width, t))
    drawRect(sombra, Offset(0f, b), Size(size.width, size.height - b))
    drawRect(sombra, Offset(0f, t), Size(l, b - t))
    drawRect(sombra, Offset(rr, t), Size(size.width - rr, b - t))
    drawRect(Color.White, Offset(l, t), Size(rr - l, b - t), style = Stroke(1.5.dp.toPx()))
    val fino = 1.dp.toPx()
    for (i in 1..2) {
        val x = l + (rr - l) * i / 3f
        val y = t + (b - t) * i / 3f
        drawLine(Color.White.copy(alpha = 0.4f), Offset(x, t), Offset(x, b), fino)
        drawLine(Color.White.copy(alpha = 0.4f), Offset(l, y), Offset(rr, y), fino)
    }
    val len = 26.dp.toPx()
    val gr = 5.dp.toPx()
    val h2 = gr / 2f
    // esquinas en L
    drawLine(Color.White, Offset(l - h2, t), Offset(l + len, t), gr)
    drawLine(Color.White, Offset(l, t - h2), Offset(l, t + len), gr)
    drawLine(Color.White, Offset(rr + h2, t), Offset(rr - len, t), gr)
    drawLine(Color.White, Offset(rr, t - h2), Offset(rr, t + len), gr)
    drawLine(Color.White, Offset(l - h2, b), Offset(l + len, b), gr)
    drawLine(Color.White, Offset(l, b + h2), Offset(l, b - len), gr)
    drawLine(Color.White, Offset(rr + h2, b), Offset(rr - len, b), gr)
    drawLine(Color.White, Offset(rr, b + h2), Offset(rr, b - len), gr)
    if (libre) {
        val mx = (l + rr) / 2f
        val my = (t + b) / 2f
        val a = 14.dp.toPx()
        drawLine(Color.White, Offset(mx - a, t), Offset(mx + a, t), gr, cap = androidx.compose.ui.graphics.StrokeCap.Round)
        drawLine(Color.White, Offset(mx - a, b), Offset(mx + a, b), gr, cap = androidx.compose.ui.graphics.StrokeCap.Round)
        drawLine(Color.White, Offset(l, my - a), Offset(l, my + a), gr, cap = androidx.compose.ui.graphics.StrokeCap.Round)
        drawLine(Color.White, Offset(rr, my - a), Offset(rr, my + a), gr, cap = androidx.compose.ui.graphics.StrokeCap.Round)
    }
}

// ---------- Carga, exportación y subida ----------

private fun edCargar(ctx: Context, ruta: String): EdCarga? {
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

private suspend fun edExportar(base: Bitmap, e: EdEstado, destino: File): Boolean =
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
private suspend fun edSubir(ctx: Context, ruta: String): String? {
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

// ---------- Piezas de interfaz ----------

@Composable
private fun EdSelectorColor(elegido: Int, alElegir: (Int) -> Unit) {
    Row(
        Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        for (c in EdColores) {
            val sel = c == elegido
            Box(
                Modifier.size(34.dp)
                    .clip(CircleShape)
                    .background(Color(c))
                    .border(
                        if (sel) 3.dp else 1.dp,
                        if (sel) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant,
                        CircleShape
                    )
                    .clickable { alElegir(c) }
            )
        }
    }
}

@Composable
private fun EdDeslizador(
    titulo: String,
    valor: Float,
    rango: ClosedFloatingPointRange<Float>,
    texto: String,
    alMover: (Float) -> Unit,
    alTerminar: () -> Unit
) {
    Column {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(titulo, style = MaterialTheme.typography.labelLarge)
            Text(texto, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
        }
        Slider(
            value = valor,
            onValueChange = alMover,
            onValueChangeFinished = alTerminar,
            valueRange = rango
        )
    }
}

@Composable
private fun EdHerramienta(
    icono: ImageVector,
    nombre: String,
    activo: Boolean,
    modifier: Modifier,
    alTocar: () -> Unit
) {
    val fondo by animateColorAsState(
        if (activo) MaterialTheme.colorScheme.primary else Color.Transparent,
        label = "fondoHerramienta"
    )
    val tinta = if (activo) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSecondaryContainer
    Column(
        modifier.clip(RoundedCornerShape(26.dp)).background(fondo).clickable(onClick = alTocar).padding(vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Icon(icono, contentDescription = nombre, tint = tinta, modifier = Modifier.size(22.dp))
        Text(nombre, style = MaterialTheme.typography.labelSmall, color = tinta, maxLines = 1)
    }
}

// ---------- Pantalla del editor ----------

@Composable
fun EditorFoto(item: ItemGaleria, cerrar: () -> Unit) {
    val ctx = LocalContext.current
    val alcance = rememberCoroutineScope()

    var base by remember { mutableStateOf<Bitmap?>(null) }
    var previa by remember { mutableStateOf<Bitmap?>(null) }
    var mini by remember { mutableStateOf<Bitmap?>(null) }
    var inicial by remember { mutableStateOf(EdEstado()) }
    var error by remember { mutableStateOf<String?>(null) }

    var historial by remember { mutableStateOf(listOf(EdEstado())) }
    var indice by remember { mutableIntStateOf(0) }
    var vivo by remember { mutableStateOf<EdEstado?>(null) }
    val confirmado = historial[indice]
    val estado = vivo ?: confirmado
    val hayCambios = confirmado != inicial

    var modo by remember { mutableIntStateOf(0) } // 0 recortar, 1 ajustes, 2 filtros, 3 dibujar, 4 texto
    var guardando by remember { mutableStateOf(false) }
    var salir by remember { mutableStateOf(false) }
    var dialogoTexto by remember { mutableStateOf<Int?>(null) }
    var seleccion by remember { mutableIntStateOf(-1) }
    var colorLapiz by remember { mutableIntStateOf(EdColores[2]) }
    var colorTexto by remember { mutableIntStateOf(EdColores[0]) }
    var grosor by remember { mutableFloatStateOf(0.012f) }
    var resaltador by remember { mutableStateOf(false) }
    var aspecto by remember { mutableStateOf<Float?>(null) }
    var recorte by remember { mutableStateOf(EdRect(0f, 0f, 1f, 1f)) }

    val confirmar: (EdEstado) -> Unit = { n ->
        historial = historial.take(indice + 1) + n
        indice += 1
        vivo = null
    }
    val terminar: () -> Unit = {
        val v = vivo
        if (v != null && v != confirmado) {
            confirmar(v)
        } else {
            vivo = null
        }
    }

    val confirmadoAct by rememberUpdatedState(confirmado)
    val confirmarAct by rememberUpdatedState(confirmar)
    val aspectoAct by rememberUpdatedState(aspecto)
    val recorteAct by rememberUpdatedState(recorte)
    val colorAct by rememberUpdatedState(colorLapiz)
    val grosorAct by rememberUpdatedState(grosor)
    val resaltadorAct by rememberUpdatedState(resaltador)

    LaunchedEffect(item.archivoId) {
        val c = TelegramAuth.cliente
        val ruta = if (c != null) Miniaturas.rutaArchivo(c, item.archivoId) else null
        if (ruta == null) {
            error = "No se pudo abrir la foto"
            return@LaunchedEffect
        }
        val r = withContext(Dispatchers.IO) { edCargar(ctx, ruta) }
        if (r == null) {
            error = "No se pudo cargar la foto para editarla"
            return@LaunchedEffect
        }
        base = r.base
        previa = r.previa
        mini = r.mini
        inicial = r.estado
        historial = listOf(r.estado)
        indice = 0
    }

    // Al entrar al recorte (o tras deshacer / girar) el marco parte del recorte ya confirmado
    LaunchedEffect(modo, indice, base) {
        recorte = EdRect(confirmado.rl, confirmado.rt, confirmado.rr, confirmado.rb)
    }

    val nombreSalida = remember(item.nombre) {
        val b = item.nombre.substringBeforeLast('.')
            .replace(Regex("[^\\p{L}\\p{N}._ -]"), "_")
            .ifBlank { "foto" }
        (if (b.endsWith("_editada")) b else b + "_editada") + ".jpg"
    }

    val guardar: () -> Unit = {
        val b = base
        if (b != null && !guardando) {
            guardando = true
            val aGuardar = confirmado
            alcance.launch {
                val dir = File(ctx.cacheDir, "editadas").apply { mkdirs() }
                val destino = File(dir, nombreSalida)
                val ok = edExportar(b, aGuardar, destino)
                val fallo = if (!ok) "No se pudo procesar la imagen" else edSubir(ctx, destino.path)
                destino.delete()
                guardando = false
                if (fallo == null) {
                    Toast.makeText(
                        ctx,
                        "Foto editada subida a Telegram. Desliza hacia abajo en la galería para verla.",
                        Toast.LENGTH_LONG
                    ).show()
                    cerrar()
                } else {
                    Toast.makeText(ctx, fallo, Toast.LENGTH_LONG).show()
                }
            }
        }
    }

    val intentarSalir: () -> Unit = {
        if (!guardando) {
            if (hayCambios) {
                salir = true
            } else {
                cerrar()
            }
        }
    }

    Dialog(
        onDismissRequest = intentarSalir,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false,
            dismissOnClickOutside = false
        )
    ) {
        Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.surface) {
            Box(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing)) {
                Column(Modifier.fillMaxSize()) {

                    // ---- Barra superior ----
                    Row(
                        Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        IconButton(onClick = intentarSalir) {
                            Icon(painterResource(R.drawable.ic_cerrar), contentDescription = "Cerrar")
                        }
                        Text(
                            "Editar foto",
                            style = MaterialTheme.typography.titleMedium,
                            modifier = Modifier.weight(1f).padding(start = 4.dp)
                        )
                        IconButton(enabled = indice > 0 && !guardando, onClick = { indice -= 1; vivo = null }) {
                            Icon(EdIconos.deshacer, contentDescription = "Deshacer")
                        }
                        IconButton(
                            enabled = indice < historial.size - 1 && !guardando,
                            onClick = { indice += 1; vivo = null }
                        ) {
                            Icon(EdIconos.rehacer, contentDescription = "Rehacer")
                        }
                        Spacer(Modifier.width(4.dp))
                        Button(
                            onClick = guardar,
                            enabled = hayCambios && !guardando && base != null,
                            shapes = ButtonDefaults.shapes()
                        ) {
                            Icon(painterResource(R.drawable.ic_check), contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Guardar")
                        }
                    }

                    // ---- Lienzo ----
                    Box(
                        Modifier.weight(1f).fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp)
                            .clip(RoundedCornerShape(28.dp))
                            .background(MaterialTheme.colorScheme.surfaceContainerLowest),
                        contentAlignment = Alignment.Center
                    ) {
                        val p = previa
                        if (p != null) {
                            val enCrop = modo == 0
                            val sel = if (seleccion in estado.textos.indices) seleccion else -1
                            Canvas(
                                Modifier.fillMaxSize().pointerInput(modo, p) {
                                    awaitEachGesture {
                                        val down = awaitFirstDown(requireUnconsumed = false)
                                        val e0 = confirmadoAct
                                        val enC = modo == 0
                                        val g = edGeo(
                                            p.width, p.height, e0.rot,
                                            if (enC) 0f else e0.rl, if (enC) 0f else e0.rt,
                                            if (enC) 1f else e0.rr, if (enC) 1f else e0.rb,
                                            size.width.toFloat(), size.height.toFloat()
                                        )
                                        when (modo) {
                                            0 -> {
                                                val r0 = recorteAct
                                                val umbral = 40.dp.toPx()
                                                val l = g.vx(r0.l)
                                                val t = g.vy(r0.t)
                                                val r = g.vx(r0.r)
                                                val b = g.vy(r0.b)
                                                val libre = aspectoAct == null
                                                fun cerca(x: Float, y: Float) =
                                                    hypot(down.position.x - x, down.position.y - y) < umbral
                                                val asa = when {
                                                    cerca(l, t) -> 1
                                                    cerca(r, t) -> 2
                                                    cerca(l, b) -> 3
                                                    cerca(r, b) -> 4
                                                    libre && cerca((l + r) / 2f, t) -> 5
                                                    libre && cerca((l + r) / 2f, b) -> 6
                                                    libre && cerca(l, (t + b) / 2f) -> 7
                                                    libre && cerca(r, (t + b) / 2f) -> 8
                                                    down.position.x in l..r && down.position.y in t..b -> 9
                                                    else -> 0
                                                }
                                                if (asa != 0) {
                                                    var actual = r0
                                                    val an = aspectoAct?.let { it * g.h / g.w }
                                                    drag(down.id) { ch ->
                                                        ch.consume()
                                                        val dx = (ch.position.x - ch.previousPosition.x) / (g.s * g.w)
                                                        val dy = (ch.position.y - ch.previousPosition.y) / (g.s * g.h)
                                                        actual = edMover(actual, asa, dx, dy, an)
                                                        recorte = actual
                                                    }
                                                }
                                            }
                                            3 -> {
                                                val pts = ArrayList<EdPunto>()
                                                fun anadir(o: Offset) {
                                                    pts.add(
                                                        EdPunto(
                                                            g.nx(o.x).coerceIn(0f, 1f),
                                                            g.ny(o.y).coerceIn(0f, 1f)
                                                        )
                                                    )
                                                }
                                                val grosorEf = if (resaltadorAct) grosorAct * 2.2f else grosorAct
                                                val colorEf = colorAct
                                                val esResaltador = resaltadorAct
                                                fun actualizar() {
                                                    vivo = e0.copy(
                                                        trazos = e0.trazos + EdTrazo(pts.toList(), colorEf, grosorEf, esResaltador)
                                                    )
                                                }
                                                anadir(down.position)
                                                actualizar()
                                                drag(down.id) { ch ->
                                                    ch.consume()
                                                    anadir(ch.position)
                                                    actualizar()
                                                }
                                                vivo?.let { confirmarAct(it) }
                                            }
                                            4 -> {
                                                val px = g.nx(down.position.x) * g.w
                                                val py = g.ny(down.position.y) * g.h
                                                val margen = 24.dp.toPx() / g.s
                                                var idx = -1
                                                for (i in e0.textos.indices.reversed()) {
                                                    val rc = edRectTexto(e0.textos[i], g.w, g.h)
                                                    if (px >= rc.left - margen && px <= rc.right + margen &&
                                                        py >= rc.top - margen && py <= rc.bottom + margen
                                                    ) {
                                                        idx = i
                                                        break
                                                    }
                                                }
                                                seleccion = idx
                                                if (idx >= 0) {
                                                    var tx = e0.textos[idx]
                                                    drag(down.id) { ch ->
                                                        ch.consume()
                                                        val dx = (ch.position.x - ch.previousPosition.x) / (g.s * g.w)
                                                        val dy = (ch.position.y - ch.previousPosition.y) / (g.s * g.h)
                                                        tx = tx.copy(
                                                            x = (tx.x + dx).coerceIn(0f, 1f),
                                                            y = (tx.y + dy).coerceIn(0f, 1f)
                                                        )
                                                        vivo = e0.copy(
                                                            textos = e0.textos.mapIndexed { i, t -> if (i == idx) tx else t }
                                                        )
                                                    }
                                                    val v = vivo
                                                    if (v != null && v != e0) {
                                                        confirmarAct(v)
                                                    } else {
                                                        vivo = null
                                                    }
                                                }
                                            }
                                            else -> {}
                                        }
                                    }
                                }
                            ) {
                                val rl = if (enCrop) 0f else estado.rl
                                val rt = if (enCrop) 0f else estado.rt
                                val rr = if (enCrop) 1f else estado.rr
                                val rb = if (enCrop) 1f else estado.rb
                                drawIntoCanvas { cv ->
                                    edRender(
                                        cv.nativeCanvas, p, estado, rl, rt, rr, rb,
                                        size.width, size.height, true, if (modo == 4) sel else -1
                                    )
                                }
                                if (enCrop) {
                                    val g = edGeo(p.width, p.height, estado.rot, 0f, 0f, 1f, 1f, size.width, size.height)
                                    edDibujarRecorte(g, recorte, aspecto == null)
                                }
                            }
                        } else if (error != null) {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(12.dp),
                                modifier = Modifier.padding(24.dp)
                            ) {
                                Text(error ?: "", style = MaterialTheme.typography.bodyLarge)
                                TextButton(onClick = cerrar) { Text("Cerrar") }
                            }
                        } else {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(12.dp),
                                modifier = Modifier.padding(32.dp)
                            ) {
                                Text("Preparando foto…", style = MaterialTheme.typography.titleMedium)
                                LinearWavyProgressIndicator(modifier = Modifier.fillMaxWidth(0.6f))
                            }
                        }
                    }

                    // ---- Panel de opciones de la herramienta ----
                    val pr = previa
                    if (pr != null) {
                        Surface(
                            shape = RoundedCornerShape(28.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerHigh,
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp)
                        ) {
                            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                when (modo) {
                                    0 -> {
                                        val ow = (if (confirmado.rot % 2 == 1) pr.height else pr.width).toFloat()
                                        val oh = (if (confirmado.rot % 2 == 1) pr.width else pr.height).toFloat()
                                        val opciones = listOf<Pair<String, Float?>>(
                                            "Libre" to null,
                                            "Original" to ow / oh,
                                            "1:1" to 1f,
                                            "4:3" to 4f / 3f,
                                            "3:4" to 3f / 4f,
                                            "16:9" to 16f / 9f,
                                            "9:16" to 9f / 16f
                                        )
                                        Row(
                                            Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            for ((nombre, ratio) in opciones) {
                                                FilterChip(
                                                    selected = aspecto == ratio,
                                                    onClick = {
                                                        aspecto = ratio
                                                        if (ratio != null) recorte = edAspecto(recorte, ratio * oh / ow)
                                                    },
                                                    label = { Text(nombre) }
                                                )
                                            }
                                        }
                                        Row(
                                            Modifier.fillMaxWidth(),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            FilledTonalIconButton(onClick = { aspecto = null; confirmar(edGirar(confirmado)) }) {
                                                Icon(EdIconos.girar, contentDescription = "Girar 90°")
                                            }
                                            FilledTonalIconButton(onClick = { aspecto = null; confirmar(edVoltear(confirmado)) }) {
                                                Icon(EdIconos.voltear, contentDescription = "Voltear")
                                            }
                                            Spacer(Modifier.weight(1f))
                                            TextButton(onClick = {
                                                aspecto = null
                                                recorte = EdRect(0f, 0f, 1f, 1f)
                                                if (confirmado.rl != 0f || confirmado.rt != 0f || confirmado.rr != 1f || confirmado.rb != 1f) {
                                                    confirmar(confirmado.copy(rl = 0f, rt = 0f, rr = 1f, rb = 1f))
                                                }
                                            }) { Text("Restablecer") }
                                            Button(
                                                onClick = {
                                                    val n = confirmado.copy(
                                                        rl = recorte.l, rt = recorte.t, rr = recorte.r, rb = recorte.b
                                                    )
                                                    if (n != confirmado) confirmar(n)
                                                },
                                                shapes = ButtonDefaults.shapes()
                                            ) { Text("Aplicar") }
                                        }
                                    }
                                    1 -> {
                                        EdDeslizador("Brillo", estado.brillo, -1f..1f, "${(estado.brillo * 100).roundToInt()}",
                                            { vivo = confirmado.copy(brillo = it) }, terminar)
                                        EdDeslizador("Contraste", estado.contraste, -1f..1f, "${(estado.contraste * 100).roundToInt()}",
                                            { vivo = confirmado.copy(contraste = it) }, terminar)
                                        EdDeslizador("Saturación", estado.saturacion, -1f..1f, "${(estado.saturacion * 100).roundToInt()}",
                                            { vivo = confirmado.copy(saturacion = it) }, terminar)
                                        EdDeslizador("Calidez", estado.calidez, -1f..1f, "${(estado.calidez * 100).roundToInt()}",
                                            { vivo = confirmado.copy(calidez = it) }, terminar)
                                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                                            TextButton(onClick = {
                                                val n = confirmado.copy(brillo = 0f, contraste = 0f, saturacion = 0f, calidez = 0f)
                                                if (n != confirmado) confirmar(n)
                                            }) { Text("Restablecer ajustes") }
                                        }
                                    }
                                    2 -> {
                                        val m = mini
                                        if (m != null) {
                                            val imagen = remember(m) { m.asImageBitmap() }
                                            LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                                itemsIndexed(EdFiltros) { i, nombre ->
                                                    val activo = estado.filtro == i
                                                    Column(
                                                        horizontalAlignment = Alignment.CenterHorizontally,
                                                        modifier = Modifier.clip(RoundedCornerShape(18.dp))
                                                            .clickable { if (!activo) confirmar(confirmado.copy(filtro = i)) }
                                                    ) {
                                                        Image(
                                                            bitmap = imagen,
                                                            contentDescription = nombre,
                                                            contentScale = ContentScale.Crop,
                                                            colorFilter = ColorFilter.colorMatrix(ColorMatrix(edMatrizFiltro(i).array)),
                                                            modifier = Modifier.size(72.dp)
                                                                .clip(RoundedCornerShape(18.dp))
                                                                .border(
                                                                    if (activo) 3.dp else 0.dp,
                                                                    if (activo) MaterialTheme.colorScheme.primary else Color.Transparent,
                                                                    RoundedCornerShape(18.dp)
                                                                )
                                                        )
                                                        Text(
                                                            nombre,
                                                            style = MaterialTheme.typography.labelSmall,
                                                            color = if (activo) MaterialTheme.colorScheme.primary
                                                            else MaterialTheme.colorScheme.onSurface,
                                                            modifier = Modifier.padding(top = 4.dp)
                                                        )
                                                    }
                                                }
                                            }
                                        }
                                    }
                                    3 -> {
                                        Row(
                                            Modifier.fillMaxWidth(),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            FilterChip(selected = !resaltador, onClick = { resaltador = false }, label = { Text("Lápiz") })
                                            FilterChip(selected = resaltador, onClick = { resaltador = true }, label = { Text("Resaltador") })
                                            Spacer(Modifier.weight(1f))
                                            TextButton(
                                                enabled = confirmado.trazos.isNotEmpty(),
                                                onClick = { confirmar(confirmado.copy(trazos = emptyList())) }
                                            ) { Text("Borrar todo") }
                                        }
                                        EdDeslizador("Grosor", grosor, 0.004f..0.04f, "${(grosor * 1000).roundToInt()}",
                                            { grosor = it }, {})
                                        EdSelectorColor(colorLapiz) { colorLapiz = it }
                                    }
                                    4 -> {
                                        val sel = if (seleccion in confirmado.textos.indices) seleccion else -1
                                        Row(
                                            Modifier.fillMaxWidth(),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            Button(onClick = { dialogoTexto = -1 }, shapes = ButtonDefaults.shapes()) {
                                                Icon(painterResource(R.drawable.ic_mas), contentDescription = null, modifier = Modifier.size(18.dp))
                                                Spacer(Modifier.width(6.dp))
                                                Text("Añadir texto")
                                            }
                                            Spacer(Modifier.weight(1f))
                                            if (sel >= 0) {
                                                FilledTonalIconButton(onClick = { dialogoTexto = sel }) {
                                                    Icon(painterResource(R.drawable.ic_editar), contentDescription = "Editar texto")
                                                }
                                                FilledTonalIconButton(onClick = {
                                                    confirmar(confirmado.copy(textos = confirmado.textos.filterIndexed { i, _ -> i != sel }))
                                                    seleccion = -1
                                                }) {
                                                    Icon(painterResource(R.drawable.ic_borrar), contentDescription = "Borrar texto")
                                                }
                                            }
                                        }
                                        if (sel >= 0) {
                                            val t = estado.textos.getOrNull(sel) ?: confirmado.textos[sel]
                                            EdDeslizador("Tamaño", t.tam, 0.03f..0.22f, "${(t.tam * 100).roundToInt()}",
                                                { v -> vivo = confirmado.copy(textos = confirmado.textos.mapIndexed { i, x -> if (i == sel) x.copy(tam = v) else x }) },
                                                terminar)
                                            EdSelectorColor(t.color) { c ->
                                                colorTexto = c
                                                confirmar(confirmado.copy(textos = confirmado.textos.mapIndexed { i, x -> if (i == sel) x.copy(color = c) else x }))
                                            }
                                        } else {
                                            Text(
                                                "Toca un texto para moverlo con el dedo, o añade uno nuevo.",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                            EdSelectorColor(colorTexto) { colorTexto = it }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    // ---- Barra de herramientas (mismo estilo que la barra del visor) ----
                    Surface(
                        shape = RoundedCornerShape(36.dp),
                        color = MaterialTheme.colorScheme.secondaryContainer,
                        modifier = Modifier.fillMaxWidth().padding(start = 20.dp, end = 20.dp, top = 6.dp, bottom = 10.dp)
                    ) {
                        Row(
                            Modifier.fillMaxWidth().padding(horizontal = 6.dp, vertical = 6.dp),
                            horizontalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            EdHerramienta(EdIconos.recortar, "Recortar", modo == 0, Modifier.weight(1f)) { modo = 0 }
                            EdHerramienta(EdIconos.ajustes, "Ajustes", modo == 1, Modifier.weight(1f)) { modo = 1 }
                            EdHerramienta(EdIconos.filtros, "Filtros", modo == 2, Modifier.weight(1f)) { modo = 2 }
                            EdHerramienta(EdIconos.dibujar, "Dibujar", modo == 3, Modifier.weight(1f)) { modo = 3 }
                            EdHerramienta(EdIconos.texto, "Texto", modo == 4, Modifier.weight(1f)) { modo = 4 }
                        }
                    }
                }

                // ---- Subiendo a Telegram ----
                if (guardando) {
                    Box(
                        Modifier.fillMaxSize()
                            .background(Color.Black.copy(alpha = 0.5f))
                            .pointerInput(Unit) { detectTapGestures { } },
                        contentAlignment = Alignment.Center
                    ) {
                        Surface(
                            shape = RoundedCornerShape(28.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerHigh,
                            modifier = Modifier.padding(32.dp).fillMaxWidth(0.8f)
                        ) {
                            Column(Modifier.padding(24.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                                Text("Subiendo a Telegram…", style = MaterialTheme.typography.titleMedium)
                                LinearWavyProgressIndicator(modifier = Modifier.fillMaxWidth())
                            }
                        }
                    }
                }
            }
        }
    }

    // ---- Diálogo de texto ----
    dialogoTexto?.let { idx ->
        var valor by remember(idx) {
            mutableStateOf(if (idx >= 0) confirmado.textos.getOrNull(idx)?.texto ?: "" else "")
        }
        AlertDialog(
            onDismissRequest = { dialogoTexto = null },
            title = { Text(if (idx >= 0) "Editar texto" else "Añadir texto") },
            text = {
                OutlinedTextField(
                    value = valor,
                    onValueChange = { valor = it },
                    maxLines = 4,
                    shape = RoundedCornerShape(20.dp),
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    val limpio = valor.trim()
                    if (limpio.isNotEmpty()) {
                        if (idx >= 0 && idx < confirmado.textos.size) {
                            confirmar(confirmado.copy(textos = confirmado.textos.mapIndexed { i, t -> if (i == idx) t.copy(texto = limpio) else t }))
                        } else {
                            val nuevo = EdTexto(
                                texto = limpio,
                                x = (confirmado.rl + confirmado.rr) / 2f,
                                y = (confirmado.rt + confirmado.rb) / 2f,
                                color = colorTexto,
                                tam = 0.08f
                            )
                            val n = confirmado.textos.size
                            confirmar(confirmado.copy(textos = confirmado.textos + nuevo))
                            seleccion = n
                        }
                    }
                    dialogoTexto = null
                }) { Text("Aceptar") }
            },
            dismissButton = { TextButton(onClick = { dialogoTexto = null }) { Text("Cancelar") } }
        )
    }

    // ---- Confirmación al salir con cambios ----
    if (salir) {
        AlertDialog(
            onDismissRequest = { salir = false },
            title = { Text("¿Descartar los cambios?") },
            text = { Text("Perderás las ediciones que no hayas guardado.") },
            confirmButton = { TextButton(onClick = { salir = false; cerrar() }) { Text("Descartar") } },
            dismissButton = { TextButton(onClick = { salir = false }) { Text("Seguir editando") } }
        )
    }
}
