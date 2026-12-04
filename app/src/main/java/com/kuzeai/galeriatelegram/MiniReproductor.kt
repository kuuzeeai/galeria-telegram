@file:OptIn(
    androidx.compose.material3.ExperimentalMaterial3Api::class,
    androidx.compose.foundation.ExperimentalFoundationApi::class
)

package com.kuzeai.galeriatelegram

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage

/** Burbuja flotante de reproducción (mini-reproductor) con el estilo de PixelPlayer. PASO-5G: tamaño reducido. */
@Composable
fun MiniReproductor(
    modifier: Modifier = Modifier,
    alAbrir: () -> Unit = { EstadoReproductor.abierto.value = true }
) {
    val ctx = LocalContext.current
    val e by ControlMusica.estado.collectAsState()
    val canciones by CancionesCanal.canciones.collectAsState()
    val portada = remember(e.id, canciones) { canciones.firstOrNull { it.id == e.id }?.albumArtUriString }
    val esquema = MaterialTheme.colorScheme

    AnimatedVisibility(
        visible = e.id != null,
        enter = slideInVertically { it } + fadeIn(),
        exit = slideOutVertically { it } + fadeOut(),
        modifier = modifier.navigationBarsPadding()
    ) {
        Surface(
            onClick = alAbrir,
            shape = CircleShape,
            color = esquema.primaryContainer,
            contentColor = esquema.onPrimaryContainer,
            shadowElevation = 6.dp,
            modifier = Modifier.padding(horizontal = 20.dp).fillMaxWidth().height(64.dp)
        ) {
            Row(Modifier.padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(
                    Modifier.size(50.dp).clip(CircleShape).background(esquema.secondaryContainer),
                    contentAlignment = Alignment.Center
                ) {
                    if (portada != null) {
                        AsyncImage(
                            model = portada,
                            contentDescription = null,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize()
                        )
                    } else {
                        Icon(Icons.Rounded.MusicNote, contentDescription = null)
                    }
                }
                Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
                    Text(
                        e.titulo,
                        style = MaterialTheme.typography.titleSmall,
                        maxLines = 1,
                        modifier = Modifier.basicMarquee()
                    )
                    Text(
                        e.artista,
                        style = MaterialTheme.typography.bodySmall,
                        maxLines = 1,
                        color = esquema.onPrimaryContainer.copy(alpha = 0.7f)
                    )
                }
                BotonMini(Icons.Rounded.SkipPrevious, "Anterior", 40.dp, esquema.surface, esquema.onSurface) {
                    ControlMusica.anterior(ctx)
                }
                Spacer(Modifier.width(6.dp))
                BotonMini(
                    if (e.sonando) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                    if (e.sonando) "Pausar" else "Reproducir",
                    50.dp, esquema.primary, esquema.onPrimary
                ) { ControlMusica.alternar(ctx) }
                Spacer(Modifier.width(6.dp))
                BotonMini(Icons.Rounded.SkipNext, "Siguiente", 40.dp, esquema.surface, esquema.onSurface) {
                    ControlMusica.siguiente(ctx)
                }
            }
        }
    }
}

@Composable
private fun BotonMini(
    icono: ImageVector,
    descripcion: String,
    tamano: Dp,
    fondo: Color,
    tinta: Color,
    alTocar: () -> Unit
) {
    Surface(
        onClick = alTocar,
        shape = CircleShape,
        color = fondo,
        contentColor = tinta,
        modifier = Modifier.size(tamano)
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(icono, contentDescription = descripcion, modifier = Modifier.size(22.dp))
        }
    }
}
