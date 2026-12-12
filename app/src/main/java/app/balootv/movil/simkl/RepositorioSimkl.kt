package app.balootv.movil.simkl

import app.balootv.cerebro.simkl.ActividadesSimkl
import app.balootv.cerebro.simkl.ClienteSimkl
import app.balootv.cerebro.simkl.FalloSimkl
import app.balootv.cerebro.simkl.MedioSimkl
import app.balootv.cerebro.simkl.TituloSimkl
import app.balootv.movil.datos.InicioCacheDao
import app.balootv.movil.datos.OperacionPendienteDao
import app.balootv.movil.datos.entidades.InicioCacheEntidad
import app.balootv.movil.dominio.EnCurso
import app.balootv.movil.dominio.Episodio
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
import javax.inject.Inject

/**
 * Lo que se lee de SIMKL, guardado donde guarda Trakt ([RepositorioTraktRed]) para que las pantallas no cambien:
 *
 * - Inicio: «Seguir viendo» sale de las pausas (`sync/playback`); «Esta semana» y «Lo último visto» son de Trakt y
 *   quedan vacíos.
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
) {

    suspend fun refrescarInicio() = sinRed(inicio = true) {
        val actividades = cliente.actividades()
        val anterior = leerActividades(ACT_INICIO)
        if (!cambio(actividades, anterior, CAMPOS_INICIO) && guardado.sigueValiendo(inicio = true)) return@sinRed
        val quitados = quitados()
        val enCurso = cliente.pausados().mapNotNull { p ->
            EnCurso(
                minimo(p.titulo) ?: return@mapNotNull null,
                p.episodio?.let { Episodio(it.temporada, it.numero, null, null) },
                (p.progreso / 100.0).toFloat(),
                p.pausadoEn ?: return@mapNotNull null,
                playbackId = p.id,
            )
        }.sortedByDescending { it.pausadoEn }.groupBy { it.titulo.clave }
            .mapNotNull { (clave, todas) ->
                // Lo que espera en la cola para borrarse no vuelve.
                val entradas = todas.filter { it.playbackId !in quitados[clave]?.playbackIds.orEmpty() }
                entradas.firstOrNull()?.copy(playbackIds = entradas.mapNotNull { it.playbackId })
            }
        val fichas = titulos.resolver(enCurso.map { it.titulo })
        guardado.guardarEnCursoDeOtro(enCurso.map { it.copy(titulo = fichas.getValue(it.titulo.clave)) })
        guardarActividades(ACT_INICIO, actividades)
    }

    suspend fun refrescarListas() = sinRed(inicio = false) {
        val actividades = cliente.actividades()
        val anterior = leerActividades(ACT_LISTAS)
        val cambianPendientes = cambio(actividades, anterior, CAMPOS_LISTAS)
        val cambianPropias = anterior == null || actividades.listas != anterior.listas
        if (!cambianPendientes && !cambianPropias && guardado.sigueValiendo(inicio = false)) return@sinRed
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
        ActividadesSimkl.desde(dao.leer(clave).first()?.json)

    private suspend fun guardarActividades(clave: String, actividades: ActividadesSimkl) {
        dao.guardar(InicioCacheEntidad(clave, actividades.aTexto(), reloj.ahora().toEpochMilli(), sinConexion = false))
    }

    /** Sin red, con SIMKL caído o yendo deprisa: lo guardado se queda, marcado, y se lanza [SinConexion]. */
    private suspend fun sinRed(inicio: Boolean, bloque: suspend () -> Unit) {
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
        private const val ACT_INICIO = "simkl_actividades_inicio"
        private const val ACT_LISTAS = "simkl_actividades_listas"
        private val TIPOS = listOf("movies", "shows", "anime")
        private val CAMPOS_INICIO = listOf("playback")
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
