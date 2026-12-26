package app.balootv.movil.trakt

import app.balootv.movil.dominio.ListaPersonal
import app.balootv.movil.dominio.Titulo
import app.balootv.movil.trakt.dto.TraktListItemDto
import app.balootv.movil.trakt.dto.TraktUserListDto

/**
 * El reparto de las listas propias de Trakt en filas de Mi lista, sin red: una fila por lista, con su nombre y sus
 * películas y series en el orden de Trakt, sin repetir un título dentro de la misma fila. Una lista sin nada que
 * enseñar (vacía, o solo con episodios, temporadas o personas) no sale. Lo que ya está en la lista de seguimiento
 * sale también en su lista: es el usuario quien lo agrupó así.
 */
object ListasPersonales {

    /** Como mucho, cuántas listas se leen (una petición cada una). */
    const val MAXIMO = 20

    fun componer(listas: List<Pair<TraktUserListDto, List<TraktListItemDto>>>): List<ListaPersonal> =
        listas.mapNotNull { (lista, elementos) ->
            val id = lista.ids?.trakt?.toLong() ?: return@mapNotNull null
            val nombre = lista.name?.trim()?.takeIf { it.isNotEmpty() } ?: return@mapNotNull null
            val titulos = elementos.mapNotNull { tituloMinimo(it.movie, it.show) }.distinctBy { it.clave }
            ListaPersonal(id, nombre, titulos).takeIf { titulos.isNotEmpty() }
        }

    /** Las listas que vale la pena pedir: con id y, si Trakt lo dice, con algo dentro. */
    fun aPedir(listas: List<TraktUserListDto>): List<TraktUserListDto> =
        listas.filter { it.ids?.trakt != null && (it.itemCount ?: 1) > 0 }.take(MAXIMO)

    /** Cambia cada título mínimo por su ficha ([fichas], por clave). */
    fun conFichas(listas: List<ListaPersonal>, fichas: Map<String, Titulo>): List<ListaPersonal> =
        listas.map { l -> l.copy(titulos = l.titulos.map { fichas[it.clave] ?: it }) }
}
