package app.balootv.movil.almacenamiento

import app.balootv.cerebro.textos.Frases
import app.balootv.movil.descargas.TextosDescargas
import java.io.File
import java.nio.file.Files

/**
 * Los grupos de Ajustes › Almacenamiento, en su orden. [cache]: se vacía con «Vaciar caché» (se vuelve a bajar
 * cuando hace falta); lo demás no se toca desde aquí.
 */
enum class GrupoAlmacen(val cache: Boolean) {
    DESCARGAS(cache = false),
    IMAGENES(cache = true),
    CATALOGO(cache = true),
    SUBTITULOS(cache = true),
    APP(cache = false),
    ;

    val titulo: String
        get() = when (this) {
            DESCARGAS -> Frases.almacenamiento.descargas
            IMAGENES -> Frases.almacenamiento.imagenes
            CATALOGO -> Frases.almacenamiento.catalogo
            SUBTITULOS -> Frases.almacenamiento.subtitulos
            APP -> Frases.almacenamiento.laApp
        }

    val detalle: String
        get() = when (this) {
            DESCARGAS -> Frases.almacenamiento.descargasTexto
            IMAGENES -> Frases.almacenamiento.imagenesTexto
            CATALOGO -> Frases.almacenamiento.catalogoTexto
            SUBTITULOS -> Frases.almacenamiento.subtitulosTexto
            APP -> Frases.almacenamiento.laAppTexto
        }
}

/**
 * Dónde guarda la app cada cosa: [cache] es `cacheDir`; [datos], la carpeta de datos de la app (`dataDir`, que tiene
 * dentro la caché, `files`, `databases`, `shared_prefs`…); [descargas], la carpeta de lo descargado (fuera de
 * [datos] o dentro de `files` si no hay almacenamiento externo); [apk], la propia app.
 */
data class CarpetasApp(val cache: File, val datos: File, val descargas: File, val apk: File? = null)

/** Lo que ocupa cada grupo, en bytes. */
data class Ocupacion(val porGrupo: Map<GrupoAlmacen, Long>) {
    val total: Long get() = porGrupo.values.sum()
    val cache: Long get() = porGrupo.filterKeys { it.cache }.values.sum()
    fun de(g: GrupoAlmacen): Long = porGrupo[g] ?: 0L
}

/**
 * Medir y vaciar, puro (solo `java.io`) para probarlo en JVM. Vaciar borra solo lo que hay dentro de la caché de la
 * app: nunca DataStore, la base de datos, las claves cifradas (que viven en DataStore) ni las descargas.
 */
object Almacenamiento {

    /** La caché de imágenes de Coil 3 (su carpeta por defecto, vista en el aparato). */
    const val CARPETA_IMAGENES = "coil3_disk_cache"

    /** Los subtítulos bajados (`carpetaSubtitulos` del reproductor). */
    const val CARPETA_SUBTITULOS = "subtitulos"

    /** La actualización de la app mientras se baja (`Actualizador`): vaciar no la corta a medias. */
    const val CARPETA_ACTUALIZACION = "actualizacion"

    /**
     * El diario de las cachés de disco (OkHttp y Coil). Se deja: si se borra con la caché abierta, esta no vuelve a
     * guardar nada hasta reiniciar la app; sin sus ficheros, cada entrada se da por perdida y se vuelve a pedir.
     */
    private val DIARIOS = setOf("journal", "journal.bkp", "journal.tmp")

    /**
     * Los cerrojos de las bases de datos (Room y WorkManager dejan `balootv.db.lck` y `…/androidx.work.workdb.lck` en
     * la caché): un fichero vacío que guarda el acceso entre procesos; no se borra con la base abierta.
     */
    private fun seQueda(f: File): Boolean = f.name in DIARIOS || f.name.endsWith(".lck")

    /** El grupo de lo que hay en la raíz de la caché: imágenes, subtítulos y el resto, datos del catálogo. */
    fun grupoDeCache(nombre: String): GrupoAlmacen = when (nombre) {
        CARPETA_IMAGENES -> GrupoAlmacen.IMAGENES
        CARPETA_SUBTITULOS -> GrupoAlmacen.SUBTITULOS
        else -> GrupoAlmacen.CATALOGO
    }

