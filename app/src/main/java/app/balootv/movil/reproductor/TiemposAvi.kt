package app.balootv.movil.reproductor

import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.PriorityQueue
import kotlin.math.roundToLong

/**
 * El tiempo de cada imagen que sale de [DecodificadorMpeg4]. El decodificador devuelve las imágenes en orden de
 * presentación y con retraso (las B esperan a la siguiente P), así que el tiempo del paquete que acaba de entrar no es
 * el de la imagen que sale: en un AVI con B, todas iban un fotograma tarde. Cada imagen se lleva el tiempo más bajo
 * de los que han entrado y aún no han salido. Vale para los AVI (tiempos en orden, uno por hueco de imagen) y para
 * MP4 y MKV (tiempos de presentación en orden de decodificación).
 */
class OrdenTiemposMpeg4 {
    private val pendientes = PriorityQueue<Long>()

    fun entra(tiempoUs: Long) {
        pendientes.add(tiempoUs)
    }

    /** El tiempo de la imagen que acaba de salir; null si no había ninguno pendiente. */
    fun sale(): Long? = pendientes.poll()

    /**
     * Tras cada paquete no pueden quedar pendientes más tiempos que imágenes retiene el decodificador ([retraso]):
     * los de un paquete que no dio imagen (dañado o vacío) se tiran para que no desplacen a los siguientes.
     */
    fun recorta(retraso: Int) {
        while (pendientes.size > retraso.coerceAtLeast(0)) pendientes.poll()
    }

    fun vaciar() = pendientes.clear()
}

/**
 * El tiempo de los trozos de audio de un AVI con audio de tamaño fijo (MP3 o AC-3 a ritmo constante, PCM), como lo
 * calculan FFmpeg y mpv: por los bytes de audio que van antes. El extractor AVI de Media3 reparte la duración por
 * igual entre los trozos aunque midan distinto; en un DivX real el primero trae medio segundo de audio (8064 bytes)
 * y los demás 40 ms, así que todo el sonido iba casi medio segundo adelantado respecto a la imagen.
 *
 * Se construye con el cuerpo de `hdrl` y el de `idx1` tal cual los lee el extractor ([ExtractoresAvi]) y traduce el
 * tiempo que el extractor da a un trozo al bueno. Solo para pistas de audio con `dwSampleSize` distinto de cero: en
 * las demás cada trozo es una unidad y el reparto de Media3 ya es el bueno.
 */
class TiemposAudioAvi private constructor(private val pistas: Map<Int, Pista>) {

    private class Pista(
        val escala: Long,
        val ritmo: Long,
        val muestra: Long,
        /** La duración y el número de trozos con los que reparte Media3 (`ChunkReader`). */
        val duracionMedia3Us: Long,
        val trozosMedia3: Long,
        /** Bytes de audio antes de cada trozo, en orden de archivo. */
        val antes: LongArray,
    )

    /** El tiempo bueno del trozo de audio de la pista [pista] al que Media3 ha dado [tiempoMedia3Us]; null si no se toca. */
    fun tiempo(pista: Int, tiempoMedia3Us: Long): Long? {
        val p = pistas[pista] ?: return null
        if (p.duracionMedia3Us <= 0 || p.trozosMedia3 <= 0) return null
        val k = (tiempoMedia3Us.toDouble() * p.trozosMedia3 / p.duracionMedia3Us).roundToLong()
        if (k < 0 || k >= p.antes.size) return null
        return p.antes[k.toInt()] * p.escala * 1_000_000L / (p.ritmo * p.muestra)
    }

