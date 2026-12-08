@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class, androidx.compose.foundation.ExperimentalFoundationApi::class)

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
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.boundsInWindow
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

@Composable
internal fun Cuadricula(
    lista: List<ItemGaleria>,
    estado: LazyGridState,
    conCarrusel: Boolean,
    favoritos: Set<Long>,
    listaCarrusel: List<ItemGaleria>? = null,
    insignias: Map<Long, String>? = null,
    cabecera: (@Composable () -> Unit)? = null,
    seleccion: Set<Long> = emptySet(),
    alSeleccionar: ((ItemGaleria) -> Unit)? = null,
    alTocar: (ItemGaleria) -> Unit
) {
    val grupos = remember(lista) { agruparPorDia(lista) }
    val hoy = remember(lista) { LocalDate.now() }
    val arrastre = rememberArrastreSeleccion(lista, estado, seleccion, alSeleccionar)
    // Posición de cada encabezado de día dentro de la cuadrícula (para la barra de salto en el tiempo)
    val previos = (if (cabecera != null) 1 else 0) + (if (conCarrusel) 1 else 0)
    val inicios = remember(grupos, previos) {
        val r = IntArray(grupos.size)
        var p = previos
        grupos.forEachIndexed { i, g ->
            r[i] = p
            p += 1 + g.items.size
        }
        r
    }
    val etiquetas = remember(grupos) { grupos.map { etiquetaMes(it.dia) } }
    ColoresDeFondo(lista, estado, if (conCarrusel) elegirDelDia(listaCarrusel ?: lista) else null)
    Box(Modifier.fillMaxSize()) {
        LazyVerticalGrid(
            state = estado,
            columns = GridCells.Fixed(4),
            modifier = Modifier.fillMaxSize().then(arrastre),
            contentPadding = PaddingValues(start = 0.dp, end = 0.dp, top = 4.dp, bottom = 140.dp),
            horizontalArrangement = Arrangement.spacedBy(2.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            // El carrusel va arriba del todo y, debajo, la cabecera (en la galería: Todo / Fotos / Videos)
            if (conCarrusel) {
                item(key = "carrusel", span = { GridItemSpan(maxLineSpan) }) {
                    Box(Modifier.padding(horizontal = 12.dp)) { Carrusel(listaCarrusel ?: lista, alTocar) }
                }
            }
            if (cabecera != null) {
                item(key = "cabecera", span = { GridItemSpan(maxLineSpan) }) {
                    Box(Modifier.padding(horizontal = 12.dp)) { cabecera() }
                }
            }
            grupos.forEach { g ->
                stickyHeader(key = "dia-${g.dia.toEpochDay()}") {
                    Row(
                        Modifier.fillMaxWidth()
                            .padding(start = 16.dp, end = 16.dp, top = 10.dp, bottom = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            tituloDia(g.dia, hoy),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold,
                            modifier = Modifier
                                .background(MaterialTheme.colorScheme.surface.copy(alpha = 0.85f), CircleShape)
                                .padding(horizontal = 12.dp, vertical = 4.dp)
                        )
                        Spacer(Modifier.weight(1f))
                        Box(
                            Modifier.background(MaterialTheme.colorScheme.secondaryContainer, CircleShape)
                                .padding(horizontal = 12.dp, vertical = 4.dp)
                        ) {
                            Text(
                                "${g.items.size}",
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.onSecondaryContainer
                            )
                        }
                    }
                }
                items(g.items, key = { x -> x.id }) { x ->
                    Celda(
                        x, x.id in favoritos, Modifier.animateItem(),
                        seleccionado = x.id in seleccion,
                        modoSeleccion = seleccion.isNotEmpty(),
                        alMantener = null,
                        insignia = insignias?.get(x.id)
                    ) {
                        if (seleccion.isNotEmpty() && alSeleccionar != null) alSeleccionar(x) else alTocar(x)
                    }
                }
            }
        }
        BarraTiempo(estado = estado, inicios = inicios, etiquetas = etiquetas)
    }
}

/**
 * 5 fotos (sin videos) que cambian cada día: primero las verticales y, dentro de ellas, las de hace
 * casi un año o más. Si hay pocas verticales, se completan con las demás para no dejar el carrusel corto.
 */
private fun elegirDelDia(lista: List<ItemGaleria>): List<ItemGaleria> {
    val limite = System.currentTimeMillis() / 1000 - 330L * 24 * 3600
    val azar = Random(LocalDate.now().toEpochDay())
    fun ordenar(fotos: List<ItemGaleria>): List<ItemGaleria> {
        val (viejos, nuevos) = fotos.partition { it.fecha <= limite }
        return viejos.shuffled(azar) + nuevos.shuffled(azar)
    }
    val (verticales, otras) = lista.filter { !it.esVideo }.ifEmpty { lista }.partition { it.vertical == true }
    return (ordenar(verticales) + ordenar(otras)).take(5)
}

@Composable
private fun Carrusel(lista: List<ItemGaleria>, alTocar: (ItemGaleria) -> Unit) {
    val items = remember(lista) { elegirDelDia(lista) }
    val n = items.size
    if (n == 0) return
    val ctx = LocalContext.current
    // Baja de antemano las 5 originales y borra las del día anterior para no ocupar espacio
    LaunchedEffect(items) {
        val c = TelegramAuth.cliente ?: return@LaunchedEffect
        items.forEach { x ->
            if (x.esVideo) x.miniId?.let { Miniaturas.bitmap(c, it, 1080, true) }
            else Miniaturas.grande(c, x.archivoId, 1080)
        }
        // Con videos no se toca la lista de originales del día: ahí solo se guardan fotos
        if (items.any { it.esVideo }) return@LaunchedEffect
        val prefs = ctx.getSharedPreferences("galeria", Context.MODE_PRIVATE)
        val hoy = items.map { it.archivoId }
        prefs.getString("carrusel_archivos", "")!!
            .split(',').mapNotNull { it.toIntOrNull() }
            .filter { it !in hoy }
            .forEach { Limpieza.borrar(it) }
        prefs.edit().putString("carrusel_archivos", hoy.joinToString(",")).apply()
    }
    val total = 10_000
    val inicio = total / 2 - (total / 2) % n
    val pager = rememberPagerState(initialPage = if (n > 1) inicio else 0) { if (n > 1) total else 1 }
    LaunchedEffect(items) {
        if (n > 1) {
            while (true) {
                delay(2000)
                if (!pager.isScrollInProgress) pager.animateScrollToPage(pager.currentPage + 1)
            }
        }
    }
    Box(Modifier.fillMaxWidth().padding(top = 8.dp, bottom = 4.dp)) {
        HorizontalPager(
            state = pager,
            pageSpacing = 8.dp,
            // casi de lado a lado: solo queda una pequeña separación con el borde
            modifier = Modifier
                .layout { medible, c ->
                    val extra = 8.dp.roundToPx()
                    val w = c.maxWidth + extra
                    val p = medible.measure(c.copy(minWidth = w, maxWidth = w))
                    layout(c.maxWidth, p.height) { p.place(-extra / 2, 0) }
                }
                .height(230.dp)
        ) { i ->
            val x = items[i % n]
            Box(
                Modifier.fillMaxSize()
                    .clip(RoundedCornerShape(28.dp))
                    .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                    .clickable { alTocar(x) }
            ) {
                ImagenGrande(x, Modifier.fillMaxSize())
                if (x.esVideo) InsigniaVideo(Modifier.align(Alignment.BottomStart).padding(16.dp))
            }
        }
    }
}

@Composable
private fun InsigniaVideo(modifier: Modifier = Modifier, lado: androidx.compose.ui.unit.Dp = 32.4.dp) {
    Box(
        modifier.size(lado)
            .background(MaterialTheme.colorScheme.primaryContainer, MaterialShapes.Cookie9Sided.toShape()),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            painterResource(R.drawable.ic_play), null,
            Modifier.size(lado / 2),
            tint = MaterialTheme.colorScheme.onPrimaryContainer
        )
    }
}

