package app.balootv.movil.descargas

import app.balootv.cerebro.addons.FallosFuentes
import android.content.Context
import android.content.pm.ServiceInfo
import android.util.Log
import androidx.hilt.work.HiltWorker
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.ForegroundInfo
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import app.balootv.cerebro.textos.Escrito
import app.balootv.cerebro.textos.Frases
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject
import dagger.hilt.android.qualifiers.ApplicationContext
import app.balootv.cerebro.descargas.Descargador
import app.balootv.cerebro.descargas.EleccionDescarga
import app.balootv.cerebro.descargas.FinDescarga
import app.balootv.cerebro.fuentes.Eleccion
import app.balootv.cerebro.fuentes.ResolverConSalto
import app.balootv.cerebro.reproduccion.ClienteSubtitulos
import app.balootv.cerebro.reproduccion.SubtitulosDeFuera
import app.balootv.cerebro.servicio.Resolucion
import app.balootv.movil.reproductor.ClaveServicio
import app.balootv.cerebro.MotorFuentes
import app.balootv.movil.datos.DescargaDao
import app.balootv.movil.datos.entidades.DescargaEntidad
import app.balootv.movil.preferencias.AlmacenPreferencias
import app.balootv.movil.preferencias.CalidadDescarga
import app.balootv.movil.reproductor.CapacidadesAparato
import app.balootv.movil.reproductor.PeticionReproduccion
import app.balootv.movil.tmdb.DatosFuentes
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import javax.inject.Inject
import javax.inject.Named

/**
 * La tarea que baja la cola de descargas (la excepción a «nada en segundo plano»): de una en una, en
 * primer plano con su notificación (tipo `dataSync`, para que ColorOS y MIUI no la maten), y muere al vaciar la cola.
 * Para cada una: busca la fuente como Reproducir (sin 4K si la calidad es 1080p), la resuelve en el servicio, guarda el
 * cartel y los subtítulos del idioma en que se pidió y baja el vídeo por trozos. Sin red, se queda en cola y WorkManager la sigue
 * cuando vuelva (o cuando haya wifi, si es «solo wifi»).
 */
