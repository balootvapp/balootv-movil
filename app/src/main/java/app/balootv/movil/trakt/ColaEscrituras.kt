package app.balootv.movil.trakt

import app.balootv.cerebro.inicio.RespuestaApartar
import app.balootv.cerebro.textos.Escrito
import app.balootv.cerebro.textos.Frases
import app.balootv.movil.datos.OperacionPendienteDao
import app.balootv.movil.datos.entidades.OperacionPendienteEntidad
import app.balootv.movil.dominio.AnadirPendiente
import app.balootv.movil.dominio.EpisodioEnCuenta
import app.balootv.movil.dominio.MarcarEpisodioVisto
import app.balootv.movil.dominio.MarcarEpisodiosVistos
import app.balootv.movil.dominio.QuitarEpisodiosVistos
import app.balootv.movil.dominio.MarcarSerieVista
import app.balootv.movil.dominio.MarcarVisto
import app.balootv.movil.dominio.Operacion
import app.balootv.movil.dominio.Quitar
import app.balootv.movil.dominio.QuitarDeSeguirViendo
import app.balootv.movil.dominio.QuitarDelHistorial
import app.balootv.movil.dominio.QuitarVisto
import app.balootv.movil.dominio.Reloj
import app.balootv.movil.dominio.Servicio
import app.balootv.movil.simkl.SubidaSimkl
import app.balootv.cerebro.simkl.FalloSimkl
import app.balootv.movil.dominio.Tipo
import app.balootv.movil.dominio.vistoEnCola
import app.balootv.movil.trakt.dto.TraktHistoryRemoveDto
import app.balootv.movil.trakt.dto.TraktIdsDto
import app.balootv.movil.trakt.dto.TraktSyncEpisodeDto
import app.balootv.movil.trakt.dto.TraktSyncItemDto
import app.balootv.movil.trakt.dto.TraktSyncItemsDto
import app.balootv.movil.trakt.dto.TraktSyncResponseDto
import app.balootv.movil.trakt.dto.TraktSyncSeasonDto
import app.balootv.movil.dominio.DevolverSerie
import kotlinx.coroutines.withContext
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import retrofit2.HttpException
import retrofit2.Response
import java.io.IOException

/**
 * Lo que quedó de una pasada de [ColaEscrituras.vaciar]: cuántas operaciones subieron, cuántas quedan por subir (sin
 * contar las bloqueadas por el límite), cuántas están bloqueadas y si hay que volver a intentarlo más tarde (sin red
 * o con Trakt caído).
 */
/** Una operación aparcada, para Ajustes: su [id] en la cola, qué es y por qué no sube. */
data class Aparcada(val id: Long, val operacion: Operacion, val motivo: Escrito)

data class ResultadoVaciado(val subidas: Int, val pendientes: Int, val bloqueadasPorLimite: Int, val reintentar: Boolean)

/**
 * La cola de escrituras a Trakt, guardada en Room: primero se guarda, después se sube (la sube `SubidaTrabajo`).
 *
 * - [encolar] mantiene una sola operación de cada clase por título: un `AnadirPendiente` no se encola si ya hay
 *   otro; y un `Quitar` lo borra y solo se encola si había podido llegar a Trakt. Dos `QuitarDeSeguirViendo` se funden en uno con
 *   todas las entradas; los «visto» repetidos (la misma película, el mismo episodio, la serie entera) no se encolan.
 * - [vaciar] sube por orden de llegada. `AnadirPendiente` es un `POST sync/watchlist`. `QuitarDeSeguirViendo` va por pasos y guarda cada
 *   paso hecho (cada entrada borrada y el progreso oculto). Un 420 deja la operación bloqueada hasta [reintentarBloqueadas]. Un
 *   401 para la pasada; sin red o con Trakt caído suma un intento, para y pide reintento; otro 4xx aparca la
 *   operación (suma un intento) y sigue con las de otros títulos.
 *
 * El cerrojo cubre solo la base, nunca la red: [encolar] no espera a una subida en curso. Si mientras una operación
 * sube [encolar] la cambia o la borra, la subida no pisa el cambio: deja la fila como está (se sube en la vuelta
 * siguiente) o la da por descartada. Una operación que falla [TOPE_INTENTOS] veces por algo que no es la red queda
 * aparcada: no se vuelve a intentar sola y se ve en Ajustes con su motivo ([aparcadas]), para reintentarla o tirarla.
 *
 * Cada operación recuerda la cuenta con la que se encoló ([usuario], el de la sesión). Antes de encolar y de subir se
 * descarta lo de otra cuenta: tras desvincular y vincular otra, lo de la anterior no se escribe en la nueva. Lo de la
 * misma cuenta (vincular otra vez tras una sesión caducada) se conserva, y lo que no sabe de qué cuenta es, también
 *.
 *
 * Cada operación recuerda también el servicio ([servicioActivo] al encolar, Trakt o SIMKL): solo se sube, se funde y se
 * enseña lo del servicio vinculado, más lo encolado sin cuenta, que sube el primero que se vincule. Lo del otro servicio
 * se queda guardado, sin subir, por si se vuelve a él con la misma cuenta. A SIMKL sube [simkl].
 */
