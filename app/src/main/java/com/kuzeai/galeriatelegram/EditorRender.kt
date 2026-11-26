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

internal fun edMatrizFiltro(i: Int): ColorMatrixAndroid = ColorMatrixAndroid().apply {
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

internal class EdGeo(
    val ox: Float, val oy: Float, val s: Float,
    val w: Float, val h: Float,
    val rl: Float, val rt: Float
) {
    fun vx(n: Float) = ox + (n - rl) * w * s
    fun vy(n: Float) = oy + (n - rt) * h * s
    fun nx(p: Float) = rl + (p - ox) / (s * w)
    fun ny(p: Float) = rt + (p - oy) / (s * h)
}

internal fun edGeo(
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

internal fun edGirar(e: EdEstado) = e.copy(
    rot = if (e.flip) (e.rot + 3) % 4 else (e.rot + 1) % 4,
    rl = 1f - e.rb, rt = e.rl, rr = 1f - e.rt, rb = e.rr,
    trazos = e.trazos.map { t -> t.copy(puntos = t.puntos.map { EdPunto(1f - it.y, it.x) }) },
    textos = e.textos.map { it.copy(x = 1f - it.y, y = it.x) }
)

internal fun edVoltear(e: EdEstado) = e.copy(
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

internal fun edRectTexto(t: EdTexto, w: Float, h: Float): RectF {
    val p = edPaintTexto(t, minOf(w, h))
    val lineas = t.texto.split("\n")
    val lh = p.textSize * 1.15f
    val ancho = lineas.maxOf { p.measureText(it) }
    val alto = lineas.size * lh
    val cx = t.x * w
    val cy = t.y * h
    return RectF(cx - ancho / 2f, cy - alto / 2f, cx + ancho / 2f, cy + alto / 2f)
}

internal fun edRender(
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

internal fun edAspecto(r: EdRect, an: Float): EdRect {
    val cx = (r.l + r.r) / 2f
    val cy = (r.t + r.b) / 2f
    var w = r.r - r.l
    var h = r.b - r.t
    if (w / h > an) w = h * an else h = w / an
    return EdRect(cx - w / 2f, cy - h / 2f, cx + w / 2f, cy + h / 2f)
}

/** asa: 1 sup-izq, 2 sup-der, 3 inf-izq, 4 inf-der, 5 arriba, 6 abajo, 7 izquierda, 8 derecha, 9 mover. */
internal fun edMover(r: EdRect, asa: Int, dx: Float, dy: Float, an: Float?): EdRect {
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

internal fun DrawScope.edDibujarRecorte(g: EdGeo, r: EdRect, libre: Boolean) {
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
