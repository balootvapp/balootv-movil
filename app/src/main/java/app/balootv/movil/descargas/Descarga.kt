package app.balootv.movil.descargas

import app.balootv.cerebro.fuentes.Motivo
import app.balootv.cerebro.idioma.IdiomaContenido
import app.balootv.cerebro.textos.Escrito
import app.balootv.cerebro.textos.Frases
import app.balootv.movil.datos.entidades.DescargaEntidad
import app.balootv.movil.reproductor.PeticionReproduccion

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
    val causa: Escrito?,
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
    causa = causa?.let(Escrito::leer),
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
    fun tamano(bytes: Long): String = Frases.formatos.tamano(bytes)

    /** «T1 · E2 · Nombre» de un episodio, o nada. */
    fun episodio(d: Descarga): String? =
        d.temporada?.let { t -> listOfNotNull(Frases.formatos.codigoEpisodio(t, d.episodio ?: 0), d.nombreEpisodio).joinToString(" · ") }

    fun estado(d: Descarga): String = when (d.estado) {
        EstadoDescarga.COMPLETA -> d.bytesTotales?.let(::tamano) ?: Frases.descargas.descargada
        EstadoDescarga.BAJANDO -> {
            val pct = d.progreso?.let { Frases.formatos.porcentaje((it * 100).toInt()) }
            val de = d.bytesTotales?.let { Frases.descargas.llevaDe(tamano(d.bytesBajados), tamano(it)) }
            listOfNotNull(pct, de).joinToString(" · ").ifEmpty { Frases.descargas.preparando }
        }
        EstadoDescarga.EN_COLA -> d.causa?.texto ?: Frases.descargas.enCola
        EstadoDescarga.PAUSADA -> Frases.descargas.enPausa(d.progreso?.let { (it * 100).toInt() })
        EstadoDescarga.FALLIDA -> d.causa?.texto ?: Frases.descargas.sinDescargar
    }

    /** Por qué no se eligió fuente sola, dicho para una descarga (la elige a mano con «Cambiar enlace»). */
    fun sinFuente(motivo: Motivo?, servicio: String = "TorBox", contenido: IdiomaContenido = IdiomaContenido.CASTELLANO): String =
        Frases.contenido(contenido).porQueNoSeDescarga(motivo, servicio)

    /** La cabecera de Descargas: lo que ocupa lo bajado y lo que queda libre. */
    fun espacio(ocupado: Long, libre: Long): String =
        Frases.descargas.espacio(if (ocupado <= 0) null else tamano(ocupado), tamano(libre))
}