class ColaEscrituras(
    private val dao: OperacionPendienteDao,
    private val api: TraktApi,
    /** La cuenta del servicio vinculado (usuario de Trakt o `simkl:<id>`). */
    private val usuario: suspend () -> String?,
    private val reloj: Reloj,
    private val simkl: SubidaSimkl? = null,
    private val servicioActivo: Flow<Servicio> = flowOf(Servicio.TRAKT),
) {
    private val cerrojo = Mutex()
    /** Un `vaciar` cada vez (ver [vaciar]). */
    private val turno = Mutex()

    /** La fila que [vaciar] está subiendo ahora; se lee y se escribe con [cerrojo]. */
    private var subiendo: Long? = null

    /** El servicio al que sube ahora la cola. */
    suspend fun servicio(): Servicio = servicioActivo.first()

    /** Las filas del servicio vinculado (y las encoladas sin cuenta), por orden de llegada. */
    private fun delServicio(): Flow<List<OperacionPendienteEntidad>> =
        combine(dao.observar(), servicioActivo) { filas, servicio -> filas.filter { it.de(servicio) } }

    fun bloqueadasPorLimite(): Flow<Int> = delServicio().map { filas -> filas.count { it.bloqueadaPorLimite } }

    /** Los títulos con algo encolado: lo que Mi lista marca como «sin subir» (03 §5). */
    fun clavesPorSubir(): Flow<Set<String>> = delServicio().map { filas -> filas.map { it.clave }.toSet() }

    /** Lo que espera en la cola del servicio vinculado, por orden de llegada (la marca de «visto»). */
    fun operacionesPorSubir(): Flow<List<Operacion>> = delServicio().map { filas -> filas.mapNotNull { Operacion.desdeJson(it.json) } }

    /** Lo marcado visto (true) o no visto (false) en el móvil que aún no ha subido, por `Titulo.clave`. */
    fun vistoPorSubir(): Flow<Map<String, Boolean>> =
        delServicio().map { filas -> vistoEnCola(filas.mapNotNull { Operacion.desdeJson(it.json) }) }

    /**
     * Deja [operacion] en la cola, fundida con lo que ya hubiera de ese título. Un `Quitar` de algo apuntado que no ha
     * subido nada no escribe en Trakt, salvo que [enTrakt]: Trakt ya tiene el título (de una subida anterior o de la
     * tele) y hay que quitarlo de allí.
     */
    suspend fun encolar(operacion: Operacion, enTrakt: Boolean = false): Unit = cerrojo.withLock {
        val activo = servicioActivo.first()
        val cuenta = olvidarOtrasCuentas(activo)
        val previas = dao.porClave(operacion.clave).filter { it.de(activo) }
            .mapNotNull { fila -> Operacion.desdeJson(fila.json)?.let { fila to it } }
        when (operacion) {
            is AnadirPendiente -> if (previas.none { it.second.esAnadir }) insertar(operacion, cuenta, activo)
            is Quitar -> {
                val anadidas = previas.filter { it.second.esAnadir }
                anadidas.forEach { dao.borrar(it.first.id) }
                // La que está subiendo ahora cuenta como subida: puede llegar a Trakt aunque se borre aquí.
                val nuncaSubida = anadidas.isNotEmpty() &&
                    anadidas.none { a ->
                        // También la que ya lo intentó: la respuesta pudo perderse con la petición ya en Trakt.
                        a.first.id == subiendo || a.first.ultimoError != null
                    }
                if ((enTrakt || !nuncaSubida) && previas.none { it.second is Quitar }) insertar(operacion, cuenta, activo)
            }
            is MarcarVisto -> if (previas.none { it.second is MarcarVisto }) insertar(operacion, cuenta, activo)
            is MarcarEpisodioVisto ->
                if (operacion.enCuenta !in porMarcar(previas.map { it.second })) insertar(operacion, cuenta, activo)
            is MarcarEpisodiosVistos -> {
                val yaEstan = porMarcar(previas.map { it.second })
                val faltan = operacion.episodios.filter { it !in yaEstan }
                if (faltan.isNotEmpty()) insertar(operacion.copy(episodios = faltan), cuenta, activo)
            }
            is QuitarEpisodiosVistos -> {
                // Lo marcado de ellos que aún no ha subido ya no sube; el quitar va igual, por si la cuenta ya los tenía.
                val quitados = operacion.episodios.toSet()
                previas.forEach { (fila, anterior) ->
                    if (anterior is MarcarEpisodioVisto && anterior.enCuenta in quitados) dao.borrar(fila.id)
                    if (anterior is MarcarEpisodiosVistos && anterior.episodios.any { it in quitados }) {
                        val quedan = anterior.episodios.filter { it !in quitados }
                        if (quedan.isEmpty()) dao.borrar(fila.id) else dao.actualizar(fila.copy(json = anterior.copy(episodios = quedan).aJson()))
                    }
                }
                // Repetido y sin nada marcado entre medias, sobra.
                val ultima = previas.lastOrNull { it.second is QuitarEpisodiosVistos || it.second is QuitarVisto || it.second.esMarcarVisto }?.second
                if (ultima != operacion) insertar(operacion, cuenta, activo)
            }
            is MarcarSerieVista -> if (previas.none { it.second is MarcarSerieVista }) insertar(operacion, cuenta, activo)
            is QuitarVisto -> {
                // Lo marcado visto que aún no ha subido ya no sube; el quitar va igual, por si Trakt ya lo tenía visto.
                previas.filter { it.second.esMarcarVisto }.forEach { dao.borrar(it.first.id) }
                if (previas.none { it.second is QuitarVisto }) insertar(operacion, cuenta, activo)
            }
            is QuitarDelHistorial -> if (previas.isEmpty()) insertar(operacion, cuenta, activo)
            is QuitarDeSeguirViendo -> {
                // Ocultarla otra vez anula un «Devolver» que aún no ha subido.
                if (operacion.ocultarSerie) previas.filter { it.second is DevolverSerie }.forEach { dao.borrar(it.first.id) }
                val (fila, anterior) = previas.lastOrNull { it.second is QuitarDeSeguirViendo } ?: return@withLock insertar(operacion, cuenta, activo)
                anterior as QuitarDeSeguirViendo
                // Si la nueva pide ocultar y la anterior no, el progreso aún no se ha ocultado.
                val fundida = anterior.copy(
                    playbackIds = (anterior.playbackIds + operacion.playbackIds).distinct(),
                    hasta = listOfNotNull(anterior.hasta, operacion.hasta).maxOrNull(),
                    ocultarSerie = anterior.ocultarSerie || operacion.ocultarSerie,
                    ocultada = anterior.ocultada && (anterior.ocultarSerie || !operacion.ocultarSerie),
                )
                dao.actualizar(fila.copy(json = fundida.aJson(), usuario = cuenta))
            }
            is DevolverSerie -> {
                // Lo que iba a ocultarla y aún no lo ha hecho ya no la oculta; lo demás (borrar sus entradas) sigue.
                previas.forEach { (fila, anterior) ->
                    if (anterior is QuitarDeSeguirViendo && anterior.ocultarSerie && !anterior.ocultada) {
                        if (anterior.playbackIds.isEmpty()) dao.borrar(fila.id)
                        else dao.actualizar(fila.copy(json = anterior.copy(ocultarSerie = false).aJson()))
                    }
                }
                // Siempre se sube: Trakt puede tenerla oculta de antes (o desde la tele).
                if (previas.none { it.second is DevolverSerie }) insertar(operacion, cuenta, activo)
            }
        }
    }

    /** «Reintentar» de Mi lista: las bloqueadas por el límite vuelven a la cola. */
    suspend fun reintentarBloqueadas() = cerrojo.withLock { dao.desbloquear() }

    /** Las aparcadas (fallaron [TOPE_INTENTOS] veces por algo que no es la red), con su motivo, por orden de llegada. */
    fun aparcadas(): Flow<List<Aparcada>> = combine(delServicio(), servicioActivo) { filas, servicio ->
        filas.filter { it.aparcada }.mapNotNull { fila ->
            Operacion.desdeJson(fila.json)?.let { Aparcada(fila.id, it, fila.ultimoError?.let(Escrito::leer) ?: Escrito { Frases.cuentas.noLaHaAdmitido(servicio.nombre) }) }
        }
    }

    /** «Reintentar» de una aparcada: vuelve a la cola con la cuenta de intentos a cero. */
    suspend fun reintentarAparcada(id: Long) = cerrojo.withLock {
        dao.porId(id)?.let { dao.actualizar(it.copy(intentos = 0)) }
        Unit
    }

    /** «Descartar» de una aparcada: no se sube. True si marcaba o desmarcaba un título entero, que se corrigió también en lo guardado de la cuenta. */
    suspend fun descartarAparcada(id: Long): Boolean = cerrojo.withLock {
        val operacion = dao.porId(id)?.let { Operacion.desdeJson(it.json) }
        dao.borrar(id)
        operacion is MarcarVisto || operacion is MarcarSerieVista || operacion is QuitarVisto || operacion is QuitarEpisodiosVistos
    }

    /**
     * Al vincular la cuenta [usuario] de [servicio]: lo encolado con otra cuenta de ese servicio no se escribirá en esta
     * (lo del otro servicio se queda, sin subir). Devuelve cuántas se han descartado, para decírselo al usuario.
     */
    suspend fun olvidarOtrasCuentas(usuario: String, servicio: Servicio = Servicio.TRAKT): Int = cerrojo.withLock {
        if (usuario.isBlank()) 0 else dao.borrarDeOtraCuenta(usuario, servicio.clave)
    }

    /**
     * Sube lo que hay, en orden. Dos a la vez no (una tarea cancelada por REPLACE que aún no ha terminado y la nueva):
     * [turno] lo impide, porque [cerrojo] ya no cubre la red y podrían subir la misma fila.
     */
    suspend fun vaciar(): ResultadoVaciado = turno.withLock { vaciarEnTurno() }

    private suspend fun vaciarEnTurno(): ResultadoVaciado {
        var subidas = 0
        var reintentar = false
        val activo = servicioActivo.first()
        val cuenta = cerrojo.withLock { olvidarOtrasCuentas(activo) }
        // Sin saber cuál es la cuenta vinculada, lo encolado con una cuenta se guarda para cuando se sepa.
        val filas = dao.todas().filter { it.de(activo) && (cuenta != null || it.usuario == null) }
        // Las de un título que no ha podido subir esperan a la siguiente pasada: el orden de un título se respeta.
        val aplazadas = filas.filter { it.bloqueadaPorLimite || it.aparcada }.map { it.clave }.toMutableSet()
        for (inicial in filas) {
            val fila = cerrojo.withLock {
                dao.porId(inicial.id)?.takeIf { !it.bloqueadaPorLimite && !it.aparcada && it.clave !in aplazadas }
                    ?.also { subiendo = it.id }
            } ?: continue
            val desenlace = try {
                subir(fila, activo)
            } finally {
                withContext(NonCancellable) { cerrojo.withLock { subiendo = null } }
            }
            when (desenlace) {
                Desenlace.SUBIDA -> subidas++
                Desenlace.DESCARTADA -> Unit
                Desenlace.APLAZADA, Desenlace.BLOQUEADA -> aplazadas += inicial.clave
                Desenlace.SIN_SESION -> break
                Desenlace.SIN_RED -> {
                    reintentar = true
                    break
                }
            }
        }
        val quedan = dao.todas().filter { it.de(activo) }
        return ResultadoVaciado(
            subidas = subidas,
            pendientes = quedan.count { !it.bloqueadaPorLimite && !it.aparcada },
            bloqueadasPorLimite = quedan.count { it.bloqueadaPorLimite },
            reintentar = reintentar,
        )
    }

    private val Operacion.esAnadir: Boolean get() = this is AnadirPendiente

    private val Operacion.esMarcarVisto: Boolean
        get() = this is MarcarVisto || this is MarcarSerieVista || this is MarcarEpisodioVisto || this is MarcarEpisodiosVistos

    private val MarcarEpisodioVisto.enCuenta get() = EpisodioEnCuenta(temporada, episodio)

    /** Los episodios sueltos que [previas] ya van a marcar. */
    private fun porMarcar(previas: List<Operacion>): Set<EpisodioEnCuenta> = previas.flatMapTo(HashSet()) {
        when (it) {
            is MarcarEpisodioVisto -> listOf(it.enCuenta)
            is MarcarEpisodiosVistos -> it.episodios
            else -> emptyList()
        }
    }

    private val OperacionPendienteEntidad.aparcada: Boolean get() = intentos >= TOPE_INTENTOS

    /** Si la fila sube con [servicio]: es suya, o se encoló sin saber la cuenta. */
    private fun OperacionPendienteEntidad.de(servicio: Servicio): Boolean = usuario == null || this.servicio == servicio.clave

    /** Borra lo encolado con otra cuenta de [servicio] y devuelve la vinculada; null si no se sabe (sin sesión o sin usuario). */
    private suspend fun olvidarOtrasCuentas(servicio: Servicio): String? {
        val cuenta = usuario()?.takeIf { it.isNotBlank() } ?: return null
        dao.borrarDeOtraCuenta(cuenta, servicio.clave)
        return cuenta
    }

    private suspend fun insertar(operacion: Operacion, cuenta: String?, servicio: Servicio) {
        dao.insertar(
            OperacionPendienteEntidad(
                id = 0,
                clave = operacion.clave,
                json = operacion.aJson(),
                creadaEn = reloj.ahora().toEpochMilli(),
                intentos = 0,
                ultimoError = null,
                bloqueadaPorLimite = false,
                usuario = cuenta,
                servicio = servicio.clave,
            ),
        )
    }

    /**
     * Sube una operación. La red va fuera del cerrojo; cada escritura en la base va dentro y solo si la fila sigue como
     * la dejó esta subida (si [encolar] la cambió o la borró entretanto, se para con [Cambiada]).
     */
    private suspend fun subir(fila: OperacionPendienteEntidad, servicio: Servicio): Desenlace {
        // Un JSON de una versión que ya no existe no se podrá subir nunca.
        val operacion = Operacion.desdeJson(fila.json)
            ?: return Desenlace.DESCARTADA.also { cerrojo.withLock { dao.borrar(fila.id) } }
        var json = fila.json
        val guardar: suspend (Operacion) -> Unit = { progreso ->
            cerrojo.withLock {
                val ahora = vigente(fila.id, json)
                json = progreso.aJson()
                dao.actualizar(ahora.copy(json = json))
            }
        }
        return try {
            if (servicio == Servicio.SIMKL) {
                checkNotNull(simkl) { Frases.cuentas.simklSinServicio }.subir(operacion, guardar)
            } else when (operacion) {
                is AnadirPendiente -> api.addToWatchlist(cuerpo(operacion)).comprobarEncontrado()
                is Quitar -> quitar(operacion)
                is MarcarVisto -> if (!(operacion.respaldo && yaEnHistorial(operacion))) {
                    api.addHistory(cuerpo(operacion, vistoEn = operacion.vistoEn.toString())).comprobarEncontrado()
                }
                is MarcarSerieVista -> api.addHistory(cuerpo(operacion, vistoEn = operacion.vistoEn.toString())).comprobarEncontrado()
                is MarcarEpisodioVisto -> if (!(operacion.respaldo && yaEnHistorial(operacion)) && !yaVisto(operacion)) {
                    api.addHistory(episodios(operacion.tmdbId, listOf(operacion.enCuenta), operacion.vistoEn)).comprobarEncontrado()
                }
                is MarcarEpisodiosVistos -> api.addHistory(episodios(operacion.tmdbId, operacion.episodios, operacion.vistoEn)).comprobarEncontrado()
                // Sin episodios quitaría la serie entera.
                is QuitarEpisodiosVistos ->
                    if (operacion.episodios.isNotEmpty()) api.removeFromHistory(episodios(operacion.tmdbId, operacion.episodios, null)).comprobar()
                is QuitarVisto -> api.removeFromHistory(cuerpo(operacion)).comprobar()
                is QuitarDelHistorial -> api.removeHistory(TraktHistoryRemoveDto(listOf(operacion.idHistorial))).comprobar()
                is QuitarDeSeguirViendo -> quitarDeSeguirViendo(operacion, guardar)
                is DevolverSerie -> devolver(operacion)
            }
            cerrojo.withLock {
                vigente(fila.id, json)
                dao.borrar(fila.id)
            }
            Desenlace.SUBIDA
        } catch (e: Cambiada) {
            // Lo que cambió [encolar] se sube en la vuelta siguiente; lo que borró, ya no hace falta.
            if (e.borrada) Desenlace.DESCARTADA else Desenlace.APLAZADA
        } catch (e: FalloSimkl) {
            falloSimkl(fila.id, json, operacion, e)
        } catch (e: NoEncontrado) {
            // Trakt aún no tiene ese id de TMDB: se reintenta y, tras [TOPE_INTENTOS], se aparca con el motivo a la vista.
            fallo(fila.id, json, Escrito { Frases.cuentas.noConoceElTitulo("Trakt", operacion.tmdbId) }, sumar = true)
        } catch (e: Rechazo) {
            rechazada(fila.id, json, e.codigo)
        } catch (e: HttpException) {
            rechazada(fila.id, json, e.code())
        } catch (e: IOException) {
            // Sin red o con Trakt caído no cuenta para aparcarla: se reintentará con la red.
            fallo(fila.id, json, e.message?.let(Escrito::fijo) ?: Escrito { Frases.ajustes.sinConexion }, sumar = false)
            Desenlace.SIN_RED
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            // Algo que no se esperaba (una respuesta que no se entiende): se aparta esta y las demás siguen.
            fallo(fila.id, json, Escrito { Frases.cuentas.sinSubir(e.message ?: e::class.simpleName.orEmpty()) }, sumar = true)
        }
    }

    /** La fila [id] si sigue con [json] (lo último que escribió esta subida); si no, [Cambiada]. Dentro del cerrojo. */
    private suspend fun vigente(id: Long, json: String): OperacionPendienteEntidad {
        val ahora = dao.porId(id) ?: throw Cambiada(borrada = true)
        if (ahora.json != json) throw Cambiada(borrada = false)
        return ahora
    }

    /** Apunta el fallo en la fila, si sigue como la dejó la subida; con [sumar], cuenta para el tope. */
    private suspend fun fallo(id: Long, json: String, error: Escrito, sumar: Boolean, bloquear: Boolean = false): Desenlace =
        cerrojo.withLock {
            val ahora = dao.porId(id)?.takeIf { it.json == json } ?: return@withLock Desenlace.APLAZADA
            dao.actualizar(
                ahora.copy(
                    intentos = ahora.intentos + if (sumar) 1 else 0,
                    ultimoError = error.guardar(),
                    bloqueadaPorLimite = ahora.bloqueadaPorLimite || bloquear,
                ),
            )
            if (bloquear) Desenlace.BLOQUEADA else Desenlace.APLAZADA
        }

    /**
     * Lo de SIMKL, como lo de Trakt: la cuota diaria agotada es su 420 (bloqueada hasta «Reintentar»); sin red, caído o
     * yendo deprisa, se reintenta con la red; sin sesión para la pasada; lo que no conoce o rechaza suma para aparcarla.
     */
    private suspend fun falloSimkl(id: Long, json: String, operacion: Operacion, e: FalloSimkl): Desenlace = when (e) {
        is FalloSimkl.CuotaAgotada -> fallo(id, json, Escrito { Frases.cuentas.simklCuotaAgotada }, sumar = false, bloquear = true)
        is FalloSimkl.SinRed, is FalloSimkl.Caido, is FalloSimkl.Ritmo -> {
            fallo(id, json, Escrito { e.message ?: Frases.cuentas.sinConexionCon("SIMKL") }, sumar = false)
            Desenlace.SIN_RED
        }
        is FalloSimkl.SinSesion, is FalloSimkl.SesionCaducada -> {
            fallo(id, json, Escrito { Frases.cuentas.haCerradoLaSesion("SIMKL") }, sumar = false)
            Desenlace.SIN_SESION
        }
        is FalloSimkl.NoEncontrado -> fallo(id, json, Escrito { Frases.cuentas.noConoceElTitulo("SIMKL", operacion.tmdbId) }, sumar = true)
        is FalloSimkl.Rechazo -> fallo(id, json, Escrito { Frases.errores.respondio("SIMKL", e.codigo) }, sumar = true)
    }

    private suspend fun rechazada(id: Long, json: String, codigo: Int): Desenlace = when (codigo) {
        420 -> fallo(id, json, Escrito { Frases.cuentas.limiteDeTrakt }, sumar = false, bloquear = true)
        401 -> {
            fallo(id, json, Escrito { Frases.cuentas.sesionDeTrakt }, sumar = false)
            Desenlace.SIN_SESION
        }
        else -> fallo(id, json, Escrito { Frases.errores.respondio("Trakt", codigo) }, sumar = true)
    }

    /** Devuelve una serie oculta: la quita de las ocultas del progreso y de las abandonadas (las dos que mira la tele). */
    private suspend fun devolver(operacion: DevolverSerie) {
        val cuerpo = cuerpo(operacion)
        for (seccion in SECCIONES_OCULTAS) api.mostrar(seccion, cuerpo).comprobar()
    }

    private suspend fun quitar(operacion: Quitar) {
        api.removeFromWatchlist(cuerpo(operacion)).comprobar()
    }

    /**
     * Cada entrada de `sync/playback` (una que ya no existe, 404, cuenta como borrada) y, si toca, el progreso oculto.
     * Con `hasta`, antes se buscan en Trakt las pausas de ese título de hasta entonces y se borran también.
     */
    private suspend fun quitarDeSeguirViendo(inicial: QuitarDeSeguirViendo, guardar: suspend (Operacion) -> Unit) {
        var operacion = inicial
        if (inicial.hasta != null) {
            val respuesta = api.getPlayback()
            respuesta.comprobar()
            val enTrakt = respuesta.body().orEmpty().filter { item ->
                val tmdb = if (inicial.tipo == Tipo.PELICULA) item.movie?.ids?.tmdb else item.show?.ids?.tmdb
                val pausadoEn = try {
                    item.pausedAt?.let(java.time.Instant::parse)
                } catch (_: java.time.format.DateTimeParseException) {
                    null
                }
                tmdb == inicial.tmdbId && (item.type == null || (item.type == "movie") == (inicial.tipo == Tipo.PELICULA)) &&
                    inicial.copy(playbackIds = emptyList()).cubre(item.id, pausadoEn)
            }.mapNotNull { it.id }
            if (enTrakt.any { it !in operacion.playbackIds }) {
                operacion = operacion.copy(playbackIds = (operacion.playbackIds + enTrakt).distinct())
                guardar(operacion)
            }
        }
        for (id in operacion.playbackIds) {
            val respuesta = api.removePlayback(id)
            if (respuesta.code() != 404) respuesta.comprobar()
            operacion = operacion.copy(playbackIds = operacion.playbackIds - id)
            guardar(operacion)
        }
        if (operacion.ocultarSerie && !operacion.ocultada) {
            api.hideProgress(cuerpo(operacion)).comprobarEncontrado()
            guardar(operacion.copy(ocultada = true))
        }
    }

    /**
     * Si el historial de Trakt ya tiene lo que [operacion] marca, visto desde poco antes de [vistoEn]: un «stop» que
     * llegó a Trakt aunque su respuesta se perdiera. Así el respaldo no lo apunta dos veces.
     */
    private suspend fun yaEnHistorial(operacion: Operacion): Boolean {
        val vistoEn = when (operacion) {
            is MarcarVisto -> operacion.vistoEn
            is MarcarEpisodioVisto -> operacion.vistoEn
            else -> return false
        }
        val respuesta = api.getHistorial(pagina = 1, desde = vistoEn.minus(MARGEN_RESPALDO).toString())
        respuesta.comprobar()
        return respuesta.body().orEmpty().any { item ->
            when (operacion) {
                is MarcarVisto -> item.movie?.ids?.tmdb == operacion.tmdbId
                is MarcarEpisodioVisto -> item.show?.ids?.tmdb == operacion.tmdbId &&
                    item.episode?.season == operacion.temporada && item.episode.number == operacion.episodio
                else -> false
            }
        }
    }

    /**
     * Un episodio marcado sin saber lo visto en la cuenta: si ella ya lo tiene, no se apunta otra vez. Lo de antes de poner la serie
     * a cero no cuenta. Si Trakt no la conoce por su IMDb no se sabe, y se apunta por su número de TMDB.
     */
    private suspend fun yaVisto(operacion: MarcarEpisodioVisto): Boolean {
        val respuesta = api.getShowProgressImdb(operacion.siFaltaEn ?: return false)
        if (RespuestaApartar.diceQueNo(respuesta.code())) return false
        respuesta.comprobar()
        val progreso = respuesta.body()
        val cero = progreso?.resetAt?.let { runCatching { java.time.Instant.parse(it) }.getOrNull() }
        return progreso?.seasons.orEmpty().firstOrNull { it.number == operacion.temporada }?.episodes.orEmpty()
            .any { it.number == operacion.episodio && it.visto(cero) }
    }

    private fun episodios(tmdbId: Int, episodios: List<EpisodioEnCuenta>, vistoEn: java.time.Instant?): TraktSyncItemsDto {
        val temporadas = episodios.groupBy { it.temporada }
            .map { (temporada, suyos) -> TraktSyncSeasonDto(temporada, suyos.map { TraktSyncEpisodeDto(it.episodio, vistoEn?.toString()) }) }
        return TraktSyncItemsDto(shows = listOf(TraktSyncItemDto(TraktIdsDto(tmdb = tmdbId), seasons = temporadas)))
    }

    private fun cuerpo(operacion: Operacion, vistoEn: String? = null): TraktSyncItemsDto {
        val item = listOf(TraktSyncItemDto(TraktIdsDto(tmdb = operacion.tmdbId), watchedAt = vistoEn))
        return if (operacion.tipo == Tipo.PELICULA) TraktSyncItemsDto(movies = item) else TraktSyncItemsDto(shows = item)
    }

    /** Un 2xx sigue; Trakt caído (5xx) o el ritmo superado (429) es como no tener red; lo demás, [Rechazo]. */
    private fun Response<*>.comprobar() {
        if (isSuccessful) return
        val codigo = code()
        if (codigo >= 500 || codigo == 429) throw IOException(Frases.errores.respondio("Trakt", codigo))
        throw Rechazo(codigo)
    }

    /** Al añadir, Trakt responde 201 aunque no conozca el id: lo dice en `not_found`. */
    private fun Response<TraktSyncResponseDto>.comprobarEncontrado() {
        comprobar()
        val noEncontrados = body()?.notFound ?: return
        if (!noEncontrados.movies.isNullOrEmpty() || !noEncontrados.shows.isNullOrEmpty()) throw NoEncontrado()
    }

    private class Rechazo(val codigo: Int) : Exception()

    private class NoEncontrado : Exception()

    /** [encolar] cambió ([borrada] = false) o borró la fila mientras subía. */
    private class Cambiada(val borrada: Boolean) : Exception()

    private enum class Desenlace { SUBIDA, DESCARTADA, APLAZADA, BLOQUEADA, SIN_SESION, SIN_RED }

    private companion object {

        /** Fallos (que no son de red) antes de aparcar una operación. */
        const val TOPE_INTENTOS = 5

        /** Cuánto antes del respaldo se busca el «stop» en el historial (el «stop» se manda justo antes). */
        val MARGEN_RESPALDO: java.time.Duration = java.time.Duration.ofHours(3)
    }
}
