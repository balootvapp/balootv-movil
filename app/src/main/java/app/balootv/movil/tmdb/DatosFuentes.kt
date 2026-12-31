package app.balootv.movil.tmdb

import app.balootv.cerebro.Busqueda
import app.balootv.cerebro.fuentes.EstrenoEnCasa
import app.balootv.cerebro.fuentes.Homonimos
import app.balootv.cerebro.fuentes.PeliculaBuscada
import app.balootv.cerebro.fuentes.Rodaje
import app.balootv.cerebro.idioma.IdiomaContenido
import app.balootv.cerebro.idioma.RegionContenido
import app.balootv.cerebro.idioma.RegionEnUso
import app.balootv.movil.dominio.Reloj
import app.balootv.movil.reproductor.PeticionReproduccion
import app.balootv.movil.tmdb.dto.TmdbFuentesDto
import kotlinx.coroutines.withTimeoutOrNull
import java.time.LocalDate
import java.util.concurrent.ConcurrentHashMap
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Completa lo que el motor de fuentes sabe de lo pedido con lo que solo dice TMDB (mismas
 * reglas): el título en inglés, si la película ya ha salido en casa y si hay otra con el mismo título. Sin esos datos
 * el motor no se cae, pero ante la duda (TMDB no responde, plazo, 429) una película cuenta con homónimos: sin año en
 * el nombre, ningún enlace se confirma.
 */
interface DatosFuentes {
    /** [contenido]: el idioma en que se va a buscar. Cambia el título por el que se miran los homónimos. */
    suspend fun busqueda(p: PeticionReproduccion, contenido: IdiomaContenido): Busqueda
}

/** Lo que TMDB aporta de una película o serie para el motor; se recuerda por título mientras la app esté abierta. */
internal data class Extra(
    val en: String?,
    /** El título de México: el motor lo usa para delatar el latino («Halloween» frente a «La noche de Halloween»). */
    val mx: String? = null,
    val homonimos: Boolean,
    val fechasCasa: List<String>,
    val cines: String?,
    /** false si la búsqueda de homónimos no contestó: no se recuerda, para repetirla la próxima vez. */
    val completo: Boolean = true,
    val idiomaOriginal: String? = null,
    /** El título de España, que fuera del castellano no es el que enseña la app. */
    val es: String? = null,
    /** Los idiomas en que se rodó, si no basta con el original ([Rodaje]). */
    val rodaje: String? = null,
    /** Películas, el día en que se estrenó. Series, el día en que empezó cada temporada. */
    val primerEstreno: String? = null,
    val temporadas: Map<Int, String> = emptyMap(),
) {
    /** El estreno del que depende que falte el idioma: el de la película o el de la [temporada]. */
    fun estreno(temporada: Int?): String? = primerEstreno ?: temporadas[temporada]
}