@Composable
internal fun Miniatura(item: ItemGaleria, lado: Int, guardar: Boolean, modifier: Modifier, ajustar: Boolean = false) {
    val fid = item.miniId ?: if (!item.esVideo) item.archivoId else null
    var mini by remember(item.id) { mutableStateOf(Miniaturas.miniGuardada(item.id)) }
    var img by remember(item.id) {
        mutableStateOf(
            if (guardar && fid != null) Miniaturas.cacheado(fid)?.asImageBitmap() else null
        )
    }
    LaunchedEffect(item.id) {
        val datos = item.mini
        if (mini == null && datos != null) {
            mini = withContext(Dispatchers.Default) { Miniaturas.decodificarMini(item.id, datos) }
        }
        if (img == null) {
            val c = TelegramAuth.cliente
            if (c != null && fid != null) img = Miniaturas.bitmap(c, fid, lado, guardar, ajustar)?.asImageBitmap()
        }
    }
    val alfaEntrada by animateFloatAsState(
        if (mini != null || img != null) 1f else 0f, tween(350), label = "alfaEntrada"
    )
    Box(modifier.graphicsLayer { alpha = alfaEntrada }) {
        mini?.let { Image(it, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop) }
        img?.let { Image(it, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop) }
    }
}

/** Foto del carrusel: borrosa al instante, luego la miniatura y al final la original nítida. */
@Composable
private fun ImagenGrande(item: ItemGaleria, modifier: Modifier) {
    var mini by remember(item.id) { mutableStateOf(Miniaturas.miniGuardada(item.id)) }
    var chica by remember(item.id) { mutableStateOf<ImageBitmap?>(null) }
    var grande by remember(item.id) {
        mutableStateOf(Miniaturas.grandeGuardada(item.archivoId)?.asImageBitmap())
    }
    LaunchedEffect(item.id) {
        val c = TelegramAuth.cliente ?: return@LaunchedEffect
        val datos = item.mini
        if (mini == null && datos != null) {
            mini = withContext(Dispatchers.Default) { Miniaturas.decodificarMini(item.id, datos) }
        }
        if (grande == null) {
            item.miniId?.let { chica = Miniaturas.bitmap(c, it, if (item.esVideo) 1080 else 640, true)?.asImageBitmap() }
            if (!item.esVideo) grande = Miniaturas.grande(c, item.archivoId, 1080)?.asImageBitmap()
        }
    }
    Box(modifier) {
        mini?.let { Image(it, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop) }
        chica?.let { Image(it, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop) }
        grande?.let { Image(it, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop) }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun Celda(
    item: ItemGaleria,
    favorito: Boolean,
    modifier: Modifier,
    seleccionado: Boolean = false,
    modoSeleccion: Boolean = false,
    alMantener: (() -> Unit)? = null,
    insignia: String? = null,
    alTocar: () -> Unit
) {
    val fuente = remember { MutableInteractionSource() }
    val presionado by fuente.collectIsPressedAsState()
    val esc = animateFloatAsState(
        if (presionado) 0.92f else 1f,
        spring(Spring.DampingRatioMediumBouncy, Spring.StiffnessMedium), label = "esc"
    )
    val escSel by animateFloatAsState(
        if (seleccionado) 0.86f else 1f,
        spring(Spring.DampingRatioMediumBouncy, Spring.StiffnessMedium), label = "escSel"
    )
    val radio by animateDpAsState(
        if (presionado) 32.dp else if (seleccionado) 28.dp else 16.dp,
        spring(Spring.DampingRatioMediumBouncy, Spring.StiffnessMedium), label = "radio"
    )
    DisposableEffect(item.id) { onDispose { Origen.celdas.remove(item.id) } }
    Box(
        modifier.aspectRatio(1f)
            .onGloballyPositioned { Origen.celdas[item.id] = it.boundsInWindow() }
            .graphicsLayer {
                scaleX = esc.value * escSel
                scaleY = esc.value * escSel
            }
            .clip(RoundedCornerShape(radio))
            .background(MaterialTheme.colorScheme.surfaceContainerHigh)
            .combinedClickable(
                interactionSource = fuente,
                indication = null,
                onLongClick = alMantener,
                onClick = alTocar
            )
    ) {
        // 4 columnas: la miniatura se pide del tamaño real de la celda en esta pantalla
        val lado = (LocalConfiguration.current.screenWidthDp *
            LocalContext.current.resources.displayMetrics.density / 4f).roundToInt().coerceAtLeast(96)
        Miniatura(item, lado, true, Modifier.fillMaxSize(), ajustar = true)
        if (item.esVideo) {
            InsigniaVideo(Modifier.align(Alignment.BottomStart).padding(8.dp), 28.dp)
        }
        if (favorito) {
            Icon(
                painterResource(R.drawable.ic_corazon_lleno), null,
                Modifier.align(Alignment.TopEnd).padding(8.dp).size(20.dp),
                tint = Color.White
            )
        }
        if (insignia != null) {
            // Papelera: días que le quedan; en rojo cuando faltan 3 o menos
            val urgente = (insignia.takeWhile { it.isDigit() }.toIntOrNull() ?: 0) <= 3
            Text(
                insignia,
                style = MaterialTheme.typography.labelMedium,
                color = if (urgente) MaterialTheme.colorScheme.onErrorContainer else Color.White,
                modifier = Modifier.align(Alignment.BottomEnd).padding(8.dp)
                    .background(
                        if (urgente) MaterialTheme.colorScheme.errorContainer else Color.Black.copy(alpha = 0.55f),
                        CircleShape
                    )
                    .padding(horizontal = 8.dp, vertical = 2.dp)
            )
        }
        if (modoSeleccion) {
            Box(
                Modifier.align(Alignment.TopStart).padding(8.dp).size(22.dp)
                    .background(
                        if (seleccionado) MaterialTheme.colorScheme.primary else Color.Black.copy(alpha = 0.25f),
                        CircleShape
                    )
                    .then(if (seleccionado) Modifier else Modifier.border(1.5.dp, Color.White, CircleShape)),
                contentAlignment = Alignment.Center
            ) {
                if (seleccionado) {
                    Icon(
                        painterResource(R.drawable.ic_check), null,
                        Modifier.size(14.dp),
                        tint = MaterialTheme.colorScheme.onPrimary
                    )
                }
            }
        }
    }
}
