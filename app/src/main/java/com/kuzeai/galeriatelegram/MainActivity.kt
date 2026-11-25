package com.kuzeai.galeriatelegram

import android.os.Build
import android.os.Bundle
import kotlinx.coroutines.Job
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.toShape
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.res.painterResource
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.LargeFlexibleTopAppBar
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MotionScheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.runtime.derivedStateOf
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.zIndex

class MainActivity : ComponentActivity() {
    private var limpieza: Job? = null

    override fun onStart() {
        super.onStart()
        limpieza?.cancel()
    }

    override fun onStop() {
        super.onStop()
        limpieza = MainScope().launch {
            delay(60_000)
            if (!Respaldo.activo()) Limpieza.todo()
        }
    }

    override fun onResume() {
        super.onResume()
        reconectarTelegram()
        Automatico.asegurar(applicationContext)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        TelegramAuth.iniciar(applicationContext)
        setContent {
            AppTheme {
                Pantalla()
            }
        }
    }
}

@Composable
@OptIn(androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class)
fun AppTheme(content: @Composable () -> Unit) {
    val oscuro = isSystemInDarkTheme()
    val context = LocalContext.current
    val colores = if (Build.VERSION.SDK_INT >= 31) {
        if (oscuro) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
    } else {
        if (oscuro) darkColorScheme() else lightColorScheme()
    }
    androidx.compose.material3.MaterialExpressiveTheme(
        colorScheme = colores,
        motionScheme = MotionScheme.expressive(),
        content = content
    )
}

private fun subtitulo(e: TelegramAuth.Estado): String = when (e) {
    is TelegramAuth.Estado.Iniciando -> "Conectando…"
    is TelegramAuth.Estado.PedirTelefono -> "Inicia sesión"
    is TelegramAuth.Estado.PedirCodigo -> "Código de verificación"
    is TelegramAuth.Estado.PedirPassword -> "Verificación en dos pasos"
    is TelegramAuth.Estado.Listo -> "Conectado"
    is TelegramAuth.Estado.NoSoportado -> "Paso no soportado"
}

/** Cada pestaña queda siempre lista; al cambiar solo se desvanece la nueva por encima de la anterior. */
@Composable
private fun CapaPestana(activa: Boolean, contenido: @Composable () -> Unit) {
    val t = animateFloatAsState(if (activa) 1f else 0f, tween(220), label = "capa")
    val fondo = MaterialTheme.colorScheme.surface
    Box(
        Modifier.fillMaxSize()
            .zIndex(if (activa) 1f else 0f)
            .graphicsLayer {
                alpha = if (activa) t.value else if (t.value > 0f) 1f else 0f
            }
            .background(fondo)
            .pointerInput(Unit) {}
    ) {
        contenido()
    }
}

