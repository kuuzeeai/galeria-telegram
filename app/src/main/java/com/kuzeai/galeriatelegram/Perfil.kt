@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)

package com.kuzeai.galeriatelegram

import android.graphics.Bitmap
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
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.g000sha256.tdl.TdlResult
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow

/** Datos del perfil de la cuenta de Telegram conectada (solo se leen, no se guarda nada). */
object Perfil {
    class Datos(val titulo: String, val telefono: String, val inicial: String, val foto: Bitmap?)

    val datos = MutableStateFlow<Datos?>(null)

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
        "Tus archivos se guardan en tu canal privado.",
        style = MaterialTheme.typography.bodyLarge
    )
}
