package app.balootv.movil.descargas

import app.balootv.cerebro.fuentes.Motivo
import app.balootv.movil.datos.entidades.DescargaEntidad
import app.balootv.movil.reproductor.PeticionReproduccion
import java.util.Locale

/**
 * Por dónde va una descarga. EN_COLA también es «esperando wifi o red» (la causa lo dice); BAJANDO solo hay una a la
 * vez; PAUSADA la para quien la pausó; FALLIDA lleva la causa en llano; COMPLETA se puede ver sin red.
 */
enum class EstadoDescarga { EN_COLA, BAJANDO, PAUSADA, FALLIDA, COMPLETA }

data class Descarga(
    val id: String,
    val tmdbId: Int,
    val serie: Boolean,
    val titulo: String,
    val temporada: Int?,
    val episodio: Int?,
    val nombreEpisodio: String?,
    val cartel: String?,
    val estado: EstadoDescarga,
    val causa: String?,
    val fuente: String?,
    val bytesTotales: Long?,
    val bytesBajados: Long,
    val peticion: PeticionReproduccion,
) {
    val progreso: Float? get() = bytesTotales?.takeIf { it > 0 }?.let { (bytesBajados.toFloat() / it).coerceIn(0f, 1f) }

    val puedePausar: Boolean get() = estado == EstadoDescarga.EN_COLA || estado == EstadoDescarga.BAJANDO
    val puedeReanudar: Boolean get() = estado == EstadoDescarga.PAUSADA || estado == EstadoDescarga.FALLIDA
}

fun DescargaEntidad.aDominio(): Descarga = Descarga(
    id = id,
    tmdbId = tmdbId,
    serie = serie,
    titulo = titulo,
    temporada = temporada,
    episodio = episodio,
    nombreEpisodio = nombreEpisodio,
    cartel = cartelLocal?.let { "file://$it" } ?: cartel,
    estado = runCatching { EstadoDescarga.valueOf(estado) }.getOrDefault(EstadoDescarga.FALLIDA),
    causa = causa,
    fuente = fuente,
    bytesTotales = bytesTotales,
    bytesBajados = bytesBajados,
    peticion = PeticionReproduccion.desdeJson(peticion).copy(
        ficheroLocal = fichero.takeIf { estado == EstadoDescarga.COMPLETA.name },
        subtituloLocal = subtitulos,
        posicionMs = null,
    ),
)

/** Lo que se enseña de una descarga, en llano. */
object TextosDescargas {

    /** Lo que hay, sin redondear hacia arriba: 0 KB es 0 KB, y por debajo de 1 MB, en KB. */
    fun tamano(bytes: Long): String {
        val gb = bytes / 1_073_741_824.0
        val mb = bytes / 1_048_576.0
        return when {
            gb >= 1 -> String.format(Locale.forLanguageTag("es-ES"), "%.1f GB", gb)
            mb >= 1 -> "${mb.toLong()} MB"
            bytes <= 0 -> "0 KB"
            else -> "${(bytes / 1_024.0).toLong().coerceAtLeast(1)} KB"
        }
    }

    /** «T1 · E2 · Nombre» de un episodio, o nada. */
    fun episodio(d: Descarga): String? =
        d.temporada?.let { t -> listOfNotNull("T$t · E${d.episodio}", d.nombreEpisodio).joinToString(" · ") }

    fun estado(d: Descarga): String = when (d.estado) {
        EstadoDescarga.COMPLETA -> d.bytesTotales?.let(::tamano) ?: "Descargada"
        EstadoDescarga.BAJANDO -> {
            val pct = d.progreso?.let { "${(it * 100).toInt()} %" }
            val de = d.bytesTotales?.let { "${tamano(d.bytesBajados)} de ${tamano(it)}" }
            listOfNotNull(pct, de).joinToString(" · ").ifEmpty { "Preparando…" }
        }
        EstadoDescarga.EN_COLA -> d.causa ?: "En cola"
        EstadoDescarga.PAUSADA -> "En pausa" + (d.progreso?.let { " · ${(it * 100).toInt()} %" } ?: "")
        EstadoDescarga.FALLIDA -> d.causa ?: "No se pudo descargar"
    }

    /** Por qué no se eligió fuente sola, dicho para una descarga (la elige a mano con «Cambiar fuente»). */
    fun sinFuente(motivo: Motivo?, servicio: String = "TorBox"): String = when (motivo) {
        Motivo.SOLO_NO_CACHEADO -> "Aún no está en $servicio. Prueba más tarde o elige otra fuente."
        Motivo.SOLO_DUDOSO -> "No hay castellano seguro: elige la fuente en «Cambiar fuente»."
        Motivo.SIN_CALIDAD -> "Solo hay castellano por debajo de 1080p: elige la fuente en «Cambiar fuente»."
        Motivo.SOLO_SIN_CONFIRMAR -> "Los enlaces no confirman el título: elige a mano en «Cambiar fuente»."
        Motivo.AUN_EN_CINES -> "Aún está en cines, no ha salido en casa."
        Motivo.SOLO_LATINO -> "Solo hay versión en latino."
        Motivo.SIN_CASTELLANO, null -> "No hay versión en castellano."
    }

    /** La cabecera de Descargas: lo que ocupa lo bajado y lo que queda libre. */
    fun espacio(ocupado: Long, libre: Long): String =
        (if (ocupado <= 0) "No ocupan nada" else "Ocupan ${tamano(ocupado)}") + " · Libres ${tamano(libre)}"
}
