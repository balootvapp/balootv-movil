package app.balootv.movil.dominio

import kotlinx.serialization.Serializable

/**
 * Lo visto según la cuenta (Trakt o SIMKL), como se guarda: las `Titulo.clave` de las películas vistas y de las series
 * vistas enteras, y [marca], lo que dijo la cuenta de su última actividad (si no cambia, no se vuelve a bajar nada).
 */
@Serializable
data class VistosDeCuenta(val claves: Set<String>, val marca: String? = null)

/**
 * Qué títulos están vistos, para la marca de los carteles (como la tele). Se calcula una vez por cambio de
 * lo guardado o de la cola, y cada cartel solo pregunta si su clave está en el conjunto: nunca una petición por cartel.
 * Si un título está visto y en Mi lista, gana «visto» (lo decide el cartel).
 */
object Vistos {

    /**
     * Una serie está vista entera cuando se han visto todos sus episodios emitidos ([emitidos], sin especiales), como
     * la tele (`isFullyWatchedAgainstAiredList`). Sin saber cuántos hay emitidos, no. Límite: se cuentan, no se cruzan
     * uno a uno con la lista de emitidos; un episodio visto que Trakt no da por emitido podría tapar uno sin ver.
     */
    fun serieEntera(emitidos: Int?, vistos: Collection<Pair<Int, Int>>): Boolean {
        if (emitidos == null || emitidos <= 0) return false
        return vistos.filterTo(HashSet()) { it.first > 0 }.size >= emitidos
    }

    /**
     * Lo de la cuenta ([deCuenta]) con lo marcado en el móvil que aún espera en la [cola]: la película o la serie entera
     * marcada como vista entra, y lo marcado como no visto sale. Un episodio suelto no hace vista la serie. Sin cuenta
     * vinculada (o caducada) no se marca nada.
     */
    fun claves(conCuenta: Boolean, deCuenta: Set<String>, cola: List<Operacion>): Set<String> {
        if (!conCuenta) return emptySet()
        val resultado = HashSet(deCuenta)
        cola.filter { it is QuitarVisto || it is MarcarVisto || it is MarcarSerieVista }
            .groupBy { it.clave }
            .forEach { (clave, operaciones) ->
                if (operaciones.last() is QuitarVisto) resultado -= clave else resultado += clave
            }
        return resultado
    }
}
