package com.kuzeai.galeriatelegram

import android.content.Context
import android.graphics.Bitmap
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.label.ImageLabeling
import com.google.mlkit.vision.label.defaults.ImageLabelerOptions
import java.io.File
import java.text.Normalizer
import java.util.concurrent.ConcurrentHashMap
import kotlin.coroutines.resume
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext

/**
 * Búsqueda por contenido: ML Kit (en el celular, sin internet ni claves) pone etiquetas a cada
 * miniatura una sola vez; se guardan en un archivo y la barra de búsqueda las usa.
 */
object Etiquetas {
    private val mapa = ConcurrentHashMap<Long, List<String>>()
    private var cargado = false
    val version = MutableStateFlow(0)
    val progreso = MutableStateFlow<Pair<Int, Int>?>(null)

    private val etiquetador by lazy {
        ImageLabeling.getClient(ImageLabelerOptions.Builder().setConfidenceThreshold(0.55f).build())
    }

    private fun archivo(ctx: Context) = File(ctx.filesDir, "etiquetas.txt")

    private suspend fun cargar(ctx: Context) = withContext(Dispatchers.IO) {
        if (!cargado) {
            val f = archivo(ctx)
            if (f.exists()) {
                f.forEachLine { linea ->
                    val i = linea.indexOf('\t')
                    val id = if (i > 0) linea.substring(0, i).toLongOrNull() else null
                    if (id != null) {
                        mapa[id] = linea.substring(i + 1).split(',').filter { it.isNotBlank() }
                    }
                }
            }
            cargado = true
        }
    }

    private suspend fun etiquetar(b: Bitmap): List<String>? = suspendCancellableCoroutine { k ->
        etiquetador.process(InputImage.fromBitmap(b, 0))
            .addOnSuccessListener { k.resume(it.map { l -> l.text.lowercase() }) }
            .addOnFailureListener { k.resume(null) }
    }

    /** Etiqueta lo que falte; si se interrumpe, la próxima vez sigue donde se quedó. */
    suspend fun analizar(ctx: Context, items: List<ItemGaleria>) {
        cargar(ctx)
        val pendientes = items.filter { it.id !in mapa }
        if (pendientes.isEmpty()) {
            progreso.value = null
            return
        }
        val total = items.size
        var hechos = total - pendientes.size
        for ((n, x) in pendientes.withIndex()) {
            val c = TelegramAuth.cliente ?: break
            val fid = x.miniId ?: if (!x.esVideo) x.archivoId else null
            val lista: List<String>? = if (fid == null) {
                emptyList()
            } else {
                val b = Miniaturas.bitmap(c, fid, 256, false)
                if (b != null) etiquetar(b) else null
            }
            if (lista != null) {
                mapa[x.id] = lista
                withContext(Dispatchers.IO) {
                    archivo(ctx).appendText(x.id.toString() + "\t" + lista.joinToString(",") + "\n")
                }
            }
            hechos++
            progreso.value = hechos to total
            if (n % 10 == 0) version.value++
        }
        version.value++
        progreso.value = null
    }

    private fun normal(s: String): String =
        Normalizer.normalize(s.lowercase(), Normalizer.Form.NFD).replace(Regex("\\p{Mn}+"), "")

