@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package com.kuzeai.galeriatelegram

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.LruCache
import android.widget.MediaController
import android.widget.VideoView
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.interaction.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.*
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import dev.g000sha256.tdl.TdlClient
import dev.g000sha256.tdl.TdlResult
import dev.g000sha256.tdl.dto.MessageDocument
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

data class ItemGaleria(
    val id: Long,
    val nombre: String,
    val esVideo: Boolean,
    val miniId: Int?,
    val archivoId: Int
)

private val EXT_IMG = listOf("jpg", "jpeg", "png", "webp", "gif", "heic", "heif", "bmp")
private val EXT_VID = listOf("mp4", "mov", "mkv", "webm", "3gp", "avi")

object Miniaturas {
    private val cache = object : LruCache<Int, Bitmap>(50 * 1024 * 1024) {
        override fun sizeOf(key: Int, value: Bitmap): Int = value.byteCount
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
                    lista.add(ItemGaleria(m.id, d.fileName, vid, d.thumbnail?.file?.id, d.document.id))
                }
            }
        }
        ultimo = msgs.last().id
    }
    return lista
}

@Composable
fun Galeria(modifier: Modifier = Modifier) {
    val ctx = LocalContext.current
    var elementos by remember { mutableStateOf<List<ItemGaleria>?>(null) }
    var abierto by remember { mutableStateOf<ItemGaleria?>(null) }
    LaunchedEffect(Unit) {
        val c = TelegramAuth.cliente
        val canal = ctx.getSharedPreferences("galeria", Context.MODE_PRIVATE)
            .getLong("canal_id", 0L)
        elementos = if (c != null && canal != 0L) cargarItems(canal, c) else emptyList()
    }
    val lista = elementos
    Box(modifier.fillMaxSize()) {
        if (lista == null) {
            ContainedLoadingIndicator(modifier = Modifier.align(Alignment.Center))
        } else if (lista.isEmpty()) {
            Text("Aún no hay fotos en el canal", Modifier.align(Alignment.Center))
        } else {
            Column(Modifier.fillMaxSize()) {
                Text(
                    "${lista.size} elementos",
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.padding(16.dp)
                )
                LazyVerticalGrid(
                    columns = GridCells.Adaptive(110.dp),
                    contentPadding = PaddingValues(8.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(lista, key = { it.id }) { item ->
                        Celda(item, Modifier.animateItem()) { abierto = item }
                    }
                }
            }
        }
    }
    abierto?.let { Visor(it) { abierto = null } }
}

@Composable
private fun Celda(item: ItemGaleria, modifier: Modifier, alTocar: () -> Unit) {
    var bmp by remember(item.id) { mutableStateOf<Bitmap?>(null) }
    LaunchedEffect(item.id) {
        val c = TelegramAuth.cliente
        val fid = item.miniId ?: if (!item.esVideo) item.archivoId else null
        if (c != null && fid != null) bmp = Miniaturas.bitmap(c, fid, 256, true)
    }
    val fuente = remember { MutableInteractionSource() }
    val presionado by fuente.collectIsPressedAsState()
    val esc by animateFloatAsState(
        targetValue = if (presionado) 0.92f else 1f,
        animationSpec = spring(Spring.DampingRatioMediumBouncy, Spring.StiffnessMedium),
        label = "esc"
    )
    val radio by animateDpAsState(
        targetValue = if (presionado) 32.dp else 16.dp,
        animationSpec = spring(Spring.DampingRatioMediumBouncy, Spring.StiffnessMedium),
        label = "radio"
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
            .clickable(interactionSource = fuente, indication = null, onClick = alTocar),
        contentAlignment = Alignment.Center
    ) {
        val b = bmp
        if (b != null) {
            Image(b.asImageBitmap(), null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
        }
        if (item.esVideo) {
            Text("▶", color = Color.White, style = MaterialTheme.typography.titleLarge)
        }
    }
}

@Composable
private fun Visor(item: ItemGaleria, cerrar: () -> Unit) {
    var bmp by remember(item.id) { mutableStateOf<Bitmap?>(null) }
    var ruta by remember(item.id) { mutableStateOf<String?>(null) }
    var fallo by remember(item.id) { mutableStateOf(false) }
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
    val entrada = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        entrada.animateTo(1f, spring(Spring.DampingRatioLowBouncy, Spring.StiffnessMediumLow))
    }
    Dialog(onDismissRequest = cerrar, properties = DialogProperties(usePlatformDefaultWidth = false)) {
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
                AndroidView(
                    modifier = Modifier.fillMaxSize(),
                    factory = { x ->
                        VideoView(x).apply {
                            val mc = MediaController(x)
                            mc.setAnchorView(this)
                            setMediaController(mc)
                            setVideoPath(r)
                            setOnPreparedListener { start() }
                        }
                    }
                )
            } else {
                ContainedLoadingIndicator()
            }
            FilledTonalButton(
                onClick = cerrar,
                modifier = Modifier.align(Alignment.TopEnd).statusBarsPadding().padding(12.dp)
            ) { Text("Cerrar") }
        }
    }
}
