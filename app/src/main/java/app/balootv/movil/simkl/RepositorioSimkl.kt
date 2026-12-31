package app.balootv.movil.simkl

import app.balootv.cerebro.inicio.LoVisto
import app.balootv.cerebro.simkl.ActividadesSimkl
import app.balootv.cerebro.simkl.ClienteSimkl
import app.balootv.cerebro.simkl.FalloSimkl
import app.balootv.cerebro.simkl.LoVistoSimkl
import app.balootv.cerebro.simkl.MedioSimkl
import app.balootv.cerebro.simkl.PausadoSimkl
import app.balootv.cerebro.simkl.TituloSimkl
import app.balootv.cerebro.simkl.VistoSimkl
import app.balootv.cerebro.idioma.RegionContenido
import app.balootv.cerebro.idioma.enUnaRegion
import app.balootv.cerebro.idioma.regionDeAhora
import app.balootv.movil.datos.InicioCacheDao
import app.balootv.movil.datos.OperacionPendienteDao
import app.balootv.movil.datos.entidades.InicioCacheEntidad
import app.balootv.movil.dominio.EnCurso
import app.balootv.movil.dominio.HistorialCuenta
import app.balootv.movil.dominio.IdeasSinTrakt
import app.balootv.movil.dominio.VistoCuenta
import app.balootv.movil.dominio.VistoHasta
import app.balootv.movil.dominio.desmarcadas
import app.balootv.movil.dominio.superadaPor
import app.balootv.movil.dominio.Episodio
import app.balootv.movil.dominio.EpisodioVisto
import app.balootv.movil.dominio.Ids
import app.balootv.movil.dominio.ListaPersonal
import app.balootv.movil.dominio.Operacion
import app.balootv.movil.dominio.Pendiente
import app.balootv.movil.dominio.QuitarDeSeguirViendo
import app.balootv.movil.dominio.Reloj
import app.balootv.movil.dominio.Servicio
import app.balootv.movil.dominio.SinConexion
import app.balootv.movil.dominio.Tipo
import app.balootv.movil.dominio.Titulo
import app.balootv.movil.tmdb.RepositorioTitulos
import app.balootv.movil.trakt.ListasPersonales
import app.balootv.movil.trakt.RepositorioTraktRed
import app.balootv.movil.trakt.resolver
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.first
import java.time.Instant
import javax.inject.Inject

/**
 * Lo que se lee de SIMKL, guardado donde guarda Trakt ([RepositorioTraktRed]) para que las pantallas no cambien:
 *
 * - Inicio: «Seguir viendo» sale de las pausas (`sync/playback`) y del siguiente episodio de las series en curso, de
 *   lo visto (`sync/all-items` con los episodios, que se guarda en [HistorialGuardado] y alimenta también las ideas).
 *   Manda el estado de cada serie en SIMKL: la que se está viendo da su siguiente sin caducar y la aparcada (en
 *   pausa, abandonada o pendiente) no sale, tampoco por una pausa;
 *   «Esta semana» y «Lo último visto» son de Trakt y quedan vacíos.
 * - Mi lista: «Plan to watch» de películas, series y anime, y debajo las listas personales (solo PRO y VIP; si no hay o
 *   la cuenta no las tiene, no sale nada).
 *
 * Antes de bajar nada se pregunta `sync/activities` (una petición), y solo se baja lo que ha cambiado desde la última
 * vez (SIMKL lo pide así: la cuota es de 500 peticiones al día por usuario, sumando todas sus apps). Sin red o con SIMKL
 * caído, lo guardado se queda marcado y se lanza [SinConexion], como con Trakt.
 */
