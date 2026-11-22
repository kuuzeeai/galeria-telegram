package com.kuzeai.galeriatelegram

import android.content.Context
import android.os.Build
import dev.g000sha256.tdl.*
import dev.g000sha256.tdl.dto.*
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch

object TelegramAuth {

    sealed interface Estado {
        data object Iniciando : Estado
        data object PedirTelefono : Estado
        data object PedirCodigo : Estado
        data object PedirPassword : Estado
        data object Listo : Estado
        data class NoSoportado(val nombre: String) : Estado
    }

    val estado = MutableStateFlow<Estado>(Estado.Iniciando)
    val cargando = MutableStateFlow(false)
    val error = MutableStateFlow<String?>(null)

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private var client: TdlClient? = null
    val cliente: TdlClient? get() = client

    fun iniciar(context: Context) {
        if (client != null) return
        val appContext = context.applicationContext
        val nuevo = TdlClient.create()
        client = nuevo
        scope.launch(start = CoroutineStart.UNDISPATCHED) { nuevo.messageSendSucceededUpdates.collect { Subidor.resultados[it.oldMessageId] = "" } }
        scope.launch(start = CoroutineStart.UNDISPATCHED) { nuevo.messageSendFailedUpdates.collect { Subidor.resultados[it.oldMessageId] = "Error ${it.error.code}: ${it.error.message}" } }
        scope.launch(start = CoroutineStart.UNDISPATCHED) {
            nuevo.authorizationStateUpdates.collect { update ->
                scope.launch { manejar(appContext, nuevo, update.authorizationState) }
            }
        }
        scope.launch { nuevo.getAuthorizationState() }
    }

    private suspend fun manejar(ctx: Context, c: TdlClient, s: AuthorizationState) {
        when (s) {
            is AuthorizationStateWaitTdlibParameters -> {
                if (BuildConfig.TG_API_ID == 0 || BuildConfig.TG_API_HASH.isBlank()) {
                    error.value = "Faltan las claves de Telegram en esta compilación"
                    return
                }
                val carpetaDatos = ctx.filesDir.resolve("tdlib").also { it.mkdirs() }.absolutePath
                val carpetaArchivos = ctx.cacheDir.resolve("tdlib_files").also { it.deleteRecursively(); it.mkdirs() }.absolutePath
                val r = c.setTdlibParameters(
                    useTestDc = false,
                    databaseDirectory = carpetaDatos,
                    filesDirectory = carpetaArchivos,
                    databaseEncryptionKey = ByteArray(0),
                    useFileDatabase = false,
                    useChatInfoDatabase = true,
                    useMessageDatabase = true,
                    useSecretChats = false,
                    apiId = BuildConfig.TG_API_ID,
                    apiHash = BuildConfig.TG_API_HASH,
                    systemLanguageCode = "es",
                    deviceModel = Build.MODEL,
                    systemVersion = Build.VERSION.RELEASE,
                    applicationVersion = BuildConfig.VERSION_NAME,
                )
                if (r is TdlResult.Failure) error.value = "Error ${r.code}: ${r.message}"
            }
            is AuthorizationStateWaitPhoneNumber -> {
                cargando.value = false
                estado.value = Estado.PedirTelefono
            }
            is AuthorizationStateWaitCode -> {
                cargando.value = false
                estado.value = Estado.PedirCodigo
            }
            is AuthorizationStateWaitPassword -> {
                cargando.value = false
                estado.value = Estado.PedirPassword
            }
            is AuthorizationStateReady -> {
                cargando.value = false
                estado.value = Estado.Listo
            }
            else -> estado.value = Estado.NoSoportado(s::class.simpleName ?: "desconocido")
        }
    }

    fun enviarTelefono(numero: String) =
        ejecutar { it.setAuthenticationPhoneNumber(phoneNumber = numero.trim()) }

    fun enviarCodigo(codigo: String) =
        ejecutar { it.checkAuthenticationCode(code = codigo.trim()) }

    fun enviarPassword(clave: String) =
        ejecutar { it.checkAuthenticationPassword(password = clave) }

    private fun ejecutar(llamada: suspend (TdlClient) -> TdlResult<*>) {
        val c = client ?: return
        scope.launch {
            error.value = null
            cargando.value = true
            val r = llamada(c)
            if (r is TdlResult.Failure) error.value = "Error ${r.code}: ${r.message}"
            cargando.value = false
        }
    }
}
