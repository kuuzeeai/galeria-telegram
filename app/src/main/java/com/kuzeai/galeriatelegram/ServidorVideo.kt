package com.kuzeai.galeriatelegram

import dev.g000sha256.tdl.TdlClient
import dev.g000sha256.tdl.TdlResult
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.io.RandomAccessFile
import java.net.InetAddress
import java.net.ServerSocket
import java.net.Socket
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap

/**
 * Servidor local (solo 127.0.0.1) para ver los videos en streaming: el reproductor pide trozos
 * y aquí se van bajando de Telegram justo en esa posición, sin esperar a que baje todo el archivo.
 */
object ServidorVideo {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val token = UUID.randomUUID().toString().replace("-", "")
    private val mimes = ConcurrentHashMap<Int, String>()
    private val candados = ConcurrentHashMap<Int, Mutex>()
    private var servidor: ServerSocket? = null

    @Synchronized
    fun url(fileId: Int, mime: String): String? {
        if (servidor == null) {
            servidor = try {
                ServerSocket(0, 20, InetAddress.getByName("127.0.0.1"))
            } catch (e: Exception) {
                null
            }
            val ss = servidor ?: return null
            scope.launch {
                while (true) {
                    val s = try { ss.accept() } catch (e: Exception) { break }
                    launch { atender(s) }
                }
            }
        }
        val ss = servidor ?: return null
        mimes[fileId] = mime
        return "http://127.0.0.1:${ss.localPort}/$token/$fileId"
    }

    /** Espera hasta que la posición [pos] esté disponible en disco. Devuelve (ruta, hasta dónde hay datos). */
    private suspend fun esperar(c: TdlClient, fileId: Int, pos: Long): Pair<String, Long>? {
        var intentos = 0
        while (intentos < 400) {
            val r = c.getFile(fileId = fileId)
            if (r !is TdlResult.Success) return null
            val f = r.result
            val l = f.local
            if (l.path.isNotEmpty()) {
                if (l.isDownloadingCompleted) return l.path to Long.MAX_VALUE
                val desde = l.downloadOffset
                val hasta = desde + l.downloadedPrefixSize
                if (pos >= desde && pos < hasta) return l.path to hasta
                val lejos = pos < desde || pos > hasta + 512 * 1024
                if (!l.isDownloadingActive || lejos) {
                    c.downloadFile(fileId = fileId, priority = 32, offset = pos, limit = 0L, synchronous = false)
                }
            } else {
                c.downloadFile(fileId = fileId, priority = 32, offset = pos, limit = 0L, synchronous = false)
            }
            delay(120)
            intentos++
        }
        return null
    }

    private suspend fun atender(s: Socket) {
        try {
            s.use { sock ->
                sock.soTimeout = 0
                val entrada = sock.getInputStream().bufferedReader(Charsets.ISO_8859_1)
                val salida = sock.getOutputStream()
                val primera = entrada.readLine() ?: return
                var rango: String? = null
                while (true) {
                    val l = entrada.readLine() ?: break
                    if (l.isEmpty()) break
                    if (l.startsWith("Range:", ignoreCase = true)) rango = l.substringAfter(':').trim()
                }
                val partes = primera.split(' ')
                val seg = (partes.getOrNull(1) ?: return).trim('/').split('/')
                if (seg.size != 2 || seg[0] != token) {
                    salida.write("HTTP/1.1 403 Forbidden\r\nContent-Length: 0\r\nConnection: close\r\n\r\n".toByteArray())
                    return
                }
                val fileId = seg[1].toIntOrNull() ?: return
                val c = TelegramAuth.cliente ?: return
                val r0 = c.getFile(fileId = fileId)
                if (r0 !is TdlResult.Success) return
                val f0 = r0.result
                val total = maxOf(f0.size, f0.expectedSize)
                if (total <= 0L) return

                var ini = 0L
                var fin = total - 1
                if (rango != null && rango.startsWith("bytes=")) {
                    val r = rango.removePrefix("bytes=").split('-')
                    if (r[0].isEmpty()) {
                        ini = maxOf(0L, total - (r.getOrNull(1)?.toLongOrNull() ?: 0L))
                    } else {
                        ini = r[0].toLongOrNull() ?: 0L
                        r.getOrNull(1)?.toLongOrNull()?.let { fin = minOf(it, total - 1) }
                    }
                }
                if (ini >= total) {
                    salida.write("HTTP/1.1 416 Range Not Satisfiable\r\nContent-Range: bytes */$total\r\nContent-Length: 0\r\nConnection: close\r\n\r\n".toByteArray())
                    return
                }
                val cab = StringBuilder()
                cab.append(if (rango != null) "HTTP/1.1 206 Partial Content\r\n" else "HTTP/1.1 200 OK\r\n")
                cab.append("Content-Type: ${mimes[fileId] ?: "video/mp4"}\r\n")
                cab.append("Accept-Ranges: bytes\r\n")
                cab.append("Content-Length: ${fin - ini + 1}\r\n")
                if (rango != null) cab.append("Content-Range: bytes $ini-$fin/$total\r\n")
                cab.append("Connection: close\r\n\r\n")
                salida.write(cab.toString().toByteArray(Charsets.ISO_8859_1))
                salida.flush()
                if (partes[0].equals("HEAD", ignoreCase = true)) return

                val candado = candados.getOrPut(fileId) { Mutex() }
                val buf = ByteArray(128 * 1024)
                var pos = ini
                var raf: RandomAccessFile? = null
                var rutaAbierta = ""
                try {
                    while (pos <= fin) {
                        var n = 0
                        candado.withLock {
                            val e = esperar(c, fileId, pos) ?: return
                            if (raf == null || rutaAbierta != e.first) {
                                raf?.close()
                                raf = RandomAccessFile(e.first, "r")
                                rutaAbierta = e.first
                            }
                            val quedan = minOf(e.second - pos, fin - pos + 1, buf.size.toLong()).toInt()
                            val r = raf!!
                            r.seek(pos)
                            n = r.read(buf, 0, quedan)
                        }
                        if (n <= 0) { delay(100); continue }
                        salida.write(buf, 0, n)
                        pos += n
                    }
                    salida.flush()
                } finally {
                    raf?.close()
                }
            }
        } catch (e: Exception) {
            // el reproductor cierra la conexión al saltar de posición o salir: es normal
        }
    }
}
