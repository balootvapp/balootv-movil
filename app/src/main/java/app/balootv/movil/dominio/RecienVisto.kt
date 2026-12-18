package app.balootv.movil.dominio

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import java.time.Duration
import java.time.Instant
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Lo que se acaba de ver en este aparato: el punto en que se dejó un título (de una serie, su episodio, en la
 * numeración de Trakt) y cuándo. [terminado] si pasó del umbral de visto. Sirve de puente mientras la cuenta (Trakt o
 * SIMKL) no devuelve la pausa: justo al salir del reproductor, Trakt aún lo tiene «viendo» (sin punto) y SIMKL tarda
 * en dar la pausa, y «Seguir viendo» lo perdía unos segundos.
 */
data class RecienVisto(
    val titulo: Titulo,
    val episodio: Episodio?,
    val progreso: Float,
    val en: Instant,
    val terminado: Boolean = false,
) {
    companion object {
        /** Lo que dura el puente: después, lo que diga la cuenta. */
        val VENTANA: Duration = Duration.ofHours(3)

        /** Lo que puede ir el reloj del aparato por delante del de la cuenta sin dejar de contar como confirmado. */
        private val MARGEN: Duration = Duration.ofMinutes(1)

        /**
         * «Seguir viendo» de la cuenta ([cuenta]) con lo recién visto aquí ([recien]), ganando lo más reciente de cada
         * título. Si la cuenta ya tiene un punto igual de nuevo, vale el suyo (no se duplica); si tiene uno anterior, se
         * queda su tarjeta (con sus entradas, para poder quitarla) con el punto de aquí; si no lo tiene, entra. Lo
         * terminado aquí sale aunque la cuenta aún tenga el punto de antes. Ordenado de lo más reciente a lo más viejo.
         */
        fun unir(cuenta: List<EnCurso>, recien: Collection<RecienVisto>, ahora: Instant): List<EnCurso> {
            val vigentes = recien.filter { Duration.between(it.en, ahora) <= VENTANA }.associateBy { it.titulo.clave }
            if (vigentes.isEmpty()) return cuenta
            val confirmado = { e: EnCurso, r: RecienVisto -> !e.pausadoEn.isBefore(r.en.minus(MARGEN)) }
            val unidos = cuenta.mapNotNull { e ->
                val r = vigentes[e.titulo.clave] ?: return@mapNotNull e
                when {
                    confirmado(e, r) -> e
                    r.terminado -> null
                    // Probar unos segundos el siguiente episodio, o empezar desde el principio y salir: no es un punto
                    // para seguir, y la tarjeta de la cuenta se quedaría fuera de «Seguir viendo».
                    !EnCurso(r.titulo, r.episodio, r.progreso, r.en).empezado() -> e
                    else -> e.copy(
                        episodio = e.episodio?.takeIf { it.temporada == r.episodio?.temporada && it.numero == r.episodio.numero } ?: r.episodio,
                        progreso = r.progreso,
                        pausadoEn = r.en,
                    )
                }
            }
            val enCuenta = cuenta.mapTo(HashSet()) { it.titulo.clave }
            val nuevos = vigentes.values.filter { !it.terminado && it.titulo.clave !in enCuenta }
                .map { EnCurso(it.titulo, it.episodio, it.progreso, it.en) }
            return (unidos + nuevos).sortedByDescending { it.pausadoEn }
        }
    }
}

/**
 * Lo recién visto en este aparato, uno por título (`Titulo.clave`), solo en memoria: es un puente de minutos, y si la
 * app se cierra, al abrirla la cuenta ya tiene la pausa. Lo anota el reproductor y lo une Inicio ([RecienVisto.unir]).
 */
@Singleton
class RecienVistos @Inject constructor() {
    private val _puntos = MutableStateFlow<Map<String, RecienVisto>>(emptyMap())
    val puntos: StateFlow<Map<String, RecienVisto>> = _puntos.asStateFlow()

    /** Un punto de un aviso anterior que llega tarde no pisa uno más nuevo del mismo título. */
    fun anotar(r: RecienVisto) = _puntos.update { puntos ->
        val antes = puntos[r.titulo.clave]
        if (antes != null && antes.en.isAfter(r.en)) puntos else puntos + (r.titulo.clave to r)
    }

    /**
     * Cambia por [titulo] (la ficha) y [episodio] (en la numeración de la cuenta) lo anotado de [clave] en [en], si
     * sigue siendo lo último de ese título; si ya hay otro punto o se olvidó, nada.
     */
    fun completar(clave: String, en: Instant, titulo: Titulo, episodio: Episodio?) = _puntos.update { puntos ->
        val r = puntos[clave]?.takeIf { it.en == en && titulo.clave == clave } ?: return@update puntos
        puntos + (clave to r.copy(titulo = titulo, episodio = episodio ?: r.episodio))
    }

    /** Al desvincular o cambiar de cuenta: lo visto con la anterior no sale en la nueva. */
    fun vaciar() = _puntos.update { emptyMap() }

    /** Quitado de «Seguir viendo» (o marcado visto desde la hoja): que no vuelva por aquí. */
    fun olvidar(clave: String) = _puntos.update { it - clave }
}
