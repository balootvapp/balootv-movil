package app.balootv.movil.trakt

import app.balootv.cerebro.inicio.SerieSinSeguir
import app.balootv.cerebro.inicio.SeriesSinSeguir
import app.balootv.movil.datos.AccionesSoloRoom
import app.balootv.movil.datos.HistorialDao
import app.balootv.movil.datos.ApuntadoDao
import app.balootv.movil.dominio.AccionTitulo
import app.balootv.movil.dominio.AccionesLista
import app.balootv.movil.dominio.AccionesTitulo
import app.balootv.movil.dominio.AnadirPendiente
import app.balootv.movil.dominio.EnCurso
import app.balootv.movil.dominio.EstadoTitulo
import app.balootv.movil.dominio.Ids
import app.balootv.movil.dominio.MarcarEpisodioVisto
import app.balootv.movil.dominio.MarcarSerieVista
import app.balootv.movil.dominio.MarcarVisto
import app.balootv.movil.dominio.MarcasEpisodios
import app.balootv.movil.dominio.NoSeApunta
import app.balootv.movil.dominio.aunNoLeida
import app.balootv.movil.datos.aDominio
import app.balootv.movil.dominio.OpcionesTitulo
import app.balootv.movil.dominio.Quitar
import app.balootv.movil.dominio.QuitarDeSeguirViendo
import app.balootv.movil.dominio.QuitarVisto
import app.balootv.movil.dominio.Reloj
import app.balootv.movil.dominio.Servicio
import app.balootv.movil.dominio.Tipo
import app.balootv.movil.dominio.Titulo
import app.balootv.movil.episodios.RepositorioEpisodios
import app.balootv.movil.episodios.paraEnsenar
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.transformLatest
import kotlinx.coroutines.withContext
import java.time.temporal.ChronoUnit
import javax.inject.Inject

/**
 * Las acciones de Mi lista y la ficha: primero cambian el móvil ([AccionesSoloRoom]), después dejan la escritura en
 * la cola y programan la subida. «Visto» en una película va al historial y la quita de las listas; en una serie solo
 * la quita. Lo que solo está en la lista de seguimiento (de la tele) también se quita, y lo que Trakt ya tiene se
 * quita de allí aunque se haya vuelto a apuntar sin red ([listas]).
 *
 * Nada de esto se cancela a medias: si la pantalla se cierra justo después de pulsar, lo de Room y la cola quedan
 * a la vez (la cola puede estar esperando a que suba una operación).
 */
class AccionesConCola @Inject constructor(
    private val local: AccionesSoloRoom,
    private val cola: ColaEscrituras,
    private val subida: ProgramadorSubida,
    private val reloj: Reloj,
    private val noSeApunta: NoSeApunta,
    private val listas: ListasDeTrakt,
) : AccionesLista {

    /** Sin regla de la cuenta (las pruebas de lo que no es apuntar): todo se puede apuntar. */
    constructor(local: AccionesSoloRoom, cola: ColaEscrituras, subida: ProgramadorSubida, reloj: Reloj, listas: ListasDeTrakt) :
        this(local, cola, subida, reloj, NoSeApunta { false }, listas)

    /**
     * Lo guarda en el móvil y encola `AnadirPendiente` (la lista de seguimiento de Trakt). Lo que la cuenta no deja
     * apuntar ([noSeApunta]: con SIMKL, lo ya visto) no se guarda ni se encola, y devuelve false para que se diga.
     */
    override suspend fun apuntar(titulo: Titulo): Boolean = withContext(NonCancellable) {
        if (noSeApunta.es(titulo)) return@withContext false
        val apuntado = local.guardar(titulo)
        cola.encolar(AnadirPendiente(apuntado.tipo, apuntado.tmdbId))
        subida.programar()
        true
    }

    override suspend fun marcarVisto(titulo: Titulo) = sinCancelar {
        local.marcarVisto(titulo)
        val tmdbId = titulo.ids.tmdb ?: return@sinCancelar
        if (titulo.tipo == Tipo.PELICULA) {
            cola.encolar(MarcarVisto(titulo.tipo, tmdbId, reloj.ahora().truncatedTo(ChronoUnit.SECONDS)))
            // En SIMKL, verla la saca sola de «Plan to watch»; quitarla la borraría de la biblioteca, vista incluida.
            if (cola.servicio() == Servicio.SIMKL) return@sinCancelar subida.programar()
        }
        cola.encolar(Quitar(titulo.tipo, tmdbId), enTrakt = listas.tiene(titulo.clave))
        subida.programar()
    }

    override suspend fun quitar(titulo: Titulo) = sinCancelar {
        local.quitar(titulo)
        val tmdbId = titulo.ids.tmdb ?: return@sinCancelar
        cola.encolar(Quitar(titulo.tipo, tmdbId), enTrakt = listas.tiene(titulo.clave))
        subida.programar()
    }

    private suspend fun sinCancelar(bloque: suspend () -> Unit) = withContext(NonCancellable) { bloque() }
}

