package com.kuzeai.galeriatelegram

import android.content.Context
import android.provider.MediaStore
import dev.g000sha256.tdl.TdlClient
import dev.g000sha256.tdl.TdlResult
import dev.g000sha256.tdl.dto.*
import java.io.File
import java.io.RandomAccessFile
import java.security.MessageDigest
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
import kotlinx.coroutines.withContext

/**
 * Sube a Telegram la música del teléfono que pesa más de 2 MB.
 * Va al mismo canal «Mi Galería» que las fotos y videos; la galería solo muestra fotos y videos,
 * así que las canciones no se ven ahí.
 */
object SubidorMusica {

    /** Solo se sube lo que pesa más de esto (2 MB). */
    const val MIN_BYTES = 2L * 1024 * 1024

    private const val MAX_TELEGRAM = 2_097_152_000L

    private class Cancion(val id: Long, val ruta: String, val nombre: String, val bytes: Long)

    class Resumen(val canciones: Int, val bytes: Long, val pendientes: Int)

    val progreso = MutableStateFlow(Subidor.Progreso())

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var trabajo: Job? = null

    fun iniciar(ctx: Context) {
        if (trabajo?.isActive == true) return
        val app = ctx.applicationContext
        progreso.update { it.copy(corriendo = true) }
        trabajo = scope.launch {
            try {
                subirTodo(app)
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

    /** Una canción bajada de Telegram al teléfono ya está en Telegram: no hay que subirla otra vez. */
    fun registrarDescargada(ctx: Context, id: Long, ruta: String) {
        marcar(ctx, id, huella(ruta))
    }

    /** Cuántas canciones de más de 2 MB hay y cuántas faltan por subir. */
    suspend fun resumen(ctx: Context): Resumen = withContext(Dispatchers.IO) {
        val todas = listar(ctx)
        val ya = leerSubidos(ctx)
        Resumen(todas.size, todas.sumOf { it.bytes }, todas.count { it.id !in ya })
    }

    private suspend fun subirTodo(ctx: Context) {
        val c = TelegramAuth.cliente
        if (c == null) {
            aviso("Telegram no está listo")
            return
        }
        progreso.value = Subidor.Progreso(corriendo = true, mensaje = "Buscando tu música…")
        val canal = obtenerCanal(ctx, c) ?: return
        val ya = leerSubidos(ctx)
        val huellas = leerHuellas(ctx)
        val pendientes = listar(ctx).filter { it.id !in ya }
        progreso.value = Subidor.Progreso(
            corriendo = true,
            total = pendientes.size,
            mensaje = if (pendientes.isEmpty()) "No hay música nueva de más de 2 MB" else null
        )
        var ok = 0
        var errores = 0
        var seguidos = 0
        for (a in pendientes) {
            currentCoroutineContext().ensureActive()
            val h = huella(a.ruta)
            if (h != null && h in huellas) {
                // La misma canción ya subida (copiada en otra carpeta): no se repite
                marcar(ctx, a.id, null)
                progreso.update { it.copy(total = it.total - 1) }
                continue
            }
            progreso.update { it.copy(actual = a.nombre) }
            val fallo = enviar(c, canal, a)
            if (fallo == null) {
                ok++
                seguidos = 0
                marcar(ctx, a.id, h)
                if (h != null) huellas.add(h)
            } else {
                errores++
                seguidos++
                aviso(fallo)
                if (seguidos >= 5) return
            }
            progreso.update { it.copy(subidos = ok, errores = errores) }
        }
        if (pendientes.isNotEmpty()) aviso("Terminado: $ok subidas, $errores con error")
    }

    // ---- Canal (el mismo «Mi Galería» de las fotos y videos) ----

    private suspend fun obtenerCanal(ctx: Context, c: TdlClient): Long? {
        val prefs = ctx.getSharedPreferences("galeria", Context.MODE_PRIVATE)
        val guardado = prefs.getLong("canal_id", 0L)
        if (guardado != 0L) {
            val existe = c.getChat(chatId = guardado)
            if (existe is TdlResult.Success) return guardado
        }
        buscarCanalExistente(ctx, c)?.let { return it }
        val r = c.createNewSupergroupChat(
            title = "Mi Galería",
            isForum = false,
            isChannel = true,
            description = "Fotos y videos subidos por TeleGalería",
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

    // ---- Envío ----

    private suspend fun enviar(c: TdlClient, canal: Long, a: Cancion): String? {
        repeat(3) {
            val r = c.sendMessage(
                chatId = canal,
                inputMessageContent = InputMessageDocument(
                    document = InputDocument(
                        document = InputFileLocal(path = a.ruta),
                        thumbnail = null,
                        // false: Telegram la reconoce como canción (título, artista y reproductor)
                        disableContentTypeDetection = false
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
                        delay(500); if (i == 1200) return "Sin confirmación de Telegram (tiempo agotado)"
                    }
                }
            }
        }
        return "Telegram pidió esperar demasiado"
    }

    // ---- Qué canciones hay ----

    private fun listar(ctx: Context): List<Cancion> {
        val lista = ArrayList<Cancion>()
        val proyeccion = arrayOf(
            MediaStore.Audio.Media._ID,
            MediaStore.Audio.Media.DATA,
            MediaStore.Audio.Media.DISPLAY_NAME
        )
        // Más de 2 MB y sin contar tonos de llamada, alarmas ni notificaciones
        val filtro = "${MediaStore.Audio.Media.SIZE} > ? AND " +
            "${MediaStore.Audio.Media.IS_RINGTONE} = 0 AND " +
            "${MediaStore.Audio.Media.IS_ALARM} = 0 AND " +
            "${MediaStore.Audio.Media.IS_NOTIFICATION} = 0"
        ctx.contentResolver.query(
            MediaStore.Audio.Media.EXTERNAL_CONTENT_URI,
            proyeccion,
            filtro,
            arrayOf(MIN_BYTES.toString()),
            "${MediaStore.Audio.Media.DATE_ADDED} DESC"
        )?.use { c ->
            val iId = c.getColumnIndexOrThrow(MediaStore.Audio.Media._ID)
            val iRuta = c.getColumnIndexOrThrow(MediaStore.Audio.Media.DATA)
            val iNombre = c.getColumnIndexOrThrow(MediaStore.Audio.Media.DISPLAY_NAME)
            while (c.moveToNext()) {
                val ruta = c.getString(iRuta) ?: continue
                val archivo = File(ruta)
                val bytes = archivo.length()
                if (!archivo.exists() || bytes <= MIN_BYTES || bytes > MAX_TELEGRAM) continue
                val nombre = c.getString(iNombre) ?: archivo.name
                if (nombre.startsWith(".")) continue
                lista.add(Cancion(c.getLong(iId), ruta, nombre, bytes))
            }
        }
        return lista
    }

    // ---- Registro de lo ya subido (aparte del de fotos y videos) ----

    private fun registro(ctx: Context) = File(ctx.filesDir, "subidos_musica.txt")

    private fun archivoHuellas(ctx: Context) = File(ctx.filesDir, "huellas_musica.txt")

    private fun leerSubidos(ctx: Context): HashSet<Long> {
        val f = registro(ctx)
        if (!f.exists()) return HashSet()
        return f.readLines().mapNotNullTo(HashSet()) { it.toLongOrNull() }
    }

    private fun leerHuellas(ctx: Context): HashSet<String> {
        val f = archivoHuellas(ctx)
        if (!f.exists()) return HashSet()
        return f.readLines().mapNotNullTo(HashSet()) { it.trim().ifEmpty { null } }
    }

    private fun marcar(ctx: Context, id: Long, huella: String?) {
        registro(ctx).appendText("$id\n")
        if (huella != null) archivoHuellas(ctx).appendText("$huella\n")
    }

    /** Tamaño + SHA-1 de tres fragmentos (inicio, medio y final). */
    private fun huella(ruta: String): String? = try {
        val f = File(ruta)
        val tam = f.length()
        val md = MessageDigest.getInstance("SHA-1")
        md.update(tam.toString().toByteArray())
        val buf = ByteArray(65536)
        RandomAccessFile(f, "r").use { raf ->
            val posiciones = if (tam <= 3L * buf.size) longArrayOf(0L)
            else longArrayOf(0L, tam / 2 - buf.size / 2, tam - buf.size)
            for (p in posiciones) {
                raf.seek(p)
                var restante = if (tam <= 3L * buf.size) tam.toInt() else buf.size
                while (restante > 0) {
                    val n = raf.read(buf, 0, minOf(buf.size, restante))
                    if (n <= 0) break
                    md.update(buf, 0, n)
                    restante -= n
                }
            }
        }
        md.digest().joinToString("") { "%02x".format(it) }
    } catch (e: Exception) {
        null
    }
}