@HiltWorker
class TrabajoDescargas @AssistedInject constructor(
    @Assisted contexto: Context,
    @Assisted parametros: WorkerParameters,
    private val dao: DescargaDao,
    private val repo: RepositorioDescargas,
    private val motor: MotorFuentes,
    private val datosFuentes: DatosFuentes,
    private val subtitulos: ClienteSubtitulos,
    private val almacen: AlmacenPreferencias,
    @Named("video") private val http: OkHttpClient,
    private val avisos: NotificacionDescargas,
    private val clave: ClaveServicio,
) : CoroutineWorker(contexto, parametros) {

    private val descargador = Descargador(http, agente = "BalooTV")

    override suspend fun getForegroundInfo(): ForegroundInfo = primerPlano(null)

    override suspend fun doWork(): Result {
        runCatching { setForeground(primerPlano(null)) }
        while (true) {
            val e = dao.siguiente() ?: break
            when (bajarUna(e)) {
                FinDescarga.SinConexion -> return Result.retry()
                else -> Unit
            }
        }
        return Result.success()
    }

    private fun primerPlano(d: Descarga?): ForegroundInfo =
        ForegroundInfo(NotificacionDescargas.ID, avisos.progreso(d), ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC)

    private suspend fun bajarUna(e: DescargaEntidad): FinDescarga? {
        dao.estado(e.id, EstadoDescarga.BAJANDO.name, null)
        try {
            val p = PeticionReproduccion.desdeJson(e.peticion)
            // Los del momento en que se pidió, no los que haya puestos ahora.
            val idiomas = p.idiomasPedidos
            val carpeta = repo.carpetaDe(e.id).apply { mkdirs() }
            var actual = dao.porId(e.id) ?: return null
            avisar(actual)

            // 0. Ya estaba bajada (el sistema paró la tarea justo antes de apuntarla como completa).
            val previo = actual.fichero?.let(::File)
            if (previo != null && previo.length() > 0 && !Descargador.parte(previo).exists() &&
                (actual.bytesTotales == null || previo.length() >= actual.bytesTotales!!)
            ) {
                dao.actualizar(actual.copy(estado = EstadoDescarga.COMPLETA.name, causa = null, bytesBajados = previo.length(), bytesTotales = previo.length()))
                return FinDescarga.Completa
            }

            // 1. La fuente: la que ya tenía (o la elegida con «Cambiar enlace»), o la que elegiría Reproducir.
            // 2. El enlace del servicio. Si la eligió la app y falla, salta como el reproductor: otra del mismo
            //    servicio y luego del siguiente. La elegida a mano no salta: se dice qué pasa.
            val lista: Resolucion.Lista
            val urlAddon: String
            if (actual.urlAddon == null) {
                val calidad = almacen.preferencias.first().calidadDescarga
                val hd = calidad == CalidadDescarga.HD
                val pref = (if (hd) CapacidadesAparato.prudentes().copy(mbpsMaximo = EleccionDescarga.MBPS_1080) else CapacidadesAparato.preferencias())
                    .con(idiomas)
                val busqueda = datosFuentes.busqueda(p, pref.contenido)
                val h = motor.buscar(busqueda, pref, p.bingeGroup)
                val el = when (val x = h.eleccion) {
                    // En 1080p, nunca por encima; y solo lo que cabe (antes se elegía un remux de 28 GB y no cabía).
                    is Eleccion.Elegido -> when (
                        val d = EleccionDescarga.elegir(
                            x, clave.actuales().orden, busqueda.peticion, pref, repo.libre(), limiteAlto = pref.altoMaximo.takeIf { hd },
                        )
                    ) {
                        is EleccionDescarga.Resultado.Elegido -> d.eleccion
                        else -> return fallar(e.id, Escrito { EleccionDescarga.texto(d, pref.altoMaximo) })
                    }
                    is Eleccion.SinEleccion -> {
                        val servicio = clave.actual().servicio.nombre
                        val causa = if (x.lista.isEmpty() && h.fallos.isNotEmpty()) Escrito { FallosFuentes.corto(h.fallos) }
                        else Escrito { TextosDescargas.sinFuente(x.motivo, servicio, idiomas.contenido) }
                        return fallar(e.id, causa)
                    }
                }
                val r = ResolverConSalto.resolver(el.mejor, el.lista, busqueda.peticion, pref, clave.actuales().orden) { c ->
                    val r = motor.resolverUrl(c.enlace?.url ?: return@resolver Resolucion.Fallo(Escrito { Frases.errores.sinEnlace }), c.servicio)
                    EleccionDescarga.alAbrir(r, repo.libre())
                }
                val c = r.elegido.candidato
                urlAddon = c.enlace?.url ?: return fallar(e.id, Escrito { Frases.errores.sinEnlace })
                actual = apuntar(e.id, null) { it.copy(urlAddon = urlAddon, fuente = r.elegido.linea, bytesTotales = c.enlace?.videoSize) }
                    ?: return parada(e.id)
                lista = when (val res = r.resolucion) {
                    is Resolucion.Lista -> res
                    Resolucion.NoEnCache -> {
                        val servicio = c.servicio?.nombre ?: clave.actual().servicio.nombre
                        return fallar(e.id, Escrito { Frases.descargas.aunNoEstaEn(servicio) })
                    }
                    is Resolucion.Fallo -> return fallar(e.id, res.escrito)
                }
            } else {
                urlAddon = actual.urlAddon!!
                lista = when (val r = motor.resolverUrl(urlAddon)) {
                    is Resolucion.Lista -> r
                    Resolucion.NoEnCache -> return fallar(e.id, Escrito { Frases.descargas.aunNoEstaEnTuServicio })
                    is Resolucion.Fallo -> return fallar(e.id, r.escrito)
                }
            }
            val ext = Regex("\\.(mkv|mp4|avi|m4v|webm|ts)(\\?|$)", RegexOption.IGNORE_CASE)
                .find(lista.url)?.groupValues?.get(1)?.lowercase() ?: "mkv"
            val fichero = File(carpeta, "video.$ext")
            actual = apuntar(e.id, urlAddon) { it.copy(fichero = fichero.path, bytesTotales = lista.bytes ?: it.bytesTotales) }
                ?: return parada(e.id)

            // 3. Lo que hace falta para verla sin red: cartel y subtítulos (si no salen, se sigue igual).
            var cartelLocal = actual.cartelLocal
            var subtitulosLocal = actual.subtitulos
            if (cartelLocal == null && actual.cartel != null) {
                cartelLocal = guardar(actual.cartel!!, File(carpeta, "cartel.jpg"))?.path
            }
            if (subtitulosLocal == null) {
                // La misma elección que al ver por la red (regla común): se leen unos pocos y se guarda el mejor del idioma
                // en que se ve, nunca uno automático. Los demás leídos se borran.
                val leidos = File(carpeta, "subtitulos-leidos")
                val ext2 = SubtitulosDeFuera.preparar(
                    subtitulos, idiomas, p.imdb, p.episodio?.temporada, p.episodio?.episodio,
                    // El servicio sirve el vídeo con su nombre de fichero al final de la dirección.
                    runCatching { java.net.URLDecoder.decode(lista.url.substringBefore('?').substringAfterLast('/'), "UTF-8") }.getOrNull(),
                    lista.bytes, leidos, sinPrisa = true,
                )
                SubtitulosDeFuera.mejor(ext2, idiomas)?.fichero?.let { f ->
                    val destino = File(carpeta, SubtitulosDeFuera.ficheroLocal(idiomas))
                    subtitulosLocal = runCatching { File(f).copyTo(destino, overwrite = true).path }.getOrNull()
                }
                leidos.deleteRecursively()
            }
            actual = apuntar(e.id, urlAddon) { it.copy(cartelLocal = cartelLocal, subtitulos = subtitulosLocal) }
                ?: return parada(e.id)

            // 4. El vídeo, vigilando si lo pausan o lo borran.
            return bajarVideo(actual, lista, fichero)
        } catch (c: CancellationException) {
            // WorkManager la para (se fue el wifi, el sistema la echó): vuelve a la cola y sigue luego desde el trozo.
            withContext(NonCancellable) {
                dao.porId(e.id)?.takeIf { it.estado == EstadoDescarga.BAJANDO.name }?.let {
                    dao.estado(e.id, EstadoDescarga.EN_COLA.name, Escrito { Frases.descargas.esperandoConexion }.guardar())
                }
            }
            throw c
        } catch (x: Exception) {
            Log.w(TAG, "Descarga fallida", x)
            return fallar(e.id, Escrito { Frases.descargas.sinDescargar })
        }
    }

    private suspend fun bajarVideo(e: DescargaEntidad, lista: Resolucion.Lista, fichero: File): FinDescarga = coroutineScope {
        val vigente = MutableStateFlow(true)
        val bajados = MutableStateFlow(e.bytesBajados to e.bytesTotales)
        val vigilante = launch {
            // La pausa y el borrado llegan por la base: se mira cada segundo y se apunta el progreso.
            while (isActive) {
                delay(1_000)
                val ahora = dao.porId(e.id)
                vigente.value = ahora?.estado == EstadoDescarga.BAJANDO.name
                val (b, t) = bajados.value
                if (ahora != null) {
                    dao.progreso(e.id, b, t)
                    avisar(ahora.copy(bytesBajados = b, bytesTotales = t ?: ahora.bytesTotales))
                }
            }
        }
        val fin = descargador.bajar(
            url = lista.url,
            destino = fichero,
            total = lista.bytes ?: e.bytesTotales,
            renovar = { (motor.resolverUrl(e.urlAddon!!) as? Resolucion.Lista)?.url },
            progreso = { b, t -> bajados.value = b to t },
            seguir = { vigente.value },
        )
        vigilante.cancel()
        val (b, t) = bajados.value
        when (fin) {
            FinDescarga.Completa -> {
                val tam = fichero.length()
                dao.porId(e.id)?.let { dao.actualizar(it.copy(estado = EstadoDescarga.COMPLETA.name, causa = null, bytesBajados = tam, bytesTotales = tam)) }
                avisos.terminada(e.titulo, TextosDescargas.episodio(e.aDominio()))
            }
            FinDescarga.Parada -> {
                // Borrada mientras bajaba: lo que quedó del trozo se va también. Pausada: se apunta lo bajado. Con
                // otra fuente elegida, lo bajado ya no cuenta (vuelve a la cola desde cero).
                val ahora = dao.porId(e.id)
                if (ahora == null) repo.carpetaDe(e.id).deleteRecursively()
                else if (ahora.urlAddon != e.urlAddon) Descargador.parte(fichero).delete()
                else if (ahora.estado == EstadoDescarga.PAUSADA.name) dao.progreso(e.id, b, t)
            }
            is FinDescarga.SinEspacio -> fallar(e.id, Escrito { Frases.descargas.faltan(TextosDescargas.tamano(fin.faltan)) })
            FinDescarga.SinConexion -> {
                dao.progreso(e.id, b, t)
                dao.estado(e.id, EstadoDescarga.EN_COLA.name, Escrito { Frases.descargas.esperandoConexion }.guardar())
            }
            is FinDescarga.Fallo -> fallar(e.id, fin.escrito)
        }
        fin
    }

    /**
     * Apunta [cambio] sobre la fila tal como está ahora, solo si sigue bajando (y con la misma fuente, si se da
     * [fuente]): mientras se buscaba o se resolvía, el usuario pudo pausarla, borrarla o elegir otra fuente, y eso
     * manda. null si ya no toca seguir con ella.
     */
    private suspend fun apuntar(id: String, fuente: String?, cambio: (DescargaEntidad) -> DescargaEntidad): DescargaEntidad? {
        val ahora = dao.porId(id)
        if (ahora == null || Preparacion.de(ahora, fuente) != Preparacion.SEGUIR) return null
        return cambio(ahora).also { dao.actualizar(it) }
    }

    /** La dejó de lado el usuario a medio preparar: si la borró, se va también su carpeta. */
    private suspend fun parada(id: String): FinDescarga {
        if (Preparacion.de(dao.porId(id), null) == Preparacion.BORRAR_CARPETA) repo.carpetaDe(id).deleteRecursively()
        return FinDescarga.Parada
    }

    private suspend fun fallar(id: String, causa: Escrito): FinDescarga {
        // Si entretanto la pausaron o le eligieron otra fuente, eso manda sobre el fallo.
        if (Preparacion.de(dao.porId(id), null) == Preparacion.SEGUIR) dao.estado(id, EstadoDescarga.FALLIDA.name, causa.guardar())
        return FinDescarga.Fallo(causa)
    }

    private suspend fun avisar(e: DescargaEntidad) {
        runCatching { setForeground(primerPlano(e.aDominio())) }
    }

    /** Baja algo pequeño (cartel, subtítulos) a [destino]; null si no sale. */
    private suspend fun guardar(url: String, destino: File): File? = withContext(kotlinx.coroutines.Dispatchers.IO) {
        runCatching {
            http.newCall(Request.Builder().url(url).header("User-Agent", "BalooTV").build()).execute().use { r ->
                if (!r.isSuccessful) return@use null
                destino.outputStream().use { s -> r.body!!.byteStream().copyTo(s) }
                destino
            }
        }.getOrNull()
    }

    companion object {
        const val NOMBRE = "descargas"
        private const val TAG = "Descargas"
    }
}

