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
            ImageLabelerOptions.Builder().setConfidenceThreshold(0.45f).build()
        )
    }

    // Traducción y palabras amplias (categorías) para cada etiqueta de ML Kit.
    private val ES = mapOf(
        // naturaleza y paisajes
        "sky" to "cielo paisaje naturaleza", "cloud" to "nube cielo paisaje naturaleza",
        "mountain" to "montaña paisaje naturaleza", "himalayan" to "montaña paisaje naturaleza",
        "iceberg" to "hielo iceberg paisaje naturaleza", "cliff" to "acantilado paisaje naturaleza",
        "sea" to "mar océano agua paisaje naturaleza", "ocean" to "mar océano agua paisaje naturaleza",
        "beach" to "playa arena mar paisaje naturaleza", "water" to "agua", "lake" to "lago agua paisaje naturaleza",
        "river" to "río agua paisaje naturaleza", "forest" to "bosque árboles paisaje naturaleza",
        "tree" to "árbol paisaje naturaleza", "plant" to "planta naturaleza", "flower" to "flor flores planta naturaleza",
        "petal" to "pétalo flor naturaleza", "twig" to "rama naturaleza", "grass" to "pasto césped paisaje naturaleza",
        "sunset" to "atardecer puesta de sol cielo paisaje naturaleza", "sunrise" to "amanecer cielo paisaje naturaleza",
        "snow" to "nieve paisaje naturaleza", "rock" to "roca piedra naturaleza", "reef" to "arrecife mar paisaje naturaleza",
        "cave" to "cueva naturaleza", "caving" to "cueva naturaleza", "aurora" to "aurora boreal cielo paisaje naturaleza",
        "comet" to "cometa cielo", "park" to "parque paisaje naturaleza", "landscape" to "paisaje naturaleza",
        "nature" to "naturaleza paisaje", "night" to "noche", "underwater" to "bajo el agua mar",
        "pier" to "muelle mar paisaje", "dam" to "presa agua paisaje", "bonfire" to "fogata fuego",
        "camping" to "acampar campamento naturaleza", "safari" to "safari animales naturaleza",
        // ciudad y lugares
        "building" to "edificio ciudad", "tower" to "torre ciudad", "bridge" to "puente ciudad",
        "cathedral" to "catedral iglesia ciudad", "temple" to "templo", "castle" to "castillo",
        "statue" to "estatua", "stadium" to "estadio deporte", "road" to "carretera calle ciudad",
        "street" to "calle ciudad", "city" to "ciudad", "house" to "casa", "kitchen" to "cocina casa",
        "bathroom" to "baño casa", "room" to "cuarto habitación", "stairs" to "escaleras", "factory" to "fábrica",
        "construction" to "construcción", "infrastructure" to "infraestructura ciudad", "playground" to "parque infantil",
        "aquarium" to "acuario", "circus" to "circo", "casino" to "casino", "nightclub" to "discoteca fiesta noche",
        "bar" to "bar", "brick" to "ladrillo", "ferris wheel" to "rueda de la fortuna",
        // animales
        "dog" to "perro mascota animal", "cat" to "gato mascota animal", "bird" to "pájaro ave animal",
        "horse" to "caballo animal", "fish" to "pez pescado animal", "bear" to "oso animal",
        "bull" to "toro animal", "butterfly" to "mariposa insecto animal", "insect" to "insecto animal",
        "larva" to "larva insecto animal", "gerbil" to "jerbo roedor animal mascota",
        "shetland sheepdog" to "perro pastor mascota animal", "fur" to "pelaje animal", "animal" to "animal",
        "pet" to "mascota animal", "bullfighting" to "toros corrida",
        // comida
        "food" to "comida", "cake" to "pastel torta comida", "pizza" to "pizza comida",
        "fruit" to "fruta comida", "vegetable" to "verdura comida", "drink" to "bebida",
        "coffee" to "café bebida", "dish" to "plato comida", "cheeseburger" to "hamburguesa comida",
        "hot dog" to "hot dog comida", "fast food" to "comida rápida comida", "bento" to "bento comida",
        "eating" to "comiendo comida", "picnic" to "picnic comida", "cookware and bakeware" to "utensilios cocina",
        // personas
        "person" to "persona gente", "people" to "gente personas", "crowd" to "multitud gente personas",
        "team" to "equipo gente personas", "community" to "comunidad gente personas", "selfie" to "selfie persona",
        "smile" to "sonrisa persona", "laugh" to "risa persona", "beard" to "barba persona", "face" to "cara rostro persona",
        "hair" to "cabello pelo persona", "model" to "modelo persona", "groom" to "novio boda persona",
        "wedding" to "boda", "graduation" to "graduación", "prom" to "baile fiesta", "clown" to "payaso",
        "sitting" to "sentado persona", "interaction" to "interacción personas", "toe" to "dedo del pie",
        // ropa y accesorios
        "dress" to "vestido ropa", "shorts" to "short ropa", "tights" to "medias ropa", "swimwear" to "traje de baño ropa",
        "wetsuit" to "traje de neopreno", "tie" to "corbata ropa", "sunglasses" to "lentes de sol gafas",
        "glasses" to "lentes gafas", "hat" to "sombrero gorra", "mortarboard" to "birrete graduación",
        "necklace" to "collar joyas", "bracelet" to "pulsera joyas", "textile" to "tela", "needlework" to "costura tela",
        "clothing" to "ropa", "shoe" to "zapato ropa",
        // vehículos
        "car" to "carro coche auto vehículo", "vehicle" to "vehículo", "bicycle" to "bicicleta vehículo",
        "bus" to "autobús vehículo", "boat" to "barco bote vehículo", "brig" to "barco velero vehículo",
        "shipwreck" to "naufragio barco", "airplane" to "avión vehículo", "airliner" to "avión vehículo",
        "tractor" to "tractor vehículo", "sled" to "trineo", "windshield" to "parabrisas carro", "racing" to "carreras",
        // deporte y actividades
        "sports" to "deporte", "soccer" to "fútbol deporte", "badminton" to "bádminton deporte",
        "surfboard" to "tabla de surf deporte", "surfing" to "surf deporte", "windsurfing" to "windsurf deporte",
        "rafting" to "rafting deporte", "cycling" to "ciclismo deporte", "marathon" to "maratón deporte",
        "competition" to "competencia deporte", "track" to "pista deporte", "dancing" to "baile",
        "concert" to "concierto música", "piano" to "piano música", "guitar" to "guitarra música",
        "event" to "evento", "leisure" to "ocio", "fun" to "diversión", "party" to "fiesta",
        "balloon" to "globo fiesta", "wreath" to "corona", "toy" to "juguete",
        // dibujos, arte y otros
        "comics" to "anime manga cómic dibujo caricatura animado", "cartoon" to "anime dibujo animado caricatura",
        "art" to "arte", "drawing" to "dibujo", "illustration" to "ilustración dibujo",
        "watercolor paint" to "acuarela pintura arte dibujo", "poster" to "póster", "monochrome" to "blanco y negro",
        "porcelain" to "porcelana", "text" to "texto", "font" to "texto letra", "pattern" to "patrón",
        "furniture" to "mueble", "table" to "mesa", "bed" to "cama", "sofa" to "sofá", "chair" to "silla",
        "bench" to "banca", "cushion" to "cojín", "sink" to "lavabo", "cabinetry" to "gabinete mueble",
        "computer" to "computadora", "receipt" to "recibo", "placemat" to "mantel individual",
        "subwoofer" to "bocina parlante", "product" to "producto", "net" to "red",
        "wheelbarrow" to "carretilla", "roller" to "rodillo", "boxer" to "boxeador", "tattoo" to "tatuaje",
        "fireworks" to "fuegos artificiales", "steaming" to "vapor"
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

    private fun archivo(ctx: Context) = File(ctx.filesDir, "etiquetas2.txt")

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
        return palabras.all { p ->
            // también acepta plurales: "flores" encuentra "flor", "perros" encuentra "perro"
            texto.contains(p) || (p.length > 3 && texto.contains(p.removeSuffix("es").removeSuffix("s")))
        }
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