    companion object {
        private const val AVIIF_KEYFRAME = 0x10

        /** null si no hay ninguna pista que corregir o las cabeceras no se entienden. */
        fun de(hdrl: ByteArray, idx1: ByteArray): TiemposAudioAvi? = runCatching {
            val cabeceras = cabecerasAudio(hdrl)
            if (cabeceras.isEmpty() || idx1.size < 16) return null
            val tamanos = mutableMapOf<Int, MutableList<Int>>()
            val claves = mutableMapOf<Int, Int>()
            val b = ByteBuffer.wrap(idx1).order(ByteOrder.LITTLE_ENDIAN)
            while (b.remaining() >= 16) {
                val id = b.int
                val flags = b.int
                b.int // posición
                val tamano = b.int
                val pista = numeroPista(id) ?: continue
                if (pista !in cabeceras || !esAudio(id)) continue
                tamanos.getOrPut(pista) { mutableListOf() } += tamano
                if (flags and AVIIF_KEYFRAME != 0) claves[pista] = (claves[pista] ?: 0) + 1
            }
            val pistas = cabeceras.mapNotNull { (pista, c) ->
                val t = tamanos[pista] ?: return@mapNotNull null
                val antes = LongArray(t.size)
                var suma = 0L
                t.forEachIndexed { i, n -> antes[i] = suma; suma += n }
                val duracion = c.largo * 1_000_000L * c.escala / c.ritmo
                // Como Media3: con dwSampleSize, el número de trozos es el de entradas clave del índice, si hay.
                val trozos = claves[pista]?.toLong()?.takeIf { it > 0 } ?: c.largo
                pista to Pista(c.escala, c.ritmo, c.muestra, duracion, trozos, antes)
            }.toMap()
            if (pistas.isEmpty()) null else TiemposAudioAvi(pistas)
        }.getOrNull()

        private class Cabecera(val escala: Long, val ritmo: Long, val largo: Long, val muestra: Long)

        /** Las pistas de audio con tamaño fijo de muestra, por su número (el orden de los `strl`). */
        private fun cabecerasAudio(hdrl: ByteArray): Map<Int, Cabecera> {
            val b = ByteBuffer.wrap(hdrl).order(ByteOrder.LITTLE_ENDIAN)
            val salida = mutableMapOf<Int, Cabecera>()
            var pista = 0
            while (b.remaining() >= 8) {
                val id = b.int
                val tamano = b.int
                if (tamano < 0 || tamano > b.remaining()) break
                val inicio = b.position()
                if (id == fourcc("LIST") && tamano >= 4 && b.getInt(inicio) == fourcc("strl")) {
                    leerStrl(b, inicio + 4, inicio + tamano)?.let { salida[pista] = it }
                    pista++
                }
                b.position(inicio + tamano + (tamano and 1))
            }
            return salida
        }

        private fun leerStrl(b: ByteBuffer, desde: Int, hasta: Int): Cabecera? {
            var i = desde
            while (i + 8 <= hasta) {
                val id = b.getInt(i)
                val tamano = b.getInt(i + 4)
                if (tamano < 0) return null
                if (id == fourcc("strh") && tamano >= 48 && i + 8 + 48 <= hasta) {
                    val h = i + 8
                    if (b.getInt(h) != fourcc("auds")) return null
                    val escala = b.getInt(h + 20).toLong() and 0xffffffffL
                    val ritmo = b.getInt(h + 24).toLong() and 0xffffffffL
                    val largo = b.getInt(h + 32).toLong() and 0xffffffffL
                    val muestra = b.getInt(h + 44).toLong() and 0xffffffffL
                    if (escala == 0L || ritmo == 0L || muestra == 0L) return null
                    return Cabecera(escala, ritmo, largo, muestra)
                }
                i += 8 + tamano + (tamano and 1)
            }
            return null
        }

        private fun fourcc(s: String): Int =
            ByteBuffer.wrap(s.toByteArray(Charsets.US_ASCII)).order(ByteOrder.LITTLE_ENDIAN).int

        /** «01wb» → 1: las dos primeras letras del identificador del trozo son el número de pista. */
        private fun numeroPista(id: Int): Int? {
            val d1 = (id and 0xff) - '0'.code
            val d2 = ((id shr 8) and 0xff) - '0'.code
            return if (d1 in 0..9 && d2 in 0..9) d1 * 10 + d2 else null
        }

        private fun esAudio(id: Int): Boolean = ((id shr 16) and 0xff) == 'w'.code && ((id shr 24) and 0xff) == 'b'.code
    }
}
