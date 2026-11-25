@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class, UnstableApi::class)

package com.kuzeai.galeriatelegram

import android.content.Context
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.view.TextureView
import android.widget.Toast
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearWavyProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RangeSlider
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.media3.common.Effect
import androidx.media3.common.MediaItem
import androidx.media3.common.util.UnstableApi
import androidx.media3.effect.Brightness
import androidx.media3.effect.Contrast
import androidx.media3.effect.Crop
import androidx.media3.effect.HslAdjustment
import androidx.media3.effect.Presentation
import androidx.media3.effect.RgbAdjustment
import androidx.media3.effect.RgbFilter
import androidx.media3.effect.ScaleAndRotateTransformation
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.transformer.Composition
import androidx.media3.transformer.EditedMediaItem
import androidx.media3.transformer.Effects
import androidx.media3.transformer.ExportException
import androidx.media3.transformer.ExportResult
import androidx.media3.transformer.ProgressHolder
import androidx.media3.transformer.Transformer
import dev.g000sha256.tdl.TdlResult
import dev.g000sha256.tdl.dto.InputDocument
import dev.g000sha256.tdl.dto.InputFileLocal
import dev.g000sha256.tdl.dto.InputMessageDocument
import dev.g000sha256.tdl.dto.InputThumbnail
import java.io.File
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlin.coroutines.resume

// ============================================================================
//  EDITOR DE VÍDEO  ·  Cortar / Encuadre / Ajustes / Filtros / Salida
//  Usa Media3 Transformer (librería oficial de Google). No cambia cómo carga
//  la galería: pide el archivo igual que el editor de fotos y, al guardar,
//  sube el vídeo editado al canal "Mi Galería" (el original no se toca).
// ============================================================================

private data class EvEstado(
    val rot: Int = 0,               // giros de 90° en sentido horario
    val espejo: Boolean = false,    // espejo horizontal (después de girar)
    val aspecto: Float? = null,     // null = original; si no, ancho/alto centrado
    val brillo: Float = 0f,         // -0.5..0.5
    val contraste: Float = 0f,      // -0.5..0.5
    val saturacion: Float = 0f,     // -100..100
    val calidez: Float = 0f,        // -1..1
    val filtro: Int = 0,
    val silencio: Boolean = false,
    val ladoCorto: Int = 0          // 0 = calidad original; si no, lado corto máximo en px
)

private class EvInfo(val ancho: Int, val alto: Int, val dur: Long)

private val EvFiltros = listOf("Original", "B/N", "Cálido", "Frío", "Vívido", "Suave", "Negativo")

// ---------- Iconos (vectores propios; si alguno fallara, queda vacío en vez de cerrar la app) ----------

private fun evIcono(nombre: String, ruta: String): ImageVector {
    val b = ImageVector.Builder(
        name = nombre,
        defaultWidth = 24.dp,
        defaultHeight = 24.dp,
        viewportWidth = 24f,
        viewportHeight = 24f
    )
    return try {
        b.addPath(pathData = addPathNodes(ruta), fill = SolidColor(Color.Black)).build()
    } catch (e: Exception) {
        ImageVector.Builder(
            name = nombre, defaultWidth = 24.dp, defaultHeight = 24.dp,
            viewportWidth = 24f, viewportHeight = 24f
        ).build()
    }
}

