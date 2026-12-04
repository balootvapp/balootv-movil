package app.balootv.movil

import app.balootv.movil.ui.Ruta
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Estado que la skill `revisar-pantalla` fuerza en las pantallas para las capturas:
 * `am start -n <paquete>/.MainActivity --es balootv.estado <estado>`. Solo en la debug; `MainActivity` lo rellena al
 * arrancar y los ViewModels lo leen por inyección. `null` es el estado real.
 */
@Singleton
class EstadoForzado @Inject constructor() {

    var valor: String? = null

    companion object {
        const val EXTRA = "balootv.estado"

        /**
         * `--es balootv.ficha tv:249042`: arranca en esa ficha. Lo usan las capturas (con cualquiera de los cinco
         * estados) y las notificaciones de descargas, así que vale también en la firmada.
         */
        const val EXTRA_FICHA = "balootv.ficha"

        /** Los cinco estados de cada pantalla. */
        val ESTADOS = setOf("vacio", "cargando", "datos", "error", "sintrakt")

        /** El estado del extra si es uno de los cinco y la compilación es la de depuración; si no, ninguno. */
        fun leer(extra: String?, depuracion: Boolean): String? = extra?.takeIf { depuracion && it in ESTADOS }

        /** La ficha del extra («tv:249042» o «movie:603»); si no es eso, ninguna. */
        fun leerFicha(extra: String?): Ruta.Ficha? {
            if (extra == null) return null
            val (tipo, id) = extra.split(":").takeIf { it.size == 2 } ?: return null
            if (tipo != "tv" && tipo != "movie") return null
            return id.toIntOrNull()?.let { Ruta.Ficha(tipo, it) }
        }
    }
}
