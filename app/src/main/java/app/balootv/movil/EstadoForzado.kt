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

        /** Los cinco estados de cada pantalla, y «demo»: un Inicio de muestra sin Trakt (`DemoInicio`). */
        val ESTADOS = setOf("vacio", "cargando", "datos", "error", "sintrakt", "demo", "sinred", "sinredvacio")

        /** El estado del extra si es uno de los de [ESTADOS] y la compilación es la de depuración; si no, ninguno. */
        fun leer(extra: String?, depuracion: Boolean): String? = extra?.takeIf { depuracion && it in ESTADOS }

        /** La ficha del extra («tv:249042», «movie:603» o, para abrirla en un episodio, «tv:95396:2:5»); si no es eso, ninguna. */
        fun leerFicha(extra: String?): Ruta.Ficha? {
            if (extra == null) return null
            val partes = extra.split(":").takeIf { it.size == 2 || it.size == 4 } ?: return null
            val tipo = partes[0]
            if (tipo != "tv" && tipo != "movie") return null
            val id = partes[1].toIntOrNull() ?: return null
            if (partes.size == 2) return Ruta.Ficha(tipo, id)
            if (tipo != "tv") return null
            return Ruta.Ficha(tipo, id, partes[2].toIntOrNull() ?: return null, partes[3].toIntOrNull() ?: return null)
        }
    }
}
