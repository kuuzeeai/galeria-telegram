@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)

package com.kuzeai.galeriatelegram

import android.content.Context
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.windowInsetsTopHeight
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import java.security.MessageDigest
import java.security.SecureRandom

/**
 * Carpeta privada: las fotos y videos que se meten aquí se esconden de la galería, de álbumes,
 * de favoritos y de la búsqueda. Siguen en tu canal de Telegram; solo se guarda en el teléfono
 * cuáles son privados y la contraseña (cifrada con SHA-256 y sal, nunca en texto).
 */
object Privada {
    private fun prefs(ctx: Context) = ctx.getSharedPreferences("galeria", Context.MODE_PRIVATE)

    fun leer(ctx: Context): Set<Long> =
        prefs(ctx).getStringSet("privados", emptySet())!!.mapNotNull { it.toLongOrNull() }.toSet()

    fun guardar(ctx: Context, ids: Set<Long>) {
        prefs(ctx).edit().putStringSet("privados", ids.map { it.toString() }.toSet()).apply()
    }

    fun tieneClave(ctx: Context): Boolean = prefs(ctx).getString("privada_hash", null) != null

    fun definirClave(ctx: Context, clave: String) {
        val bytes = ByteArray(16)
        SecureRandom().nextBytes(bytes)
        val sal = hex(bytes)
        prefs(ctx).edit()
            .putString("privada_sal", sal)
            .putString("privada_hash", resumen(sal, clave))
            .apply()
    }

    fun verificar(ctx: Context, clave: String): Boolean {
        val p = prefs(ctx)
        val sal = p.getString("privada_sal", null) ?: return false
        val guardado = p.getString("privada_hash", null) ?: return false
        return MessageDigest.isEqual(guardado.toByteArray(), resumen(sal, clave).toByteArray())
    }

    private fun resumen(sal: String, clave: String): String =
        hex(MessageDigest.getInstance("SHA-256").digest((sal + clave).toByteArray()))

    private fun hex(bytes: ByteArray): String = bytes.joinToString("") { "%02x".format(it) }
}

/**
 * Detecta el zoom con dos dedos (separarlos) sin quitarle los toques a nadie:
 * mira los gestos primero y no consume nada, así el desplazamiento y la selección siguen igual.
 */
@Composable
internal fun Modifier.alZoomConDosDedos(alZoom: () -> Unit): Modifier {
    val actual by rememberUpdatedState(alZoom)
    return pointerInput(Unit) {
        // Hay que separar mucho los dedos (casi el doble y al menos 130 dp) para no abrirla sin querer
        val minimo = 130.dp.toPx()
        awaitEachGesture {
            awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
            var inicial = 0f
            var disparado = false
            do {
                val evento = awaitPointerEvent(PointerEventPass.Initial)
                val activos = evento.changes.filter { it.pressed }
                if (activos.size >= 2 && !disparado) {
                    val d = (activos[0].position - activos[1].position).getDistance()
                    if (inicial == 0f) {
                        inicial = d
                    } else if (d > inicial * 1.8f && d - inicial > minimo) {
                        disparado = true
                        actual()
                    }
                } else if (activos.size < 2) {
                    inicial = 0f
                }
            } while (evento.changes.any { it.pressed })
        }
    }
}

/** Pantalla completa de la carpeta privada: primero pide o crea la contraseña, luego muestra el contenido. */
@Composable
fun PantallaPrivada(
    modifier: Modifier = Modifier,
    elementos: List<ItemGaleria>?,
    alCargar: (List<ItemGaleria>) -> Unit,
    privados: Set<Long>,
    alCambiarPrivados: (Set<Long>) -> Unit,
    favoritos: Set<Long>,
    alFavorito: (ItemGaleria) -> Unit,
    albumes: Map<String, Set<Long>>,
    guardarAlbumes: (Map<String, Set<Long>>) -> Unit,
    alCerrar: () -> Unit
) {
    val ctx = LocalContext.current
    var tieneClave by remember { mutableStateOf(Privada.tieneClave(ctx)) }
    var desbloqueada by remember { mutableStateOf(false) }
    // Atrás cierra la privada; la selección, el selector y el visor tienen su propio atrás, que tiene prioridad
    BackHandler { alCerrar() }

    Box(modifier.fillMaxSize().background(MaterialTheme.colorScheme.surface).pointerInput(Unit) {}) {
        if (!desbloqueada) {
            PuertaPrivada(
                nueva = !tieneClave,
                alEnviar = { clave, repetida ->
                    if (!tieneClave) {
                        when {
                            clave.isEmpty() -> "Escribe una contraseña"
                            clave != repetida -> "Las contraseñas no coinciden"
                            else -> {
                                Privada.definirClave(ctx, clave)
                                tieneClave = true
                                desbloqueada = true
                                null
                            }
                        }
                    } else if (Privada.verificar(ctx, clave)) {
                        desbloqueada = true
                        null
                    } else {
                        "Contraseña incorrecta"
                    }
                },
                alCerrar = alCerrar
            )
        } else {
            ContenidoPrivada(
                elementos, alCargar, privados, alCambiarPrivados,
                favoritos, alFavorito, albumes, guardarAlbumes, alCerrar
            )
        }
    }
}