    // Palabra en español -> etiquetas (en inglés) que ML Kit puede devolver.
    private val ES: Map<String, List<String>> = mapOf(
        "animal" to listOf("animal", "pet", "dog", "cat", "bird", "fish", "horse", "insect", "butterfly", "mammal", "reptile"),
        "perro" to listOf("dog", "puppy"),
        "gato" to listOf("cat", "kitten"),
        "pajaro" to listOf("bird"),
        "ave" to listOf("bird"),
        "pez" to listOf("fish"),
        "pescado" to listOf("fish"),
        "caballo" to listOf("horse"),
        "insecto" to listOf("insect", "butterfly"),
        "mariposa" to listOf("butterfly"),
        "paisaje" to listOf("sky", "mountain", "lake", "river", "forest", "tree", "grass", "beach", "sea", "sunset", "cloud", "field", "landscape", "nature", "sunrise", "snow", "hill", "valley", "waterfall"),
        "naturaleza" to listOf("nature", "tree", "forest", "grass", "flower", "plant", "mountain", "lake", "river", "sky"),
        "cielo" to listOf("sky", "cloud"),
        "nube" to listOf("cloud", "sky"),
        "playa" to listOf("beach", "sea", "sand", "coast", "ocean"),
        "mar" to listOf("sea", "ocean", "wave", "water", "beach"),
        "oceano" to listOf("ocean", "sea", "wave", "water"),
        "agua" to listOf("water", "sea", "lake", "river", "ocean"),
        "montana" to listOf("mountain", "hill", "valley"),
        "rio" to listOf("river", "water"),
        "lago" to listOf("lake", "water"),
        "arbol" to listOf("tree", "forest", "plant"),
        "bosque" to listOf("forest", "tree"),
        "flor" to listOf("flower", "petal", "plant"),
        "planta" to listOf("plant", "flower", "tree", "leaf"),
        "atardecer" to listOf("sunset", "sky", "sunrise"),
        "sol" to listOf("sun", "sunset", "sunrise", "sky"),
        "nieve" to listOf("snow", "winter"),
        "comida" to listOf("food", "dish", "meal", "cuisine", "fruit", "pizza", "cake", "dessert", "vegetable", "drink", "coffee"),
        "fruta" to listOf("fruit"),
        "pizza" to listOf("pizza"),
        "postre" to listOf("dessert", "cake"),
        "torta" to listOf("cake"),
        "cafe" to listOf("coffee", "cup"),
        "carro" to listOf("car", "vehicle", "truck", "motorcycle"),
        "coche" to listOf("car", "vehicle"),
        "auto" to listOf("car", "vehicle"),
        "moto" to listOf("motorcycle", "vehicle"),
        "bici" to listOf("bicycle"),
        "bicicleta" to listOf("bicycle"),
        "casa" to listOf("house", "building", "home", "architecture"),
        "edificio" to listOf("building", "skyscraper", "architecture", "tower"),
        "ciudad" to listOf("city", "skyscraper", "street", "building", "urban"),
        "calle" to listOf("street", "road", "city"),
        "puente" to listOf("bridge"),
        "persona" to listOf("person", "people", "face", "smile", "selfie", "crowd", "man", "woman"),
        "gente" to listOf("people", "crowd", "person"),
        "selfie" to listOf("selfie", "face", "smile"),
        "cara" to listOf("face", "head", "smile", "selfie"),
        "rostro" to listOf("face", "head"),
        "bebe" to listOf("baby", "toddler", "child"),
        "nino" to listOf("child", "toddler", "baby"),
        "anime" to listOf("cartoon", "animation", "illustration", "drawing", "anime", "fictional character"),
        "manga" to listOf("cartoon", "illustration", "drawing", "comics"),
        "dibujo" to listOf("drawing", "cartoon", "illustration", "art"),
        "caricatura" to listOf("cartoon", "animation", "illustration"),
        "arte" to listOf("art", "painting", "drawing", "illustration"),
        "texto" to listOf("text", "font", "poster", "document", "screenshot"),
        "captura" to listOf("screenshot", "text", "font", "gadget"),
        "pantalla" to listOf("screenshot", "display device", "text"),
        "celular" to listOf("mobile phone", "gadget", "electronics", "smartphone"),
        "telefono" to listOf("mobile phone", "gadget", "smartphone"),
        "computadora" to listOf("computer", "laptop", "electronics"),
        "deporte" to listOf("sports", "football", "ball", "basketball", "soccer"),
        "futbol" to listOf("football", "soccer", "ball"),
        "musica" to listOf("musical instrument", "guitar", "concert", "microphone"),
        "fiesta" to listOf("party", "concert", "crowd", "fun", "event"),
        "noche" to listOf("night", "sky", "city"),
        "foto" to emptyList()
    )

    /** Devuelve una función que dice si un elemento coincide con lo que se escribió. */
    fun filtro(consulta: String): (Long) -> Boolean {
        val palabras = normal(consulta).split(' ', ',').filter { it.length >= 2 }
        if (palabras.isEmpty()) return { false }
        val objetivos = palabras.map { t ->
            val formas = setOf(t, t.removeSuffix("s"), t.removeSuffix("es"))
            val set = HashSet<String>()
            for ((k, v) in ES) {
                if (k in formas || (t.length >= 3 && k.startsWith(t))) set.addAll(v)
            }
            t to set
        }
        return { id ->
            val e = mapa[id]
            e != null && objetivos.all { (t, set) -> e.any { l -> l.contains(t) || l in set } }
        }
    }
}
