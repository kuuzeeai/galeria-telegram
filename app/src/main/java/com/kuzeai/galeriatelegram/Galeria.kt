@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)

package com.kuzeai.galeriatelegram

import android.app.Activity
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
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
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
    val ratio: Float = 1f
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
    private val cacheGrandes = object : LruCache<Int, Bitmap>(40 * 1024 * 1024) {
        override fun sizeOf(key: Int, value: Bitmap): Int = value.byteCount
    }
    private val cacheNitidas = object : LruCache<Int, Bitmap>(32 * 1024 * 1024) {
        override fun sizeOf(key: Int, value: Bitmap): Int = value.byteCount
    }
    private val cacheMinis = LruCache<Long, ImageBitmap>(3000)
    private val limite = Semaphore(3)

    fun vaciar() { cache.evictAll(); cacheGrandes.evictAll(); cacheNitidas.evictAll(); cacheMinis.evictAll() }

    fun nitidaGuardada(fileId: Int): Bitmap? = cacheNitidas.get(fileId)

    fun grandeGuardada(fileId: Int): Bitmap? = cacheGrandes.get(fileId)

    fun cacheado(fileId: Int): Bitmap? = cache.get(fileId)

    fun miniGuardada(id: Long): ImageBitmap? = cacheMinis.get(id)

    fun decodificarMini(id: Long, datos: ByteArray): ImageBitmap? {
        cacheMinis.get(id)?.let { return it }
        val b = BitmapFactory.decodeByteArray(datos, 0, datos.size)?.asImageBitmap()
        if (b != null) cacheMinis.put(id, b)
        return b
    }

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

    /** Foto original reducida al tamaño de la pantalla (no se guarda ningún archivo reducido). */
    suspend fun grande(c: TdlClient, fileId: Int, lado: Int): Bitmap? {
        cacheGrandes.get(fileId)?.let { return it }
        val ruta = rutaArchivo(c, fileId) ?: return null
        val b = limite.withPermit { withContext(Dispatchers.IO) { decodificar(ruta, lado) } }
        if (b != null) cacheGrandes.put(fileId, b)
        return b
    }

    /** Foto original reducida a ~900 px por el lado largo, para los cuadros grandes del mosaico. */
    suspend fun nitida(c: TdlClient, fileId: Int, maxLado: Int): Bitmap? {
        cacheNitidas.get(fileId)?.let { return it }
        val ruta = rutaArchivo(c, fileId) ?: return null
        val b = limite.withPermit {
            withContext(Dispatchers.IO) {
                val o = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                BitmapFactory.decodeFile(ruta, o)
                var sm = 1
                while (maxOf(o.outWidth, o.outHeight) / (sm * 2) >= maxLado) sm *= 2
                BitmapFactory.decodeFile(ruta, BitmapFactory.Options().apply { inSampleSize = sm })
            }
        }
        if (b != null) cacheNitidas.put(fileId, b)
        return b
    }

    suspend fun bitmap(c: TdlClient, fileId: Int, lado: Int, guardar: Boolean): Bitmap? {
        if (guardar) cache.get(fileId)?.let { return it }
        val ruta = rutaArchivo(c, fileId) ?: return null
        val b = limite.withPermit { withContext(Dispatchers.IO) { decodificar(ruta, lado) } }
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
                            d.document.id, m.date, d.minithumbnail?.data,
                            (d.minithumbnail?.let { t -> if (t.height > 0) t.width.toFloat() / t.height else 1f } ?: 1f)
                                .coerceIn(0.6f, 1.8f)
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
private fun CabeceraGaleria(
    subtitulo: String,
    filtro: Int,
    alFiltrar: (Int) -> Unit,
    alAjustes: () -> Unit
) {
    Column(Modifier.fillMaxWidth()) {
        Row(
            Modifier.fillMaxWidth().padding(start = 4.dp, top = 40.dp),
            verticalAlignment = Alignment.Top
        ) {
            Column(Modifier.weight(1f)) {
                Text("Galería", style = MaterialTheme.typography.headlineLargeEmphasized)
                Text(
                    subtitulo,
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            FilledTonalIconButton(onClick = alAjustes, modifier = Modifier.size(52.dp)) {
                Icon(painterResource(R.drawable.ic_ajustes), contentDescription = "Ajustes")
            }
        }
        Row(
            Modifier.fillMaxWidth().horizontalScroll(rememberScrollState())
                .padding(start = 4.dp, end = 4.dp, top = 16.dp, bottom = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            listOf("Todo", "Fotos", "Videos").forEachIndexed { i, t ->
                FilterChip(
                    selected = filtro == i,
                    onClick = { alFiltrar(i) },
                    shape = CircleShape,
                    label = { Text(t) }
                )
            }
        }
    }
}

@Composable
fun Galeria(
    modifier: Modifier = Modifier,
    elementos: List<ItemGaleria>?,
    alCargar: (List<ItemGaleria>) -> Unit,
    cuadricula: LazyGridState,
    busqueda: Boolean,
    alCerrarBusqueda: () -> Unit,
    alAjustes: () -> Unit,
    favoritos: Set<Long>,
    alFavorito: (ItemGaleria) -> Unit,
    albumes: Map<String, Set<Long>>,
    guardarAlbumes: (Map<String, Set<Long>>) -> Unit
) {
    val ctx = LocalContext.current
    var abierto by remember { mutableStateOf<ItemGaleria?>(null) }
    var navegables by remember { mutableStateOf<List<ItemGaleria>>(emptyList()) }
    var texto by remember { mutableStateOf("") }
    var filtro by remember { mutableIntStateOf(0) }
    val foco = remember { FocusRequester() }
    val etiquetasVersion by Etiquetado.version.collectAsState()
    val analizando by Etiquetado.pendientes.collectAsState()

    LaunchedEffect(elementos) {
        val cl = TelegramAuth.cliente
        if (cl != null && elementos != null && elementos.isNotEmpty()) Etiquetado.procesar(ctx, cl, elementos)
    }

    LaunchedEffect(Unit) {
        if (elementos == null) {
            val c = TelegramAuth.cliente
            val canal = if (c != null) buscarCanalExistente(ctx, c) ?: 0L else 0L
            alCargar(if (c != null && canal != 0L) cargarItems(canal, c) else emptyList())
        }
    }
    LaunchedEffect(busqueda) {
        if (busqueda) { delay(150); runCatching { foco.requestFocus() } } else texto = ""
    }

    Column(modifier.fillMaxSize()) {
        Spacer(
            Modifier.fillMaxWidth()
                .windowInsetsTopHeight(WindowInsets.statusBars)
                .background(MaterialTheme.colorScheme.surface)
        )
        AnimatedVisibility(visible = busqueda, enter = fadeIn() + slideInVertically(), exit = fadeOut() + slideOutVertically()) {
            TextField(
                value = texto,
                onValueChange = { texto = it },
                placeholder = { Text(if (analizando > 0) "Buscar en tu galería (analizando $analizando)" else "Buscar en tu galería") },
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
        Box(Modifier.fillMaxSize()) {
            val cabecera: @Composable () -> Unit = {
                CabeceraGaleria(
                    subtitulo = if (elementos == null) "Cargando…" else "${elementos.size} elementos",
                    filtro = filtro,
                    alFiltrar = { filtro = it },
                    alAjustes = alAjustes
                )
            }
            if (elementos == null) {
                Column(Modifier.fillMaxSize()) {
                    cabecera()
                    Box(Modifier.weight(1f).fillMaxWidth()) {
                        ContainedLoadingIndicator(modifier = Modifier.align(Alignment.Center))
                    }
                }
            } else {
                val visibles = remember(elementos, texto, filtro, etiquetasVersion) {
                    elementos.filter {
                        (filtro == 0 || (filtro == 1 && !it.esVideo) || (filtro == 2 && it.esVideo)) &&
                            (texto.isBlank() || it.nombre.contains(texto, ignoreCase = true) || Etiquetado.coincide(it.id, texto))
                    }
                }
                if (visibles.isEmpty()) {
                    Column(Modifier.fillMaxSize()) {
                        cabecera()
                        Box(Modifier.weight(1f).fillMaxWidth()) {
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
                        }
                    }
                } else {
                    Cuadricula(
                        lista = visibles,
                        estado = cuadricula,
                        conCarrusel = filtro == 0 && texto.isBlank() && visibles.size >= 3,
                        favoritos = favoritos,
                        cabecera = cabecera
                    ) { navegables = visibles; abierto = it }
                }
            }
        }
    }
    abierto?.let { item ->
        Visor(
            item = item,
            lista = navegables,
            alBorrado = { borrado ->
                val i = navegables.indexOfFirst { it.id == borrado.id }
                val resto = navegables.filter { it.id != borrado.id }
                alCargar((elementos ?: emptyList()).filter { it.id != borrado.id })
                navegables = resto
                abierto = resto.getOrNull(minOf(i, resto.lastIndex))
            },
            favoritos = favoritos,
            alFavorito = alFavorito,
            carpetas = albumes,
            alAlternar = { nombre, x ->
                val dentro = albumes[nombre] ?: emptySet()
                guardarAlbumes(albumes + (nombre to (if (x.id in dentro) dentro - x.id else dentro + x.id)))
            },
            alNueva = { nombre, x ->
                guardarAlbumes(albumes + (nombre to ((albumes[nombre] ?: emptySet()) + x.id)))
            }
        ) { abierto = null }
    }
}

private enum class TipoBloque { TRES, GRANDE_IZQ, GRANDE_DER, ANCHO, DOS, ALTA_IZQ, ALTA_DER }

private class BloqueFotos(val tipo: TipoBloque, val items: List<ItemGaleria>, val aspecto: Float = 1.4f)

/** Mezcla bloques como Google Fotos. El resultado es siempre el mismo para las mismas fotos. */
private fun armarBloques(items: List<ItemGaleria>): List<BloqueFotos> {
    val out = ArrayList<BloqueFotos>()
    var i = 0
    var anteriorGrande = true
    while (i < items.size) {
        val resto = items.size - i
        // los ids de Telegram son multiplos de 2^20: se descartan esos bits antes de mezclar
        val azar = kotlin.random.Random(((items[i].id ushr 20) * 7919L) + 13L)
        val r = azar.nextInt(100)
        var tipo = when {
            anteriorGrande -> if (r < 25) TipoBloque.DOS else TipoBloque.TRES
            r < 22 -> TipoBloque.TRES
            r < 36 -> TipoBloque.GRANDE_IZQ
            r < 50 -> TipoBloque.GRANDE_DER
            r < 62 -> TipoBloque.ANCHO
            r < 74 -> TipoBloque.DOS
            r < 87 -> TipoBloque.ALTA_IZQ
            else -> TipoBloque.ALTA_DER
        }
        val necesita = when (tipo) {
            TipoBloque.ANCHO -> 1
            TipoBloque.DOS -> 2
            TipoBloque.TRES -> 1
            TipoBloque.GRANDE_IZQ, TipoBloque.GRANDE_DER -> 3
            else -> 5
        }
        if (resto < necesita) tipo = if (resto >= 2) TipoBloque.DOS else TipoBloque.TRES
        val n = when (tipo) {
            TipoBloque.ANCHO -> 1
            TipoBloque.DOS -> 2
            TipoBloque.TRES -> minOf(3, resto)
            TipoBloque.GRANDE_IZQ, TipoBloque.GRANDE_DER -> 3
            else -> 5
        }
        val aspecto = listOf(1.0f, 1.4f, 1.8f)[azar.nextInt(3)]
        out.add(BloqueFotos(tipo, items.subList(i, i + n), aspecto))
        anteriorGrande = tipo != TipoBloque.TRES && tipo != TipoBloque.DOS
        i += n
    }
    return out
}

@Composable
private fun BloqueUI(
    b: BloqueFotos,
    favoritos: Set<Long>,
    modifier: Modifier,
    alTocar: (ItemGaleria) -> Unit
) {
    val fotos = b.items
    when (b.tipo) {
        TipoBloque.TRES -> Row(
            modifier.fillMaxWidth().aspectRatio(3f),
            horizontalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            fotos.forEach { x ->
                Celda(x, x.id in favoritos, Modifier.weight(1f).fillMaxHeight(), 320) { alTocar(x) }
            }
            repeat(3 - fotos.size) { Spacer(Modifier.weight(1f)) }
        }
        TipoBloque.DOS -> Row(
            modifier.fillMaxWidth().aspectRatio(2f),
            horizontalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            fotos.forEach { x ->
                Celda(x, x.id in favoritos, Modifier.weight(1f).fillMaxHeight(), 480) { alTocar(x) }
            }
        }
        TipoBloque.ANCHO -> Celda(
            fotos[0], fotos[0].id in favoritos, modifier.fillMaxWidth().aspectRatio(b.aspecto), 640
        ) { alTocar(fotos[0]) }
        TipoBloque.GRANDE_IZQ, TipoBloque.GRANDE_DER -> {
            val grandeIzq = b.tipo == TipoBloque.GRANDE_IZQ
            Row(
                modifier.fillMaxWidth().aspectRatio(1.5f),
                horizontalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                if (!grandeIzq) ColumnaChicas(fotos[1], fotos[2], favoritos, Modifier.weight(1f).fillMaxHeight(), alTocar)
                Celda(fotos[0], fotos[0].id in favoritos, Modifier.weight(2f).fillMaxHeight(), 640) { alTocar(fotos[0]) }
                if (grandeIzq) ColumnaChicas(fotos[1], fotos[2], favoritos, Modifier.weight(1f).fillMaxHeight(), alTocar)
            }
        }
        TipoBloque.ALTA_IZQ, TipoBloque.ALTA_DER -> {
            val altaIzq = b.tipo == TipoBloque.ALTA_IZQ
            Row(
                modifier.fillMaxWidth().aspectRatio(1.5f),
                horizontalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                if (!altaIzq) CuatroChicas(fotos, favoritos, Modifier.weight(2f).fillMaxHeight(), alTocar)
                Celda(fotos[0], fotos[0].id in favoritos, Modifier.weight(1f).fillMaxHeight(), 640) { alTocar(fotos[0]) }
                if (altaIzq) CuatroChicas(fotos, favoritos, Modifier.weight(2f).fillMaxHeight(), alTocar)
            }
        }
    }
}

/** Cuatro cuadros chicos (fotos 1 a 4) en dos filas de dos. */
@Composable
private fun CuatroChicas(
    fotos: List<ItemGaleria>,
    favoritos: Set<Long>,
    modifier: Modifier,
    alTocar: (ItemGaleria) -> Unit
) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(2.dp)) {
        for (f in 0..1) {
            Row(Modifier.weight(1f).fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                for (c in 0..1) {
                    val x = fotos[1 + f * 2 + c]
                    Celda(x, x.id in favoritos, Modifier.weight(1f).fillMaxHeight(), 320) { alTocar(x) }
                }
            }
        }
    }
}

@Composable
private fun ColumnaChicas(
    a: ItemGaleria,
    b: ItemGaleria,
    favoritos: Set<Long>,
    modifier: Modifier,
    alTocar: (ItemGaleria) -> Unit
) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Celda(a, a.id in favoritos, Modifier.weight(1f).fillMaxWidth(), 320) { alTocar(a) }
        Celda(b, b.id in favoritos, Modifier.weight(1f).fillMaxWidth(), 320) { alTocar(b) }
    }
}

@Composable
internal fun Cuadricula(
    lista: List<ItemGaleria>,
    estado: LazyGridState,
    conCarrusel: Boolean,
    favoritos: Set<Long>,
    cabecera: (@Composable () -> Unit)? = null,
    alTocar: (ItemGaleria) -> Unit
) {
    val grupos = remember(lista) {
        lista.groupBy { nombreMes(it.fecha) }.mapValues { (_, v) -> v to armarBloques(v) }
    }
    LazyVerticalGrid(
        state = estado,
        columns = GridCells.Adaptive(100.dp),
        contentPadding = PaddingValues(start = 6.dp, end = 6.dp, top = 4.dp, bottom = 140.dp),
        horizontalArrangement = Arrangement.spacedBy(2.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        if (cabecera != null) {
            item(key = "cabecera", span = { GridItemSpan(maxLineSpan) }) { cabecera() }
        }
        if (conCarrusel) {
            item(key = "carrusel", span = { GridItemSpan(maxLineSpan) }) {
                Carrusel(lista, alTocar)
            }
        }
        grupos.entries.forEachIndexed { n, (mes, par) ->
            val items = par.first
            val bloques = par.second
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
            items(bloques, key = { b -> "bloque-${b.items.first().id}" }, span = { GridItemSpan(maxLineSpan) }) { b ->
                BloqueUI(b, favoritos, Modifier.animateItem(), alTocar)
            }
        }
    }
}

/** 5 fotos (sin videos) que cambian cada día: primero las de hace casi un año o más, y si faltan, otras. */
private fun elegirDelDia(lista: List<ItemGaleria>): List<ItemGaleria> {
    val limite = System.currentTimeMillis() / 1000 - 330L * 24 * 3600
    val azar = Random(LocalDate.now().toEpochDay())
    val (viejos, nuevos) = lista.filter { !it.esVideo }.partition { it.fecha <= limite }
    return (viejos.shuffled(azar) + nuevos.shuffled(azar)).take(5)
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
        items.forEach { Miniaturas.grande(c, it.archivoId, 1080) }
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
internal fun Miniatura(item: ItemGaleria, lado: Int, guardar: Boolean, modifier: Modifier, nitida: Boolean = false) {
    val fid = item.miniId ?: if (!item.esVideo) item.archivoId else null
    var mini by remember(item.id) { mutableStateOf(Miniaturas.miniGuardada(item.id)) }
    var img by remember(item.id) {
        mutableStateOf(
            if (guardar && fid != null) Miniaturas.cacheado(fid)?.asImageBitmap() else null
        )
    }
    var hd by remember(item.id) {
        mutableStateOf(if (nitida && !item.esVideo) Miniaturas.nitidaGuardada(item.archivoId)?.asImageBitmap() else null)
    }
    LaunchedEffect(item.id) {
        val datos = item.mini
        if (mini == null && datos != null) {
            mini = withContext(Dispatchers.Default) { Miniaturas.decodificarMini(item.id, datos) }
        }
        if (img == null) {
            val c = TelegramAuth.cliente
            if (c != null && fid != null) img = Miniaturas.bitmap(c, fid, lado, guardar)?.asImageBitmap()
        }
        // cuadros grandes: tras una pausa (para no cargar mientras se desliza rápido) se pasa a la foto nítida
        if (nitida && !item.esVideo && hd == null) {
            delay(250)
            val c = TelegramAuth.cliente
            if (c != null) hd = Miniaturas.nitida(c, item.archivoId, 900)?.asImageBitmap()
        }
    }
    Box(modifier) {
        mini?.let { Image(it, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop) }
        img?.let { Image(it, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop) }
        hd?.let { Image(it, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop) }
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
            item.miniId?.let { chica = Miniaturas.bitmap(c, it, 640, true)?.asImageBitmap() }
            grande = Miniaturas.grande(c, item.archivoId, 1080)?.asImageBitmap()
        }
    }
    Box(modifier) {
        mini?.let { Image(it, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop) }
        chica?.let { Image(it, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop) }
        grande?.let { Image(it, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop) }
    }
}

@Composable
private fun Celda(item: ItemGaleria, favorito: Boolean, modifier: Modifier, lado: Int, alTocar: () -> Unit) {
    val fuente = remember { MutableInteractionSource() }
    val presionado by fuente.collectIsPressedAsState()
    val esc = animateFloatAsState(
        if (presionado) 0.92f else 1f,
        spring(Spring.DampingRatioMediumBouncy, Spring.StiffnessMedium), label = "esc"
    )
    val radio by animateDpAsState(
        if (presionado) 32.dp else 16.dp,
        spring(Spring.DampingRatioMediumBouncy, Spring.StiffnessMedium), label = "radio"
    )
    Box(
        modifier
            .graphicsLayer {
                scaleX = esc.value
                scaleY = esc.value
            }
            .clip(RoundedCornerShape(radio))
            .background(MaterialTheme.colorScheme.surfaceContainerHigh)
            .clickable(interactionSource = fuente, indication = null, onClick = alTocar)
    ) {
        Miniatura(item, lado, true, Modifier.fillMaxSize(), nitida = lado >= 480)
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
private suspend fun compartirArchivo(ctx: Context, item: ItemGaleria, alAvance: (Float) -> Unit) {
    val c = TelegramAuth.cliente
    val ruta = if (c != null) bajarArchivo(c, item.archivoId, alAvance) else null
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

private suspend fun bajarArchivo(c: TdlClient, fileId: Int, alAvance: (Float) -> Unit): String? = coroutineScope {
    val colector = launch {
        c.fileUpdates.collect { u ->
            val f = u.file
            if (f.id == fileId) {
                val total = maxOf(f.size, f.expectedSize)
                if (total > 0L) alAvance((f.local.downloadedSize.toFloat() / total).coerceIn(0f, 1f))
            }
        }
    }
    try {
        Miniaturas.rutaArchivo(c, fileId)
    } finally {
        colector.cancel()
    }
}

private fun mimeDe(item: ItemGaleria): String {
    val ext = item.nombre.substringAfterLast('.', "").lowercase()
    val m = MimeTypeMap.getSingleton().getMimeTypeFromExtension(ext)
    return if (item.esVideo) {
        if (m != null && m.startsWith("video/")) m else "video/mp4"
    } else {
        if (m != null && m.startsWith("image/")) m else "image/jpeg"
    }
}

/** Copia el archivo de Telegram a la galería del teléfono (Pictures/TeleGalería o Movies/TeleGalería). */
private suspend fun guardarEnTelefono(ctx: Context, item: ItemGaleria, alAvance: (Float) -> Unit): Boolean {
    if (Build.VERSION.SDK_INT < 29) return false
    val c = TelegramAuth.cliente ?: return false
    val ruta = bajarArchivo(c, item.archivoId) { alAvance(it * 0.9f) } ?: return false
    return withContext(Dispatchers.IO) {
        try {
            val origen = File(ruta)
            val coleccion = if (item.esVideo) {
                MediaStore.Video.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
            } else {
                MediaStore.Images.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
            }
            val valores = ContentValues().apply {
                put(MediaStore.MediaColumns.DISPLAY_NAME, item.nombre)
                put(MediaStore.MediaColumns.MIME_TYPE, mimeDe(item))
                put(
                    MediaStore.MediaColumns.RELATIVE_PATH,
                    (if (item.esVideo) Environment.DIRECTORY_MOVIES else Environment.DIRECTORY_PICTURES) + "/TeleGalería"
                )
                put(MediaStore.MediaColumns.IS_PENDING, 1)
            }
            val uri = ctx.contentResolver.insert(coleccion, valores) ?: return@withContext false
            val total = origen.length().coerceAtLeast(1L)
            val salida = ctx.contentResolver.openOutputStream(uri)
            if (salida == null) {
                ctx.contentResolver.delete(uri, null, null)
                return@withContext false
            }
            salida.use { out ->
                origen.inputStream().use { entrada ->
                    val buf = ByteArray(256 * 1024)
                    var copiado = 0L
                    while (true) {
                        val n = entrada.read(buf)
                        if (n < 0) break
                        out.write(buf, 0, n)
                        copiado += n
                        alAvance(0.9f + 0.1f * (copiado.toFloat() / total))
                    }
                }
            }
            // Se registra como ya subido para que la subida automática no lo vuelva a subir
            Subidor.registrarDescargado(ctx, ContentUris.parseId(uri), ruta)
            valores.clear()
            valores.put(MediaStore.MediaColumns.IS_PENDING, 0)
            ctx.contentResolver.update(uri, valores, null, null)
            true
        } catch (e: Exception) {
            false
        }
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
    registrar: (Int) -> Unit
) {
    var grande by remember(item.id) { mutableStateOf<Bitmap?>(null) }
    var chica by remember(item.id) { mutableStateOf<Bitmap?>(null) }
    var ruta by remember(item.id) { mutableStateOf<String?>(null) }
    var fallo by remember(item.id) { mutableStateOf(false) }
    var listo by remember(item.id) { mutableStateOf(false) }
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
            if (bajarArchivo(c, item.archivoId) { avance = it } == null) {
                fallo = true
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
            val url = ServidorVideo.url(item.archivoId, mimeDe(item))
            if (url == null) fallo = true else ruta = url
        }
    }
    LaunchedEffect(escala, activa) { if (activa) alZoom(escala > 1.01f) }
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
            if (g != null) {
                Image(g.asImageBitmap(), null, Modifier.fillMaxSize(), contentScale = ContentScale.Fit)
            } else if (item.esVideo && activa && r != null) {
                key(item.id) {
                    AndroidView(
                        modifier = Modifier.fillMaxSize(),
                        factory = { x ->
                            VideoView(x).apply {
                                setVideoURI(android.net.Uri.parse(r))
                                setOnPreparedListener { mp ->
                                    fijarMotor(mp)
                                    listo = true
                                    start()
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
                        onTap = { alToque() },
                        onDoubleTap = {
                            if (escala > 1f) { escala = 1f; desp = Offset.Zero } else escala = 2.5f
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
        )

        if (fallo) {
            Text("No se pudo abrir", color = Color.White, modifier = Modifier.align(Alignment.Center))
        } else if ((item.esVideo && activa && (ruta == null || !listo)) || (!item.esVideo && grande == null)) {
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
    val ctx = LocalContext.current
    val horizontal = LocalConfiguration.current.orientation == Configuration.ORIENTATION_LANDSCAPE
    val alcance = rememberCoroutineScope()
    val inicial = remember { lista.indexOfFirst { it.id == item.id }.coerceAtLeast(0) }
    val pager = rememberPagerState(initialPage = inicial) { lista.size }
    val actual = lista.getOrNull(pager.settledPage) ?: item
    var zoomActivo by remember { mutableStateOf(false) }
    var controles by remember { mutableStateOf(true) }
    var verInfo by remember { mutableStateOf(false) }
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
        entrada.animateTo(1f, spring(Spring.DampingRatioLowBouncy, Spring.StiffnessMediumLow))
    }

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
            HorizontalPager(
                state = pager,
                modifier = Modifier.fillMaxSize(),
                beyondViewportPageCount = 1,
                userScrollEnabled = !zoomActivo,
                key = { lista.getOrNull(it)?.id ?: it }
            ) { p ->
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
                        registrar = { vistos.add(it) }
                    )
                }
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
                                DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                                    DropdownMenuItem(
                                        text = { Text("Agregar al álbum") },
                                        leadingIcon = { Icon(painterResource(R.drawable.ic_almacen), null) },
                                        onClick = { menu = false; verCarpetas = true }
                                    )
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
                    if (actual.esVideo && video != null) {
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
                    if (!horizontal) {
                    Surface(
                        shape = RoundedCornerShape(36.dp),
                        color = MaterialTheme.colorScheme.secondaryContainer,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        val esFavorito = actual.id in favoritos
                        Row(
                            Modifier.fillMaxWidth().padding(vertical = 14.dp),
                            horizontalArrangement = Arrangement.SpaceEvenly,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            IconButton(onClick = { alFavorito(actual) }) {
                                Icon(
                                    painterResource(if (esFavorito) R.drawable.ic_corazon_lleno else R.drawable.ic_corazon),
                                    contentDescription = "Favorito",
                                    tint = if (esFavorito) MaterialTheme.colorScheme.primary
                                    else MaterialTheme.colorScheme.onSecondaryContainer
                                )
                            }
                            IconButton(
                                enabled = tarea == null,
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
                                Icon(painterResource(R.drawable.ic_descargar), contentDescription = "Descargar")
                            }
                            IconButton(onClick = { verInfo = true }) {
                                Icon(painterResource(R.drawable.ic_info), contentDescription = "Información")
                            }
                            IconButton(
                                enabled = tarea == null,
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
                                Icon(painterResource(R.drawable.ic_compartir), contentDescription = "Compartir")
                            }
                            IconButton(enabled = tarea == null, onClick = { porBorrar = actual }) {
                                Icon(painterResource(R.drawable.ic_borrar), contentDescription = "Eliminar")
                            }
                        }
                    }
                    }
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
            title = { Text("¿Eliminar de Telegram?") },
            text = {
                Text(
                    "Se borrará de tu canal de Telegram. No se puede deshacer. " +
                        "La copia que tengas en el celular no se toca."
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    porBorrar = null
                    alcance.launch {
                        tarea = "Eliminando"
                        avance = -1f
                        val c = TelegramAuth.cliente
                        val canal = ctx.getSharedPreferences("galeria", Context.MODE_PRIVATE)
                            .getLong("canal_id", 0L)
                        val r = if (c != null && canal != 0L) {
                            c.deleteMessages(chatId = canal, messageIds = longArrayOf(objetivo.id), revoke = true)
                        } else null
                        tarea = null
                        if (r is TdlResult.Success) alBorrado(objetivo)
                        else Toast.makeText(ctx, "No se pudo eliminar", Toast.LENGTH_SHORT).show()
                    }
                }) { Text("Eliminar") }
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