/** Campo de contraseña con el mismo estilo del buscador: redondo, relleno y sin línea. */
@Composable
private fun CampoClave(
    valor: String,
    alCambiar: (String) -> Unit,
    etiqueta: String,
    fondo: Color,
    transformacion: VisualTransformation = PasswordVisualTransformation(),
    extremo: (@Composable () -> Unit)? = null,
    accion: ImeAction = ImeAction.Done,
    alAccion: (() -> Unit)? = null
) {
    TextField(
        value = valor,
        onValueChange = alCambiar,
        singleLine = true,
        shape = CircleShape,
        placeholder = { Text(etiqueta) },
        visualTransformation = transformacion,
        keyboardOptions = KeyboardOptions(imeAction = accion),
        keyboardActions = if (alAccion == null) KeyboardActions.Default else KeyboardActions(onDone = { alAccion() }, onNext = { alAccion() }, onGo = { alAccion() }),
        trailingIcon = extremo,
        colors = TextFieldDefaults.colors(
            focusedIndicatorColor = Color.Transparent,
            unfocusedIndicatorColor = Color.Transparent,
            focusedContainerColor = fondo,
            unfocusedContainerColor = fondo
        ),
        modifier = Modifier.fillMaxWidth()
    )
}

@Composable
private fun PuertaPrivada(nueva: Boolean, alEnviar: (String, String) -> String?, alCerrar: () -> Unit) {
    var clave by remember { mutableStateOf("") }
    var repetir by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }
    var ver by remember { mutableStateOf(false) }
    val transformacion = if (ver) VisualTransformation.None else PasswordVisualTransformation()
    val foco = LocalFocusManager.current
    val enviar: () -> Unit = { error = alEnviar(clave, repetir) }
    val siguiente: () -> Unit = { foco.moveFocus(FocusDirection.Down) }
    Column(
        Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.systemBars).padding(24.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Icon(painterResource(R.drawable.ic_candado), contentDescription = null, modifier = Modifier.size(48.dp))
        Spacer(Modifier.height(16.dp))
        Text(
            if (nueva) "Crea tu carpeta privada" else "Carpeta privada",
            style = MaterialTheme.typography.titleLargeEmphasized
        )
        Spacer(Modifier.height(8.dp))
        Text(
            if (nueva) "Elige una contraseña. Puede ser lo que quieras, de cualquier largo. " +
                "Si la olvidas no se puede recuperar."
            else "Escribe tu contraseña para entrar.",
            style = MaterialTheme.typography.bodyMedium
        )
        Spacer(Modifier.height(20.dp))
        CampoClave(
            valor = clave,
            alCambiar = { clave = it; error = null },
            etiqueta = "Contraseña",
            fondo = MaterialTheme.colorScheme.surfaceContainerHigh,
            transformacion = transformacion,
            extremo = { TextButton(onClick = { ver = !ver }) { Text(if (ver) "Ocultar" else "Ver") } },
            accion = if (nueva) ImeAction.Next else ImeAction.Done,
            alAccion = if (nueva) siguiente else enviar
        )
        if (nueva) {
            Spacer(Modifier.height(8.dp))
            CampoClave(
                valor = repetir,
                alCambiar = { repetir = it; error = null },
                accion = ImeAction.Done,
                alAccion = enviar,
                etiqueta = "Repite la contraseña",
                fondo = MaterialTheme.colorScheme.surfaceContainerHigh,
                transformacion = transformacion
            )
        }
        error?.let {
            Spacer(Modifier.height(8.dp))
            Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium)
        }
        Spacer(Modifier.height(20.dp))
        FilledTonalButton(onClick = { error = alEnviar(clave, repetir) }) {
            Text(if (nueva) "Guardar y entrar" else "Entrar")
        }
        TextButton(onClick = alCerrar) { Text("Cancelar") }
    }
}