private object EvIconos {
    val cortar = evIcono("cortar", "M9.64,7.64c0.23,-0.5 0.36,-1.05 0.36,-1.64 0,-2.21 -1.79,-4 -4,-4S2,3.79 2,6s1.79,4 4,4c0.59,0 1.14,-0.13 1.64,-0.36L10,12l-2.36,2.36C7.14,14.13 6.59,14 6,14c-2.21,0 -4,1.79 -4,4s1.79,4 4,4 4,-1.79 4,-4c0,-0.59 -0.13,-1.14 -0.36,-1.64L12,14l7,7h3v-1L9.64,7.64zM6,8c-1.1,0 -2,-0.89 -2,-2s0.9,-2 2,-2 2,0.89 2,2 -0.9,2 -2,2zM6,20c-1.1,0 -2,-0.89 -2,-2s0.9,-2 2,-2 2,0.89 2,2 -0.9,2 -2,2zM12,12.5c-0.28,0 -0.5,-0.22 -0.5,-0.5s0.22,-0.5 0.5,-0.5 0.5,0.22 0.5,0.5 -0.22,0.5 -0.5,0.5zM19,3l-6,6 2,2 7,-7L22,3z")
    val encuadre = evIcono("encuadre", "M17,15h2V7c0,-1.1 -0.9,-2 -2,-2H9v2h8v8zM7,17V1H5v4H1v2h4v10c0,1.1 0.9,2 2,2h10v4h2v-4h4v-2H7z")
    val ajustes = evIcono("ajustes", "M3,17v2h6v-2L3,17zM3,5v2h10L13,5L3,5zM13,21v-2h8v-2h-8v-2h-2v6h2zM7,9v2L3,11v2h4v2h2L9,9L7,9zM21,13v-2L11,11v2h10zM15,9h2L17,7h4L21,5h-4L17,3h-2v6z")
    val filtros = evIcono("filtros", "M11.99,18.54l-7.37,-5.73L3,14.07l9,7 9,-7 -1.63,-1.27 -7.38,5.74zM12,16l7.36,-5.73L21,9l-9,-7 -9,7 1.63,1.27L12,16z")
    val girar = evIcono("girar", "M15.55,5.55L11,1v3.07C7.06,4.56 4,7.92 4,12s3.05,7.44 7,7.93v-2.02c-2.84,-0.48 -5,-2.94 -5,-5.91s2.16,-5.43 5,-5.91V10l4.55,-4.45zM19.93,11c-0.17,-1.39 -0.72,-2.73 -1.62,-3.89l-1.42,1.42c0.54,0.75 0.88,1.6 1.02,2.47h2.02zM13,17.9v2.02c1.39,-0.17 2.74,-0.71 3.9,-1.61l-1.44,-1.44c-0.75,0.54 -1.59,0.89 -2.46,1.03zM16.89,15.48l1.42,1.41c0.9,-1.16 1.45,-2.5 1.62,-3.89h-2.02c-0.14,0.87 -0.48,1.72 -1.02,2.48z")
    val voltear = evIcono("voltear", "M3,19h8V5L3,19zM13,5v14h8L13,5z")
}

// ---------- Lectura del vídeo ----------

private fun evLeerInfo(ruta: String): EvInfo? {
    val r = MediaMetadataRetriever()
    try {
        r.setDataSource(ruta)
        val w = r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)?.toIntOrNull()
        val h = r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)?.toIntOrNull()
        val giro = r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_ROTATION)?.toIntOrNull() ?: 0
        val dur = r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull()
        if (w == null || h == null || dur == null || dur <= 0L) return null
        val vertical = giro == 90 || giro == 270
        return EvInfo(if (vertical) h else w, if (vertical) w else h, dur)
    } catch (e: Exception) {
        return null
    } finally {
        try { r.release() } catch (_: Exception) {}
    }
}

private fun evTiempo(ms: Long): String {
    val s = (ms / 1000L).coerceAtLeast(0L)
    return "%d:%02d".format(s / 60L, s % 60L)
}

// ---------- Efectos (los mismos para la vista previa y para guardar) ----------

/** Tamaño (ancho, alto) que tendrá el vídeo tras girar y recortar el encuadre. */
private fun evDimensiones(e: EvEstado, i: EvInfo): Pair<Float, Float> {
    var w = if (e.rot % 2 == 1) i.alto.toFloat() else i.ancho.toFloat()
    var h = if (e.rot % 2 == 1) i.ancho.toFloat() else i.alto.toFloat()
    val a = e.aspecto
    if (a != null) {
        val r = w / h
        if (a > r) h = w / a else w = h * a
    }
    return w to h
}

private fun evCrop(e: EvEstado, i: EvInfo): Crop? {
    val a = e.aspecto ?: return null
    val w = if (e.rot % 2 == 1) i.alto.toFloat() else i.ancho.toFloat()
    val h = if (e.rot % 2 == 1) i.ancho.toFloat() else i.alto.toFloat()
    val r = w / h
    return if (a > r) {
        val f = r / a
        Crop(-1f, 1f, -f, f)
    } else {
        val f = a / r
        Crop(-f, f, -1f, 1f)
    }
}