/** Arranca [TrabajoDescargas] con red (o solo con wifi, según Ajustes). */
class ProgramadorWorkManagerDescargas @Inject constructor(
    @ApplicationContext private val contexto: Context,
    private val almacen: AlmacenPreferencias,
) : ProgramadorDescargas {

    override suspend fun programar(reemplazar: Boolean) {
        val wifi = almacen.preferencias.first().soloWifi
        val red = if (wifi) NetworkType.UNMETERED else NetworkType.CONNECTED
        val peticion = OneTimeWorkRequestBuilder<TrabajoDescargas>()
            .setConstraints(Constraints.Builder().setRequiredNetworkType(red).build())
            .addTag(TrabajoDescargas.NOMBRE)
            .build()
        WorkManager.getInstance(contexto).enqueueUniqueWork(TrabajoDescargas.NOMBRE, politica(reemplazar), peticion)
    }

    companion object {
        /**
         * Con [reemplazar], la tarea que hubiera se cambia por la nueva. Si no, la nueva va detrás de la que corre (y
         * la sustituye si ya acabó): con `KEEP`, reanudar justo cuando la tarea acababa de ver la cola vacía se perdía
         * y la descarga se quedaba en cola hasta abrir la app. La de detrás, si no queda nada, acaba al momento.
         */
        fun politica(reemplazar: Boolean): ExistingWorkPolicy =
            if (reemplazar) ExistingWorkPolicy.REPLACE else ExistingWorkPolicy.APPEND_OR_REPLACE
    }
}
