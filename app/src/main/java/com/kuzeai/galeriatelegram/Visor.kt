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
import android.widget.ImageView
import android.graphics.ImageDecoder
import android.graphics.drawable.AnimatedImageDrawable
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
import androidx.compose.foundation.pager.VerticalPager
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
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.zIndex
import androidx.compose.foundation.gestures.detectVerticalDragGestures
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

/** GIF animado (Android 9 o más). */
@androidx.annotation.RequiresApi(28)
private fun crearVistaGif(ctx: Context, ruta: String): ImageView = ImageView(ctx).apply {
    scaleType = ImageView.ScaleType.FIT_CENTER
    try {
        val d = ImageDecoder.decodeDrawable(ImageDecoder.createSource(File(ruta)))
        setImageDrawable(d)
        (d as? AnimatedImageDrawable)?.let {
            it.repeatCount = AnimatedImageDrawable.REPEAT_INFINITE
            it.start()
        }
    } catch (e: Exception) {
    }
}

@Composable
private fun PaginaVisor(
    item: ItemGaleria,
    activa: Boolean,
    alToque: () -> Unit,
    alZoom: (Boolean) -> Unit,
    fijarVideo: (VideoView?) -> Unit,
    fijarMotor: (MediaPlayer) -> Unit,
    alCompletar: () -> Unit,
    registrar: (Int) -> Unit,
    alDobleToqueVideo: () -> Unit,
    alSaltoVideo: (Int) -> Unit,
    tactiles: Boolean,
    gestos: GestosVideo,
    bucle: Boolean,
    alAcelerar: (Boolean) -> Unit,
    alFavoritoDoble: () -> Unit
) {
    val favoritoActual by rememberUpdatedState(alFavoritoDoble)
    val ctxPagina = LocalContext.current
    val automatica = remember { Reproduccion.automatica(ctxPagina) }
    val reanudar = remember { Reproduccion.reanudar(ctxPagina) }
    val gestosActual by rememberUpdatedState(gestos)
    val dobleToqueActual by rememberUpdatedState(alDobleToqueVideo)
    val saltoActual by rememberUpdatedState(alSaltoVideo)
    val aceleradoActual by rememberUpdatedState(alAcelerar)
    var grande by remember(item.id) { mutableStateOf<Bitmap?>(null) }
    var chica by remember(item.id) { mutableStateOf<Bitmap?>(null) }
    var ruta by remember(item.id) { mutableStateOf<String?>(null) }
    var fallo by remember(item.id) { mutableStateOf(false) }
    var gifRuta by remember(item.id) { mutableStateOf<String?>(null) }
    var avance by remember(item.id) { mutableFloatStateOf(-1f) }
    var escala by remember(item.id) { mutableFloatStateOf(1f) }
    var desp by remember(item.id) { mutableStateOf(Offset.Zero) }
    var tam by remember { mutableStateOf(IntSize.Zero) }
    val mini = remember(item.id) {
        item.mini?.let { BitmapFactory.decodeByteArray(it, 0, it.size) }
    }

    // Foto: vista previa inmediata y luego la imagen completa (con una pequeña espera para no
    // cargar las que se pasan muy rápido al deslizar)
    LaunchedEffect(item.id) {
        val c = TelegramAuth.cliente
        if (c == null) { fallo = true; return@LaunchedEffect }
        val fid = item.miniId
        if (fid != null) chica = Miniaturas.bitmap(c, fid, 256, true)
        if (!item.esVideo) {
            delay(150)
            registrar(item.archivoId)
            val rutaFoto = bajarArchivo(c, item.archivoId) { avance = it }
            if (rutaFoto == null) {
                fallo = true
                return@LaunchedEffect
            }
            if (item.nombre.endsWith(".gif", ignoreCase = true) && Build.VERSION.SDK_INT >= 28) {
                gifRuta = rutaFoto
                return@LaunchedEffect
            }
            val b = Miniaturas.bitmap(c, item.archivoId, 2048, false)
            if (b == null) fallo = true else grande = b
        }
    }
    // Video: solo se descarga cuando la página queda quieta en pantalla
    LaunchedEffect(item.id, activa) {
        if (item.esVideo && activa && ruta == null) {
            val c = TelegramAuth.cliente
            if (c == null) { fallo = true; return@LaunchedEffect }
            delay(200)
            registrar(item.archivoId)
            val r = Streaming.url(c, item.archivoId) ?: bajarArchivo(c, item.archivoId) { avance = it }
            if (r == null) fallo = true else ruta = r
        }
    }
    LaunchedEffect(escala, activa) { if (activa) alZoom(escala > 1.01f) }
    // Video: al salir de su página se borra lo que se bajó (al volver se vuelve a pedir)
    LaunchedEffect(item.id, activa) {
        if (item.esVideo && !activa && ruta != null) {
            ruta = null
            avance = -1f
            Streaming.liberar(item.archivoId)
        }
    }
    DisposableEffect(item.id) {
        onDispose { if (item.esVideo) Streaming.liberar(item.archivoId) }
    }
    LaunchedEffect(activa) {
        if (!activa) { escala = 1f; desp = Offset.Zero }
    }

    Box(Modifier.fillMaxSize().onSizeChanged { tam = it }) {
        Box(
            Modifier.fillMaxSize().graphicsLayer {
                scaleX = escala
                scaleY = escala
                translationX = desp.x
                translationY = desp.y
            },
            contentAlignment = Alignment.Center
        ) {
            val g = grande
            val r = ruta
            val gif = gifRuta
            if (g != null) {
                Image(g.asImageBitmap(), null, Modifier.fillMaxSize(), contentScale = ContentScale.Fit)
            } else if (gif != null && Build.VERSION.SDK_INT >= 28) {
                key(item.id) {
                    AndroidView(
                        modifier = Modifier.fillMaxSize(),
                        factory = { x -> crearVistaGif(x, gif) },
                        onRelease = { (it.drawable as? AnimatedImageDrawable)?.stop() }
                    )
                }
            } else if (item.esVideo && activa && r != null) {
                key(item.id) {
                    AndroidView(
                        modifier = Modifier.fillMaxSize(),
                        factory = { x ->
                            VideoView(x).apply {
                                setVideoPath(r)
                                setOnPreparedListener { mp ->
                                    fijarMotor(mp)
                                    val dur = mp.duration
                                    // Videos muy cortos (como un GIF) se repiten solos
                                    mp.isLooping = bucle || dur in 1..8000
                                    val guardado = if (reanudar && dur >= Reproduccion.MIN_LARGO)
                                        Reproduccion.posicionGuardada(ctxPagina, item.id) else 0
                                    val retomar = if (guardado in 1 until dur - 10_000) guardado else 0
                                    if (retomar > 0) {
                                        seekTo(retomar)
                                        Toast.makeText(
                                            ctxPagina, "Continuando desde ${tiempo(retomar)}", Toast.LENGTH_SHORT
                                        ).show()
                                    } else if (!automatica) seekTo(1)
                                    if (automatica) start()
                                }
                                setOnCompletionListener { alCompletar() }
                                fijarVideo(this)
                            }
                        },
                        onRelease = { it.stopPlayback() }
                    )
                }
            } else {
                val previa = chica ?: mini
                if (previa != null) {
                    Image(previa.asImageBitmap(), null, Modifier.fillMaxSize(), contentScale = ContentScale.Fit)
                }
            }
        }

        // Capa de gestos: un toque muestra u oculta los controles, doble toque hace zoom,
        // pellizco amplía y, con zoom, un dedo mueve la imagen
        Box(
            Modifier.fillMaxSize()
                .pointerInput(item.id) {
                    detectTapGestures(
                        // Mantener pulsado en un video: 2x mientras se sostiene
                        onPress = {
                            if (item.esVideo && ruta != null) {
                                tryAwaitRelease()
                                aceleradoActual(false)
                            }
                        },
                        onLongPress = { if (item.esVideo && ruta != null) aceleradoActual(true) },
                        onTap = { alToque() },
                        onDoubleTap = { o ->
                            if (item.esVideo && ruta != null) {
                                val frac = o.x / tam.width.coerceAtLeast(1)
                                if (tactiles && frac < 0.33f) saltoActual(-10_000)
                                else if (tactiles && frac > 0.67f) saltoActual(10_000)
                                else dobleToqueActual()
                            }
                            else if (escala > 1f) { escala = 1f; desp = Offset.Zero } else favoritoActual()
                        }
                    )
                }
                .pointerInput(item.id) {
                    awaitEachGesture {
                        awaitFirstDown(requireUnconsumed = false)
                        do {
                            val ev = awaitPointerEvent()
                            val consumido = ev.changes.any { it.isConsumed }
                            if (!consumido) {
                                val zoom = ev.calculateZoom()
                                val pan = ev.calculatePan()
                                if (escala > 1f || ev.changes.count { it.pressed } > 1) {
                                    val nueva = (escala * zoom).coerceIn(1f, 5f)
                                    val maxX = tam.width * (nueva - 1f) / 2f
                                    val maxY = tam.height * (nueva - 1f) / 2f
                                    desp = Offset(
                                        (desp.x + pan.x).coerceIn(-maxX, maxX),
                                        (desp.y + pan.y).coerceIn(-maxY, maxY)
                                    )
                                    escala = nueva
                                    ev.changes.forEach { if (it.positionChanged()) it.consume() }
                                }
                            }
                        } while (!consumido && ev.changes.any { it.pressed })
                    }
                }
                // Solo en video: derecha = volumen, izquierda = brillo, centro = adelantar/atrasar
                .pointerInput(item.id, activa, ruta != null) {
                    if (tactiles && item.esVideo && activa && ruta != null) {
                        detectarGestosVideo(
                            habilitado = { escala <= 1f },
                            // En modo Reels las zonas de volumen y brillo son la mitad de angostas
                            anchoLateral = if (bucle) 0.165f else 0.33f,
                            alIniciar = { gestosActual.alIniciar(it) },
                            alMoverVertical = { z, d -> gestosActual.alMoverVertical(z, d) },
                            alMoverHorizontal = { gestosActual.alMoverHorizontal(it) },
                            alTerminar = { gestosActual.alTerminar() }
                        )
                    }
                }
        )

        if (fallo) {
            Text("No se pudo abrir", color = Color.White, modifier = Modifier.align(Alignment.Center))
        } else if ((item.esVideo && activa && ruta == null) || (!item.esVideo && grande == null && gifRuta == null)) {
            Column(
                Modifier.align(Alignment.BottomCenter).padding(bottom = 140.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (avance >= 0f) {
                    LinearProgressIndicator(progress = { avance }, modifier = Modifier.width(220.dp))
                    Text("${(avance * 100).toInt()} %", color = Color.White, style = MaterialTheme.typography.labelLarge)
                } else {
                    LinearProgressIndicator(modifier = Modifier.width(220.dp))
                }
            }
        }
    }
}

/** Candado que se abre con un rebote cuando se permite girar la pantalla. */
@Composable
private fun IconoCandado(abierto: Boolean, color: Color, modifier: Modifier = Modifier) {
    val p by animateFloatAsState(
        if (abierto) 1f else 0f,
        spring(Spring.DampingRatioMediumBouncy, Spring.StiffnessLow),
        label = "candado"
    )
    Canvas(modifier.size(24.dp)) {
        val u = size.width / 24f
        val cuerpo = Path().apply {
            fillType = PathFillType.EvenOdd
            addRoundRect(RoundRect(4f * u, 10f * u, 20f * u, 22f * u, CornerRadius(2.5f * u, 2.5f * u)))
            addOval(Rect(Offset(12f * u, 16f * u), 1.8f * u))
        }
        drawPath(cuerpo, color)
        val arco = Path().apply {
            moveTo(7f * u, 10f * u)
            lineTo(7f * u, 7f * u)
            arcTo(Rect(7f * u, 2f * u, 17f * u, 12f * u), 180f, 180f, false)
            lineTo(17f * u, 10f * u)
        }
        translate(top = -2.5f * u * p) {
            rotate(-32f * p, Offset(7f * u, 10f * u)) {
                drawPath(arco, color, style = Stroke(width = 2.2f * u, cap = StrokeCap.Round))
            }
        }
    }
}

@Composable
internal fun Visor(
    item: ItemGaleria,
    lista: List<ItemGaleria>,
    alBorrado: (ItemGaleria) -> Unit,
    favoritos: Set<Long>,
    alFavorito: (ItemGaleria) -> Unit,
    carpetas: Map<String, Set<Long>>,
    alAlternar: (String, ItemGaleria) -> Unit,
    alNueva: (String, ItemGaleria) -> Unit,
    cerrar: () -> Unit
) {
    val ctxVisor = LocalContext.current
    // Modo Reels (opción en Ajustes): si se abre un video, se recorre solo entre videos y vertical
    val reels = remember { Reproduccion.reels(ctxVisor) && item.esVideo }
    val navegables = remember(lista, reels) {
        if (reels) {
            val videos = lista.filter { it.esVideo }
            if (Reproduccion.reelsAleatorio(ctxVisor)) listOf(item) + videos.filter { it.id != item.id }.shuffled()
            else videos
        } else lista
    }
    VisorInterno(
        item, navegables, reels, alBorrado, favoritos, alFavorito, carpetas, alAlternar, alNueva, cerrar
    )
}

@Composable
private fun VisorInterno(
    item: ItemGaleria,
    lista: List<ItemGaleria>,
    reels: Boolean,
    alBorrado: (ItemGaleria) -> Unit,
    favoritos: Set<Long>,
    alFavorito: (ItemGaleria) -> Unit,
    carpetas: Map<String, Set<Long>>,
    alAlternar: (String, ItemGaleria) -> Unit,
    alNueva: (String, ItemGaleria) -> Unit,
    cerrar: () -> Unit
) {
    val ctx = LocalContext.current
    val horizontal = LocalConfiguration.current.orientation == Configuration.ORIENTATION_LANDSCAPE
    val tactiles = remember { Reproduccion.tactiles(ctx) }
    val alcance = rememberCoroutineScope()
    val inicial = remember { lista.indexOfFirst { it.id == item.id }.coerceAtLeast(0) }
    val pager = rememberPagerState(initialPage = inicial) { lista.size }
    val actual = lista.getOrNull(pager.settledPage) ?: item
    var zoomActivo by remember { mutableStateOf(false) }
    var controles by remember { mutableStateOf(true) }
    var verInfo by remember { mutableStateOf(false) }
    var editando by remember { mutableStateOf<ItemGaleria?>(null) }
    var menu by remember { mutableStateOf(false) }
    var girar by remember { mutableStateOf(false) }
    var porBorrar by remember { mutableStateOf<ItemGaleria?>(null) }
    var verCarpetas by remember { mutableStateOf(false) }
    var tarea by remember { mutableStateOf<String?>(null) }
    var avance by remember { mutableFloatStateOf(-1f) }

    var video by remember(actual.id) { mutableStateOf<VideoView?>(null) }
    var motor by remember(actual.id) { mutableStateOf<MediaPlayer?>(null) }
    var reproduciendo by remember(actual.id) { mutableStateOf(false) }
    var posicion by remember(actual.id) { mutableIntStateOf(0) }
    var duracion by remember(actual.id) { mutableIntStateOf(0) }
    var arrastrando by remember(actual.id) { mutableStateOf(false) }
    var silencio by remember(actual.id) { mutableStateOf(false) }
    val vistos = remember { HashSet<Int>() }
    val automatica = remember { Reproduccion.automatica(ctx) }
    var yaInicio by remember(actual.id) { mutableStateOf(false) }
    LaunchedEffect(actual.id, reproduciendo) { if (reproduciendo) yaInicio = true }

    // Mantener pulsado: reproducir a 2x mientras se sostiene
    var acelerado by remember(actual.id) { mutableStateOf(false) }
    fun acelerar(encender: Boolean) {
        val mp = motor ?: return
        if (encender == acelerado) return
        if (encender && !reproduciendo) return
        val sonaba = reproduciendo
        try {
            mp.playbackParams = mp.playbackParams.setSpeed(if (encender) 2f else 1f)
            acelerado = encender
            // Cambiar la velocidad no debe reanudar un video que ya terminó o estaba en pausa
            if (!sonaba) { video?.pause(); reproduciendo = false }
        } catch (e: Exception) {
        }
    }

    // Gestos del video (volumen / brillo / adelantar)
    val audio = remember { ctx.getSystemService(Context.AUDIO_SERVICE) as AudioManager }
    val ventanaRef = remember { arrayOfNulls<Window>(1) }
    var volumenFrac by remember { mutableFloatStateOf(0f) }
    var brilloFrac by remember { mutableFloatStateOf(-1f) }
    var indicador by remember { mutableStateOf<IndicadorGesto?>(null) }
    var gestoActivo by remember { mutableStateOf(false) }
    var zonaGesto by remember { mutableIntStateOf(-1) }
    var seekInicio by remember { mutableIntStateOf(0) }
    var seekDestino by remember { mutableIntStateOf(0) }
    var seekTotal by remember { mutableFloatStateOf(0f) }
    var seekSalto by remember { mutableIntStateOf(0) }

    // Al empezar a reproducirse un video los controles bajan; solo suben con un toque
    LaunchedEffect(actual.id, reproduciendo) {
        if (reproduciendo && tactiles) controles = false
    }
    // El aviso del gesto se quita un momento después de soltar
    LaunchedEffect(indicador, gestoActivo) {
        if (indicador != null && !gestoActivo) {
            delay(700)
            indicador = null
        }
    }

    fun gestoIniciar(zona: Int) {
        zonaGesto = zona
        gestoActivo = true
        if (zona == 2) {
            val m = audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1)
            volumenFrac = audio.getStreamVolume(AudioManager.STREAM_MUSIC).toFloat() / m
        } else if (zona == 0) {
            if (brilloFrac < 0f) brilloFrac = brilloInicial(ventanaRef[0], ctx)
        } else {
            seekInicio = posicion
            seekDestino = seekInicio
            seekTotal = 0f
            seekSalto = 0
            arrastrando = video != null && duracion > 0
        }
    }

    fun gestoVertical(zona: Int, d: Float) {
        val cambio = -d * 1.5f
        if (zona == 2) {
            volumenFrac = (volumenFrac + cambio).coerceIn(0f, 1f)
            try {
                val m = audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1)
                audio.setStreamVolume(
                    AudioManager.STREAM_MUSIC,
                    (volumenFrac * m).roundToInt().coerceIn(0, m),
                    0
                )
            } catch (e: Exception) {
            }
            indicador = IndicadorGesto("Volumen  ${(volumenFrac * 100).roundToInt()} %", volumenFrac)
        } else if (zona == 0) {
            brilloFrac = (brilloFrac + cambio).coerceIn(0.01f, 1f)
            ventanaRef[0]?.let { w ->
                val p = w.attributes
                p.screenBrightness = brilloFrac
                w.attributes = p
            }
            indicador = IndicadorGesto("Brillo  ${(brilloFrac * 100).roundToInt()} %", brilloFrac)
        }
    }

    fun gestoHorizontal(d: Float) {
        if (!arrastrando || duracion <= 0) return
        seekTotal += d
        val rango = minOf(duracion, 120_000).toFloat()
        val bruto = seekInicio + seekTotal * rango
        val holgura = 0.6f * rango
        seekSalto = when {
            bruto > duracion + holgura && pager.settledPage < lista.lastIndex -> 1
            bruto < -holgura && pager.settledPage > 0 -> -1
            else -> 0
        }
        seekDestino = bruto.coerceIn(0f, duracion.toFloat()).toInt()
        posicion = seekDestino
        val dif = (seekDestino - seekInicio) / 1000
        val texto = when (seekSalto) {
            1 -> "Siguiente  ›"
            -1 -> "‹  Anterior"
            else -> "${tiempo(seekDestino)} / ${tiempo(duracion)}   (${if (dif >= 0) "+" else "-"}${abs(dif)} s)"
        }
        indicador = IndicadorGesto(texto, null)
    }

    fun gestoTerminar() {
        gestoActivo = false
        if (zonaGesto == 1 && arrastrando) {
            val salto = seekSalto
            if (salto != 0) {
                val destino = pager.settledPage + salto
                alcance.launch { pager.animateScrollToPage(destino) }
            } else {
                video?.seekTo(seekDestino)
            }
            arrastrando = false
        }
        zonaGesto = -1
    }

    // La posición se lee fuera del hilo de la pantalla: en videos largos el reproductor puede tardar
    // en contestar (por ejemplo al saltar a un minuto que aún no se ha bajado) y así no se traba el toque
    val recordar = remember { Reproduccion.reanudar(ctx) }
    LaunchedEffect(video) {
        val v = video ?: return@LaunchedEffect
        val idVideo = actual.id
        var ultimoGuardado = 0L
        var guardadoEnPausa = false
        while (true) {
            val datos = withContext(Dispatchers.Default) {
                try { intArrayOf(if (v.isPlaying) 1 else 0, v.currentPosition, v.duration) } catch (e: Exception) { null }
            }
            if (datos != null) {
                reproduciendo = datos[0] == 1
                if (!arrastrando) posicion = datos[1]
                duracion = datos[2].coerceAtLeast(0)
                if (recordar && duracion >= Reproduccion.MIN_LARGO && !arrastrando) {
                    val ahora = System.currentTimeMillis()
                    if (reproduciendo) {
                        guardadoEnPausa = false
                        if (ahora - ultimoGuardado >= 5000) {
                            Reproduccion.guardarPosicion(ctx, idVideo, posicion, duracion)
                            ultimoGuardado = ahora
                        }
                    } else if (!guardadoEnPausa) {
                        Reproduccion.guardarPosicion(ctx, idVideo, posicion, duracion)
                        guardadoEnPausa = true
                    }
                }
            }
            delay(250)
        }
    }
    LaunchedEffect(Unit) {
        ctx.actividad()?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_LOCKED
    }
    DisposableEffect(Unit) {
        onDispose {
            vistos.toList().forEach { Limpieza.borrar(it) }
            ctx.actividad()?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
        }
    }
    val entrada = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        entrada.animateTo(1f, spring(Spring.DampingRatioNoBouncy, Spring.StiffnessMediumLow))
    }
    var arrastreY by remember { mutableFloatStateOf(0f) }
    var corazon by remember { mutableIntStateOf(0) }
    var saliendo by remember { mutableStateOf(false) }
    val salir: () -> Unit = {
        if (!saliendo) {
            saliendo = true
            video?.pause()
            alcance.launch { entrada.animateTo(0f, tween(220)); cerrar() }
        }
    }

    Dialog(
        onDismissRequest = salir,
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)
    ) {
        ventanaRef[0] = (LocalView.current.parent as? DialogWindowProvider)?.window
        SideEffect {
            ventanaRef[0]?.setDimAmount(0f)
            ventanaRef[0]?.setWindowAnimations(0)
        }
        Box(
            Modifier.fillMaxSize()
                .drawBehind {
                    val caida = (arrastreY / size.height * 2f).coerceIn(0f, 1f)
                    drawRect(Color.Black, alpha = entrada.value.coerceIn(0f, 1f) * (1f - caida))
                }
                .pointerInput(actual.id, zoomActivo) {
                    if (!actual.esVideo && !zoomActivo) detectVerticalDragGestures(
                        onDragEnd = {
                            if (arrastreY > size.height * 0.15f) salir() else arrastreY = 0f
                        },
                        onDragCancel = { arrastreY = 0f }
                    ) { cambio, d ->
                        cambio.consume()
                        arrastreY = (arrastreY + d).coerceAtLeast(0f)
                    }
                }
                .graphicsLayer {
                    val t = entrada.value.coerceIn(0f, 1f)
                    val celda = Origen.celdas[actual.id]
                    val chica = if (celda != null) celda.width / size.width else 0.85f
                    val achique = 1f - (arrastreY / size.height).coerceIn(0f, 0.3f)
                    scaleX = (chica + (1f - chica) * t) * achique
                    scaleY = scaleX
                    if (celda != null) {
                        translationX = (celda.center.x - size.width / 2f) * (1f - t)
                        translationY = (celda.center.y - size.height / 2f) * (1f - t)
                    }
                    translationY += arrastreY * t
                    alpha = (t * 2f).coerceAtMost(1f)
                },
            contentAlignment = Alignment.Center
        ) {
            CorazonGrande(corazon, Modifier.align(Alignment.Center).zIndex(5f))
            val pagina: @Composable (Int) -> Unit = { p ->
                val x = lista.getOrNull(p)
                if (x != null) {
                    PaginaVisor(
                        item = x,
                        activa = p == pager.settledPage,
                        alToque = { controles = !controles },
                        alZoom = { zoomActivo = it },
                        fijarVideo = { video = it },
                        fijarMotor = { motor = it },
                        alCompletar = { reproduciendo = false },
                        registrar = { vistos.add(it) },
                        alDobleToqueVideo = {
                            val v = video
                            if (v != null) {
                                if (reproduciendo) { v.pause(); reproduciendo = false }
                                else {
                                    if (duracion > 0 && posicion >= duracion - 300) v.seekTo(0)
                                    v.start(); reproduciendo = true
                                }
                            }
                        },
                        alSaltoVideo = { delta ->
                            val v = video
                            if (v != null && duracion > 0) {
                                val destino = (posicion + delta).coerceIn(0, duracion)
                                v.seekTo(destino)
                                posicion = destino
                                indicador = IndicadorGesto(
                                    if (delta > 0) "+10 s  ›››" else "‹‹‹  -10 s", null
                                )
                            }
                        },
                        tactiles = tactiles,
                        gestos = GestosVideo(
                            alIniciar = { gestoIniciar(it) },
                            alMoverVertical = { z, d -> gestoVertical(z, d) },
                            alMoverHorizontal = { gestoHorizontal(it) },
                            alTerminar = { gestoTerminar() }
                        ),
                        bucle = reels,
                        alAcelerar = { acelerar(it) },
                        alFavoritoDoble = {
                            if (x.id !in favoritos) alFavorito(x)
                            corazon++
                        }
                    )
                }
            
            }
            if (reels) {
                VerticalPager(
                    state = pager,
                    modifier = Modifier.fillMaxSize(),
                    beyondViewportPageCount = 1,
                    userScrollEnabled = !zoomActivo,
                    key = { lista.getOrNull(it)?.id ?: it }
                ) { p -> pagina(p) }
            } else {
                HorizontalPager(
                    state = pager,
                    modifier = Modifier.fillMaxSize(),
                    beyondViewportPageCount = 1,
                    userScrollEnabled = !zoomActivo,
                    key = { lista.getOrNull(it)?.id ?: it }
                ) { p -> pagina(p) }
            }

            // Aviso de volumen / brillo / posición mientras se hace el gesto
            indicador?.let { ind ->
                Column(
                    Modifier.align(Alignment.TopCenter).statusBarsPadding().padding(top = 72.dp)
                        .clip(RoundedCornerShape(20.dp))
                        .background(Color.Black.copy(alpha = 0.65f))
                        .padding(horizontal = 20.dp, vertical = 12.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(ind.texto, color = Color.White, style = MaterialTheme.typography.titleMedium)
                    ind.progreso?.let { p ->
                        LinearProgressIndicator(progress = { p }, modifier = Modifier.width(140.dp))
                    }
                }
            }

            if (acelerado) {
                Text(
                    "2×  ››",
                    color = Color.White,
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.align(Alignment.TopCenter).statusBarsPadding().padding(top = 24.dp)
                        .clip(RoundedCornerShape(20.dp))
                        .background(Color.Black.copy(alpha = 0.65f))
                        .padding(horizontal = 16.dp, vertical = 8.dp)
                )
            }

            // Arriba: atrás a la izquierda, rotación y menú a la derecha
            AnimatedVisibility(
                visible = controles && !horizontal,
                modifier = Modifier.align(Alignment.TopCenter),
                enter = fadeIn() + slideInVertically { -it },
                exit = fadeOut() + slideOutVertically { -it }
            ) {
                Row(
                    Modifier.fillMaxWidth().statusBarsPadding().padding(horizontal = 16.dp, vertical = 12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    FilledTonalIconButton(onClick = salir, modifier = Modifier.size(56.dp)) {
                        Icon(painterResource(R.drawable.ic_atras), contentDescription = "Atrás")
                    }
                    Surface(
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.secondaryContainer
                    ) {
                        Row(
                            Modifier.padding(horizontal = 6.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            IconButton(onClick = {
                                girar = !girar
                                ctx.actividad()?.requestedOrientation =
                                    if (girar) ActivityInfo.SCREEN_ORIENTATION_SENSOR
                                    else ActivityInfo.SCREEN_ORIENTATION_LOCKED
                            }) {
                                IconoCandado(
                                    abierto = girar,
                                    color = if (girar) MaterialTheme.colorScheme.primary
                                    else MaterialTheme.colorScheme.onSecondaryContainer
                                )
                            }
                            Box {
                                IconButton(onClick = { menu = true }) {
                                    Icon(painterResource(R.drawable.ic_mas), contentDescription = "Más")
                                }
                                MenuVisorExpresivo(menu, { menu = false }) {
                                    ItemMenuExpresivo(
                                        text = { Text("Agregar al álbum") },
                                        leadingIcon = { Icon(painterResource(R.drawable.ic_almacen), null) },
                                        onClick = { menu = false; verCarpetas = true }
                                    )
                                    if (!actual.esVideo) {
                                        ItemMenuExpresivo(
                                            text = { Text("Fondo de pantalla") },
                                            leadingIcon = { Icon(painterResource(R.drawable.ic_galeria), null) },
                                            onClick = {
                                                menu = false
                                                val objetivo = actual
                                                alcance.launch { ponerFondoDePantalla(ctx, objetivo) }
                                            }
                                        )
                                    }
                                    ItemMenuExpresivo(
                                        text = { Text("Información") },
                                        leadingIcon = { Icon(painterResource(R.drawable.ic_info), null) },
                                        onClick = { menu = false; verInfo = true }
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Abajo: reproductor (solo video) y barra de acciones
            AnimatedVisibility(
                visible = controles,
                modifier = Modifier.align(Alignment.BottomCenter),
                enter = fadeIn() + slideInVertically { it },
                exit = fadeOut() + slideOutVertically { it }
            ) {
                Column(
                    Modifier.fillMaxWidth().navigationBarsPadding()
                        .padding(bottom = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    if (tactiles && actual.esVideo && video != null && duracion > 0) {
                        BarraVideo(
                            progreso = posicion.toFloat() / duracion,
                            alMover = { f ->
                                arrastrando = true
                                gestoActivo = true
                                posicion = (f * duracion).toInt()
                                indicador = IndicadorGesto("${tiempo(posicion)} / ${tiempo(duracion)}", null)
                            },
                            alSoltar = { f ->
                                video?.seekTo((f * duracion).toInt())
                                arrastrando = false
                                gestoActivo = false
                            }
                        )
                    }
                    if (!tactiles && actual.esVideo && video != null) {
                        Surface(
                            shape = CircleShape,
                            color = MaterialTheme.colorScheme.secondaryContainer,
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp)
                        ) {
                            Row(
                                Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                IconButton(onClick = {
                                    val v = video
                                    if (v != null) {
                                        if (reproduciendo) { v.pause(); reproduciendo = false }
                                        else {
                                            if (duracion > 0 && posicion >= duracion - 300) v.seekTo(0)
                                            v.start(); reproduciendo = true
                                        }
                                    }
                                }, modifier = Modifier.size(40.dp)) {
                                    Icon(
                                        painterResource(if (reproduciendo) R.drawable.ic_pausa else R.drawable.ic_play),
                                        contentDescription = if (reproduciendo) "Pausar" else "Reproducir"
                                    )
                                }
                                Text(tiempo(posicion), style = MaterialTheme.typography.labelMedium)
                                Slider(
                                    value = posicion.toFloat().coerceIn(0f, maxOf(duracion, 1).toFloat()),
                                    onValueChange = { arrastrando = true; posicion = it.toInt() },
                                    onValueChangeFinished = {
                                        video?.seekTo(posicion)
                                        arrastrando = false
                                    },
                                    valueRange = 0f..maxOf(duracion, 1).toFloat(),
                                    modifier = Modifier.weight(1f).padding(horizontal = 8.dp)
                                )
                                Text(tiempo(duracion), style = MaterialTheme.typography.labelMedium)
                                IconButton(onClick = {
                                    silencio = !silencio
                                    val v = if (silencio) 0f else 1f
                                    motor?.setVolume(v, v)
                                }, modifier = Modifier.size(40.dp)) {
                                    Icon(
                                        painterResource(if (silencio) R.drawable.ic_silencio else R.drawable.ic_volumen),
                                        contentDescription = "Volumen"
                                    )
                                }
                            }
                        }
                    }
                    if (!horizontal) {
                    Surface(
                        shape = RoundedCornerShape(36.dp),
                        color = MaterialTheme.colorScheme.secondaryContainer,
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp)
                    ) {
                        val esFavorito = actual.id in favoritos
                        Row(
                            Modifier.fillMaxWidth().padding(vertical = 8.dp),
                            horizontalArrangement = Arrangement.SpaceEvenly,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            IconButton(onClick = { alFavorito(actual) }, modifier = Modifier.size(40.dp)) {
                                Icon(
                                    painterResource(if (esFavorito) R.drawable.ic_corazon_lleno else R.drawable.ic_corazon),
                                    contentDescription = "Favorito",
                                    modifier = Modifier.size(22.dp),
                                    tint = if (esFavorito) MaterialTheme.colorScheme.primary
                                    else MaterialTheme.colorScheme.onSecondaryContainer
                                )
                            }
                            IconButton(
                                enabled = tarea == null,
                                modifier = Modifier.size(40.dp),
                                onClick = {
                                    val objetivo = actual
                                    alcance.launch {
                                        tarea = "Descargando"
                                        avance = 0f
                                        val ok = guardarEnTelefono(ctx, objetivo) { avance = it }
                                        tarea = null
                                        Toast.makeText(
                                            ctx,
                                            when {
                                                ok -> "Guardado en el teléfono (TeleGalería)"
                                                Build.VERSION.SDK_INT < 29 -> "Necesita Android 10 o superior"
                                                else -> "No se pudo descargar"
                                            },
                                            Toast.LENGTH_SHORT
                                        ).show()
                                    }
                                }
                            ) {
                                Icon(painterResource(R.drawable.ic_descargar), contentDescription = "Descargar", modifier = Modifier.size(22.dp))
                            }
                            IconButton(
                                enabled = tarea == null,
                                onClick = { if (actual.esVideo) { video?.pause(); reproduciendo = false }; editando = actual },
                                modifier = Modifier.size(40.dp)
                            ) {
                                Icon(painterResource(R.drawable.ic_editar), contentDescription = "Editar", modifier = Modifier.size(22.dp))
                            }
                            IconButton(
                                enabled = tarea == null,
                                modifier = Modifier.size(40.dp),
                                onClick = {
                                    val objetivo = actual
                                    alcance.launch {
                                        tarea = "Preparando"
                                        avance = 0f
                                        compartirArchivo(ctx, objetivo) { avance = it }
                                        tarea = null
                                    }
                                }
                            ) {
                                Icon(painterResource(R.drawable.ic_compartir), contentDescription = "Compartir", modifier = Modifier.size(22.dp))
                            }
                            IconButton(enabled = tarea == null, onClick = { porBorrar = actual }, modifier = Modifier.size(40.dp)) {
                                Icon(painterResource(R.drawable.ic_borrar), contentDescription = "Eliminar", modifier = Modifier.size(22.dp))
                            }
                        }
                    }
                    }
                }
            }

            // Con la reproducción automática desactivada: botón grande para iniciar el video
            if (!automatica && actual.esVideo && video != null && !yaInicio && !reproduciendo) {
                Box(
                    Modifier.align(Alignment.Center).size(76.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.primaryContainer)
                        .clickable {
                            video?.start()
                            reproduciendo = true
                        },
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        painterResource(R.drawable.ic_play), contentDescription = "Reproducir",
                        modifier = Modifier.size(36.dp),
                        tint = MaterialTheme.colorScheme.onPrimaryContainer
                    )
                }
            }

            // Barra de progreso de descargar / compartir
            tarea?.let { t ->
                Surface(
                    shape = RoundedCornerShape(28.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    modifier = Modifier.align(Alignment.Center).padding(32.dp).fillMaxWidth(0.8f)
                ) {
                    Column(Modifier.padding(24.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Text(
                            if (avance >= 0f) "$t… ${(avance * 100).toInt()} %" else "$t…",
                            style = MaterialTheme.typography.titleMedium
                        )
                        if (avance >= 0f) {
                            LinearProgressIndicator(progress = { avance }, modifier = Modifier.fillMaxWidth())
                        } else {
                            LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                        }
                    }
                }
            }
        }
    }

    porBorrar?.let { objetivo ->
        AlertDialog(
            onDismissRequest = { porBorrar = null },
            title = { Text("¿Mover a la papelera?") },
            text = {
                Text(
                    "Dejará de verse en la galería. Puedes restaurarlo desde Ajustes > Papelera; " +
                        "a los 30 días se borra solo de tu canal de Telegram."
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    porBorrar = null
                    Papelera.enviar(ctx, listOf(objetivo.id))
                    alBorrado(objetivo)
                    Toast.makeText(ctx, "Movido a la papelera", Toast.LENGTH_SHORT).show()
                }) { Text("Mover") }
            },
            dismissButton = { TextButton(onClick = { porBorrar = null }) { Text("Cancelar") } }
        )
    }

    if (verCarpetas) {
        var nueva by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { verCarpetas = false },
            title = { Text("Agregar al álbum") },
            text = {
                Column(
                    Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    if (carpetas.isEmpty()) {
                        Text("Aún no tienes álbumes. Crea el primero aquí abajo.")
                    }
                    carpetas.keys.forEach { nombre ->
                        val dentro = actual.id in (carpetas[nombre] ?: emptySet())
                        Row(
                            Modifier.fillMaxWidth().clickable { alAlternar(nombre, actual) },
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Checkbox(checked = dentro, onCheckedChange = { alAlternar(nombre, actual) })
                            Text(nombre)
                        }
                    }
                    OutlinedTextField(
                        value = nueva,
                        onValueChange = { nueva = it },
                        singleLine = true,
                        label = { Text("Crear álbum") },
                        modifier = Modifier.fillMaxWidth().padding(top = 8.dp)
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    if (nueva.isNotBlank()) {
                        alNueva(nueva.trim(), actual)
                        nueva = ""
                    } else {
                        verCarpetas = false
                    }
                }) { Text(if (nueva.isBlank()) "Listo" else "Crear y agregar") }
            },
            dismissButton = { TextButton(onClick = { verCarpetas = false }) { Text("Cerrar") } }
        )
    }

    editando?.let { objetivo ->
        if (objetivo.esVideo) EditorVideo(item = objetivo, cerrar = { editando = null }) else EditorFoto(item = objetivo, cerrar = { editando = null })
    }

    if (verInfo) {
        AlertDialog(
            onDismissRequest = { verInfo = false },
            title = { Text("Información") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(actual.nombre, style = MaterialTheme.typography.titleMedium)
                    Text("Tipo: " + if (actual.esVideo) "Video" else "Foto")
                    Text("Fecha: " + fechaCompleta(actual.fecha))
                }
            },
            confirmButton = { TextButton(onClick = { verInfo = false }) { Text("Cerrar") } }
        )
    }
}
