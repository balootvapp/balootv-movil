package app.balootv.movil.dominio

/**
 * Qué títulos están ya en Mi lista, para la marca de los carteles de Inicio, el catálogo y Buscar.
 *
 * Se calcula una vez por cambio de lo guardado y cada cartel solo pregunta si su `Titulo.clave` está en el conjunto:
 * nunca una consulta por cartel. Cuenta lo mismo que enseña Mi lista (la lista de seguimiento de Trakt o de SIMKL, lo
 * apuntado en el móvil que aún no ha leído y las listas personales). Sin cuenta vinculada (o caducada) no se marca nada.
 */
object EnTuLista {

    fun claves(
        conCuenta: Boolean,
        pendientes: List<Pendiente>,
        personales: List<ListaPersonal>,
        locales: List<Apuntado>,
        porSubir: Set<String>,
        guardado: Guardado?,
    ): Set<String> {
        if (!conCuenta) return emptySet()
        // Como Mi lista: la más reciente de cada título manda; vista o quitada en el móvil oculta lo de la cuenta mientras
        // su baja espera en la cola.
        val ultimas = locales.sortedByDescending { it.fecha }.distinctBy { it.clave }
        val fuera = ultimas.filter { it.estado != EstadoApuntado.PENDIENTE && it.clave in porSubir }.mapTo(HashSet()) { it.clave }
        val deCuenta = pendientes.map { it.titulo.clave }.filterTo(HashSet()) { it !in fuera }
        val apuntadas = ultimas.filter {
            it.estado == EstadoApuntado.PENDIENTE && (it.clave in deCuenta || it.aunNoLeida(guardado, sinSubir = it.clave in porSubir))
        }
        return deCuenta + apuntadas.map { it.clave } + personales.flatMap { l -> l.titulos.map { it.clave } }
    }

    /** La clave de un título del catálogo (solo tiene tipo e id de TMDB): la misma que `Titulo.clave`. */
    fun clave(tipo: Tipo, tmdbId: Int): String = "${tipo.name}:${Ids(tmdbId).clave}"
}