/**
 * La hoja de la pulsación larga. Las opciones salen de lo guardado: Mi lista (las listas de Trakt y lo apuntado aquí
 * sin subir), lo visto (Ideas y lo último visto de Inicio) y «Seguir viendo» (lo que está a medias y los siguientes que
 * ha encontrado Inicio, [SiguientesEncontrados]). Al aplicar, primero el móvil (Room, Inicio
 * e Ideas) y después la cola. Marcar vista una película o un episodio de «Seguir viendo» también borra su entrada de
 * reproducción: si no, la tarjeta seguiría ahí. Una serie entera vista o una película vista salen de las listas, como
 * «Visto» en Mi lista.
 */
class AccionesTituloConCola @Inject constructor(
    private val lista: AccionesLista,
    private val cola: ColaEscrituras,
    private val subida: ProgramadorSubida,
    private val reloj: Reloj,
    private val trakt: RepositorioTrakt,
    private val ideas: RepositorioIdeas,
    private val apuntados: ApuntadoDao,
    private val historial: HistorialDao,
    private val siguientes: SiguientesEncontrados,
    private val episodios: RepositorioEpisodios,
    private val guardados: VistosGuardados = VistosGuardados { _, _ -> },
    private val marcas: MarcasEpisodios? = null,
    private val sinSeguir: SeriesSinSeguir? = null,
    private val noSeApunta: NoSeApunta = NoSeApunta { false },
) : AccionesTitulo {

    /**
     * Las opciones al momento y, si hay episodio que marcar, otra vez con su número de la tele en cuanto se sabe (si no
     * se sabe o falla, se queda el de Trakt). Lo que se escribe sigue siendo `MarcarEpisodio.episodio`, el de Trakt.
     */
    @OptIn(ExperimentalCoroutinesApi::class)
    override fun opciones(titulo: Titulo, enEstrenos: Boolean): Flow<List<AccionTitulo>> = opcionesGuardadas(titulo, enEstrenos).transformLatest { opciones ->
        emit(opciones)
        val marcar = opciones.filterIsInstance<AccionTitulo.MarcarEpisodio>().firstOrNull() ?: return@transformLatest
        val enTele = episodios.paraEnsenar(titulo, marcar.episodio).takeIf { it != marcar.episodio } ?: return@transformLatest
        emit(opciones.map { if (it == marcar) marcar.copy(enTele = enTele) else it })
    }

    private fun opcionesGuardadas(titulo: Titulo, enEstrenos: Boolean): Flow<List<AccionTitulo>> = combine(
        combine(trakt.inicio(), siguientes.porVisto, ::Pair),
        trakt.pendientes(),
        combine(apuntados.pendientes(), trakt.listasGuardadas(), cola.clavesPorSubir(), ::Triple),
        combine(ideas.vistos(), cola.vistoPorSubir(), enHistorial(titulo), ::Triple),
        sinSeguir?.numeros ?: flowOf(emptySet()),
    ) { (inicio, encontrados), pendientes, (locales, guardado, sinSubir), (vistos, porSubir, visto), noSeguidas ->
        val clave = titulo.clave
        // Lo apuntado aquí cuenta mientras no lo desmienta una lectura posterior de la cuenta, como en Mi lista y en
        // la ficha: si no, la hoja ofrecía «Quitar de Mi lista» de algo que no está en ella.
        val enLista = pendientes.any { it.titulo.clave == clave } ||
            locales.any { it.aDominio().let { local -> local.clave == clave && local.aunNoLeida(guardado, clave in sinSubir) } }
        // Lo marcado o desmarcado en el móvil manda sobre lo guardado de Trakt hasta que suba.
        // Lo visto sale de Ideas, del historial guardado o de lo último visto de Inicio: con que lo sepa uno basta.
        val vista = porSubir[clave] ?: (clave in vistos || visto || inicio?.ultimos.orEmpty().any { it.titulo.clave == clave })
        // El siguiente está en Seguir viendo si Inicio lo encontró para lo visto que tiene guardado ahora.
        val conSiguiente = inicio?.vistoHasta.orEmpty().any { it.titulo.clave == clave && (clave to it.episodio) in encontrados }
        // Lo que la cuenta no deja apuntar (con SIMKL, lo ya visto) no se ofrece.
        val sinApuntar = !enLista && noSeApunta.es(titulo)
        OpcionesTitulo.para(titulo, EstadoTitulo(enLista, vista, enCurso(inicio?.enCurso.orEmpty(), clave), conSiguiente, sinApuntar, enEstrenos, noSigue = titulo.ids.tmdb in noSeguidas))
    }

    /** Se guarda en el aparato y, con Trakt, se le dice después; no pasa por la cola, que no sabría cuál de las dos manda. */
    override suspend fun seguir(titulo: Titulo, seguir: Boolean): Boolean = withContext(NonCancellable) {
        val tmdb = titulo.ids.tmdb ?: return@withContext false
        sinSeguir?.poner(SerieSinSeguir(tmdb, titulo.titulo), seguir) == true
    }

    override suspend fun aplicar(titulo: Titulo, accion: AccionTitulo) = withContext(NonCancellable) {
        val tmdbId = titulo.ids.tmdb ?: return@withContext
        val enCurso = enCurso(trakt.inicio().first()?.enCurso.orEmpty(), titulo.clave)
        val ahora = reloj.ahora().truncatedTo(ChronoUnit.SECONDS)
        when (accion) {
            AccionTitulo.AnadirAMiLista -> {
                lista.apuntar(titulo)
                return@withContext
            }
            AccionTitulo.QuitarDeMiLista -> return@withContext lista.quitar(titulo)
            AccionTitulo.DejarDeSeguir, AccionTitulo.VolverASeguir -> {
                seguir(titulo, accion == AccionTitulo.VolverASeguir)
                return@withContext
            }
            AccionTitulo.MarcarNoVista, AccionTitulo.MarcarSerieNoVista -> {
                cola.encolar(QuitarVisto(titulo.tipo, tmdbId))
                historial.borrarDeTitulo(titulo.tipo.name, tmdbId)
                ideas.olvidarVisto(titulo)
                trakt.quitarDeUltimos(titulo.clave)
                guardados.anotar(titulo, vista = false)
                marcas?.olvidar(titulo.clave)
            }
            AccionTitulo.MarcarVista -> {
                lista.marcarVisto(titulo)
                ideas.anotarVisto(titulo)
                guardados.anotar(titulo, vista = true)
                enCurso?.let { quitarDeSeguirViendo(titulo, tmdbId, it.playbackIds, ocultar = false) }
            }
            // Va por [AccionesEpisodio], como el menú de un episodio en la ficha.
            is AccionTitulo.MarcarQueToca -> return@withContext
            is AccionTitulo.MarcarEpisodio -> {
                cola.encolar(MarcarEpisodioVisto(tmdbId, accion.episodio.temporada, accion.episodio.numero, ahora))
                ideas.anotarVisto(titulo)
                val id = enCurso?.takeIf { it.episodio == accion.episodio }?.playbackId
                if (id != null) quitarDeSeguirViendo(titulo, tmdbId, listOf(id), ocultar = false)
                // Hasta que la cuenta lo devuelva, la ficha y la hoja ya lo dan por visto. Con el número de la tele.
                if (marcas != null) {
                    val enTele = accion.enTele ?: episodios.paraEnsenar(titulo, accion.episodio)
                    marcas.poner(titulo.clave, listOf(enTele.temporada to enTele.numero), visto = true)
                }
            }
            AccionTitulo.MarcarSerie -> {
                lista.marcarVisto(titulo)
                cola.encolar(MarcarSerieVista(tmdbId, ahora))
                marcas?.olvidar(titulo.clave)
                ideas.anotarVisto(titulo)
                guardados.anotar(titulo, vista = true)
                enCurso?.let { quitarDeSeguirViendo(titulo, tmdbId, it.playbackIds, ocultar = false) }
            }
            // La tarjeta puede venir de lo recién visto, con una pausa que la cuenta aún no daba: al subir se buscan
            // también las suyas de hasta ahora.
            AccionTitulo.QuitarDeSeguirViendo ->
                quitarDeSeguirViendo(titulo, tmdbId, enCurso?.playbackIds.orEmpty(), ocultar = titulo.tipo == Tipo.SERIE, hasta = ahora)
        }
        subida.programar()
    }

    private suspend fun quitarDeSeguirViendo(titulo: Titulo, tmdbId: Int, ids: List<Long>, ocultar: Boolean, hasta: java.time.Instant? = null) {
        cola.encolar(QuitarDeSeguirViendo(titulo.tipo, tmdbId, ids, ocultar, hasta = hasta))
        trakt.quitarDeSeguirViendo(titulo.clave)
    }

    /**
     * Si el historial guardado tiene la película [titulo] (aunque Ideas aún no se haya cargado). De una serie no: un
     * episodio visto no la hace vista.
     */
    private fun enHistorial(titulo: Titulo): Flow<Boolean> =
        titulo.ids.tmdb?.takeIf { titulo.tipo == Tipo.PELICULA }?.let { historial.tieneTitulo(titulo.tipo.name, it) } ?: flowOf(false)

    private fun enCurso(lista: List<EnCurso>, clave: String): EnCurso? = lista.firstOrNull { it.titulo.clave == clave }
}

/** Si la lista de seguimiento de Trakt guardada en el móvil tiene el título de esa `Titulo.clave`. */
fun interface ListasDeTrakt {
    suspend fun tiene(clave: String): Boolean
}