@Singleton
class DatosFuentesTmdb @Inject constructor(
    private val api: TmdbApi,
    private val reloj: Reloj,
) : DatosFuentes {

    private val memoria = ConcurrentHashMap<String, Extra>()

    override suspend fun busqueda(p: PeticionReproduccion, contenido: IdiomaContenido): Busqueda {
        val base = p.busqueda()
        val peticion = base.peticion
        val extra = extra(p, contenido)
            ?: return base.copy(peticion = peticion.copy(homonimos = !p.serie))
        return base.copy(
            peticion = peticion.copy(
                titulos = peticion.titulos.copy(
                    es = deEspana(extra.es) ?: peticion.titulos.es,
                    en = extra.en, mx = peticion.titulos.mx ?: extra.mx, idiomaOriginal = extra.idiomaOriginal, rodaje = extra.rodaje,
                ),
                homonimos = extra.homonimos,
                estrenadaEnCasa = if (p.serie) null else EstrenoEnCasa.yaSalio(extra.fechasCasa, extra.cines, hoy()),
                estrenoReciente = EstrenoEnCasa.esReciente(extra.estreno(peticion.temporada), hoy()),
            ),
        )
    }

    private fun hoy(): LocalDate = reloj.ahora().atZone(RegionEnUso.actual.zona).toLocalDate()

    /** El título de España para buscar enlaces. En castellano es el que ya trae lo pedido, y no se toca. */
    private fun deEspana(titulo: String?): String? = titulo.takeIf { RegionEnUso.actual !== RegionContenido.CASTELLANO }

    /** Corto, como en la tele: no debe retrasar la elección de la fuente. */
    private suspend fun extra(p: PeticionReproduccion, contenido: IdiomaContenido): Extra? {
        // Con otro idioma del contenido se buscan los homónimos por otro título.
        val clave = "${p.tmdbId}|${p.serie}|$contenido${RegionEnUso.actual.enClave}"
        memoria[clave]?.let { return it }
        return withTimeoutOrNull(PLAZO_MS) { pedirExtra(p, contenido) }?.also { if (it.completo) memoria[clave] = it }
    }

    private suspend fun pedirExtra(p: PeticionReproduccion, contenido: IdiomaContenido): Extra? {
        val tipo = if (p.serie) "tv" else "movie"
        val ficha = pedir { api.fichaParaFuentes(tipo, p.tmdbId, anexos = if (p.serie) "translations" else "release_dates,translations") } ?: return null
        val en = (if (p.serie) ficha.name else ficha.title)?.takeIf { it.isNotBlank() }
        val mx = ficha.tituloMexico
        if (p.serie) return Extra(
            en, mx, homonimos = false, fechasCasa = emptyList(), cines = null, idiomaOriginal = ficha.idiomaOriginal, es = ficha.tituloEspana, rodaje = ficha.rodaje,
            temporadas = ficha.empiezanLasTemporadas,
        )
        val fechas = fechas(ficha)
        val homonimos = homonimos(p, deEspana(ficha.tituloEspana), en, mx, ficha.releaseDate, contenido)
        return Extra(
            en = en,
            mx = mx,
            homonimos = homonimos ?: true,
            fechasCasa = fechas.filter { it.first in TIPOS_CASA }.map { it.second },
            // El tipo 1 es el pase en festival: no es estreno en cines y adelantaría la cuenta de 120 días.
            cines = fechas.filter { it.first in TIPOS_CINES }.minOfOrNull { it.second },
            completo = homonimos != null,
            idiomaOriginal = ficha.idiomaOriginal,
            es = ficha.tituloEspana,
            rodaje = ficha.rodaje,
            primerEstreno = EstrenoEnCasa.primero(fechas, ficha.releaseDate),
        )
    }

    /** (tipo, día) de las fechas de estreno de todos los países. Tipos de TMDB: 1-3 cines, 4 digital, 5 físico, 6 tele. */
    private fun fechas(ficha: TmdbFuentesDto): List<Pair<Int, String>> =
        ficha.releaseDates?.results.orEmpty().flatMap { pais ->
            pais.releaseDates.mapNotNull { f ->
                val dia = f.releaseDate?.take(10)?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
                f.type?.let { it to dia }
            }
        }

    /** Una búsqueda por título (los de [Homonimos.consultas], en castellano el de España y el inglés); null si alguna no contesta. */
    private suspend fun homonimos(
        p: PeticionReproduccion, es: String?, en: String?, mx: String?, estreno: String?, contenido: IdiomaContenido,
    ): Boolean? {
        val anio = estreno?.take(4)?.toIntOrNull() ?: return false
        val titulos = p.busqueda().peticion.titulos.let { it.copy(es = es ?: it.es, en = en, mx = it.mx ?: mx) }
        // El título que da la búsqueda viene en el español de quien busca.
        val region = if (contenido == IdiomaContenido.LATINO) RegionContenido.LATINO else RegionContenido.CASTELLANO
        val encontradas = Homonimos.consultas(titulos, contenido).flatMap { t ->
            (pedir { api.buscarPeliculas(t, region.idiomaTmdb) } ?: return null).results.map {
                PeliculaBuscada(it.id, it.title, it.originalTitle, it.releaseDate?.take(4)?.toIntOrNull(), it.voteCount ?: 0)
            }
        }
        return Homonimos.hay(p.tmdbId, anio, titulos, encontradas, contenido)
    }

    private companion object {
        const val PLAZO_MS = 4_000L
        val TIPOS_CASA = setOf(4, 5, 6)
        val TIPOS_CINES = setOf(2, 3)
    }
}
