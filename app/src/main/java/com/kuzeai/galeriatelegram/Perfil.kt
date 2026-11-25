@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)

package com.kuzeai.galeriatelegram

import android.content.Context
import android.graphics.Bitmap
import android.text.format.Formatter
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.g000sha256.tdl.TdlResult
import dev.g000sha256.tdl.dto.MessageDocument
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow

/** Datos del perfil de la cuenta de Telegram conectada (solo se leen, no se guarda nada). */
object Perfil {
    class Datos(val titulo: String, val telefono: String, val inicial: String, val foto: Bitmap?)

    val datos = MutableStateFlow<Datos?>(null)

    /** Bytes que ocupan todos los archivos del canal (null = todavía calculando). */
    val uso = MutableStateFlow<Long?>(null)

    /** Recorre el historial del canal y suma el tamaño de todos los archivos. Solo lee. */
    suspend fun cargarUso(ctx: Context) {
        val c = TelegramAuth.cliente ?: return
        val canal = buscarCanalExistente(ctx, c) ?: return
        c.getChat(chatId = canal)
        var total = 0L
        var ultimo = 0L
        while (true) {
            val r = c.getChatHistory(
                chatId = canal, fromMessageId = ultimo, offset = 0, limit = 100, onlyLocal = false
            )
            if (r !is TdlResult.Success) break
            val msgs = r.result.messages.filterNotNull()
            if (msgs.isEmpty()) break
            for (m in msgs) {
                val cont = m.content
                if (cont is MessageDocument) {
                    val f = cont.document.document
                    total += maxOf(f.size, f.expectedSize).toLong()
                }
            }
            ultimo = msgs.last().id
        }
        uso.value = total
    }

    suspend fun cargar() {
        val c = TelegramAuth.cliente ?: return
        val r = c.getMe()
        if (r !is TdlResult.Success) return
        val u = r.result
        val nombre = listOf(u.firstName, u.lastName).filter { !it.isNullOrBlank() }.joinToString(" ")
        val usuario = u.usernames?.activeUsernames?.firstOrNull { !it.isNullOrBlank() }
        val tel = u.phoneNumber
        val telefono = if (tel.isNullOrBlank()) "" else "+" + tel.removePrefix("+")
        val fotoId = u.profilePhoto?.big?.id ?: u.profilePhoto?.small?.id
        val foto = if (fotoId != null && fotoId != 0) {
            runCatching { Miniaturas.bitmap(c, fotoId, 256, false) }.getOrNull()
        } else null
        val titulo = if (usuario != null) "@$usuario" else nombre.ifBlank { "Tu cuenta de Telegram" }
        val inicial = (usuario ?: nombre).trimStart('@').firstOrNull()?.uppercase() ?: "T"
        datos.value = Datos(titulo, telefono, inicial, foto)
    }
}

/** Contenido de la tarjeta "Tu cuenta" de Ajustes: foto, usuario (o nombre) y teléfono. */
@Composable
internal fun PerfilCuenta() {
    val d by Perfil.datos.collectAsState()
    val uso by Perfil.uso.collectAsState()
    val ctx = LocalContext.current
    LaunchedEffect(Unit) {
        runCatching { Perfil.cargarUso(ctx) }
    }
    LaunchedEffect(Unit) {
        var intentos = 0
        while (Perfil.datos.value == null && intentos < 5) {
            runCatching { Perfil.cargar() }
            if (Perfil.datos.value == null) delay(2000)
            intentos++
        }
    }
    val c = MaterialTheme.colorScheme
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Box(
            Modifier.size(72.dp).clip(CircleShape).background(c.primary),
            contentAlignment = Alignment.Center
        ) {
            val foto = d?.foto
            if (foto != null) {
                Image(
                    foto.asImageBitmap(), contentDescription = "Foto de perfil",
                    modifier = Modifier.fillMaxSize(),
                    contentScale = ContentScale.Crop
                )
            } else {
                Text(
                    d?.inicial ?: "",
                    style = MaterialTheme.typography.headlineMedium,
                    color = c.onPrimary
                )
            }
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(
                d?.titulo ?: "Cargando perfil…",
                style = MaterialTheme.typography.headlineSmallEmphasized,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            val tel = d?.telefono ?: ""
            if (tel.isNotEmpty()) {
                Text(tel, style = MaterialTheme.typography.bodyLarge)
            }
        }
    }
    Text(
        uso?.let { "Espacio ocupado en tu canal: " + Formatter.formatShortFileSize(ctx, it) }
            ?: "Calculando espacio ocupado…",
        style = MaterialTheme.typography.titleMedium
    )
    Text(
        "Tus archivos se guardan en tu canal privado.",
        style = MaterialTheme.typography.bodyLarge
    )
}