    fun medir(c: CarpetasApp): Ocupacion {
        val grupos = GrupoAlmacen.entries.associateWith { 0L }.toMutableMap()
        c.cache.listFiles().orEmpty().forEach { f -> grupos.merge(grupoDeCache(f.name), tamano(f), Long::plus) }
        grupos[GrupoAlmacen.DESCARGAS] = tamano(c.descargas)
        // Lo demás de la carpeta de datos (files, databases, shared_prefs…) y la app; sin la caché ni las descargas.
        val fuera = setOf(c.cache.absoluteFile, c.descargas.absoluteFile)
        grupos[GrupoAlmacen.APP] = tamano(c.datos, fuera) + (c.apk?.takeIf { it.isFile }?.length() ?: 0L)
        return Ocupacion(grupos)
    }

    /** Vacía la caché de la app (imágenes, catálogo, subtítulos) y devuelve los bytes liberados. */
    fun vaciarCache(c: CarpetasApp): Long {
        val antes = tamano(c.cache)
        c.cache.listFiles().orEmpty().filter { it.name != CARPETA_ACTUALIZACION }.forEach(::vaciar)
        return (antes - tamano(c.cache)).coerceAtLeast(0L)
    }

    /** Borra [f] o, si es carpeta, lo de dentro (la carpeta se queda para quien la tenga abierta), sin los diarios. */
    private fun vaciar(f: File) {
        if (esEnlace(f)) return
        if (f.isDirectory) {
            f.listFiles().orEmpty().forEach { hijo ->
                // Una carpeta con algo que se queda dentro no se borra (delete falla si no está vacía).
                if (hijo.isDirectory && !esEnlace(hijo)) { vaciar(hijo); hijo.delete() } else if (!seQueda(hijo)) hijo.delete()
            }
        } else if (!seQueda(f)) {
            f.delete()
        }
    }

    /** Lo que ocupa [f] entero, sin entrar en [fuera] ni seguir enlaces. */
    fun tamano(f: File, fuera: Set<File> = emptySet()): Long {
        if (!f.exists() || esEnlace(f) || f.absoluteFile in fuera) return 0L
        if (f.isFile) return f.length()
        return f.listFiles().orEmpty().sumOf { tamano(it, fuera) }
    }

    private fun esEnlace(f: File): Boolean = runCatching { Files.isSymbolicLink(f.toPath()) }.getOrDefault(false)

    /**
     * Lo que ocupa cada grupo sobre el total, para la barra: los grupos con algo, en su orden, y ninguno por debajo de
     * [minimo] para que se vea (se le quita al mayor). Vacío si no ocupa nada.
     */
    fun proporciones(o: Ocupacion, minimo: Float = 0.015f): List<Pair<GrupoAlmacen, Float>> {
        val total = o.total
        if (total <= 0L) return emptyList()
        val con = GrupoAlmacen.entries.filter { o.de(it) > 0L }.map { it to (o.de(it).toDouble() / total).toFloat() }
        val subidos = con.map { (g, p) -> g to maxOf(p, minimo) }
        val sobra = subidos.sumOf { it.second.toDouble() }.toFloat() - 1f
        if (sobra <= 0f) return subidos
        val mayor = subidos.maxBy { it.second }.first
        return subidos.map { (g, p) -> g to if (g == mayor) p - sobra else p }
    }
}

/** Lo que dice Ajustes › Almacenamiento, en llano. */
object TextosAlmacenamiento {
    /** El resumen de la fila en la lista de Ajustes: sin cifra, que se mide al entrar. */
    val RESUMEN: String get() = Frases.almacenamiento.resumen

    /** Por debajo de esto la caché se da por vacía (quedan los diarios de las cachés abiertas). */
    const val CACHE_VACIA = 256L * 1024

    fun hayCache(o: Ocupacion): Boolean = o.cache >= CACHE_VACIA

    fun boton(o: Ocupacion): String = Frases.almacenamiento.vaciar(TextosDescargas.tamano(o.cache))

    fun liberado(bytes: Long): String =
        if (bytes < CACHE_VACIA) Frases.almacenamiento.yaVacia else Frases.almacenamiento.liberados(TextosDescargas.tamano(bytes))
}
