package app.balootv.movil.descargas

import app.balootv.cerebro.descargas.Descargador
import app.balootv.cerebro.reproduccion.IdiomasDelVideo
import app.balootv.movil.datos.DescargaDao
import app.balootv.movil.datos.entidades.DescargaEntidad
import app.balootv.movil.dominio.Reloj
import app.balootv.movil.reproductor.PeticionReproduccion
import app.balootv.movil.reproductor.idiomasEnUso
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import java.io.File
import javax.inject.Inject
import javax.inject.Named
import javax.inject.Singleton

/** Arranca la tarea que baja la cola; una interfaz para que las pruebas JVM lo cuenten sin WorkManager. */
interface ProgramadorDescargas {
    /** Con [reemplazar], la tarea que hubiera se cambia por una nueva (al cambiar «solo wifi»). */
    suspend fun programar(reemplazar: Boolean = false)
}

/**
 * Las descargas: pedir, pausar, seguir, cambiar de fuente y borrar. Lo que se baja lo hace `TrabajoDescargas`, de una
 * en una y en orden de petición; aquí solo se anota y se le avisa. Cada descarga tiene su carpeta dentro de
 * [carpeta] (la propia de la app: no pide permisos y se borra al desinstalar).
 */
@Singleton
class RepositorioDescargas @Inject constructor(
    private val dao: DescargaDao,
    @Named("descargas") private val carpeta: File,
    private val programador: ProgramadorDescargas,
    private val reloj: Reloj,
) {
    val descargas: Flow<List<Descarga>> = dao.observar().map { l -> l.map { it.aDominio() } }

    /**
     * Pone [p] en la cola. Si ya estaba: una fallida o en pausa vuelve a la cola; las demás se quedan como estaban.
     * [titulo] es el de la película o la serie; [cartel], su cartel (se guarda una copia para verlo sin red). Se baja en los
     * [idiomas] de ese momento, aunque después cambien en Ajustes. Solo una fallida, al pedirla otra vez, pasa a los de ahora.
     */
    suspend fun pedir(p: PeticionReproduccion, titulo: String, cartel: String?, idiomas: IdiomasDelVideo = idiomasEnUso()) {
        val limpia = p.copy(posicionMs = null, ficheroLocal = null, subtituloLocal = null, siguiente = null).con(idiomas)
        val nueva = DescargaEntidad(
            id = p.clave,
            tmdbId = p.tmdbId,
            serie = p.serie,
            titulo = titulo,
            temporada = p.episodio?.temporada,
            episodio = p.episodio?.episodio,
            nombreEpisodio = p.episodio?.titulo,
            cartel = cartel,
            peticion = limpia.aJson(),
            estado = EstadoDescarga.EN_COLA.name,
            causa = null,
            urlAddon = p.urlAddon,
            fuente = null,
            bytesTotales = null,
            bytesBajados = 0,
            fichero = null,
            subtitulos = null,
            cartelLocal = null,
            creadaEn = reloj.ahora().toEpochMilli(),
        )
        if (dao.insertar(nueva) == -1L) {
            val ya = dao.porId(nueva.id) ?: return
            if (ya.estado == EstadoDescarga.FALLIDA.name && PeticionReproduccion.desdeJson(ya.peticion).idiomasPedidos != idiomas) {
                // Falló buscándola en otro idioma: el enlace y lo bajado eran de aquel.
                borrarLoBajado(ya)
                dao.actualizar(nueva.copy(creadaEn = ya.creadaEn))
                programador.programar()
                return
            }
            if (ya.estado == EstadoDescarga.FALLIDA.name || ya.estado == EstadoDescarga.PAUSADA.name) reanudar(ya.id)
            return
        }
        programador.programar()
    }

    suspend fun pausar(id: String) {
        val d = dao.porId(id) ?: return
        if (d.estado == EstadoDescarga.EN_COLA.name || d.estado == EstadoDescarga.BAJANDO.name) {
            dao.estado(id, EstadoDescarga.PAUSADA.name, null)
        }
    }

    suspend fun reanudar(id: String) {
        val d = dao.porId(id) ?: return
        if (d.estado == EstadoDescarga.PAUSADA.name || d.estado == EstadoDescarga.FALLIDA.name) {
            dao.estado(id, EstadoDescarga.EN_COLA.name, null)
            programador.programar()
        }
    }

    /** Otra fuente (de «Cambiar enlace»): lo bajado de la anterior se tira y vuelve a la cola. */
    suspend fun cambiarFuente(id: String, urlAddon: String, linea: String, bytes: Long?) {
        val d = dao.porId(id) ?: return
        borrarLoBajado(d)
        dao.actualizar(
            d.copy(
                urlAddon = urlAddon, fuente = linea, bytesTotales = bytes, bytesBajados = 0, fichero = null,
                estado = EstadoDescarga.EN_COLA.name, causa = null,
            ),
        )
        programador.programar()
    }

    private fun borrarLoBajado(d: DescargaEntidad) {
        d.fichero?.let { File(it).delete(); Descargador.parte(File(it)).delete() }
    }

    /** Borra la descarga y sus ficheros (vídeo, trozo a medias, subtítulos y cartel). */
    suspend fun borrar(id: String) {
        dao.borrar(id)
        carpetaDe(id).deleteRecursively()
    }

    /** La carpeta de una descarga: su clave sin los «:». */
    fun carpetaDe(id: String): File = File(carpeta, id.replace(Regex("[^A-Za-z0-9]"), "_"))

    /** Lo que ocupan todas las descargas, a medias incluidas. */
    fun ocupado(): Long = carpeta.walkTopDown().filter { it.isFile }.sumOf { it.length() }

    fun libre(): Long = carpeta.apply { mkdirs() }.usableSpace

    /** Al abrir la app o cambiar «solo wifi»: si queda algo por bajar, que se baje. */
    suspend fun seguirSiHace(reemplazar: Boolean = false) {
        if (dao.siguiente() != null) programador.programar(reemplazar)
    }
}
