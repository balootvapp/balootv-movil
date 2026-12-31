package app.balootv.movil.dominio

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.Serializable
import java.time.Duration
import java.time.Instant
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Lo que se acaba de ver en este aparato: el punto en que se dejó un título (de una serie, su episodio, en la
 * numeración de Trakt) y cuándo. [terminado] si pasó del umbral de visto. Sirve de puente mientras la cuenta (Trakt o
 * SIMKL) no devuelve la pausa: justo al salir del reproductor, Trakt aún lo tiene «viendo» (sin punto) y SIMKL tarda
 * en dar la pausa, y «Seguir viendo» lo perdía unos segundos. También si el punto no llega a subir (la cuenta en su
 * límite, sin red): por eso se guarda ([GuardaRecien]) y sigue ahí al cerrar la app y abrirla.
 */
@Serializable
data class RecienVisto(
    val titulo: Titulo,
    val episodio: Episodio?,
    val progreso: Float,
    @Serializable(with = InstanteIso::class) val en: Instant,
    val terminado: Boolean = false,
    /**
     * De una serie, los episodios terminados aquí, del más viejo al más nuevo y **como los numera la tele**: [episodio] pasa a la
     * numeración de la cuenta al completarse y solo es el último. Con ellos la ficha abierta después pone sus ✓. Los lleva [RecienVistos].
     */
    val terminados: List<TerminadoAqui> = emptyList(),
    /** Quitado de «Seguir viendo»: ya no es un punto donde seguir y solo queda por sus [terminados]. */
    val olvidado: Boolean = false,
) {
    /** Los [terminados] que siguen dentro de la ventana en [ahora]; los demás los dice ya la cuenta. */
    fun terminadosVigentes(ahora: Instant): List<TerminadoAqui> = terminados.filter { Duration.between(it.en, ahora) <= VENTANA }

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
            val vigentes = recien.filter { !it.olvidado && Duration.between(it.en, ahora) <= VENTANA }.associateBy { it.titulo.clave }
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

/** Un episodio terminado en este aparato, como lo numera la tele, y cuándo ([RecienVisto.terminados]). */
@Serializable
data class TerminadoAqui(val temporada: Int, val numero: Int, @Serializable(with = InstanteIso::class) val en: Instant)

/** Dónde se guarda lo recién visto entre un arranque de la app y el siguiente. Si falla, no pasa nada: es un puente. */
interface GuardaRecien {
    suspend fun leer(): List<RecienVisto>
    suspend fun guardar(puntos: List<RecienVisto>)
}

/**
 * Lo recién visto en este aparato, uno por título (`Titulo.clave`). Lo anota el reproductor y lo une Inicio
 * ([RecienVisto.unir]). Vive en memoria y, con [guarda], también guardado: si el punto no pudo subir a la cuenta (su
 * límite diario, sin red) y la app se cierra, al abrirla la tarjeta de «Seguir viendo» volvía al punto viejo de la
 * cuenta mientras el reproductor reanudaba en el nuevo. Lo guardado vale lo mismo que en memoria, [RecienVisto.VENTANA].
 */
@Singleton
class RecienVistos(private val guarda: GuardaRecien?, private val ambito: CoroutineScope?) {

    @Inject constructor(guarda: GuardaRecien) : this(guarda, CoroutineScope(SupervisorJob() + Dispatchers.IO))

    /** Solo en memoria (las pruebas de lo que no es guardar). */
    constructor() : this(null, null)

    private val _puntos = MutableStateFlow<Map<String, RecienVisto>>(emptyMap())
    val puntos: StateFlow<Map<String, RecienVisto>> = _puntos.asStateFlow()

    /** Leer y guardar van de uno en uno y por orden: lo primero, leer lo que dejó el arranque anterior. */
    private val turno = Mutex()

    init {
        if (guarda != null) ambito?.launch {
            turno.withLock {
                val guardados = runCatching { guarda.leer() }.getOrDefault(emptyList())
                // De cada título, lo más nuevo: lo anotado desde que arrancó la app o lo guardado.
                _puntos.update { ahora ->
                    val unidos = HashMap(ahora)
                    for (g in guardados) {
                        val a = unidos[g.titulo.clave]
                        if (a == null || g.en.isAfter(a.en)) unidos[g.titulo.clave] = g
                    }
                    unidos
                }
            }
        }
    }

    private fun guardar() {
        if (guarda != null) ambito?.launch { turno.withLock { runCatching { guarda.guardar(_puntos.value.values.toList()) } } }
    }

    /** Un punto de un aviso anterior que llega tarde no pisa uno más nuevo del mismo título. */
    fun anotar(r: RecienVisto) = _puntos.update { puntos ->
        val antes = puntos[r.titulo.clave]
        if (antes != null && antes.en.isAfter(r.en)) puntos else puntos + (r.titulo.clave to r.conTerminados(antes))
    }.also { guardar() }

    /** Los terminados de [antes] y, si este lo está, el suyo; dejado después más atrás, deja de contar. */
    private fun RecienVisto.conTerminados(antes: RecienVisto?): RecienVisto {
        val este = episodio?.let { TerminadoAqui(it.temporada, it.numero, en) } ?: return this
        val otros = antes?.terminados.orEmpty().filterNot { it.temporada == este.temporada && it.numero == este.numero }
        return copy(terminados = if (terminado) otros + este else otros)
    }

    /**
     * Cambia por [titulo] (la ficha) y [episodio] (en la numeración de la cuenta) lo anotado de [clave] en [en], si
     * sigue siendo lo último de ese título; si ya hay otro punto o se olvidó, nada.
     */
    fun completar(clave: String, en: Instant, titulo: Titulo, episodio: Episodio?) = _puntos.update { puntos ->
        val r = puntos[clave]?.takeIf { it.en == en && titulo.clave == clave } ?: return@update puntos
        puntos + (clave to r.copy(titulo = titulo, episodio = episodio ?: r.episodio))
    }.also { guardar() }

    /** Al desvincular o cambiar de cuenta: lo visto con la anterior no sale en la nueva. */
    fun vaciar() = _puntos.update { emptyMap() }.also { guardar() }

    /** La serie se ha marcado aquí como no vista: lo terminado antes ya no lleva su ✓. El punto de «Seguir viendo» se queda. */
    fun olvidarTerminados(clave: String) = _puntos.update { puntos ->
        val r = puntos[clave]?.takeIf { it.terminados.isNotEmpty() } ?: return@update puntos
        puntos + (clave to r.copy(terminados = emptyList()))
    }.also { guardar() }

    /** Un episodio (como lo numera la tele) se ha marcado aquí como no visto: pierde su ✓ aunque se acabe de terminar. */
    fun olvidarTerminado(clave: String, temporada: Int, numero: Int) = _puntos.update { puntos ->
        val r = puntos[clave] ?: return@update puntos
        val quedan = r.terminados.filterNot { it.temporada == temporada && it.numero == numero }
        if (quedan.size == r.terminados.size) puntos else puntos + (clave to r.copy(terminados = quedan))
    }.also { guardar() }

    /** Quitado de «Seguir viendo» (o marcado visto desde la hoja): que no vuelva por aquí. Lo terminado antes de la serie conserva su ✓. */
    fun olvidar(clave: String) = _puntos.update { puntos ->
        val r = puntos[clave]?.takeIf { it.terminados.isNotEmpty() } ?: return@update puntos - clave
        puntos + (clave to r.copy(olvidado = true))
    }.also { guardar() }
}
