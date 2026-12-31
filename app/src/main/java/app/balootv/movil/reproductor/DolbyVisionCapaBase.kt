package app.balootv.movil.reproductor

/**
 * Los perfiles de Dolby Vision de las fuentes. El 7 (el de los discos, en los remux) y el 8 llevan debajo un vídeo
 * HEVC normal (HDR10, HLG o SDR), la «capa base», que saca cualquier decodificador HEVC sin la parte Dolby Vision. El
 * 5 (el de muchos WEB) no: sus colores solo salen bien con un decodificador de Dolby Vision.
 */
object PerfilDolbyVision {

    /** El perfil de la cadena de códec de la pista («dvhe.07.06» da 7); null si no es Dolby Vision. */
    fun de(codecs: String?): Int? {
        if (codecs.isNullOrBlank()) return null
        return PERFIL.find(codecs.trim().lowercase())?.groupValues?.get(1)?.toIntOrNull()
    }

    fun conCapaBase(perfil: Int?): Boolean = perfil == 7 || perfil == 8

    private val PERFIL = Regex("^(?:dvhe|dvh1|dvav|dva1)\\.(\\d+)")
}

/**
 * En qué orden se prueban los decodificadores con un vídeo Dolby Vision. Con capa base (7 u 8), el HEVC va delante
 * del de Dolby Vision cuando ningún decodificador de Dolby Vision dice admitir este vídeo (perfil, nivel, tamaño) y
 * uno HEVC sí, o siempre tras haber fallado ya el de Dolby Vision ([porCapaBase]). El de Dolby Vision queda detrás de
 * reserva. Con el 5, o sin saber el perfil, no se toca nada. [hevc] trae los decodificadores HEVC del aparato, también
 * el mismo componente que hace de Dolby Vision (en muchos móviles es uno solo, con el mismo nombre, que sabe los dos):
 * por la capa base se le da el vídeo como HEVC.
 *
 * Para la capa base va siempre primero el de [hardware]. Con más de 1080 líneas ([alto]) el de software no se usa:
 * acepta un 4K y no saca ninguna imagen. Si tras un fallo solo queda él, no hay ninguno: el reproductor da el error
 * de siempre y se salta de fuente.
 */
object OrdenDecodificadoresDv {

    fun <T> ordenar(
        perfil: Int?,
        decodificadores: List<T>,
        esDv: (T) -> Boolean,
        admite: (T) -> Boolean,
        hevc: () -> List<T>,
        porCapaBase: Boolean,
        hardware: (T) -> Boolean = { true },
        alto: Int = 0,
    ): List<T> {
        if (!PerfilDolbyVision.conCapaBase(perfil)) return decodificadores
        val grande = alto > ALTO_SOFTWARE
        val util = { c: T -> esDv(c) || hardware(c) || !grande }
        val dv = decodificadores.filter(esDv)
        val base = (decodificadores.filterNot(esDv) + hevc().filter { !esDv(it) && it !in decodificadores })
            .filter(util)
            .sortedBy { !hardware(it) }
        if (porCapaBase) {
            if (base.isEmpty()) return if (grande) emptyList() else decodificadores
            return base.sortedBy { !admite(it) } + dv
        }
        if (dv.isEmpty() || dv.any(admite)) return decodificadores.filter(util)
        val admitidos = base.filter(admite)
        if (admitidos.isEmpty()) return decodificadores.filter(util)
        return admitidos + dv
    }

    /** Lo más que se le da a un decodificador de software. */
    const val ALTO_SOFTWARE = 1080
}

/** Qué hacer cuando el decodificador no puede con un vídeo Dolby Vision. */
enum class TrasFalloDolbyVision {
    /** Otra vez la misma fuente, en el mismo punto, por la capa base con el decodificador HEVC. */
    CAPA_BASE,

    /** No hay remedio en este aparato: como con cualquier fallo de imagen (otra fuente o el aviso). */
    NO_VA,
}

/**
 * Lo que se recuerda en el aparato de los Dolby Vision que han fallado, por perfil: [aCapaBase], los que fallaron con
 * el decodificador de Dolby Vision y van ya directos por la capa base; [sinRemedio], los que fallaron sin ella (el 5,
 * uno sin perfil conocido, que se guarda como 0, o uno cuya capa base también falló). Vale para una versión del
 * sistema: tras una actualización se vuelve a probar todo.
 */
data class FallosDolbyVision(val aCapaBase: Set<Int> = emptySet(), val sinRemedio: Set<Int> = emptySet()) {

    /** El aparato no puede con algún Dolby Vision: la búsqueda deja de recomendarlos y «Cambiar enlace» lo avisa. */
    val noVa: Boolean get() = sinRemedio.isNotEmpty()

    fun porCapaBase(perfil: Int?): Boolean = perfil != null && PerfilDolbyVision.conCapaBase(perfil) && perfil in aCapaBase

    /** Tras un fallo de imagen con un vídeo de [perfil]; [yaPorCapaBase], si ya iba por la capa base. */
    fun tras(perfil: Int?, yaPorCapaBase: Boolean): Pair<TrasFalloDolbyVision, FallosDolbyVision> =
        if (!yaPorCapaBase && perfil != null && PerfilDolbyVision.conCapaBase(perfil)) {
            TrasFalloDolbyVision.CAPA_BASE to copy(aCapaBase = aCapaBase + perfil)
        } else {
            TrasFalloDolbyVision.NO_VA to copy(sinRemedio = sinRemedio + (perfil ?: 0))
        }

    fun texto(huella: String): String = listOf(huella, aCapaBase.sorted().joinToString(","), sinRemedio.sorted().joinToString(",")).joinToString("|")

    companion object {
        /** Lo guardado con [texto]; vacío si no hay nada, no se entiende o es de otra versión del sistema ([huella]). */
        fun de(texto: String?, huella: String): FallosDolbyVision {
            val partes = texto?.split("|") ?: return FallosDolbyVision()
            if (partes.size < 3 || partes.dropLast(2).joinToString("|") != huella) return FallosDolbyVision()
            val perfiles = { s: String -> s.split(",").mapNotNull { it.trim().toIntOrNull() }.toSet() }
            return FallosDolbyVision(perfiles(partes[partes.size - 2]), perfiles(partes.last()))
        }
    }
}
