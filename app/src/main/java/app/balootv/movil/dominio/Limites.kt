package app.balootv.movil.dominio

import kotlinx.serialization.Serializable

/**
 * Límites de la cuenta de Trakt (`limits` de `users/settings`). La cuenta gratis de 2026 admite 250 ítems en la lista
 * de seguimiento, 5 listas personales de 250 ítems y 100 notas; [notas] es `null` si Trakt no lo dice.
 */
@Serializable
data class Limites(val listas: Int, val itemsPorLista: Int, val watchlist: Int, val notas: Int?) {

    /** «250 en Mi lista, 5 listas, 100 notas», para Ajustes. */
    fun resumen(): String = buildList {
        add("$watchlist en Mi lista")
        add(if (listas == 1) "1 lista" else "$listas listas")
        if (notas != null) add(if (notas == 1) "1 nota" else "$notas notas")
    }.joinToString(", ")
}
