@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)

package com.kuzeai.galeriatelegram

import android.app.WallpaperManager
import android.content.Context
import android.content.Intent
import android.widget.Toast
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

// ============================================================================
//  Menú de tres puntos del visor con el diseño de la app (Material 3 Expressive)
//  y la opción "Fondo de pantalla".
// ============================================================================

/** Contenedor del menú: esquinas muy redondeadas y tono de la app. */
@Composable
internal fun MenuVisorExpresivo(
    expanded: Boolean,
    onDismissRequest: () -> Unit,
    content: @Composable ColumnScope.() -> Unit
) {
    DropdownMenu(
        expanded = expanded,
        onDismissRequest = onDismissRequest,
        shape = RoundedCornerShape(28.dp),
        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
        tonalElevation = 3.dp,
        shadowElevation = 6.dp
    ) {
        Column(
            Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            content()
        }
    }
}

/** Opción del menú: píldora redondeada con el icono dentro de un círculo de color. */
@Composable
internal fun ItemMenuExpresivo(
    text: @Composable () -> Unit,
    leadingIcon: @Composable () -> Unit,
    onClick: () -> Unit
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(22.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHighest,
        contentColor = MaterialTheme.colorScheme.onSurface
    ) {
        Row(
            Modifier.widthIn(min = 230.dp).padding(horizontal = 10.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Surface(
                shape = CircleShape,
                color = MaterialTheme.colorScheme.primaryContainer,
                contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                modifier = Modifier.size(40.dp)
            ) {
                Box(contentAlignment = Alignment.Center) { leadingIcon() }
            }
            androidx.compose.runtime.CompositionLocalProvider(
                androidx.compose.material3.LocalTextStyle provides MaterialTheme.typography.titleMedium
            ) { text() }
        }
    }
}

/**
 * Abre el recortador de fondo de pantalla de Android con esta foto
 * (ahí eliges si va en la pantalla de inicio, en la de bloqueo o en ambas).
 */
internal suspend fun ponerFondoDePantalla(ctx: Context, item: ItemGaleria) {
    Toast.makeText(ctx, "Preparando el fondo de pantalla…", Toast.LENGTH_SHORT).show()
    val c = TelegramAuth.cliente
    val ruta = if (c != null) Miniaturas.rutaArchivo(c, item.archivoId) else null
    if (ruta == null) {
        Toast.makeText(ctx, "No se pudo preparar la foto", Toast.LENGTH_SHORT).show()
        return
    }
    val uri = try {
        withContext(Dispatchers.IO) {
            val dir = File(ctx.cacheDir, "compartir")
            dir.mkdirs()
            dir.listFiles()?.forEach { it.delete() }
            val nombre = item.nombre.replace(Regex("[^\\p{L}\\p{N}._ -]"), "_").ifBlank { "fondo.jpg" }
            val destino = File(dir, nombre)
            File(ruta).copyTo(destino, overwrite = true)
            FileProvider.getUriForFile(ctx, ctx.packageName + ".fileprovider", destino)
        }
    } catch (e: Exception) {
        Toast.makeText(ctx, "No se pudo preparar la foto", Toast.LENGTH_SHORT).show()
        return
    }
    // 1.º el recortador oficial de Android; 2.º, si no existe, el selector "Usar como…"
    try {
        val recortador = WallpaperManager.getInstance(ctx).getCropAndSetWallpaperIntent(uri)
        recortador.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        ctx.startActivity(recortador)
        return
    } catch (e: Exception) {
        // sigue con el plan B
    }
    try {
        val usarComo = Intent(Intent.ACTION_ATTACH_DATA).apply {
            addCategory(Intent.CATEGORY_DEFAULT)
            setDataAndType(uri, "image/*")
            putExtra("mimeType", "image/*")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        ctx.startActivity(Intent.createChooser(usarComo, "Usar como fondo de pantalla"))
    } catch (e: Exception) {
        Toast.makeText(ctx, "Este teléfono no permite poner el fondo desde aquí", Toast.LENGTH_LONG).show()
    }
}