@Composable
fun Pantalla() {
    val ctx = LocalContext.current
    val estado by TelegramAuth.estado.collectAsState()
    val cargando by TelegramAuth.cargando.collectAsState()
    val error by TelegramAuth.error.collectAsState()
    // 0 = Galería (pantalla principal), 1 = Álbumes, 2 = Favoritos; Ajustes se abre desde la Galería
    var pestana by rememberSaveable { mutableIntStateOf(0) }
    var verAjustes by rememberSaveable { mutableStateOf(false) }
    BackHandler(enabled = verAjustes) { verAjustes = false }
    // Desde Álbumes o Favoritos, "atrás" vuelve a la Galería; desde la Galería sale de la app
    BackHandler(enabled = !verAjustes && pestana != 0) { pestana = 0 }
    var busqueda by rememberSaveable { mutableStateOf(false) }
    var elementos by remember { mutableStateOf<List<ItemGaleria>?>(null) }
    val cuadricula = rememberLazyGridState()
    var favoritos by remember { mutableStateOf(Favoritos.leer(ctx)) }
    var albumes by remember { mutableStateOf(Carpetas.leer(ctx)) }
    val alFavorito = { x: ItemGaleria ->
        favoritos = if (x.id in favoritos) favoritos - x.id else favoritos + x.id
        Favoritos.guardar(ctx, favoritos)
    }
    val guardarAlbumes = { nuevo: Map<String, Set<Long>> ->
        albumes = nuevo
        Carpetas.guardar(ctx, nuevo)
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.surface,
        contentWindowInsets = WindowInsets(0, 0, 0, 0)
    ) { _ ->
        Box(Modifier.fillMaxSize()) {
            if (estado is TelegramAuth.Estado.Listo) {
                CapaPestana(!verAjustes && pestana == 0) {
                    Galeria(
                        modifier = Modifier.fillMaxSize(),
                        elementos = elementos,
                        alCargar = { elementos = it },
                        cuadricula = cuadricula,
                        busqueda = busqueda,
                        alCerrarBusqueda = { busqueda = false },
                        alAjustes = { busqueda = false; verAjustes = true },
                        favoritos = favoritos,
                        alFavorito = alFavorito,
                        albumes = albumes,
                        guardarAlbumes = guardarAlbumes
                    )
                }
                CapaPestana(!verAjustes && pestana == 1) {
                    Albumes(
                        modifier = Modifier.fillMaxSize(),
                        activa = !verAjustes && pestana == 1,
                        elementos = elementos,
                        alCargar = { elementos = it },
                        favoritos = favoritos,
                        alFavorito = alFavorito,
                        albumes = albumes,
                        guardarAlbumes = guardarAlbumes
                    )
                }
                CapaPestana(!verAjustes && pestana == 2) {
                    PantallaFavoritos(
                        modifier = Modifier.fillMaxSize(),
                        elementos = elementos,
                        alCargar = { elementos = it },
                        favoritos = favoritos,
                        alFavorito = alFavorito,
                        albumes = albumes,
                        guardarAlbumes = guardarAlbumes
                    )
                }
                CapaPestana(verAjustes) {
                    Ajustes(Modifier.fillMaxSize(), alVolver = { verAjustes = false })
                }
                BarraInferior(
                    seleccion = if (verAjustes) -1 else pestana,
                    mostrarBusqueda = pestana == 0 && !verAjustes,
                    busquedaActiva = busqueda,
                    alElegir = { busqueda = false; verAjustes = false; pestana = it },
                    alBuscar = { busqueda = !busqueda },
                    modifier = Modifier.align(Alignment.BottomCenter).zIndex(2f)
                )
            } else {
                PantallaAcceso(estado, cargando, error)
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun PantallaAcceso(estado: TelegramAuth.Estado, cargando: Boolean, error: String?) {
    val scroll = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()
    Column(Modifier.fillMaxSize().nestedScroll(scroll.nestedScrollConnection)) {
        LargeFlexibleTopAppBar(
            title = { Text("TeleGalería", style = MaterialTheme.typography.headlineLargeEmphasized) },
            subtitle = { Text(subtitulo(estado)) },
            scrollBehavior = scroll
        )
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(20.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Box(
                Modifier.size(104.dp).background(
                    MaterialTheme.colorScheme.primaryContainer,
                    MaterialShapes.Cookie12Sided.toShape()
                ),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    painterResource(R.drawable.ic_enviar), null,
                    Modifier.size(48.dp),
                    tint = MaterialTheme.colorScheme.onPrimaryContainer
                )
            }
            Surface(
                shape = RoundedCornerShape(32.dp),
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(24.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    when (estado) {
                        is TelegramAuth.Estado.Iniciando -> Conectando()
                        is TelegramAuth.Estado.PedirTelefono -> Formulario(
                            titulo = "Tu número de Telegram",
                            ayuda = "Escríbelo con el código de país (empieza con +).",
                            etiqueta = "Número de teléfono",
                            boton = "Enviar código",
                            teclado = KeyboardType.Phone,
                            secreto = false,
                            cargando = cargando,
                            onEnviar = { TelegramAuth.enviarTelefono(it) }
                        )
                        is TelegramAuth.Estado.PedirCodigo -> Formulario(
                            titulo = "Escribe el código",
                            ayuda = "Telegram te lo envió a tu app de Telegram (o por SMS).",
                            etiqueta = "Código",
                            boton = "Entrar",
                            teclado = KeyboardType.Number,
                            secreto = false,
                            cargando = cargando,
                            onEnviar = { TelegramAuth.enviarCodigo(it) }
                        )
                        is TelegramAuth.Estado.PedirPassword -> Formulario(
                            titulo = "Tu contraseña",
                            ayuda = "Tu cuenta tiene verificación en dos pasos.",
                            etiqueta = "Contraseña",
                            boton = "Continuar",
                            teclado = KeyboardType.Password,
                            secreto = true,
                            cargando = cargando,
                            onEnviar = { TelegramAuth.enviarPassword(it) }
                        )
                        is TelegramAuth.Estado.Listo -> {}
                        is TelegramAuth.Estado.NoSoportado -> Text(
                            "Paso no soportado todavía: " + estado.nombre,
                            style = MaterialTheme.typography.bodyLarge
                        )
                    }
                    error?.let { mensaje ->
                        Text(
                            mensaje,
                            color = MaterialTheme.colorScheme.error,
                            style = MaterialTheme.typography.bodyMedium
                        )
                    }
                }
            }
        }
    }
}

@OptIn(androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun Conectando() {
    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        androidx.compose.material3.LoadingIndicator()
        Text("Conectando con Telegram…", style = MaterialTheme.typography.titleMedium)
    }
}

@OptIn(androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun Formulario(
    titulo: String,
    ayuda: String,
    etiqueta: String,
    boton: String,
    teclado: KeyboardType,
    secreto: Boolean,
    cargando: Boolean,
    onEnviar: (String) -> Unit
) {
    var texto by remember { mutableStateOf("") }
    Text(titulo, style = MaterialTheme.typography.headlineMediumEmphasized)
    Text(ayuda, style = MaterialTheme.typography.bodyLarge)
    OutlinedTextField(
        value = texto,
        onValueChange = { texto = it },
        label = { Text(etiqueta) },
        singleLine = true,
        shape = androidx.compose.foundation.shape.CircleShape,
        keyboardOptions = KeyboardOptions(keyboardType = teclado),
        visualTransformation = if (secreto) PasswordVisualTransformation() else VisualTransformation.None,
        modifier = Modifier.fillMaxWidth()
    )
    Button(
        onClick = { onEnviar(texto) },
        enabled = texto.isNotBlank() && !cargando,
        shapes = androidx.compose.material3.ButtonDefaults.shapes(),
        modifier = Modifier
            .fillMaxWidth()
            .height(androidx.compose.material3.ButtonDefaults.MediumContainerHeight)
    ) {
        if (cargando) {
            CircularProgressIndicator(modifier = Modifier.size(24.dp), strokeWidth = 3.dp)
        } else {
            Text(boton)
        }
    }
}
