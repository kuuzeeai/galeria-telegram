@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)

package com.kuzeai.galeriatelegram

import android.app.Activity
import android.content.ClipData
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import androidx.core.content.FileProvider
import java.io.File
import android.content.pm.ActivityInfo
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.MediaPlayer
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import dev.g000sha256.tdl.TdlClient
import dev.g000sha256.tdl.TdlResult
import dev.g000sha256.tdl.dto.MessageDocument
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class ItemGaleria(
    val id: Long,
    val nombre: String,
    val esVideo: Boolean,
    val miniId: Int?,
    val archivoId: Int,
    val fecha: Int,
    val mini: ByteArray?
)

private val EXT_IMG = listOf("jpg", "jpeg", "png", "webp", "gif", "heic", "heif", "bmp")
private val EXT_VID = listOf("mp4", "mov", "mkv", "webm", "3gp", "avi")

private fun nombreMes(segundos: Int): String {
    val f = DateTimeFormatter.ofPattern("MMMM yyyy", Locale("es"))
    return Instant.ofEpochSecond(segundos.toLong())
        .atZone(ZoneId.systemDefault()).format(f)
        .replaceFirstChar { it.uppercase() }
}

object Miniaturas {
    private val cache = object : LruCache<Int, Bitmap>(50 * 1024 * 1024) {
        override fun sizeOf(key: Int, value: Bitmap): Int = value.byteCount
    }

    fun vaciar() { cache.evictAll() }

    private fun decodificar(ruta: String, lado: Int): Bitmap? {
        val o = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(ruta, o)
        var s = 1
        while (o.outWidth / (s * 2) >= lado && o.outHeight / (s * 2) >= lado) s *= 2
        val o2 = BitmapFactory.Options().apply { inSampleSize = s }
        return BitmapFactory.decodeFile(ruta, o2)
    }

    suspend fun rutaArchivo(c: TdlClient, fileId: Int): String? {
        val r = c.downloadFile(
            fileId = fileId, priority = 1, offset = 0L, limit = 0L, synchronous = true
        )
        if (r !is TdlResult.Success) return null
        return r.result.local.path.ifEmpty { null }
    }

    suspend fun bitmap(c: TdlClient, fileId: Int, lado: Int, guardar: Boolean): Bitmap? {
        if (guardar) cache.get(fileId)?.let { return it }
        val ruta = rutaArchivo(c, fileId) ?: return null
        val b = withContext(Dispatchers.IO) { decodificar(ruta, lado) }
        if (b != null && guardar) cache.put(fileId, b)
        return b
    }
}

