@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)

package com.kuzeai.galeriatelegram

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch

/** Respaldo de favoritos y álbumes dentro de tu canal (ver [RespaldoDatos]). */
@Composable
fun PanelDatos(
    favoritos: Set<Long>,
    albumes: Map<String, Set<Long>>,
    alRestaurar: (DatosGuardados) -> Unit
) {
    val ctx = LocalContext.current
    val alcance = rememberCoroutineScope()
    var ocupado by remember { mutableStateOf(false) }
    var mensaje by remember { mutableStateOf<String?>(null) }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.fillMaxWidth()) {
        Text(
            "Tus favoritos y álbumes se guardan solos en tu canal «Mi Galería» (un archivo diminuto que no aparece en la galería). " +
                "Si cambias de celular, se recuperan al iniciar sesión.",
            style = MaterialTheme.typography.bodyLarge
        )
        FilledTonalButton(
            onClick = {
                alcance.launch {
                    ocupado = true
                    mensaje = "Guardando…"
                    val error = RespaldoDatos.subir(ctx, favoritos, albumes, forzar = true)
                    mensaje = error ?: "Guardado en tu canal"
                    ocupado = false
                }
            },
            enabled = !ocupado,
            shapes = ButtonDefaults.shapes(),
            modifier = Modifier.fillMaxWidth().height(ButtonDefaults.MediumContainerHeight)
        ) { Text("Guardar ahora") }
        FilledTonalButton(
            onClick = {
                alcance.launch {
                    ocupado = true
                    mensaje = "Buscando la copia…"
                    when (val r = RespaldoDatos.restaurar(ctx)) {
                        is RespaldoDatos.Resultado.Hallado -> {
                            alRestaurar(r.datos)
                            mensaje = "Recuperados ${r.datos.favoritos.size} favoritos y ${r.datos.albumes.size} álbumes"
                        }
                        is RespaldoDatos.Resultado.NoHay -> mensaje = "No hay ninguna copia en tu canal todavía"
                        is RespaldoDatos.Resultado.Fallo -> mensaje = r.motivo
                    }
                    ocupado = false
                }
            },
            enabled = !ocupado,
            shapes = ButtonDefaults.shapes(),
            modifier = Modifier.fillMaxWidth().height(ButtonDefaults.MediumContainerHeight)
        ) { Text("Restaurar desde Telegram") }
        mensaje?.let { Text(it, style = MaterialTheme.typography.bodyMedium) }
    }
}