class RepositorioSimkl @Inject constructor(
    private val cliente: ClienteSimkl,
    private val almacen: AlmacenSimkl,
    private val titulos: RepositorioTitulos,
    private val dao: InicioCacheDao,
    private val operaciones: OperacionPendienteDao,
    private val guardado: RepositorioTraktRed,
    private val reloj: Reloj,
    private val historial: HistorialGuardado,
) {

    suspend fun refrescarInicio() = sinRed(inicio = true) {
        val actividades = cliente.actividades()
        val anterior = leerActividades(ACT_INICIO)
        // Lo de la cuenta tal cual: lo recién visto en el aparato no se guarda como si fuera de SIMKL.
        val guardadoAntes = guardado.inicioGuardado()
        val historialAntes = historial.leer()
        val cambianPausas = cambio(actividades, anterior, CAMPOS_INICIO) || guardadoAntes == null
        // Lo visto se baja entero solo si cambió (o nunca se bajó, o se guardó con otro formato, o tiene más de un día): una
        // petición, la más pesada.
        val cambianVistos = cambio(actividades, anterior, LoVistoSimkl.CAMPOS_VISTOS) ||
            historialAntes?.version != LoVistoSimkl.VERSION || historial.deAyer()
        if (!cambianPausas && !cambianVistos) {
            // Nada nuevo en SIMKL; el siguiente de cada serie se recalcula igual (la ventana de 60 días corre).
            guardado.guardarInicioDeOtro(guardadoAntes!!.enCurso, siguientes(historialAntes!!, guardadoAntes.vistoHasta))
            return@sinRed
        }
        val pausados = if (cambianPausas) cliente.pausados() else null
        val nuevo = if (cambianVistos) aHistorial(cliente.vistos(), reloj.ahora()).also { historial.guardar(it) } else historialAntes!!
        val aparcadas = LoVisto.aparcadas(nuevo.vistos)
        // Las pausas se guardan ya sin las de las series aparcadas: si cambia cuáles lo están, se piden otra vez.
        val cambianAparcadas = cambianVistos && aparcadas != LoVisto.aparcadas(historialAntes?.vistos.orEmpty())
        // Y también si lo visto cambia en una serie con varias pausas, porque solo se guarda la que valía entonces.
        val cambiaCualVale = cambianVistos && pausados == null && cambiaLoVistoDe(guardadoAntes!!.enCurso.filter { it.playbackIds.size > 1 }, historialAntes, nuevo)
        val enCurso = when {
            pausados != null -> pausas(pausados, aparcadas, nuevo)
            cambianAparcadas || cambiaCualVale -> pausas(cliente.pausados(), aparcadas, nuevo)
            else -> guardadoAntes!!.enCurso
        }
        guardado.guardarInicioDeOtro(enCurso, siguientes(nuevo, guardadoAntes?.vistoHasta.orEmpty()))
        guardarActividades(ACT_INICIO, actividades)
    }

    /**
     * Se quita de «Seguir viendo» el siguiente de [clave]: SIMKL no sabe ocultar una serie, así que se recuerda aquí con
     * el episodio visto de donde salía, y vuelve cuando se ve otro.
     */
    suspend fun quitarSiguiente(clave: String) {
        val visto = guardado.inicio().first()?.vistoHasta.orEmpty().firstOrNull { it.titulo.clave == clave } ?: return
        historial.quitar(HistorialGuardado.marca(clave, visto.episodio.temporada, visto.episodio.numero))
    }

    /**
     * El siguiente de cada serie en curso (C8), de lo visto en SIMKL, con su ficha. Lo que ya estaba guardado
     * ([antes]) no se vuelve a pedir a TMDB. Fuera lo quitado de «Seguir viendo» y lo marcado como no visto que aún
     * espera en la cola.
     */
    private suspend fun siguientes(vistos: HistorialCuenta, antes: List<VistoHasta>): List<VistoHasta> {
        val enCola = operaciones.todas().filter { it.usuario == null || it.servicio == Servicio.SIMKL.clave }
            .mapNotNull { Operacion.desdeJson(it.json) }
        val desmarcadas = desmarcadas(enCola)
        val minimos = IdeasSinTrakt.vistoHasta(vistos, reloj.ahora()).mapNotNull { (v, episodio) ->
            // La ficha ya guardada si la hay; si no, la mínima con el id de TMDB o, si SIMKL solo da el de IMDb, la de
            // TMDB por IMDb (como la tele).
            val titulo = antes.firstOrNull { a -> (v.tmdb != null && a.titulo.ids.tmdb == v.tmdb) || (v.imdb != null && a.titulo.ids.imdb == v.imdb) }?.titulo
                ?: v.tmdb?.let { v.titulo() }
                ?: v.imdb?.let { titulos.porImdb(it) }?.takeIf { it.tipo == Tipo.SERIE && it.ids.tmdb != null }
                ?: return@mapNotNull null
            VistoHasta(titulo, episodio)
        }
        val quitados = historial.quitados()
        val marcas = minimos.associateBy { HistorialGuardado.marca(it.titulo.clave, it.episodio.temporada, it.episodio.numero) }
        // Una marca de quitado sirve mientras la serie no se vea más; las demás se olvidan.
        if (quitados.isNotEmpty()) historial.fijarQuitados(quitados intersect marcas.keys)
        val quedan = marcas.filterKeys { it !in quitados }.values.filterNot { it.titulo.clave in desmarcadas }
        val fichas = titulos.resolver(quedan.map { it.titulo }.filter { it.cartel == null })
        return quedan.map { v -> fichas[v.titulo.clave]?.let { v.copy(titulo = it) } ?: v }
    }

    /** De cada serie, el episodio visto del que sale su siguiente y que decide si una pausa vale ([superadaPor]). */
    private fun decisivos(vistos: HistorialCuenta?) = LoVisto.enCurso(vistos?.vistos.orEmpty(), reloj.ahora(), VistoCuenta::recientes)

    private fun List<Pair<VistoCuenta, EpisodioVisto>>.de(titulo: Titulo): EpisodioVisto? = firstOrNull { (v, _) ->
        (v.tmdb != null && v.tmdb == titulo.ids.tmdb) || (v.imdb != null && v.imdb == titulo.ids.imdb)
    }?.second

    private fun cambiaLoVistoDe(guardadas: List<EnCurso>, antes: HistorialCuenta?, ahora: HistorialCuenta): Boolean {
        if (guardadas.isEmpty()) return false
        val deAntes = decisivos(antes)
        val deAhora = decisivos(ahora)
        return guardadas.any { deAntes.de(it.titulo) != deAhora.de(it.titulo) }
    }

    /**
     * Las pausas, una tarjeta por título. Como la tele (`UnirPuntos`): lo que SIMKL da solo con el id de IMDb también
     * sale (se busca en TMDB), y de una serie vale el episodio más reciente que sigue a medias, no uno ya terminado
     * (ese lo cubre su siguiente) ni uno de antes de ver los siguientes, si hay otro. Las de una serie de las [aparcadas] no salen.
     */
    private suspend fun pausas(pausados: List<PausadoSimkl>, aparcadas: LoVisto.Aparcadas, vistos: HistorialCuenta): List<EnCurso> {
        val quitados = quitados()
        val vistoHasta = decisivos(vistos)
        fun superada(e: EnCurso) = vistoHasta.de(e.titulo)?.let(e::superadaPor) == true
        val porImdb = mutableMapOf<String, Titulo?>()
        val enCurso = pausados.filterNot { it.titulo.medio == MedioSimkl.SERIE && aparcadas.oculta(it.titulo.tmdb, it.titulo.imdb) }.mapNotNull { p ->
            val titulo = minimo(p.titulo)
                ?: p.titulo.imdb?.let { imdb -> porImdb.getOrPut(imdb) { titulos.porImdb(imdb) } }
                    ?.takeIf { it.ids.tmdb != null && (it.tipo == Tipo.PELICULA) == (p.titulo.medio == MedioSimkl.PELICULA) }
            EnCurso(
                titulo ?: return@mapNotNull null,
                p.episodio?.let { Episodio(it.temporada, it.numero, null, null) },
                (p.progreso / 100.0).toFloat(),
                p.pausadoEn ?: return@mapNotNull null,
                playbackId = p.id,
            )
        }.sortedByDescending { it.pausadoEn }.groupBy { it.titulo.clave }
            .mapNotNull { (clave, todas) ->
                // Lo que espera en la cola para borrarse no vuelve.
                val entradas = todas.filter { quitados[clave]?.cubre(it.playbackId, it.pausadoEn) != true }
                (entradas.firstOrNull { it.empezado() && !superada(it) } ?: entradas.firstOrNull { it.empezado() } ?: entradas.firstOrNull())?.copy(playbackIds = entradas.mapNotNull { it.playbackId })
            }
        val fichas = titulos.resolver(enCurso.map { it.titulo })
        return enCurso.map { it.copy(titulo = fichas.getValue(it.titulo.clave)) }
    }

    suspend fun refrescarListas() = sinRed(inicio = false) {
        val actividades = cliente.actividades()
        val anterior = leerActividades(ACT_LISTAS)
        val cambianPendientes = cambio(actividades, anterior, CAMPOS_LISTAS)
        val cambianPropias = anterior == null || actividades.listas != anterior.listas
        if (!cambianPendientes && !cambianPropias && guardado.sigueValiendo(inicio = false)) {
            completarPendientes()
            return@sinRed
        }
        if (cambianPendientes || !guardado.sigueValiendo(inicio = false)) {
            val ahora = reloj.ahora()
            val pendientes = TIPOS.flatMap { cliente.pendientes(it) }.mapNotNull { p ->
                Pendiente(minimo(p.titulo) ?: return@mapNotNull null, p.anadidoEn ?: ahora)
            }.distinctBy { it.titulo.clave }.sortedByDescending { it.anadidoEn }
            val fichas = titulos.resolver(pendientes.map { it.titulo })
            guardado.guardarPendientesDeOtro(pendientes.map { it.copy(titulo = fichas.getValue(it.titulo.clave)) })
        }
        if (cambianPropias) refrescarPropias()
        guardarActividades(ACT_LISTAS, actividades)
    }

    /**
     * Lo de Mi lista que se quedó sin ficha porque TMDB no contestaba lleva el nombre que le da SIMKL, en inglés. Fuera del castellano se
     * vuelve a pedir aunque la lista no haya cambiado.
     */
    private suspend fun completarPendientes() {
        if (regionDeAhora() === RegionContenido.CASTELLANO) return
        val pendientes = guardado.pendientes().first()
        val sinFicha = pendientes.map { it.titulo }.filter { it.cartel == null }.ifEmpty { return }
        val fichas = titulos.resolver(sinFicha)
        guardado.guardarPendientesDeOtro(pendientes.map { p -> fichas[p.titulo.clave]?.let { p.copy(titulo = it) } ?: p })
    }

    /**
     * Las listas personales, solo lectura. Una cuenta gratis no las tiene (SIMKL dice `premium_only`): no sale nada.
     * Si fallan, se queda lo guardado y Mi lista sigue con lo demás.
     */
    private suspend fun refrescarPropias() {
        val idCuenta = almacen.leer()?.idCuenta ?: return
        val listas = try {
            cliente.listas(idCuenta).filter { it.elementos > 0 }.take(ListasPersonales.MAXIMO).mapNotNull { lista ->
                val nombre = lista.nombre.trim().takeIf { it.isNotEmpty() } ?: return@mapNotNull null
                val titulos = cliente.elementosLista(lista.id).mapNotNull(::minimo).distinctBy { it.clave }
                ListaPersonal(lista.id, nombre, titulos).takeIf { titulos.isNotEmpty() }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            return
        }
        val fichas = titulos.resolver(listas.flatMap { it.titulos })
        guardado.guardarListasDeOtro(ListasPersonales.conFichas(listas, fichas))
    }

    /** Los `QuitarDeSeguirViendo` de SIMKL aún en la cola, por `Titulo.clave`. */
    private suspend fun quitados(): Map<String, QuitarDeSeguirViendo> = operaciones.todas()
        .filter { it.usuario == null || it.servicio == Servicio.SIMKL.clave }
        .mapNotNull { Operacion.desdeJson(it.json) as? QuitarDeSeguirViendo }
        .associateBy { it.clave }

    private suspend fun leerActividades(clave: String): ActividadesSimkl? =
        ActividadesSimkl.desde(dao.leer(clave + regionDeAhora().enClave).first()?.json)

    private suspend fun guardarActividades(clave: String, actividades: ActividadesSimkl) {
        dao.guardar(InicioCacheEntidad(clave + regionDeAhora().enClave, actividades.aTexto(), reloj.ahora().toEpochMilli(), sinConexion = false))
    }

    /** Sin red, con SIMKL caído o yendo deprisa: lo guardado se queda, marcado, y se lanza [SinConexion]. */
    private suspend fun sinRed(inicio: Boolean, bloque: suspend () -> Unit) = enUnaRegion {
        try {
            bloque()
        } catch (e: FalloSimkl) {
            if (e is FalloSimkl.SinRed || e is FalloSimkl.Caido || e is FalloSimkl.Ritmo) {
                guardado.marcarSinConexionDeOtro(inicio)
                throw SinConexion(e)
            }
            throw e
        }
    }

    companion object {
        // El número cambia cuando lo guardado se leía mal, para bajarlo otra vez aunque la cuenta no haya cambiado (2, películas de anime).
        private const val ACT_INICIO = "simkl_actividades_inicio_2"
        private const val ACT_LISTAS = "simkl_actividades_listas_2"
        private val TIPOS = listOf("movies", "shows", "anime")
        private val CAMPOS_INICIO = listOf("playback")

        /** Lo visto de SIMKL como se guarda (el resumen común de `:cerebro`, [LoVistoSimkl.resumir], el mismo que Windows). */
        fun aHistorial(vistos: List<VistoSimkl>, ahora: Instant): HistorialCuenta =
            HistorialCuenta(LoVistoSimkl.resumir(vistos, ahora).map(VistoCuenta::de), LoVistoSimkl.VERSION)

        private val CAMPOS_LISTAS = listOf("plantowatch", "removed_from_list", "watching", "completed", "hold", "dropped")

        /**
         * Si [campos] cambiaron desde [anterior]. Si SIMKL no da ninguno de esos campos (la respuesta no es como se
         * espera), manda la marca general: mejor una petición de más que no ver nunca lo nuevo.
         */
        fun cambio(actividades: ActividadesSimkl, anterior: ActividadesSimkl?, campos: List<String>): Boolean {
            anterior ?: return true
            val conocidos = ActividadesSimkl.GRUPOS.any { g -> campos.any { c -> actividades.de(g, c) != null } }
            return if (conocidos) actividades.cambio(anterior, campos) else actividades.todo != anterior.todo
        }

        /** El título mínimo, a falta de la ficha de TMDB; sin id de TMDB no se puede enseñar ni abrir su ficha. */
        fun minimo(t: TituloSimkl): Titulo? {
            val tmdb = t.tmdb ?: return null
            val tipo = if (t.medio == MedioSimkl.PELICULA) Tipo.PELICULA else Tipo.SERIE
            return Titulo.minimo(tipo, Ids(tmdb, t.imdb), t.titulo.orEmpty(), t.anio)
        }
    }
}