private fun evEfectos(e: EvEstado, i: EvInfo, exportar: Boolean): List<Effect> {
    val l = ArrayList<Effect>()
    if (e.rot != 0) {
        l.add(ScaleAndRotateTransformation.Builder().setRotationDegrees(-90f * e.rot).build())
    }
    if (e.espejo) {
        l.add(ScaleAndRotateTransformation.Builder().setScale(-1f, 1f).build())
    }
    evCrop(e, i)?.let { l.add(it) }
    if (e.brillo != 0f) l.add(Brightness(e.brillo))
    if (e.contraste != 0f) l.add(Contrast(e.contraste))
    if (e.saturacion != 0f) l.add(HslAdjustment.Builder().adjustSaturation(e.saturacion).build())
    if (e.calidez != 0f) {
        l.add(
            RgbAdjustment.Builder()
                .setRedScale(1f + 0.2f * e.calidez)
                .setBlueScale(1f - 0.2f * e.calidez)
                .build()
        )
    }
    when (e.filtro) {
        1 -> l.add(RgbFilter.createGrayscaleFilter())
        2 -> l.add(RgbAdjustment.Builder().setRedScale(1.15f).setBlueScale(0.85f).build())
        3 -> l.add(RgbAdjustment.Builder().setRedScale(0.88f).setBlueScale(1.15f).build())
        4 -> {
            l.add(HslAdjustment.Builder().adjustSaturation(40f).build())
            l.add(Contrast(0.12f))
        }
        5 -> {
            l.add(HslAdjustment.Builder().adjustSaturation(-35f).build())
            l.add(Brightness(0.05f))
        }
        6 -> l.add(RgbFilter.createInvertedFilter())
    }
    if (exportar && e.ladoCorto > 0) {
        val (w, h) = evDimensiones(e, i)
        val corto = minOf(w, h)
        if (corto > e.ladoCorto) {
            val s = e.ladoCorto / corto
            val nw = ((w * s) / 2f).roundToInt() * 2
            val nh = ((h * s) / 2f).roundToInt() * 2
            l.add(Presentation.createForWidthAndHeight(nw, nh, Presentation.LAYOUT_SCALE_TO_FIT))
        }
    }
    return l
}

// ---------- Guardar y subir ----------

/** Devuelve null si salió bien, o el motivo del error. Debe llamarse desde el hilo principal. */
private suspend fun evExportar(
    ctx: Context,
    entrada: String,
    e: EvEstado,
    info: EvInfo,
    ini: Long,
    fin: Long,
    destino: File,
    alAvance: (Float) -> Unit
): String? = coroutineScope {
    var transformer: Transformer? = null
    val avance = launch {
        while (true) {
            delay(300)
            val t = transformer
            if (t != null) {
                val h = ProgressHolder()
                if (t.getProgress(h) == Transformer.PROGRESS_STATE_AVAILABLE) {
                    alAvance((h.progress / 100f).coerceIn(0f, 1f))
                }
            }
        }
    }
    try {
        suspendCancellableCoroutine<String?> { cont ->
            val recortado = ini > 0L || fin < info.dur - 100L
            val mediaItem = MediaItem.Builder()
                .setUri(Uri.fromFile(File(entrada)))
                .apply {
                    if (recortado) {
                        setClippingConfiguration(
                            MediaItem.ClippingConfiguration.Builder()
                                .setStartPositionMs(ini)
                                .setEndPositionMs(fin)
                                .build()
                        )
                    }
                }
                .build()
            val editado = EditedMediaItem.Builder(mediaItem)
                .setRemoveAudio(e.silencio)
                .setEffects(Effects(emptyList(), evEfectos(e, info, true)))
                .build()
            val t = Transformer.Builder(ctx)
                .experimentalSetTrimOptimizationEnabled(true)
                .addListener(object : Transformer.Listener {
                    override fun onCompleted(composition: Composition, exportResult: ExportResult) {
                        if (cont.isActive) cont.resume(null)
                    }

                    override fun onError(
                        composition: Composition,
                        exportResult: ExportResult,
                        exportException: ExportException
                    ) {
                        if (cont.isActive) {
                            cont.resume("No se pudo procesar el vídeo (${exportException.errorCodeName})")
                        }
                    }
                })
                .build()
            transformer = t
            cont.invokeOnCancellation { t.cancel() }
            t.start(editado, destino.path)
        }
    } finally {
        avance.cancel()
    }
}