private suspend fun cargarItems(canal: Long, c: TdlClient): List<ItemGaleria> {
    c.getChat(chatId = canal)
    val lista = ArrayList<ItemGaleria>()
    var ultimo = 0L
    while (lista.size < 5000) {
        val r = c.getChatHistory(
            chatId = canal, fromMessageId = ultimo, offset = 0, limit = 100, onlyLocal = false
        )
        if (r !is TdlResult.Success) break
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
                    lista.add(
                        ItemGaleria(
                            m.id, d.fileName, vid, d.thumbnail?.file?.id,
                            d.document.id, m.date, d.minithumbnail?.data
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

private fun fechaCompleta(segundos: Int): String =
    Instant.ofEpochSecond(segundos.toLong()).atZone(ZoneId.systemDefault())
        .format(DateTimeFormatter.ofLocalizedDateTime(FormatStyle.MEDIUM).withLocale(Locale("es")))

private fun tiempo(ms: Int): String {
    val s = (ms / 1000).coerceAtLeast(0)
    return "%02d:%02d".format(s / 60, s % 60)
}

private fun Context.actividad(): Activity? {
    var c: Context? = this
    while (c is ContextWrapper) {
        if (c is Activity) return c
        c = c.baseContext
    }
    return null
}

@Composable
fun Galeria(
    modifier: Modifier = Modifier,
    elementos: List<ItemGaleria>?,
    alCargar: (List<ItemGaleria>) -> Unit,
    cuadricula: LazyGridState,
    busqueda: Boolean,
    alCerrarBusqueda: () -> Unit,
    alAjustes: () -> Unit
) {
    val ctx = LocalContext.current
    var abierto by remember { mutableStateOf<ItemGaleria?>(null) }
    var navegables by remember { mutableStateOf<List<ItemGaleria>>(emptyList()) }
    var texto by remember { mutableStateOf("") }
    var filtro by remember { mutableIntStateOf(0) }
    var favoritos by remember { mutableStateOf(Favoritos.leer(ctx)) }
    val scroll = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()
    val foco = remember { FocusRequester() }

    LaunchedEffect(Unit) {
        if (elementos == null) {
            val c = TelegramAuth.cliente
            val canal = ctx.getSharedPreferences("galeria", Context.MODE_PRIVATE)
                .getLong("canal_id", 0L)
            alCargar(if (c != null && canal != 0L) cargarItems(canal, c) else emptyList())
        }
    }
    LaunchedEffect(busqueda) {
        if (busqueda) { delay(150); runCatching { foco.requestFocus() } } else texto = ""
    }

    Column(modifier.fillMaxSize().nestedScroll(scroll.nestedScrollConnection)) {
        LargeFlexibleTopAppBar(
            title = { Text("Galería", style = MaterialTheme.typography.headlineLargeEmphasized) },
            subtitle = {
                Text(if (elementos == null) "Cargando…" else "${elementos.size} elementos")
            },
            actions = {
                FilledTonalIconButton(
                    onClick = alAjustes,
                    modifier = Modifier.padding(end = 8.dp).size(52.dp)
                ) {
                    Icon(painterResource(R.drawable.ic_ajustes), contentDescription = "Ajustes")
                }
            },
            scrollBehavior = scroll
        )
        AnimatedVisibility(visible = busqueda, enter = fadeIn() + slideInVertically(), exit = fadeOut() + slideOutVertically()) {
            TextField(
                value = texto,
                onValueChange = { texto = it },
                placeholder = { Text("Buscar en tu galería") },
                singleLine = true,
                shape = CircleShape,
                leadingIcon = { Icon(painterResource(R.drawable.ic_buscar), contentDescription = null) },
                trailingIcon = {
                    IconButton(onClick = { if (texto.isNotEmpty()) texto = "" else alCerrarBusqueda() }) {
                        Icon(painterResource(R.drawable.ic_cerrar), contentDescription = "Borrar")
                    }
                },
                colors = TextFieldDefaults.colors(
                    focusedIndicatorColor = Color.Transparent,
                    unfocusedIndicatorColor = Color.Transparent,
                    focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                    unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh
                ),
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp)
                    .focusRequester(foco)
            )
        }
        Row(
            Modifier.fillMaxWidth().horizontalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            listOf("Todo", "Fotos", "Videos", "Favoritos").forEachIndexed { i, t ->
                FilterChip(
                    selected = filtro == i,
                    onClick = { filtro = i },
                    shape = CircleShape,
                    label = { Text(t) },
                    leadingIcon = if (i == 3) {
                        { Icon(painterResource(R.drawable.ic_corazon_lleno), null, Modifier.size(18.dp)) }
                    } else null
                )
            }
        }
        Box(Modifier.fillMaxSize()) {
            if (elementos == null) {
                ContainedLoadingIndicator(modifier = Modifier.align(Alignment.Center))
            } else {
                val visibles = remember(elementos, texto, filtro, favoritos) {
                    elementos.filter {
                        (filtro == 0 || (filtro == 1 && !it.esVideo) || (filtro == 2 && it.esVideo) ||
                            (filtro == 3 && it.id in favoritos)) &&
                            (texto.isBlank() || it.nombre.contains(texto, ignoreCase = true))
                    }
                }
                if (visibles.isEmpty()) {
                    Column(
                        Modifier.align(Alignment.Center),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(16.dp)
                    ) {
                        Box(
                            Modifier.size(112.dp)
                                .background(MaterialTheme.colorScheme.secondaryContainer, MaterialShapes.Cookie9Sided.toShape()),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                painterResource(R.drawable.ic_galeria), null,
                                Modifier.size(48.dp),
                                tint = MaterialTheme.colorScheme.onSecondaryContainer
                            )
                        }
                        Text("Nada por aquí", style = MaterialTheme.typography.titleLargeEmphasized)
                    }
                } else {
                    Cuadricula(
                        lista = visibles,
                        estado = cuadricula,
                        conCarrusel = filtro == 0 && texto.isBlank() && visibles.size >= 3,
                        favoritos = favoritos
                    ) { navegables = visibles; abierto = it }
                }
            }
        }
    }
    abierto?.let { item ->
        Visor(
            item = item,
            lista = navegables,
            alCambiar = { abierto = it },
            alBorrado = { borrado ->
                val i = navegables.indexOfFirst { it.id == borrado.id }
                val resto = navegables.filter { it.id != borrado.id }
                alCargar((elementos ?: emptyList()).filter { it.id != borrado.id })
                navegables = resto
                abierto = resto.getOrNull(minOf(i, resto.lastIndex))
            },
            esFavorito = item.id in favoritos,
            alFavorito = {
                favoritos = if (item.id in favoritos) favoritos - item.id else favoritos + item.id
                Favoritos.guardar(ctx, favoritos)
            }
        ) { abierto = null }
    }
}

@Composable
private fun Cuadricula(
    lista: List<ItemGaleria>,
    estado: LazyGridState,
    conCarrusel: Boolean,
    favoritos: Set<Long>,
    alTocar: (ItemGaleria) -> Unit
) {
    val grupos = remember(lista) { lista.groupBy { nombreMes(it.fecha) } }
    LazyVerticalGrid(
        state = estado,
        columns = GridCells.Adaptive(110.dp),
        contentPadding = PaddingValues(start = 12.dp, end = 12.dp, top = 4.dp, bottom = 140.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        if (conCarrusel) {
            item(key = "carrusel", span = { GridItemSpan(maxLineSpan) }) {
                Carrusel(lista.take(8), alTocar)
            }
        }
        grupos.entries.forEachIndexed { n, (mes, items) ->
            item(key = "mes-$mes", span = { GridItemSpan(maxLineSpan) }) {
                Row(
                    Modifier.fillMaxWidth().padding(start = 4.dp, end = 4.dp, top = 16.dp, bottom = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        mes,
                        style = MaterialTheme.typography.titleLargeEmphasized,
                        modifier = Modifier.weight(1f)
                    )
                    Box(
                        Modifier.background(MaterialTheme.colorScheme.secondaryContainer, CircleShape)
                            .padding(horizontal = 12.dp, vertical = 4.dp)
                    ) {
                        Text(
                            "${items.size}",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onSecondaryContainer
                        )
                    }
                }
            }
            items(items, key = { x -> x.id }) { x ->
                Celda(x, x.id in favoritos, Modifier.animateItem()) { alTocar(x) }
            }
        }
    }
}

@Composable
private fun Carrusel(items: List<ItemGaleria>, alTocar: (ItemGaleria) -> Unit) {
    Column(Modifier.fillMaxWidth().padding(bottom = 4.dp)) {
        Text(
            "Recientes",
            style = MaterialTheme.typography.titleLargeEmphasized,
            modifier = Modifier.padding(start = 4.dp, top = 8.dp, bottom = 8.dp)
        )
        val estado = rememberCarouselState { items.size }
        HorizontalMultiBrowseCarousel(
            state = estado,
            preferredItemWidth = 260.dp,
            itemSpacing = 8.dp,
            modifier = Modifier.fillMaxWidth().height(240.dp)
        ) { i ->
            val x = items[i]
            Box(
                Modifier.fillMaxSize()
                    .maskClip(MaterialTheme.shapes.extraLarge)
                    .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                    .clickable { alTocar(x) }
            ) {
                Miniatura(x, 640, false, Modifier.fillMaxSize())
                Box(
                    Modifier.align(Alignment.BottomCenter).fillMaxWidth()
                        .background(
                            Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = 0.65f)))
                        )
                        .padding(16.dp)
                ) {
                    Text(
                        nombreMes(x.fecha),
                        style = MaterialTheme.typography.titleMedium,
                        color = Color.White,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                if (x.esVideo) InsigniaVideo(Modifier.align(Alignment.TopStart).padding(12.dp))
            }
        }
    }
}

@Composable
private fun InsigniaVideo(modifier: Modifier = Modifier) {
    Box(
        modifier.size(36.dp)
            .background(MaterialTheme.colorScheme.primaryContainer, MaterialShapes.Cookie9Sided.toShape()),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            painterResource(R.drawable.ic_play), null,
            Modifier.size(18.dp),
            tint = MaterialTheme.colorScheme.onPrimaryContainer
        )
    }
}

@Composable
private fun Miniatura(item: ItemGaleria, lado: Int, guardar: Boolean, modifier: Modifier) {
    var bmp by remember(item.id) { mutableStateOf<Bitmap?>(null) }
    val mini = remember(item.id) {
        item.mini?.let { BitmapFactory.decodeByteArray(it, 0, it.size) }
    }
    LaunchedEffect(item.id) {
        val c = TelegramAuth.cliente
        val fid = item.miniId ?: if (!item.esVideo) item.archivoId else null
        if (c != null && fid != null) bmp = Miniaturas.bitmap(c, fid, lado, guardar)
    }
    Box(modifier) {
        if (mini != null) {
            Image(mini.asImageBitmap(), null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
        }
        AnimatedVisibility(visible = bmp != null, enter = fadeIn()) {
            bmp?.let {
                Image(it.asImageBitmap(), null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
            }
        }
    }
}

@Composable
private fun Celda(item: ItemGaleria, favorito: Boolean, modifier: Modifier, alTocar: () -> Unit) {
    val fuente = remember { MutableInteractionSource() }
    val presionado by fuente.collectIsPressedAsState()
    val esc by animateFloatAsState(
        if (presionado) 0.92f else 1f,
        spring(Spring.DampingRatioMediumBouncy, Spring.StiffnessMedium), label = "esc"
    )
    val radio by animateDpAsState(
        if (presionado) 56.dp else 28.dp,
        spring(Spring.DampingRatioMediumBouncy, Spring.StiffnessMedium), label = "radio"
    )
    val entrada = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        entrada.animateTo(1f, spring(Spring.DampingRatioLowBouncy, Spring.StiffnessLow))
    }
    Box(
        modifier.aspectRatio(1f)
            .graphicsLayer {
                val e = esc * (0.8f + 0.2f * entrada.value)
                scaleX = e
                scaleY = e
                alpha = entrada.value.coerceIn(0f, 1f)
            }
            .clip(RoundedCornerShape(radio))
            .background(MaterialTheme.colorScheme.surfaceContainerHigh)
            .clickable(interactionSource = fuente, indication = null, onClick = alTocar)
    ) {
        Miniatura(item, 256, true, Modifier.fillMaxSize())
        if (item.esVideo) {
            InsigniaVideo(Modifier.align(Alignment.BottomStart).padding(8.dp))
        }
        if (favorito) {
            Icon(
                painterResource(R.drawable.ic_corazon_lleno), null,
                Modifier.align(Alignment.TopEnd).padding(8.dp).size(20.dp),
                tint = Color.White
            )
        }
    }
}

/** Copia el archivo a una carpeta temporal y abre el menú de compartir de Android. */
private suspend fun compartirArchivo(ctx: Context, item: ItemGaleria) {
    val c = TelegramAuth.cliente
    val ruta = if (c != null) Miniaturas.rutaArchivo(c, item.archivoId) else null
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

@Composable
private fun Visor(
    item: ItemGaleria,
    lista: List<ItemGaleria>,
    alCambiar: (ItemGaleria) -> Unit,
    alBorrado: (ItemGaleria) -> Unit,
    esFavorito: Boolean,
    alFavorito: () -> Unit,
    cerrar: () -> Unit
) {
    val ctx = LocalContext.current
    var bmp by remember(item.id) { mutableStateOf<Bitmap?>(null) }
    var ruta by remember(item.id) { mutableStateOf<String?>(null) }
    var fallo by remember(item.id) { mutableStateOf(false) }
    var controles by remember { mutableStateOf(true) }
    var verInfo by remember { mutableStateOf(false) }
    var menu by remember { mutableStateOf(false) }
    var rotacionFija by remember { mutableStateOf(false) }
    var confirmarBorrar by remember { mutableStateOf(false) }
    var ocupado by remember { mutableStateOf(false) }
    val alcance = rememberCoroutineScope()

    var video by remember(item.id) { mutableStateOf<VideoView?>(null) }
    var motor by remember(item.id) { mutableStateOf<MediaPlayer?>(null) }
    var reproduciendo by remember(item.id) { mutableStateOf(false) }
    var posicion by remember(item.id) { mutableIntStateOf(0) }
    var duracion by remember(item.id) { mutableIntStateOf(0) }
    var arrastrando by remember(item.id) { mutableStateOf(false) }
    var silencio by remember(item.id) { mutableStateOf(false) }

    LaunchedEffect(item.id) {
        val c = TelegramAuth.cliente
        if (c == null) { fallo = true; return@LaunchedEffect }
        if (item.esVideo) {
            ruta = Miniaturas.rutaArchivo(c, item.archivoId)
            if (ruta == null) fallo = true
        } else {
            bmp = Miniaturas.bitmap(c, item.archivoId, 2048, false)
            if (bmp == null) fallo = true
        }
    }
    LaunchedEffect(video) {
        while (true) {
            video?.let {
                reproduciendo = it.isPlaying
                if (!arrastrando) posicion = it.currentPosition
                duracion = it.duration.coerceAtLeast(0)
            }
            delay(250)
        }
    }
    DisposableEffect(item.id) {
        onDispose { Limpieza.borrar(item.archivoId) }
    }
    DisposableEffect(Unit) {
        onDispose {
            ctx.actividad()?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
        }
    }
    val entrada = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        entrada.animateTo(1f, spring(Spring.DampingRatioLowBouncy, Spring.StiffnessMediumLow))
    }
    val pronto = { Toast.makeText(ctx, "Próximamente", Toast.LENGTH_SHORT).show() }

    Dialog(
        onDismissRequest = cerrar,
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)
    ) {
        Box(
            Modifier.fillMaxSize()
                .graphicsLayer {
                    val e = 0.9f + 0.1f * entrada.value
                    scaleX = e
                    scaleY = e
                    alpha = entrada.value.coerceIn(0f, 1f)
                }
                .background(Color.Black),
            contentAlignment = Alignment.Center
        ) {
            val b = bmp
            val r = ruta
            if (fallo) {
                Text("No se pudo abrir", color = Color.White)
            } else if (b != null) {
                Image(b.asImageBitmap(), null, Modifier.fillMaxSize(), contentScale = ContentScale.Fit)
            } else if (r != null) {
                key(item.id) {
                    AndroidView(
                        modifier = Modifier.fillMaxSize(),
                        factory = { x ->
                            VideoView(x).apply {
                                setVideoPath(r)
                                setOnPreparedListener { mp ->
                                    motor = mp
                                    duracion = duration
                                    start()
                                }
                                setOnCompletionListener { reproduciendo = false }
                                video = this
                            }
                        }
                    )
                }
            } else {
                ContainedLoadingIndicator()
            }

            // Capa transparente: un toque muestra u oculta los controles;
            // deslizar a la izquierda va al siguiente archivo y a la derecha al anterior
            Box(
                Modifier.fillMaxSize()
                    .pointerInput(Unit) {
                        detectTapGestures(onTap = { controles = !controles })
                    }
                    .pointerInput(item.id, lista) {
                        val umbral = 80.dp.toPx()
                        var total = 0f
                        detectHorizontalDragGestures(
                            onDragStart = { total = 0f },
                            onDragEnd = {
                                val i = lista.indexOfFirst { it.id == item.id }
                                if (i >= 0) {
                                    if (total <= -umbral && i < lista.lastIndex) alCambiar(lista[i + 1])
                                    else if (total >= umbral && i > 0) alCambiar(lista[i - 1])
                                }
                            },
                            onDragCancel = { total = 0f },
                            onHorizontalDrag = { _, d -> total += d }
                        )
                    }
            )

            // Arriba: atrás a la izquierda, rotación y menú a la derecha
            AnimatedVisibility(
                visible = controles,
                modifier = Modifier.align(Alignment.TopCenter),
                enter = fadeIn() + slideInVertically { -it },
                exit = fadeOut() + slideOutVertically { -it }
            ) {
                Row(
                    Modifier.fillMaxWidth().statusBarsPadding().padding(horizontal = 16.dp, vertical = 12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    FilledTonalIconButton(onClick = cerrar, modifier = Modifier.size(56.dp)) {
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
                                rotacionFija = !rotacionFija
                                ctx.actividad()?.requestedOrientation =
                                    if (rotacionFija) ActivityInfo.SCREEN_ORIENTATION_LOCKED
                                    else ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
                            }) {
                                Icon(
                                    painterResource(R.drawable.ic_rotar),
                                    contentDescription = "Bloquear rotación",
                                    tint = if (rotacionFija) MaterialTheme.colorScheme.primary
                                    else MaterialTheme.colorScheme.onSecondaryContainer
                                )
                            }
                            Box {
                                IconButton(onClick = { menu = true }) {
                                    Icon(painterResource(R.drawable.ic_mas), contentDescription = "Más")
                                }
                                DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                                    DropdownMenuItem(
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
                        .padding(start = 20.dp, end = 20.dp, bottom = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    if (item.esVideo && ruta != null) {
                        Surface(
                            shape = CircleShape,
                            color = MaterialTheme.colorScheme.secondaryContainer,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                IconButton(onClick = {
                                    val v = video
                                    if (v != null) {
                                        if (v.isPlaying) { v.pause(); reproduciendo = false }
                                        else {
                                            if (duracion > 0 && posicion >= duracion - 300) v.seekTo(0)
                                            v.start(); reproduciendo = true
                                        }
                                    }
                                }) {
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
                                }) {
                                    Icon(
                                        painterResource(if (silencio) R.drawable.ic_silencio else R.drawable.ic_volumen),
                                        contentDescription = "Volumen"
                                    )
                                }
                            }
                        }
                    }
                    Surface(
                        shape = RoundedCornerShape(36.dp),
                        color = MaterialTheme.colorScheme.secondaryContainer,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            Modifier.fillMaxWidth().padding(vertical = 14.dp),
                            horizontalArrangement = Arrangement.SpaceEvenly,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            IconButton(onClick = alFavorito) {
                                Icon(
                                    painterResource(if (esFavorito) R.drawable.ic_corazon_lleno else R.drawable.ic_corazon),
                                    contentDescription = "Favorito",
                                    tint = if (esFavorito) MaterialTheme.colorScheme.primary
                                    else MaterialTheme.colorScheme.onSecondaryContainer
                                )
                            }
                            IconButton(onClick = { pronto() }) {
                                Icon(painterResource(R.drawable.ic_editar), contentDescription = "Editar")
                            }
                            IconButton(onClick = { verInfo = true }) {
                                Icon(painterResource(R.drawable.ic_info), contentDescription = "Información")
                            }
                            IconButton(
                                enabled = !ocupado,
                                onClick = {
                                    alcance.launch {
                                        ocupado = true
                                        compartirArchivo(ctx, item)
                                        ocupado = false
                                    }
                                }
                            ) {
                                Icon(painterResource(R.drawable.ic_compartir), contentDescription = "Compartir")
                            }
                            IconButton(enabled = !ocupado, onClick = { confirmarBorrar = true }) {
                                Icon(painterResource(R.drawable.ic_borrar), contentDescription = "Eliminar")
                            }
                        }
                    }
                }
            }
        }
    }

    if (confirmarBorrar) {
        AlertDialog(
            onDismissRequest = { confirmarBorrar = false },
            title = { Text("¿Eliminar de Telegram?") },
            text = {
                Text(
                    "Se borrará de tu canal de Telegram. No se puede deshacer. " +
                        "La copia que tengas en el celular no se toca."
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    confirmarBorrar = false
                    alcance.launch {
                        ocupado = true
                        val c = TelegramAuth.cliente
                        val canal = ctx.getSharedPreferences("galeria", Context.MODE_PRIVATE)
                            .getLong("canal_id", 0L)
                        val r = if (c != null && canal != 0L) {
                            c.deleteMessages(chatId = canal, messageIds = longArrayOf(item.id), revoke = true)
                        } else null
                        ocupado = false
                        if (r is TdlResult.Success) alBorrado(item)
                        else Toast.makeText(ctx, "No se pudo eliminar", Toast.LENGTH_SHORT).show()
                    }
                }) { Text("Eliminar") }
            },
            dismissButton = { TextButton(onClick = { confirmarBorrar = false }) { Text("Cancelar") } }
        )
    }

    if (verInfo) {
        AlertDialog(
            onDismissRequest = { verInfo = false },
            title = { Text("Información") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(item.nombre, style = MaterialTheme.typography.titleMedium)
                    Text("Tipo: " + if (item.esVideo) "Video" else "Foto")
                    Text("Fecha: " + fechaCompleta(item.fecha))
                }
            },
            confirmButton = { TextButton(onClick = { verInfo = false }) { Text("Cerrar") } }
        )
    }
}
