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
