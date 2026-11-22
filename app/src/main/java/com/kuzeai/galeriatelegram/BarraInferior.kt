package com.kuzeai.galeriatelegram

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp

@Composable
fun BarraInferior(seleccion: Int, alElegir: (Int) -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 12.dp),
        horizontalArrangement = Arrangement.Center
    ) {
        Surface(
            shape = RoundedCornerShape(32.dp),
            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.92f)
        ) {
            Row(
                modifier = Modifier.padding(6.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Pestana(R.drawable.ic_inicio, "Inicio", seleccion == 0) { alElegir(0) }
                Pestana(R.drawable.ic_galeria, "Galería", seleccion == 1) { alElegir(1) }
            }
        }
    }
}

@Composable
private fun Pestana(icono: Int, texto: String, elegida: Boolean, alTocar: () -> Unit) {
    val animacion = spring<androidx.compose.ui.graphics.Color>(
        dampingRatio = Spring.DampingRatioMediumBouncy,
        stiffness = Spring.StiffnessMediumLow
    )
    val fondo by animateColorAsState(
        targetValue = if (elegida) MaterialTheme.colorScheme.primary
        else androidx.compose.ui.graphics.Color.Transparent,
        animationSpec = animacion,
        label = "fondoPestana"
    )
    val contenido by animateColorAsState(
        targetValue = if (elegida) MaterialTheme.colorScheme.onPrimary
        else MaterialTheme.colorScheme.onSurfaceVariant,
        animationSpec = animacion,
        label = "contenidoPestana"
    )
    Surface(
        onClick = alTocar,
        shape = RoundedCornerShape(28.dp),
        color = fondo,
        contentColor = contenido
    ) {
        Row(
            modifier = Modifier.height(48.dp).padding(horizontal = 18.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(painterResource(icono), contentDescription = null, modifier = Modifier.size(22.dp))
            Text(text = texto, style = MaterialTheme.typography.labelLarge, maxLines = 1)
        }
    }
}
