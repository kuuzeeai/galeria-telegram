package com.kuzeai.galeriatelegram

import android.content.Context
import android.graphics.Bitmap
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.label.ImageLabeling
import com.google.mlkit.vision.label.defaults.ImageLabelerOptions
import dev.g000sha256.tdl.TdlClient
import java.io.File
import java.text.Normalizer
import java.util.concurrent.ConcurrentHashMap
import kotlin.coroutines.resume
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/**
 * Busca por contenido: ML Kit pone etiquetas a cada foto (en el celular, sin internet)
 * y se guardan en el teléfono. Cada foto se analiza una sola vez.
 */
object Etiquetado {

    /** Fotos que faltan por analizar (0 = nada pendiente). */
    val pendientes = MutableStateFlow(0)

    /** Sube cada vez que cambian las etiquetas, para refrescar la búsqueda. */
    val version = MutableStateFlow(0)

    private val etiquetas = ConcurrentHashMap<Long, String>()
    private val indice = ConcurrentHashMap<Long, String>()
    private val candado = Mutex()

    private val etiquetador by lazy {
        ImageLabeling.getClient(
            ImageLabelerOptions.Builder().setConfidenceThreshold(0.6f).build()
        )
    }

    private val ES = mapOf(
        "sky" to "cielo paisaje", "cloud" to "nube cielo paisaje", "mountain" to "montaña paisaje",
        "sea" to "mar océano paisaje", "ocean" to "mar océano paisaje", "beach" to "playa arena paisaje",
        "water" to "agua", "lake" to "lago paisaje", "river" to "río paisaje", "forest" to "bosque paisaje",
        "tree" to "árbol paisaje", "plant" to "planta", "flower" to "flor", "grass" to "pasto césped paisaje",
        "sunset" to "atardecer puesta de sol paisaje", "sunrise" to "amanecer paisaje", "snow" to "nieve paisaje",
        "rock" to "roca piedra", "landscape" to "paisaje", "nature" to "naturaleza paisaje", "sand" to "arena",
        "building" to "edificio", "tower" to "torre", "bridge" to "puente", "road" to "carretera calle",
        "street" to "calle", "city" to "ciudad", "house" to "casa", "room" to "cuarto habitación",
        "car" to "carro coche auto", "vehicle" to "vehículo", "bicycle" to "bicicleta", "motorcycle" to "moto",
        "bus" to "autobús", "train" to "tren", "airplane" to "avión", "boat" to "barco bote",
        "dog" to "perro", "cat" to "gato", "bird" to "pájaro ave", "horse" to "caballo", "fish" to "pez pescado",
        "insect" to "insecto", "butterfly" to "mariposa", "animal" to "animal",
        "food" to "comida", "cake" to "pastel torta", "pizza" to "pizza", "fruit" to "fruta",
        "vegetable" to "verdura", "drink" to "bebida", "coffee" to "café", "dish" to "plato comida",
        "person" to "persona", "people" to "gente personas", "smile" to "sonrisa", "face" to "cara rostro",
        "hair" to "cabello pelo", "hat" to "sombrero gorra", "glasses" to "lentes gafas",
        "dress" to "vestido", "shoe" to "zapato", "baby" to "bebé", "child" to "niño",
        "fun" to "diversión", "party" to "fiesta", "event" to "evento", "sports" to "deporte",
        "ball" to "pelota balón", "guitar" to "guitarra", "toy" to "juguete",
        "cartoon" to "dibujo animado caricatura anime", "art" to "arte", "drawing" to "dibujo",
        "illustration" to "ilustración dibujo", "text" to "texto", "font" to "texto letra",
        "pattern" to "patrón", "furniture" to "mueble", "table" to "mesa", "bed" to "cama",
        "sofa" to "sofá", "screenshot" to "captura de pantalla", "sunglasses" to "lentes de sol",
        "night" to "noche", "fireworks" to "fuegos artificiales", "wedding" to "boda",
        "tattoo" to "tatuaje", "cloth" to "ropa", "clothing" to "ropa"
    )

    private fun normalizar(s: String): String =
        Normalizer.normalize(s.lowercase(), Normalizer.Form.NFD).replace(Regex("\\p{Mn}+"), "")

    private fun registrar(id: Long, texto: String) {
        etiquetas[id] = texto
        val palabras = StringBuilder()
        for (en in texto.split(',')) {
            if (en.isEmpty()) continue
            palabras.append(en).append(' ').append(ES[en] ?: "").append(' ')
        }
        indice[id] = normalizar(palabras.toString())
    }

    private fun archivo(ctx: Context) = File(ctx.filesDir, "etiquetas.txt")

    private fun cargar(ctx: Context) {
        if (etiquetas.isNotEmpty()) return
        val f = archivo(ctx)
        if (!f.exists()) return
        f.forEachLine { linea ->
            val i = linea.indexOf('|')
            val id = if (i > 0) linea.substring(0, i).toLongOrNull() else null
            if (id != null) registrar(id, linea.substring(i + 1))
        }
    }

    /** ¿Esta foto coincide con lo que se escribió en el buscador? */
    fun coincide(id: Long, consulta: String): Boolean {
        val palabras = normalizar(consulta.trim()).split(' ').filter { it.isNotEmpty() }
        if (palabras.isEmpty()) return true
        val texto = indice[id] ?: return false
        return palabras.all { texto.contains(it) }
    }

    private suspend fun analizar(b: Bitmap): String? = suspendCancellableCoroutine<String?> { cont ->
        etiquetador.process(InputImage.fromBitmap(b, 0))
            .addOnSuccessListener { lista ->
                cont.resume(lista.joinToString(",") { it.text.lowercase() })
            }
            .addOnFailureListener { cont.resume(null) }
    }

    /** Analiza, de a una, las fotos que todavía no tienen etiquetas. */
    suspend fun procesar(ctx: Context, c: TdlClient, items: List<ItemGaleria>) {
        candado.withLock {
            withContext(Dispatchers.Default) {
                cargar(ctx)
                version.value = version.value + 1
                val faltan = items.filter { !etiquetas.containsKey(it.id) }
                pendientes.value = faltan.size
                var nuevos = 0
                try {
                    for (item in faltan) {
                        currentCoroutineContext().ensureActive()
                        val fid = item.miniId ?: if (!item.esVideo) item.archivoId else null
                        if (fid != null) {
                            val bmp = Miniaturas.bitmap(c, fid, 320, false)
                            if (bmp != null) {
                                val texto = analizar(bmp)
                                if (texto != null) {
                                    registrar(item.id, texto)
                                    archivo(ctx).appendText("${item.id}|$texto\n")
                                    nuevos++
                                    if (nuevos % 10 == 0) version.value = version.value + 1
                                }
                            }
                        }
                        pendientes.value = (pendientes.value - 1).coerceAtLeast(0)
                        delay(30)
                    }
                } finally {
                    pendientes.value = 0
                    version.value = version.value + 1
                }
            }
        }
    }
}
