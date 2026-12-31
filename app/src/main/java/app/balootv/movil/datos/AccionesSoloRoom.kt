package app.balootv.movil.datos

import app.balootv.cerebro.textos.Frases
import app.balootv.movil.datos.entidades.ApuntadoEntidad
import app.balootv.movil.dominio.AccionesLista
import app.balootv.movil.dominio.Apuntado
import app.balootv.movil.dominio.EstadoApuntado
import app.balootv.movil.dominio.Reloj
import app.balootv.movil.dominio.Titulo
import javax.inject.Inject

/**
 * Las acciones de Mi lista en el móvil: la parte de Room de `AccionesConCola`, que además las sube a Trakt. Visto y
 * Quitar cambian lo apuntado más reciente del título; lo que no se apuntó desde aquí, no lo tocan.
 */
class AccionesSoloRoom @Inject constructor(
    private val dao: ApuntadoDao,
    private val reloj: Reloj,
) : AccionesLista {

    override suspend fun apuntar(titulo: Titulo): Boolean {
        guardar(titulo)
        return true
    }

    /**
     * Guarda el título y lo devuelve con su id. Si ya está apuntado y pendiente, se pone al día la fecha de ese en vez
     * de apuntarlo dos veces. Lo visto o quitado se apunta de nuevo.
     */
    suspend fun guardar(titulo: Titulo): Apuntado {
        val tmdbId = requireNotNull(titulo.ids.tmdb) { Frases.acciones.soloDeTmdb }
        val pendiente = dao.porTmdb(titulo.tipo, tmdbId)?.takeIf { it.estado == EstadoApuntado.PENDIENTE }
        if (pendiente != null) {
            val actualizada = pendiente.copy(fecha = reloj.ahora().toEpochMilli())
            dao.actualizar(actualizada)
            return actualizada.aDominio()
        }
        val entidad = ApuntadoEntidad(
            id = 0,
            tipo = titulo.tipo,
            tmdbId = tmdbId,
            titulo = titulo.titulo,
            fecha = reloj.ahora().toEpochMilli(),
            estado = EstadoApuntado.PENDIENTE,
        )
        return entidad.copy(id = dao.insertar(entidad)).aDominio()
    }

    override suspend fun marcarVisto(titulo: Titulo) = cambiar(titulo, EstadoApuntado.VISTA)

    override suspend fun quitar(titulo: Titulo) = cambiar(titulo, EstadoApuntado.QUITADA)

    private suspend fun cambiar(titulo: Titulo, estado: EstadoApuntado) {
        val tmdbId = titulo.ids.tmdb ?: return
        val ultima = dao.porTmdb(titulo.tipo, tmdbId)?.takeIf { it.estado == EstadoApuntado.PENDIENTE } ?: return
        dao.cambiarEstado(ultima.id, estado)
    }
}