@Composable
private fun ContenidoPrivada(
    elementos: List<ItemGaleria>?,
    alCargar: (List<ItemGaleria>) -> Unit,
    privados: Set<Long>,
    alCambiarPrivados: (Set<Long>) -> Unit,
    favoritos: Set<Long>,
    alFavorito: (ItemGaleria) -> Unit,
    albumes: Map<String, Set<Long>>,
    guardarAlbumes: (Map<String, Set<Long>>) -> Unit,
    alCerrar: () -> Unit
) {
    val ctx = LocalContext.current
    val estado = rememberLazyGridState()
    var abierto by remember { mutableStateOf<ItemGaleria?>(null) }
    var navegables by remember { mutableStateOf<List<ItemGaleria>>(emptyList()) }
    var agregando by remember { mutableStateOf(false) }
    var cambiarClave by remember { mutableStateOf(false) }
    val lista = remember(elementos, privados) {
        elementos?.filter { it.id in privados } ?: emptyList()
    }

    Column(Modifier.fillMaxSize()) {
        Spacer(
            Modifier.fillMaxWidth()
                .windowInsetsTopHeight(WindowInsets.statusBars)
                .background(MaterialTheme.colorScheme.surface)
        )
        val cabecera: @Composable () -> Unit = {
            Row(
                Modifier.fillMaxWidth().padding(start = 4.dp, end = 12.dp, top = 40.dp, bottom = 12.dp),
                verticalAlignment = Alignment.Top
            ) {
                Column(Modifier.weight(1f)) {
                    Text("Privada", style = MaterialTheme.typography.headlineLargeEmphasized)
                    Text(
                        textoCantidad(lista.size),
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                FilledTonalIconButton(onClick = { cambiarClave = true }, modifier = Modifier.size(44.46.dp)) {
                    Icon(
                        painterResource(R.drawable.ic_ajustes),
                        contentDescription = "Cambiar contraseña",
                        modifier = Modifier.size(20.52.dp)
                    )
                }
                Spacer(Modifier.width(8.dp))
                FilledTonalIconButton(onClick = { agregando = true }, modifier = Modifier.size(44.46.dp)) {
                    Icon(
                        painterResource(R.drawable.ic_agregar),
                        contentDescription = "Agregar de la galería",
                        modifier = Modifier.size(20.52.dp)
                    )
                }
                Spacer(Modifier.width(8.dp))
                FilledTonalIconButton(onClick = alCerrar, modifier = Modifier.size(44.46.dp)) {
                    Icon(
                        painterResource(R.drawable.ic_candado),
                        contentDescription = "Bloquear y salir",
                        modifier = Modifier.size(20.52.dp)
                    )
                }
            }
        }
        Box(Modifier.fillMaxSize()) {
            if (lista.isEmpty()) {
                Column(Modifier.fillMaxSize()) {
                    cabecera()
                    Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                        Column(
                            Modifier.padding(32.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Text("Aquí no hay nada todavía", style = MaterialTheme.typography.titleLargeEmphasized)
                            Text(
                                "Toca + para mover fotos y videos de tu galería a esta carpeta.",
                                style = MaterialTheme.typography.bodyMedium
                            )
                        }
                    }
                }
            } else {
                CuadriculaSeleccionable(
                    lista = lista,
                    estado = estado,
                    conCarrusel = false,
                    favoritos = favoritos,
                    elementos = elementos,
                    alCargar = alCargar,
                    albumes = albumes,
                    guardarAlbumes = guardarAlbumes,
                    cabecera = cabecera,
                    alSacar = { sacados ->
                        alCambiarPrivados(privados - sacados.map { it.id }.toSet())
                        Toast.makeText(
                            ctx,
                            if (sacados.size == 1) "Sacado de la carpeta privada"
                            else "${sacados.size} sacados de la carpeta privada",
                            Toast.LENGTH_SHORT
                        ).show()
                    }
                ) { navegables = lista; abierto = it }
            }
        }
    }

    abierto?.let { item ->
        Visor(
            item = item,
            lista = navegables,
            alBorrado = { borrado ->
                val i = navegables.indexOfFirst { it.id == borrado.id }
                val resto = navegables.filter { it.id != borrado.id }
                alCargar((elementos ?: emptyList()).filter { it.id != borrado.id })
                navegables = resto
                abierto = resto.getOrNull(minOf(i, resto.lastIndex))
            },
            favoritos = favoritos,
            alFavorito = alFavorito,
            carpetas = albumes,
            alAlternar = { n, x ->
                val dentro = albumes[n] ?: emptySet()
                guardarAlbumes(albumes + (n to (if (x.id in dentro) dentro - x.id else dentro + x.id)))
            },
            alNueva = { n, x ->
                guardarAlbumes(albumes + (n to ((albumes[n] ?: emptySet()) + x.id)))
            }
        ) { abierto = null }
    }

    if (agregando) {
        SelectorPrivada(
            elementos = elementos,
            privados = privados,
            favoritos = favoritos,
            alAgregar = { ids ->
                alCambiarPrivados(privados + ids)
                agregando = false
                Toast.makeText(
                    ctx,
                    if (ids.size == 1) "Movido a la carpeta privada" else "${ids.size} movidos a la carpeta privada",
                    Toast.LENGTH_SHORT
                ).show()
            },
            alCerrar = { agregando = false }
        )
    }

    if (cambiarClave) {
        var nueva by remember { mutableStateOf("") }
        var repetida by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { cambiarClave = false },
            title = { Text("Cambiar contraseña") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    CampoClave(
                        valor = nueva,
                        alCambiar = { nueva = it },
                        etiqueta = "Contraseña nueva",
                        fondo = MaterialTheme.colorScheme.surfaceContainerHighest
                    )
                    CampoClave(
                        valor = repetida,
                        alCambiar = { repetida = it },
                        etiqueta = "Repite la contraseña",
                        fondo = MaterialTheme.colorScheme.surfaceContainerHighest
                    )
                }
            },
            confirmButton = {
                TextButton(
                    enabled = nueva.isNotEmpty() && nueva == repetida,
                    onClick = {
                        Privada.definirClave(ctx, nueva)
                        cambiarClave = false
                        Toast.makeText(ctx, "Contraseña cambiada", Toast.LENGTH_SHORT).show()
                    }
                ) { Text("Guardar") }
            },
            dismissButton = { TextButton(onClick = { cambiarClave = false }) { Text("Cancelar") } }
        )
    }
}

