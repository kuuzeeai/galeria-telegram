package com.kuzeai.galeriatelegram

import android.content.Context
import android.provider.MediaStore.Files.FileColumns
import dev.g000sha256.tdl.TdlClient
import dev.g000sha256.tdl.TdlResult
import dev.g000sha256.tdl.dto.*
import java.io.File
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

private data class Archivo(val id: Long, val ruta: String, val nombre: String)

object Subidor {

    private const val LIMITE_PRUEBA = 5

    data class Progreso(
        val corriendo: Boolean = false,
        val total: Int = 0,
        val subidos: Int = 0,
        val errores: Int = 0,
        val actual: String = "",
        val mensaje: String? = null
    )

    val progreso = MutableStateFlow(Progreso())
    val resultados = ConcurrentHashMap<Long, String>()

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var trabajo: Job? = null

    fun iniciar(ctx: Context, limite: Int = LIMITE_PRUEBA, maxBytes: Long = Long.MAX_VALUE) {
        if (trabajo?.isActive == true) return
        val app = ctx.applicationContext
        progreso.update { it.copy(corriendo = true) }
        trabajo = scope.launch {
            try {
                subirTodo(app, limite, maxBytes)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                aviso("Error: ${e.message}")
            } finally {
                progreso.update { it.copy(corriendo = false, actual = "") }
            }
        }
    }

    suspend fun esperar() {
        trabajo?.join()
    }

    fun detener() {
        trabajo?.cancel()
    }

    private fun aviso(texto: String) {
        progreso.update { it.copy(mensaje = texto) }
    }

    private suspend fun subirTodo(ctx: Context, limite: Int, maxBytes: Long) {
        val c = TelegramAuth.cliente
        if (c == null) {
            aviso("Telegram no está listo")
            return
        }
        progreso.value = Progreso(corriendo = true, mensaje = "Buscando tus archivos…")
        val canal = obtenerCanal(ctx, c) ?: return
        val ya = leerSubidos(ctx)
        val pendientes = listar(ctx).filter { it.id !in ya && File(it.ruta).length() <= maxBytes }.take(limite)
        progreso.value = Progreso(
            corriendo = true,
            total = pendientes.size,
            mensaje = if (pendientes.isEmpty()) "No hay archivos nuevos" else null
        )
        var ok = 0
        var errores = 0
        var seguidos = 0
        for (a in pendientes) {
            currentCoroutineContext().ensureActive()
            progreso.update { it.copy(actual = a.nombre) }
            val fallo = enviar(c, canal, a)
            if (fallo == null) {
                ok++
                seguidos = 0
                marcar(ctx, a.id)
            } else {
                errores++
                seguidos++
                aviso(fallo)
                if (seguidos >= 5) return
            }
            progreso.update { it.copy(subidos = ok, errores = errores) }
        }
        if (pendientes.isNotEmpty()) aviso("Terminado: $ok subidos, $errores con error")
    }

    private suspend fun obtenerCanal(ctx: Context, c: TdlClient): Long? {
        val prefs = ctx.getSharedPreferences("galeria", Context.MODE_PRIVATE)
        val guardado = prefs.getLong("canal_id", 0L)
        if (guardado != 0L) {
            val existe = c.getChat(chatId = guardado)
            if (existe is TdlResult.Success) return guardado
        }
        val r = c.createNewSupergroupChat(
            title = "Mi Galería",
            isForum = false,
            isChannel = true,
            description = "Fotos y videos subidos por Galería Telegram",
            location = null,
            messageAutoDeleteTime = 0,
            forImport = false
        )
        return when (r) {
            is TdlResult.Success -> {
                prefs.edit().putLong("canal_id", r.result.id).apply()
                r.result.id
            }
            is TdlResult.Failure -> {
                aviso("No se pudo crear el canal: ${r.message}")
                null
            }
        }
    }

    private suspend fun enviarCon(c: TdlClient, canal: Long, a: Archivo, p: PortadaVideo?): String? {
        repeat(3) {
            val r = c.sendMessage(
                chatId = canal,
                inputMessageContent = InputMessageDocument(
                    document = InputDocument(
                        document = InputFileLocal(path = a.ruta),
                        thumbnail = if (p != null) InputThumbnail(thumbnail = InputFileLocal(path = p.archivo.path), width = p.ancho, height = p.alto) else null,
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
                        val res = resultados.remove(id)
                        if (res != null) return if (res.isEmpty()) null else res
                        delay(500); if (i == 1200) return "Sin confirmación de Telegram (tiempo agotado)"
                    }
                }
            }
        }
        return "Telegram pidió esperar demasiado"
    }

    private suspend fun enviar(c: TdlClient, canal: Long, a: Archivo): String? {
        val p = if (Portada.esVideo(a.nombre)) Portada.crear(a.ruta) else null
        try {
            return enviarCon(c, canal, a, p)
        } finally {
            p?.archivo?.delete()
        }
    }

    private fun listar(ctx: Context): List<Archivo> {
        val lista = ArrayList<Archivo>()
        val uri = android.provider.MediaStore.Files.getContentUri("external")
        val proyeccion = arrayOf(FileColumns._ID, FileColumns.DATA, FileColumns.DISPLAY_NAME)
        val filtro = "${FileColumns.MEDIA_TYPE} IN (${FileColumns.MEDIA_TYPE_IMAGE}, ${FileColumns.MEDIA_TYPE_VIDEO})"
        ctx.contentResolver.query(uri, proyeccion, filtro, null, "${FileColumns.DATE_ADDED} DESC")?.use { c ->
            val iId = c.getColumnIndexOrThrow(FileColumns._ID)
            val iRuta = c.getColumnIndexOrThrow(FileColumns.DATA)
            val iNombre = c.getColumnIndexOrThrow(FileColumns.DISPLAY_NAME)
            while (c.moveToNext()) {
                val ruta = c.getString(iRuta) ?: continue
                val archivo = File(ruta)
                if (!archivo.exists() || archivo.length() > 2_000_000_000L) continue
                val nombre = c.getString(iNombre) ?: archivo.name
                if (nombre.startsWith(".")) continue
                lista.add(Archivo(c.getLong(iId), ruta, nombre))
            }
        }
        return lista
    }

    private fun registro(ctx: Context) = File(ctx.filesDir, "subidos.txt")

    private fun leerSubidos(ctx: Context): HashSet<Long> {
        val f = registro(ctx)
        if (!f.exists()) return HashSet()
        return f.readLines().mapNotNullTo(HashSet()) { it.toLongOrNull() }
    }

    private fun marcar(ctx: Context, id: Long) {
        registro(ctx).appendText("$id\n")
    }
}