/** Sube el vídeo editado al canal "Mi Galería" (igual que hace la subida normal). */
private suspend fun evSubir(ctx: Context, ruta: String): String? {
    val c = TelegramAuth.cliente ?: return "Telegram no está listo"
    val canal = buscarCanalExistente(ctx, c) ?: return "No se encontró el canal Mi Galería"
    val portada = withContext(Dispatchers.IO) { Portada.crear(ruta) }
    try {
        repeat(3) {
            val r = c.sendMessage(
                chatId = canal,
                inputMessageContent = InputMessageDocument(
                    document = InputDocument(
                        document = InputFileLocal(path = ruta),
                        thumbnail = if (portada != null) InputThumbnail(
                            thumbnail = InputFileLocal(path = portada.archivo.path),
                            width = portada.ancho,
                            height = portada.alto
                        ) else null,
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
                    for (i in 1..2400) {
                        val res = Subidor.resultados.remove(id)
                        if (res != null) return if (res.isEmpty()) null else res
                        delay(500)
                    }
                    return "Sin confirmación de Telegram (tiempo agotado)"
                }
            }
        }
        return "Telegram pidió esperar demasiado"
    } finally {
        portada?.archivo?.delete()
    }
}

// ---------- Piezas de interfaz ----------

@Composable
private fun EvDeslizador(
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
private fun EvHerramienta(
    icono: Painter,
    nombre: String,
    activo: Boolean,
    modifier: Modifier,
    alTocar: () -> Unit
) {
    val fondo by animateColorAsState(
        if (activo) MaterialTheme.colorScheme.primary else Color.Transparent,
        label = "fondoHerramientaVideo"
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
fun EditorVideo(item: ItemGaleria, cerrar: () -> Unit) {
    val ctx = androidx.compose.ui.platform.LocalContext.current
    val alcance = rememberCoroutineScope()

    var ruta by remember { mutableStateOf<String?>(null) }
    var info by remember { mutableStateOf<EvInfo?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var descarga by remember { mutableFloatStateOf(-1f) }

    var estado by remember { mutableStateOf(EvEstado()) }
    var vivo by remember { mutableStateOf<EvEstado?>(null) }
    val mostrado = vivo ?: estado
    var rango by remember { mutableStateOf(0f..1f) }

    var modo by remember { mutableIntStateOf(0) } // 0 cortar, 1 encuadre, 2 ajustes, 3 filtros, 4 salida
    var guardando by remember { mutableStateOf(false) }
    var fase by remember { mutableStateOf("") }
    var avance by remember { mutableFloatStateOf(-1f) }
    var salir by remember { mutableStateOf(false) }

    var posicion by remember { mutableLongStateOf(0L) }
    var reproduciendo by remember { mutableStateOf(false) }

    val player = remember { ExoPlayer.Builder(ctx).build() }
    DisposableEffect(Unit) { onDispose { player.release() } }

    val inf = info
    val ini = rango.start.toLong()
    val fin = rango.endInclusive.toLong()
    val hayCambios = inf != null && (estado != EvEstado() || ini > 0L || fin < inf.dur - 100L)

    // Descarga del archivo (igual que el editor de fotos) y lectura de sus datos
    LaunchedEffect(item.archivoId) {
        val c = TelegramAuth.cliente
        if (c == null) {
            error = "Telegram no está listo"
            return@LaunchedEffect
        }
        val colector = launch {
            c.fileUpdates.collect { u ->
                val f = u.file
                if (f.id == item.archivoId) {
                    val total = maxOf(f.size, f.expectedSize)
                    if (total > 0L) descarga = (f.local.downloadedSize.toFloat() / total).coerceIn(0f, 1f)
                }
            }
        }
        val r = Miniaturas.rutaArchivo(c, item.archivoId)
        colector.cancel()
        if (r == null) {
            error = "No se pudo abrir el vídeo"
            return@LaunchedEffect
        }
        val datos = withContext(Dispatchers.IO) { evLeerInfo(r) }
        if (datos == null) {
            error = "No se pudo leer el vídeo para editarlo"
            return@LaunchedEffect
        }
        info = datos
        rango = 0f..datos.dur.toFloat()
        ruta = r
    }

    // Vista previa: mismos efectos que al guardar
    LaunchedEffect(ruta, estado, inf) {
        if (ruta != null && inf != null) player.setVideoEffects(evEfectos(estado, inf, false))
    }
    LaunchedEffect(ruta) {
        val r = ruta
        if (r != null) {
            player.setMediaItem(MediaItem.fromUri(Uri.fromFile(File(r))))
            player.prepare()
        }
    }
    LaunchedEffect(estado.silencio) { player.volume = if (estado.silencio) 0f else 1f }

    // Seguimiento de la posición y parada al llegar al final del recorte
    LaunchedEffect(ruta, ini, fin) {
        if (ruta == null) return@LaunchedEffect
        while (true) {
            delay(80)
            posicion = player.currentPosition
            reproduciendo = player.isPlaying
            if (player.isPlaying && posicion >= fin) {
                player.pause()
                player.seekTo(ini)
            }
        }
    }

    val nombreSalida = remember(item.nombre) {
        val b = item.nombre.substringBeforeLast('.')
            .replace(Regex("[^\\p{L}\\p{N}._ -]"), "_")
            .ifBlank { "video" }
        (if (b.endsWith("_editado")) b else b + "_editado") + ".mp4"
    }

    val guardar: () -> Unit = {
        val entrada = ruta
        val datos = info
        if (entrada != null && datos != null && !guardando) {
            guardando = true
            player.pause()
            val aGuardar = estado
            val desde = ini
            val hasta = fin
            alcance.launch {
                val dir = File(ctx.cacheDir, "editadas").apply { mkdirs() }
                val destino = File(dir, nombreSalida)
                if (destino.exists()) destino.delete()
                fase = "Procesando el vídeo"
                avance = 0f
                val falloExport = evExportar(ctx, entrada, aGuardar, datos, desde, hasta, destino) { avance = it }
                if (falloExport != null) {
                    destino.delete()
                    guardando = false
                    Toast.makeText(ctx, falloExport, Toast.LENGTH_LONG).show()
                } else {
                    fase = "Subiendo a Telegram"
                    avance = -1f
                    val falloSubida = evSubir(ctx, destino.path)
                    destino.delete()
                    guardando = false
                    if (falloSubida == null) {
                        Toast.makeText(
                            ctx,
                            "Vídeo editado subido a Telegram. Desliza hacia abajo en la galería para verlo.",
                            Toast.LENGTH_LONG
                        ).show()
                        cerrar()
                    } else {
                        Toast.makeText(ctx, falloSubida, Toast.LENGTH_LONG).show()
                    }
                }
            }
        }
    }

    val intentarSalir: () -> Unit = {
        if (!guardando) {
            if (hayCambios) salir = true else cerrar()
        }
    }

    val terminar: () -> Unit = {
        val v = vivo
        if (v != null) estado = v
        vivo = null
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
                            "Editar vídeo",
                            style = MaterialTheme.typography.titleMedium,
                            modifier = Modifier.weight(1f).padding(start = 4.dp)
                        )
                        Spacer(Modifier.width(4.dp))
                        Button(
                            onClick = guardar,
                            enabled = hayCambios && !guardando && ruta != null,
                            shapes = ButtonDefaults.shapes()
                        ) {
                            Icon(painterResource(R.drawable.ic_check), contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Guardar")
                        }
                    }

                    // ---- Vista previa ----
                    Box(
                        Modifier.weight(1f).fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp)
                            .clip(RoundedCornerShape(28.dp))
                            .background(MaterialTheme.colorScheme.surfaceContainerLowest),
                        contentAlignment = Alignment.Center
                    ) {
                        if (ruta != null && inf != null) {
                            val (cw, ch) = evDimensiones(mostrado, inf)
                            AndroidView(
                                factory = { c ->
                                    TextureView(c).also { player.setVideoTextureView(it) }
                                },
                                modifier = Modifier.aspectRatio((cw / ch).coerceIn(0.2f, 5f))
                            )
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
                                Text("Preparando vídeo…", style = MaterialTheme.typography.titleMedium)
                                if (descarga in 0f..1f && descarga > 0f) {
                                    LinearWavyProgressIndicator(
                                        progress = { descarga },
                                        modifier = Modifier.fillMaxWidth(0.6f)
                                    )
                                } else {
                                    LinearWavyProgressIndicator(modifier = Modifier.fillMaxWidth(0.6f))
                                }
                            }
                        }
                    }

                    if (ruta != null && inf != null) {

                        // ---- Reproducción ----
                        Row(
                            Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 2.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            FilledIconButton(
                                onClick = {
                                    if (player.isPlaying) {
                                        player.pause()
                                    } else {
                                        if (player.currentPosition >= fin - 150L || player.currentPosition < ini) {
                                            player.seekTo(ini)
                                        }
                                        player.play()
                                    }
                                },
                                modifier = Modifier.size(44.dp)
                            ) {
                                Icon(
                                    painterResource(if (reproduciendo) R.drawable.ic_pausa else R.drawable.ic_play),
                                    contentDescription = if (reproduciendo) "Pausar" else "Reproducir",
                                    modifier = Modifier.size(22.dp)
                                )
                            }
                            Text(
                                evTiempo((posicion - ini).coerceAtLeast(0L)),
                                style = MaterialTheme.typography.labelMedium,
                                modifier = Modifier.padding(start = 10.dp)
                            )
                            Slider(
                                value = posicion.toFloat().coerceIn(rango.start, rango.endInclusive),
                                onValueChange = { player.seekTo(it.toLong()); posicion = it.toLong() },
                                valueRange = rango,
                                modifier = Modifier.weight(1f).padding(horizontal = 8.dp)
                            )
                            Text(evTiempo(fin - ini), style = MaterialTheme.typography.labelMedium)
                        }

                        // ---- Panel de opciones de la herramienta ----
                        Surface(
                            shape = RoundedCornerShape(28.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerHigh,
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp)
                        ) {
                            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                when (modo) {
                                    0 -> {
                                        val durTotal = inf.dur.toFloat()
                                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                            Text("Inicio " + evTiempo(ini), style = MaterialTheme.typography.labelLarge)
                                            Text(
                                                "Dura " + evTiempo(fin - ini),
                                                style = MaterialTheme.typography.labelLarge,
                                                color = MaterialTheme.colorScheme.primary
                                            )
                                            Text("Fin " + evTiempo(fin), style = MaterialTheme.typography.labelLarge)
                                        }
                                        RangeSlider(
                                            value = rango,
                                            onValueChange = { nuevo ->
                                                var a = nuevo.start
                                                var b = nuevo.endInclusive
                                                val minimo = minOf(500f, durTotal)
                                                if (b - a < minimo) {
                                                    if (a != rango.start) a = b - minimo else b = a + minimo
                                                }
                                                a = a.coerceAtLeast(0f)
                                                b = b.coerceAtMost(durTotal)
                                                if (a != rango.start) {
                                                    player.seekTo(a.toLong())
                                                } else if (b != rango.endInclusive) {
                                                    player.seekTo((b - 300f).coerceAtLeast(a).toLong())
                                                }
                                                rango = a..b
                                            },
                                            valueRange = 0f..durTotal
                                        )
                                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                                            TextButton(onClick = { rango = 0f..durTotal }) { Text("Restablecer corte") }
                                        }
                                    }
                                    1 -> {
                                        val opciones = listOf<Pair<String, Float?>>(
                                            "Original" to null,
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
                                                    selected = estado.aspecto == ratio,
                                                    onClick = { estado = estado.copy(aspecto = ratio) },
                                                    label = { Text(nombre) }
                                                )
                                            }
                                        }
                                        Row(
                                            Modifier.fillMaxWidth(),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            FilledTonalIconButton(onClick = { estado = estado.copy(rot = (estado.rot + 1) % 4) }) {
                                                Icon(EvIconos.girar, contentDescription = "Girar 90°")
                                            }
                                            FilledTonalIconButton(onClick = { estado = estado.copy(espejo = !estado.espejo) }) {
                                                Icon(EvIconos.voltear, contentDescription = "Voltear")
                                            }
                                            Spacer(Modifier.weight(1f))
                                            TextButton(onClick = {
                                                estado = estado.copy(rot = 0, espejo = false, aspecto = null)
                                            }) { Text("Restablecer") }
                                        }
                                    }
                                    2 -> {
                                        EvDeslizador("Brillo", mostrado.brillo, -0.5f..0.5f,
                                            "${(mostrado.brillo * 200).roundToInt()}",
                                            { vivo = estado.copy(brillo = it) }, terminar)
                                        EvDeslizador("Contraste", mostrado.contraste, -0.5f..0.5f,
                                            "${(mostrado.contraste * 200).roundToInt()}",
                                            { vivo = estado.copy(contraste = it) }, terminar)
                                        EvDeslizador("Saturación", mostrado.saturacion, -100f..100f,
                                            "${mostrado.saturacion.roundToInt()}",
                                            { vivo = estado.copy(saturacion = it) }, terminar)
                                        EvDeslizador("Calidez", mostrado.calidez, -1f..1f,
                                            "${(mostrado.calidez * 100).roundToInt()}",
                                            { vivo = estado.copy(calidez = it) }, terminar)
                                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                                            TextButton(onClick = {
                                                estado = estado.copy(brillo = 0f, contraste = 0f, saturacion = 0f, calidez = 0f)
                                            }) { Text("Restablecer ajustes") }
                                        }
                                    }
                                    3 -> {
                                        Row(
                                            Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            EvFiltros.forEachIndexed { i, nombre ->
                                                FilterChip(
                                                    selected = estado.filtro == i,
                                                    onClick = { estado = estado.copy(filtro = i) },
                                                    label = { Text(nombre) }
                                                )
                                            }
                                        }
                                    }
                                    else -> {
                                        Text("Sonido", style = MaterialTheme.typography.labelLarge)
                                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                            FilterChip(
                                                selected = !estado.silencio,
                                                onClick = { estado = estado.copy(silencio = false) },
                                                label = { Text("Con sonido") }
                                            )
                                            FilterChip(
                                                selected = estado.silencio,
                                                onClick = { estado = estado.copy(silencio = true) },
                                                label = { Text("Sin sonido") }
                                            )
                                        }
                                        Text("Calidad al guardar", style = MaterialTheme.typography.labelLarge)
                                        Row(
                                            Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            val corto = minOf(inf.ancho, inf.alto)
                                            listOf("Original" to 0, "1080p" to 1080, "720p" to 720, "480p" to 480).forEach { (nombre, lado) ->
                                                if (lado == 0 || corto > lado) {
                                                    FilterChip(
                                                        selected = estado.ladoCorto == lado,
                                                        onClick = { estado = estado.copy(ladoCorto = lado) },
                                                        label = { Text(nombre) }
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        // ---- Herramientas ----
                        Surface(
                            shape = RoundedCornerShape(36.dp),
                            color = MaterialTheme.colorScheme.secondaryContainer,
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp)
                        ) {
                            Row(Modifier.fillMaxWidth().padding(6.dp)) {
                                EvHerramienta(rememberVectorPainter(EvIconos.cortar), "Cortar", modo == 0, Modifier.weight(1f)) { modo = 0 }
                                EvHerramienta(rememberVectorPainter(EvIconos.encuadre), "Encuadre", modo == 1, Modifier.weight(1f)) { modo = 1 }
                                EvHerramienta(rememberVectorPainter(EvIconos.ajustes), "Ajustes", modo == 2, Modifier.weight(1f)) { modo = 2 }
                                EvHerramienta(rememberVectorPainter(EvIconos.filtros), "Filtros", modo == 3, Modifier.weight(1f)) { modo = 3 }
                                EvHerramienta(
                                    painterResource(if (estado.silencio) R.drawable.ic_silencio else R.drawable.ic_volumen),
                                    "Salida", modo == 4, Modifier.weight(1f)
                                ) { modo = 4 }
                            }
                        }
                    }
                }

                // ---- Procesando / subiendo ----
                if (guardando) {
                    Box(
                        Modifier.fillMaxSize()
                            .background(MaterialTheme.colorScheme.scrim.copy(alpha = 0.6f))
                            .clickable(enabled = true, onClick = {}),
                        contentAlignment = Alignment.Center
                    ) {
                        Surface(
                            shape = RoundedCornerShape(28.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerHigh
                        ) {
                            Column(
                                Modifier.padding(28.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(14.dp)
                            ) {
                                Text(fase, style = MaterialTheme.typography.titleMedium)
                                if (avance in 0f..1f) {
                                    LinearWavyProgressIndicator(
                                        progress = { avance },
                                        modifier = Modifier.width(220.dp)
                                    )
                                    Text("${(avance * 100).roundToInt()} %", style = MaterialTheme.typography.labelLarge)
                                } else {
                                    LinearWavyProgressIndicator(modifier = Modifier.width(220.dp))
                                }
                                Text(
                                    "No cierres la app hasta que termine",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    if (salir) {
        AlertDialog(
            onDismissRequest = { salir = false },
            title = { Text("¿Descartar los cambios?") },
            text = { Text("Si sales ahora se perderá lo que editaste en este vídeo.") },
            confirmButton = {
                TextButton(onClick = { salir = false; cerrar() }) { Text("Descartar") }
            },
            dismissButton = {
                TextButton(onClick = { salir = false }) { Text("Seguir editando") }
            }
        )
    }
}
