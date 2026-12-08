package com.kuzeai.galeriatelegram

import android.content.Context
import android.os.Build
import android.os.Bundle
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import androidx.activity.ComponentActivity
import androidx.activity.compose.PredictiveBackHandler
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.mutableFloatStateOf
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
private fun CapaPestana(activa: Boolean, atras: Float = 0f, contenido: @Composable () -> Unit) {
    val t = animateFloatAsState(if (activa) 1f else 0f, tween(220), label = "capa")
    val fondo = MaterialTheme.colorScheme.surface
    Box(
        Modifier.fillMaxSize()
            .zIndex(if (activa) 1f else 0f)
            .graphicsLayer {
                alpha = if (activa) t.value else if (t.value > 0f) 1f else 0f
                // Gesto atrás con vista previa: la pantalla se encoge mientras arrastras
                if (activa && atras > 0f) {
                    val e = 1f - 0.08f * atras
                    scaleX = e
                    scaleY = e
                }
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
    // Atrás con vista previa: desde Ajustes vuelve a donde estabas; desde Álbumes o Favoritos
    // vuelve a la Galería; desde la Galería sale de la app
    var progresoAtras by remember { mutableFloatStateOf(0f) }
    PredictiveBackHandler(enabled = verAjustes || pestana != 0) { eventos ->
        try {
            eventos.collect { progresoAtras = it.progress }
            if (verAjustes) { verAjustes = false } else { pestana = if (pestana == 2) 1 else 0 }
        } catch (e: CancellationException) {
            // El gesto se canceló: la pantalla vuelve a su tamaño
        } finally {
            progresoAtras = 0f
        }
    }
    var busqueda by rememberSaveable { mutableStateOf(false) }
    var elementos by remember { mutableStateOf<List<ItemGaleria>?>(null) }
    val cuadricula = rememberLazyGridState()
    var favoritos by remember { mutableStateOf(Favoritos.leer(ctx)) }
    var albumes by remember { mutableStateOf(Carpetas.leer(ctx)) }
    // Carpeta privada: lo que está dentro se esconde de Galería, Álbumes, Favoritos y la búsqueda
    var privados by remember { mutableStateOf(Privada.leer(ctx)) }
    var verPrivada by remember { mutableStateOf(false) }
    var verCapturas by remember { mutableStateOf(false) }
    var verDuplicados by remember { mutableStateOf(false) }
    var ordenBurbujas by remember { mutableStateOf(OrdenBurbujas.leer(ctx)) }
    var portadas by remember { mutableStateOf(Portadas.leer(ctx)) }
    val guardarPrivados = { nuevo: Set<Long> ->
        privados = nuevo
        Privada.guardar(ctx, nuevo)
    }
    // Papelera: lo que está dentro se esconde de todas las pantallas hasta restaurarlo o hasta los 30 días
    remember(ctx) { Papelera.iniciar(ctx) }
    val papelera by Papelera.estado.collectAsState()
    var verPapelera by remember { mutableStateOf(false) }
    // Álbum al que se le están agregando fotos y videos con el botón + (null = cerrado)
    var agregarAAlbum by remember { mutableStateOf<String?>(null) }
    val visibles = remember(elementos, privados, papelera) {
        if (privados.isEmpty() && papelera.isEmpty()) elementos
        else elementos?.filter { it.id !in privados && it.id !in papelera }
    }
    val sinPapelera = remember(elementos, papelera) {
        if (papelera.isEmpty()) elementos else elementos?.filter { it.id !in papelera }
    }
    // Las pantallas normales solo ven la lista sin privados; al devolver una lista cambiada
    // (por ejemplo tras borrar) se vuelven a unir los privados para no perderlos
    val alCargarVisibles = { nuevos: List<ItemGaleria> ->
        val ocultos = privados + Papelera.estado.value.keys
        elementos = if (ocultos.isEmpty() || nuevos.any { it.id in ocultos }) nuevos
        else (nuevos + (elementos ?: emptyList()).filter { it.id in ocultos }).sortedByDescending { it.id }
    }
    // Lo mismo para la privada, que sí ve lo privado pero no lo que está en la papelera
    val alCargarPrivada = { nuevos: List<ItemGaleria> ->
        val enPapelera = Papelera.estado.value.keys
        elementos = if (enPapelera.isEmpty() || nuevos.any { it.id in enPapelera }) nuevos
        else (nuevos + (elementos ?: emptyList()).filter { it.id in enPapelera }).sortedByDescending { it.id }
    }
    // Al salir de la app (o bloquear el teléfono) la carpeta privada se cierra sola
    val actividad = remember(ctx) {
        var c = ctx
        while (c is android.content.ContextWrapper && c !is android.app.Activity) c = c.baseContext
        c as? ComponentActivity
    }
    androidx.compose.runtime.DisposableEffect(actividad) {
        val vigilante = androidx.lifecycle.LifecycleEventObserver { _, evento ->
            if (evento == androidx.lifecycle.Lifecycle.Event.ON_STOP) verPrivada = false
        }
        actividad?.lifecycle?.addObserver(vigilante)
        onDispose { actividad?.lifecycle?.removeObserver(vigilante) }
    }
    val alFavorito = { x: ItemGaleria ->
        favoritos = if (x.id in favoritos) favoritos - x.id else favoritos + x.id
        Favoritos.guardar(ctx, favoritos)
    }
    val guardarAlbumes = { nuevo: Map<String, Set<Long>> ->
        albumes = nuevo
        Carpetas.guardar(ctx, nuevo)
    }
    val aplicarRestaurado = { datos: DatosGuardados ->
        val junto = RespaldoDatos.fusionar(favoritos, albumes, datos)
        favoritos = junto.favoritos
        Favoritos.guardar(ctx, junto.favoritos)
        guardarAlbumes(junto.albumes)
    }

    // Teléfono nuevo: al iniciar sesión se buscan los favoritos y álbumes guardados en tu canal.
    // Hasta que eso termine bien, no se sube ninguna copia (para no pisar la que ya existe).
    var datosListos by remember { mutableStateOf(false) }
    LaunchedEffect(estado) {
        if (estado !is TelegramAuth.Estado.Listo) return@LaunchedEffect
        val prefs = ctx.getSharedPreferences("galeria", Context.MODE_PRIVATE)
        if (prefs.getBoolean("datos_restaurados", false) || favoritos.isNotEmpty() || albumes.isNotEmpty()) {
            prefs.edit().putBoolean("datos_restaurados", true).apply()
            datosListos = true
            return@LaunchedEffect
        }
        when (val r = RespaldoDatos.restaurar(ctx)) {
            is RespaldoDatos.Resultado.Hallado -> {
                aplicarRestaurado(r.datos)
                prefs.edit().putBoolean("datos_restaurados", true).apply()
                datosListos = true
            }
            is RespaldoDatos.Resultado.NoHay -> {
                prefs.edit().putBoolean("datos_restaurados", true).apply()
                datosListos = true
            }
            is RespaldoDatos.Resultado.Fallo -> {}
        }
    }
    // Cada cambio en favoritos o álbumes se guarda en tu canal a los 20 segundos
    LaunchedEffect(favoritos, albumes, datosListos) {
        if (!datosListos) return@LaunchedEffect
        delay(20_000)
        RespaldoDatos.subir(ctx, favoritos, albumes)
    }

    // Papelera: lo que lleva 30 días se borra solo de Telegram (se revisa al abrir la app)
    LaunchedEffect(estado) {
        if (estado !is TelegramAuth.Estado.Listo) return@LaunchedEffect
        val vencidos = Papelera.vencidos()
        if (vencidos.isEmpty()) return@LaunchedEffect
        val borrados = Papelera.borrarDeTelegram(ctx, vencidos)
        if (borrados.isNotEmpty()) {
            elementos = elementos?.filter { it.id !in borrados }
            Papelera.quitar(ctx, borrados)
        }
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.surface,
        contentWindowInsets = WindowInsets(0, 0, 0, 0)
    ) { _ ->
        Box(Modifier.fillMaxSize()) {
            if (estado is TelegramAuth.Estado.Listo) {
                CapaPestana(!verAjustes && pestana == 0, progresoAtras) {
                    Galeria(
                        modifier = Modifier.fillMaxSize(),
                        elementos = visibles,
                        alCargar = alCargarVisibles,
                        cuadricula = cuadricula,
                        busqueda = busqueda,
                        alCerrarBusqueda = { busqueda = false },
                        alAjustes = { busqueda = false; verAjustes = true },
                        favoritos = favoritos,
                        alFavorito = alFavorito,
                        albumes = albumes,
                        guardarAlbumes = guardarAlbumes,
                        alPrivada = { busqueda = false; verPrivada = true }
                    )
                }
                CapaPestana(!verAjustes && pestana == 1, progresoAtras) {
                    Albumes(
                        modifier = Modifier.fillMaxSize(),
                        activa = !verAjustes && pestana == 1,
                        elementos = visibles,
                        alCargar = alCargarVisibles,
                        favoritos = favoritos,
                        alFavorito = alFavorito,
                        albumes = albumes,
                        guardarAlbumes = guardarAlbumes,
                        alFavoritos = { busqueda = false; pestana = 2 },
                        alCapturas = { verCapturas = true },
                        alDuplicados = { verDuplicados = true },
                        ordenBurbujas = ordenBurbujas,
                        alOrdenarBurbujas = { nuevo ->
                            ordenBurbujas = nuevo
                            OrdenBurbujas.guardar(ctx, nuevo)
                        },
                        portadas = portadas,
                        alPortada = { n, id ->
                            portadas = if (id < 0) portadas - n else portadas + (n to id)
                            Portadas.guardar(ctx, portadas)
                        },
                        alPrivada = { verPrivada = true },
                        alAgregar = { agregarAAlbum = it },
                        alPapelera = { verPapelera = true },
                        alAjustes = { busqueda = false; verAjustes = true }
                    )
                }
                CapaPestana(!verAjustes && pestana == 2, progresoAtras) {
                    PantallaFavoritos(
                        modifier = Modifier.fillMaxSize(),
                        elementos = visibles,
                        alCargar = alCargarVisibles,
                        favoritos = favoritos,
                        alFavorito = alFavorito,
                        albumes = albumes,
                        guardarAlbumes = guardarAlbumes
                    )
                }
                CapaPestana(verAjustes, progresoAtras) {
                    Ajustes(
                        Modifier.fillMaxSize(),
                        alVolver = { verAjustes = false },
                        favoritos = favoritos,
                        albumes = albumes,
                        alRestaurar = aplicarRestaurado,
                        alPapelera = { verPapelera = true },
                        enPapelera = papelera.size
                    )
                }
                BarraInferior(
                    seleccion = if (verAjustes) -1 else if (pestana == 2) 1 else pestana,
                    mostrarBusqueda = pestana == 0 && !verAjustes,
                    busquedaActiva = busqueda,
                    alElegir = { busqueda = false; verAjustes = false; pestana = it },
                    alBuscar = { busqueda = !busqueda },
                    modifier = Modifier.align(Alignment.BottomCenter).zIndex(2f)
                )
                if (verPrivada) {
                    PantallaPrivada(
                        modifier = Modifier.zIndex(3f),
                        elementos = sinPapelera,
                        alCargar = alCargarPrivada,
                        privados = privados,
                        alCambiarPrivados = guardarPrivados,
                        favoritos = favoritos,
                        alFavorito = alFavorito,
                        albumes = albumes,
                        guardarAlbumes = guardarAlbumes,
                        alCerrar = { verPrivada = false }
                    )
                }
                agregarAAlbum?.takeIf { it in albumes }?.let { n ->
                    Box(Modifier.fillMaxSize().zIndex(3f)) {
                        SelectorPrivada(
                            elementos = visibles,
                            privados = albumes[n] ?: emptySet(),
                            favoritos = favoritos,
                            titulo = "Agregar a «$n»",
                            subtitulo = "Toca las fotos y videos que quieras agregar.",
                            boton = "Agregar",
                            alAgregar = { ids ->
                                guardarAlbumes(albumes + (n to ((albumes[n] ?: emptySet()) + ids)))
                                agregarAAlbum = null
                                android.widget.Toast.makeText(
                                    ctx,
                                    if (ids.size == 1) "Agregado al álbum" else "${ids.size} agregados al álbum",
                                    android.widget.Toast.LENGTH_SHORT
                                ).show()
                            },
                            alCerrar = { agregarAAlbum = null }
                        )
                    }
                }
                if (verCapturas) {
                    PantallaCapturas(
                        modifier = Modifier.zIndex(3f),
                        elementos = visibles,
                        alCargar = alCargarVisibles,
                        favoritos = favoritos,
                        alFavorito = alFavorito,
                        albumes = albumes,
                        guardarAlbumes = guardarAlbumes,
                        alCerrar = { verCapturas = false }
                    )
                }
                if (verDuplicados) {
                    PantallaDuplicados(
                        modifier = Modifier.zIndex(3f),
                        elementos = visibles,
                        alCargar = alCargarVisibles,
                        favoritos = favoritos,
                        alFavorito = alFavorito,
                        albumes = albumes,
                        guardarAlbumes = guardarAlbumes,
                        alCerrar = { verDuplicados = false }
                    )
                }
                if (verPapelera) {
                    // Al abrirla también se revisa si algo ya cumplió los 30 días
                    PantallaPapelera(
                        modifier = Modifier.zIndex(4f),
                        elementos = elementos,
                        papelera = papelera,
                        favoritos = favoritos,
                        alBorrarDefinitivo = { borrados ->
                            elementos = elementos?.filter { it.id !in borrados }
                            Papelera.quitar(ctx, borrados)
                        },
                        alCerrar = { verPapelera = false }
                    )
                }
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
