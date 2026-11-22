package com.kuzeai.galeriatelegram

import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.runtime.remember
import androidx.compose.runtime.mutableIntStateOf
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

class MainActivity : ComponentActivity() {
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

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun Pantalla() {
    val estado by TelegramAuth.estado.collectAsState()
    val cargando by TelegramAuth.cargando.collectAsState()
    val error by TelegramAuth.error.collectAsState()
    val scroll = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()
    val pestana = remember { mutableIntStateOf(0) }

    Scaffold(
        modifier = Modifier.nestedScroll(scroll.nestedScrollConnection),
        bottomBar = {
            if (estado is TelegramAuth.Estado.Listo) {
                NavigationBar {
                    NavigationBarItem(
                        selected = pestana.intValue == 0,
                        onClick = { pestana.intValue = 0 },
                        icon = { Text("🏠") },
                        label = { Text("Inicio") }
                    )
                    NavigationBarItem(
                        selected = pestana.intValue == 1,
                        onClick = { pestana.intValue = 1 },
                        icon = { Text("🖼") },
                        label = { Text("Galería") }
                    )
                }
            }
        },
        topBar = {
            LargeFlexibleTopAppBar(
                title = { Text("Galería Telegram") },
                subtitle = { Text(subtitulo(estado)) },
                scrollBehavior = scroll
            )
        }
    ) { padding ->
        if (estado is TelegramAuth.Estado.Listo && pestana.intValue == 1) {
            Galeria(Modifier.padding(padding))
        } else
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(20.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Surface(
                shape = MaterialTheme.shapes.extraLarge,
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
                        is TelegramAuth.Estado.Listo -> {
                            PanelSubida()
                            PanelAutomatico()
                            BotonLimpiar()
                            PanelLiberar()
                            Text(
                                "¡Conectado a Telegram!",
                                style = MaterialTheme.typography.headlineMedium
                            )
                            Text(
                                "Tus archivos se guardan en tu canal privado.",
                                style = MaterialTheme.typography.bodyLarge
                            )
                        }
                        is TelegramAuth.Estado.NoSoportado -> Text(
                            "Paso no soportado todavía: " + (estado as TelegramAuth.Estado.NoSoportado).nombre,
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

@Composable
fun Conectando() {
    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        CircularProgressIndicator()
        Text("Conectando con Telegram…", style = MaterialTheme.typography.titleMedium)
    }
}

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
    Text(titulo, style = MaterialTheme.typography.headlineMedium)
    Text(ayuda, style = MaterialTheme.typography.bodyLarge)
    OutlinedTextField(
        value = texto,
        onValueChange = { texto = it },
        label = { Text(etiqueta) },
        singleLine = true,
        shape = RoundedCornerShape(28.dp),
        keyboardOptions = KeyboardOptions(keyboardType = teclado),
        visualTransformation = if (secreto) PasswordVisualTransformation() else VisualTransformation.None,
        modifier = Modifier.fillMaxWidth()
    )
    Button(
        onClick = { onEnviar(texto) },
        enabled = texto.isNotBlank() && !cargando,
        shape = MaterialTheme.shapes.extraLarge,
        modifier = Modifier
            .fillMaxWidth()
            .height(56.dp)
    ) {
        if (cargando) {
            CircularProgressIndicator(modifier = Modifier.size(24.dp), strokeWidth = 3.dp)
        } else {
            Text(boton)
        }
    }
}