/** El "+" de la carpeta privada: la galería normal para elegir qué mover. */
@Composable
internal fun SelectorPrivada(
    elementos: List<ItemGaleria>?,
    privados: Set<Long>,
    favoritos: Set<Long>,
    titulo: String = "Mover a privada",
    subtitulo: String = "Toca las fotos y videos que quieras esconder.",
    boton: String = "Mover",
    alAgregar: (Set<Long>) -> Unit,
    alCerrar: () -> Unit
) {
    val disponibles = remember(elementos, privados) {
        elementos?.filter { it.id !in privados } ?: emptyList()
    }
    val estado = rememberLazyGridState()
    var marcados by remember { mutableStateOf<Set<Long>>(emptySet()) }
    BackHandler { alCerrar() }
    val alternar = { x: ItemGaleria ->
        marcados = if (x.id in marcados) marcados - x.id else marcados + x.id
    }

    Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.surface).pointerInput(Unit) {}) {
        Column(Modifier.fillMaxSize()) {
            Spacer(
                Modifier.fillMaxWidth()
                    .windowInsetsTopHeight(WindowInsets.statusBars)
                    .background(MaterialTheme.colorScheme.surface)
            )
            Box(Modifier.fillMaxSize()) {
                Cuadricula(
                    lista = disponibles,
                    estado = estado,
                    conCarrusel = false,
                    favoritos = favoritos,
                    cabecera = {
                        Column(Modifier.fillMaxWidth().padding(start = 4.dp, top = 72.dp, bottom = 12.dp)) {
                            Text(titulo, style = MaterialTheme.typography.headlineLargeEmphasized)
                            Text(
                                subtitulo,
                                style = MaterialTheme.typography.bodyLarge,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    },
                    seleccion = marcados,
                    alSeleccionar = alternar,
                    alTocar = alternar
                )
                Surface(
                    modifier = Modifier.align(Alignment.TopCenter).fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    shape = RoundedCornerShape(36.dp),
                    color = MaterialTheme.colorScheme.secondaryContainer,
                    shadowElevation = 6.dp
                ) {
                    Row(
                        Modifier.padding(horizontal = 4.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        IconButton(onClick = alCerrar) {
                            Icon(painterResource(R.drawable.ic_cerrar), contentDescription = "Cancelar")
                        }
                        Text(
                            "${marcados.size}",
                            style = MaterialTheme.typography.titleLarge,
                            modifier = Modifier.weight(1f).padding(start = 4.dp)
                        )
                        TextButton(onClick = { marcados = disponibles.map { it.id }.toSet() }) { Text("Todo") }
                        FilledTonalButton(
                            enabled = marcados.isNotEmpty(),
                            onClick = { alAgregar(marcados) }
                        ) { Text(boton) }
                    }
                }
            }
        }
    }
}
