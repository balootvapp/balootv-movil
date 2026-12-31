package app.balootv.movil.preferencias

import androidx.datastore.core.DataMigration
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.MutablePreferences
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import app.balootv.cerebro.carteles.CartelesGuardados
import app.balootv.cerebro.carteles.OpcionesCarteles
import app.balootv.cerebro.catalogo.FilasElegidas
import app.balootv.cerebro.catalogo.OpcionesCatalogo
import app.balootv.cerebro.catalogo.Portada
import app.balootv.cerebro.catalogo.TipoFila
import app.balootv.cerebro.fuentes.AudioDelAnime
import app.balootv.cerebro.fuentes.CalidadAutomatica
import app.balootv.cerebro.fuentes.MostrarServicio
import app.balootv.cerebro.fuentes.VistaEnlaces
import app.balootv.cerebro.ajustes.CopiaDeAjustes
import app.balootv.cerebro.ajustes.TamanoDescripcion
import app.balootv.cerebro.ajustes.TamanoLetra
import app.balootv.cerebro.idioma.IdiomaAplicacion
import app.balootv.cerebro.idioma.IdiomaContenido
import app.balootv.cerebro.idioma.IdiomasGuardados
import app.balootv.cerebro.idioma.RegionContenido
import app.balootv.cerebro.reproduccion.AjusteImagen
import app.balootv.cerebro.reproduccion.FuenteSubtitulos
import app.balootv.cerebro.reproduccion.FuentesSubtitulos
import app.balootv.cerebro.reproduccion.QuitarSubtitulos
import app.balootv.movil.trakt.Cifrador
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import java.io.IOException
import java.util.Base64

/** Qué calidad se descarga: 1080p (por defecto, ocupa menos) o la mejor que haya. */
enum class CalidadDescarga { HD, MEJOR }

/**
 * Los ajustes de la app que no son de Trakt ni de avisos: descargas, el catálogo y el reproductor. [filasPeliculas] y
 * [filasSeries]: qué filas salen en cada pestaña y en qué orden (Ajustes › Catálogo); sin tocar, las de fábrica.
 */
data class Preferencias(
    val calidadDescarga: CalidadDescarga = CalidadDescarga.HD,
    val soloWifi: Boolean = true,
    val soloEstrenoDigital: Boolean = false,
    val filasPeliculas: FilasElegidas = FilasElegidas(),
    val filasSeries: FilasElegidas = FilasElegidas(),
    /** Cómo llena la imagen la pantalla en el reproductor; se recuerda para lo siguiente que se vea. */
    val ajusteImagen: AjusteImagen = AjusteImagen.AJUSTAR,
    /** Ajustes › Catálogo › «Carteles»: lo elegido y los diseños guardados. De fábrica, el cartel de siempre. */
    val carteles: CartelesGuardados = CartelesGuardados(),
    /** «Calidad automática» (regla común con la tele): Equilibrada de fábrica. Las descargas no la usan. */
    val calidadAutomatica: CalidadAutomatica = CalidadAutomatica.EQUILIBRADA,
    /** «Audio del anime» (regla común con la tele): Japonés de fábrica. Las descargas no lo usan. */
    val audioAnime: AudioDelAnime = AudioDelAnime.JAPONES,
    /** Las fuentes de subtítulos: sin nada guardado, o vacía o estropeada, la de serie. */
    val fuentesSubtitulos: List<FuenteSubtitulos> = FuentesSubtitulos.DE_FABRICA,
    /** «Cómo mostrar los enlaces» (regla común con la tele): la fuente sí, el servicio solo con varios y el archivo no. */
    val vistaEnlaces: VistaEnlaces = VistaEnlaces(),
    /** «Tamaño del texto» (regla común con la tele): Normal de fábrica y para quien actualiza. */
    val tamanoLetra: TamanoLetra = TamanoLetra.NORMAL,
    /** «Tamaño de la descripción», lo elegido; lo que se pinta nunca queda por debajo del texto. */
    val tamanoDescripcion: TamanoDescripcion = TamanoDescripcion.NORMAL,
    /** «Ocultar lo ya visto» (apagado de fábrica). */
    val ocultarVistos: Boolean = false,
    /** «Difuminar los episodios sin ver» (encendido de fábrica, también para quien actualiza). */
    val difuminarSinVer: Boolean = true,
    /** «Siguiente episodio automático» (encendido de fábrica, también para quien actualiza). */
    val siguienteAutomatico: Boolean = true,
    /** «Al pulsar Reproducir» en «Preguntar siempre» (de fábrica, Automático). */
    val preguntarSiempre: Boolean = false,
) {
    /** Lo que el catálogo tiene que saber: las opciones de Ajustes › Catálogo, siempre en uso. */
    fun opcionesCatalogo(): OpcionesCatalogo = OpcionesCatalogo(soloEstrenoDigital, ocultarVistos = ocultarVistos)
        .con(Portada.PELICULAS, filasPeliculas).con(Portada.SERIES, filasSeries)
}

/**
 * Las [Preferencias] en su DataStore (`preferencias`). Un valor que no se entiende vuelve al de por defecto.
 * Las fuentes de subtítulos van cifradas con [cifrador]: su dirección puede llevar la clave del
 * usuario, como las de enlaces de `AlmacenFuentes`.
 */
class AlmacenPreferencias(private val dataStore: DataStore<Preferences>, private val cifrador: Cifrador) {

    val preferencias: Flow<Preferencias> = dataStore.data
        .catch { e -> if (e is IOException) emit(emptyPreferences()) else throw e }
        .map { p ->
            Preferencias(
                calidadDescarga = enumOr(p[CALIDAD], CalidadDescarga.HD),
                soloWifi = p[SOLO_WIFI] ?: true,
                soloEstrenoDigital = p[SOLO_ESTRENO_DIGITAL] ?: false,
                filasPeliculas = filas(p, Portada.PELICULAS),
                filasSeries = filas(p, Portada.SERIES),
                ajusteImagen = AjusteImagen.de(p[AJUSTE_IMAGEN]),
                carteles = carteles(p),
                calidadAutomatica = CalidadAutomatica.de(p[CALIDAD_AUTOMATICA]),
                audioAnime = AudioDelAnime.de(p[AUDIO_ANIME]),
                fuentesSubtitulos = subtitulos(p),
                vistaEnlaces = VistaEnlaces(
                    fuente = p[ENLACES_FUENTE] ?: true,
                    servicio = MostrarServicio.de(p[ENLACES_SERVICIO]),
                    fichero = p[ENLACES_FICHERO] ?: false,
                ),
                tamanoLetra = TamanoLetra.de(p[TAMANO_LETRA]),
                tamanoDescripcion = TamanoDescripcion.de(p[TAMANO_DESCRIPCION]),
                ocultarVistos = p[OCULTAR_VISTOS] ?: false,
                difuminarSinVer = p[DIFUMINAR_SIN_VER] ?: true,
                siguienteAutomatico = p[SIGUIENTE_AUTOMATICO] ?: true,
                preguntarSiempre = p[PREGUNTAR_SIEMPRE] ?: false,
            )
        }

    /** Ajustes › Idioma. Va aparte de lo demás porque se lee antes de pintar nada y no necesita descifrar. */
    val idiomas: Flow<IdiomasGuardados> = dataStore.data
        .catch { e -> if (e is IOException) emit(emptyPreferences()) else throw e }
        .map(::leerIdiomas).distinctUntilChanged()

    suspend fun idiomaAplicacion(valor: IdiomaAplicacion) = dataStore.edit { it[IDIOMA_APLICACION] = valor.name }

    /** Guarda el idioma del contenido. Devuelve si las fuentes puestas pueden no tener ese audio, que se avisa una vez por idioma. */
    suspend fun idiomaContenido(valor: IdiomaContenido, conFuentes: Boolean): Boolean {
        var falta = false
        dataStore.edit {
            val nuevos = leerIdiomas(it).con(valor, conFuentes)
            it[IDIOMA_CONTENIDO] = valor.name
            if (nuevos.usados.isNotEmpty()) it[IDIOMAS_USADOS] = nuevos.usados
            falta = nuevos.puedeFaltarElAudio(conFuentes)
        }
        return falta
    }

    /** Los ajustes de una copia de seguridad, de una vez. Lo que no trae se queda como está. Devuelve lo mismo que [idiomaContenido]. */
    suspend fun cargar(copia: CopiaDeAjustes, conFuentes: Boolean): Boolean {
        var falta = false
        dataStore.edit {
            copia.preguntarSiempre?.let { si -> it[PREGUNTAR_SIEMPRE] = si }
            copia.aplicacion?.let { a -> it[IDIOMA_APLICACION] = a.name }
            copia.contenido?.let { c ->
                val nuevos = leerIdiomas(it).con(c, conFuentes)
                it[IDIOMA_CONTENIDO] = c.name
                if (nuevos.usados.isNotEmpty()) it[IDIOMAS_USADOS] = nuevos.usados
                falta = nuevos.puedeFaltarElAudio(conFuentes)
            }
        }
        return falta
    }

    suspend fun calidadDescarga(valor: CalidadDescarga) = dataStore.edit { it[CALIDAD] = valor.name }
    suspend fun soloWifi(valor: Boolean) = dataStore.edit { it[SOLO_WIFI] = valor }
    suspend fun soloEstrenoDigital(valor: Boolean) = dataStore.edit { it[SOLO_ESTRENO_DIGITAL] = valor }
    suspend fun ocultarVistos(valor: Boolean) = dataStore.edit { it[OCULTAR_VISTOS] = valor }
    suspend fun difuminarSinVer(valor: Boolean) = dataStore.edit { it[DIFUMINAR_SIN_VER] = valor }

    suspend fun siguienteAutomatico(valor: Boolean) = dataStore.edit { it[SIGUIENTE_AUTOMATICO] = valor }
    suspend fun preguntarSiempre(valor: Boolean) = dataStore.edit { it[PREGUNTAR_SIEMPRE] = valor }
    suspend fun ajusteImagen(valor: AjusteImagen) = dataStore.edit { it[AJUSTE_IMAGEN] = valor.name }

    /**
     * Cambia los carteles sobre lo que hay guardado en ese momento. La clave de la nota de IMDb de antes se borra aquí:
     * lo que valía ya va dentro de lo que se escribe.
     */
    suspend fun cambiarCarteles(cambio: (CartelesGuardados) -> CartelesGuardados) = dataStore.edit {
        val nuevos = cambio(carteles(it))
        it[CARTELES] = nuevos.actual.aJson()
        it[DISENOS_CARTELES] = nuevos.disenosAJson()
        it.remove(NOTA_EN_CARTELES)
    }
    suspend fun calidadAutomatica(valor: CalidadAutomatica) = dataStore.edit { it[CALIDAD_AUTOMATICA] = valor.name }
    suspend fun audioAnime(valor: AudioDelAnime) = dataStore.edit { it[AUDIO_ANIME] = valor.name }
    suspend fun tamanoLetra(valor: TamanoLetra) = dataStore.edit { it[TAMANO_LETRA] = valor.name }
    suspend fun tamanoDescripcion(valor: TamanoDescripcion) = dataStore.edit { it[TAMANO_DESCRIPCION] = valor.name }
    suspend fun vistaEnlaces(valor: VistaEnlaces) = dataStore.edit {
        it[ENLACES_FUENTE] = valor.fuente
        it[ENLACES_SERVICIO] = valor.servicio.name
        it[ENLACES_FICHERO] = valor.fichero
    }

    /** Las fuentes de subtítulos de ahora (las lee el reproductor en cada búsqueda). */
    suspend fun fuentesSubtitulos(): List<FuenteSubtitulos> = preferencias.first().fuentesSubtitulos

    /**
     * Añade [f] a las fuentes de subtítulos, sobre lo que hay guardado en ese momento (no sobre lo que se leyó antes).
     * Si la lectura del fichero falla, DataStore no escribe: nunca se guarda una lista vacía por un fallo. Si no se
     * puede cifrar (Keystore), no se guarda nada y devuelve false.
     */
    suspend fun anadirFuenteSubtitulos(f: FuenteSubtitulos): Boolean = runCatching {
        dataStore.edit {
            val antes = subtitulos(it)
            val despues = FuentesSubtitulos.anadir(antes, f)
            if (despues != antes) guardarSubtitulos(it, despues)
        }
    }.onFailure { if (it is kotlinx.coroutines.CancellationException) throw it }.isSuccess

    /** Sube ([paso] -1) o baja (1) un puesto la fuente de subtítulos de [direccion]; en un extremo no escribe nada. */
    suspend fun moverFuenteSubtitulos(direccion: String, paso: Int): Boolean = runCatching {
        dataStore.edit {
            val antes = subtitulos(it)
            val despues = FuentesSubtitulos.mover(antes, direccion, paso)
            if (despues != antes) guardarSubtitulos(it, despues)
        }
    }.onFailure { if (it is kotlinx.coroutines.CancellationException) throw it }.isSuccess

    /** Pone lo [escrito] como nombre de la fuente de subtítulos de [direccion]; vacío o igual que el suyo, vuelve al suyo. */
    suspend fun nombrarFuenteSubtitulos(direccion: String, escrito: String): Boolean = runCatching {
        dataStore.edit {
            val antes = subtitulos(it)
            val despues = FuentesSubtitulos.nombrar(antes, direccion, escrito)
            if (despues != antes) guardarSubtitulos(it, despues)
        }
    }.onFailure { if (it is kotlinx.coroutines.CancellationException) throw it }.isSuccess

    /**
     * Quita la fuente de subtítulos de [direccion]; la única no se quita (lo dice el resultado). Una que no está en lo
     * leído no escribe nada: si un fallo pasajero al descifrar diera la de fábrica, no se pisa la lista del usuario.
     * Si no se puede cifrar (Keystore), no se quita y devuelve null.
     */
    suspend fun quitarFuenteSubtitulos(direccion: String): QuitarSubtitulos? {
        var r: QuitarSubtitulos? = null
        runCatching {
            dataStore.edit {
                val antes = subtitulos(it)
                val q = FuentesSubtitulos.quitar(antes, direccion)
                if (q is QuitarSubtitulos.Hecho && q.lista != antes) guardarSubtitulos(it, q.lista)
                r = q
            }
        }.onFailure { if (it is kotlinx.coroutines.CancellationException) throw it; r = null }
        return r
    }

    /**
     * Al arrancar: la lista que la versión anterior guardó en claro pasa a ir cifrada. En una sola edición se escribe lo
     * cifrado y se borra lo claro; si cifrar falla (Keystore), la edición no se aplica, sigue lo de antes y se vuelve a
     * intentar la próxima vez. Devuelve si quedó migrada (o no había nada que migrar).
     */
    suspend fun migrarFuentesSubtitulos(): Boolean = runCatching {
        dataStore.edit {
            val clara = it[FUENTES_SUBTITULOS] ?: return@edit
            guardarSubtitulos(it, FuentesSubtitulos.leer(clara))
        }
    }.isSuccess

    /**
     * La lista guardada: la cifrada si la hay (si no se puede descifrar, la de fábrica), si no la clara de la versión
     * anterior (aún sin migrar) y, sin nada, la de fábrica.
     */
    private fun subtitulos(p: Preferences): List<FuenteSubtitulos> {
        p[FUENTES_SUBTITULOS_CIFRADAS]?.let { cifrada ->
            val texto = runCatching { cifrador.descifrar(Base64.getDecoder().decode(cifrada)) }.getOrNull()
            return FuentesSubtitulos.leer(texto)
        }
        return FuentesSubtitulos.leer(p[FUENTES_SUBTITULOS])
    }

    /** Escribe [lista] cifrada y borra la clara; si cifrar falla, lanza y la edición entera no se aplica. */
    private fun guardarSubtitulos(p: MutablePreferences, lista: List<FuenteSubtitulos>) {
        p[FUENTES_SUBTITULOS_CIFRADAS] = Base64.getEncoder().encodeToString(cifrador.cifrar(FuentesSubtitulos.codificar(lista)))
        p.remove(FUENTES_SUBTITULOS)
    }

    /**
     * Cambia las filas de [portada] (Películas o Series): el orden, lo que se ve o, con lo de fábrica, restablecer. Los
     * géneros que alguien marcó antes de que las filas se ordenaran se pasan aquí al formato nuevo y su clave se borra. Cada región
     * tiene las suyas, porque no hay las mismas plataformas en todas.
     */
    suspend fun cambiarFilas(portada: Portada, cambio: (FilasElegidas) -> FilasElegidas) = dataStore.edit {
        val nuevas = cambio(filas(it, portada))
        val serie = portada == Portada.SERIES
        val region = leerIdiomas(it).region
        if (region === RegionContenido.CASTELLANO) it.remove(if (serie) GENEROS_SERIES else GENEROS_PELICULAS)
        val k = claveFilas(serie, region)
        if (nuevas.deFabrica) it.remove(k) else it[k] = nuevas.aTexto()
    }

    /**
     * El «Modo avanzado» se quitó y sus opciones están siempre en uso. Para que quien lo tenía
     * apagado no note nada, al abrir el almacén la primera vez: apagado (o sin tocar), las opciones vuelven a su valor
     * por defecto; encendido, se conservan. En los dos casos se borra la clave, así que corre una sola vez.
     */
    object MigracionModoAvanzado : DataMigration<Preferences> {
        override suspend fun shouldMigrate(currentData: Preferences): Boolean = MODO_AVANZADO in currentData
        override suspend fun migrate(currentData: Preferences): Preferences = sinModoAvanzado(currentData)
        override suspend fun cleanUp() = Unit
    }

    /**
     * La app es siempre oscura: la apariencia que alguien eligiera («Claro», «Como el sistema»)
     * ya no se lee. Al abrir el almacén se borra su clave, sin aviso, y corre una sola vez.
     */
    object MigracionApariencia : DataMigration<Preferences> {
        override suspend fun shouldMigrate(currentData: Preferences): Boolean = APARIENCIA in currentData
        override suspend fun migrate(currentData: Preferences): Preferences =
            currentData.toMutablePreferences().apply { remove(APARIENCIA) }.toPreferences()
        override suspend fun cleanUp() = Unit
    }

    companion object {
        /** Las migraciones del almacén, en orden: las usa la app y las pruebas. */
        val MIGRACIONES: List<DataMigration<Preferences>> get() = listOf(MigracionModoAvanzado, MigracionApariencia)

        /** [p] sin la clave del modo avanzado y, si estaba apagado, sin las opciones que guardó. */
        fun sinModoAvanzado(p: Preferences): Preferences {
            val m = p.toMutablePreferences()
            if (m[MODO_AVANZADO] != true) {
                m.remove(SOLO_ESTRENO_DIGITAL)
                m.remove(GENEROS_PELICULAS)
                m.remove(GENEROS_SERIES)
            }
            m.remove(MODO_AVANZADO)
            return m.toPreferences()
        }

        private fun leerIdiomas(p: Preferences) = IdiomasGuardados(p[IDIOMA_APLICACION], p[IDIOMA_CONTENIDO], p[IDIOMAS_USADOS].orEmpty())

        /** En castellano, la clave de siempre. */
        private fun claveFilas(serie: Boolean, region: RegionContenido) =
            stringPreferencesKey(region.fichero(if (serie) "filas_series" else "filas_peliculas"))

        /**
         * Las filas de [portada] en la región en que se ve: lo guardado por identificador o, para quien actualiza con géneros marcados y no ha
         * tocado nada después, esas mismas filas de género.
         */
        private fun filas(p: Preferences, portada: Portada): FilasElegidas {
            val serie = portada == Portada.SERIES
            val region = leerIdiomas(p).region
            p[claveFilas(serie, region)]?.let { return FilasElegidas.deTexto(it) }
            // Los géneros de antes se marcaron viendo en castellano.
            if (region !== RegionContenido.CASTELLANO) return FilasElegidas()
            return FilasElegidas.deGeneros(if (serie) TipoFila.SERIE else TipoFila.PELICULA, p[if (serie) GENEROS_SERIES else GENEROS_PELICULAS])
        }

        /**
         * Los carteles guardados o, para quien actualiza con «Nota de IMDb en los carteles» encendida y no ha tocado
         * nada después, el cartel de siempre con su nota.
         */
        private fun carteles(p: Preferences): CartelesGuardados {
            val guardados = p[CARTELES]
            if (guardados == null && p[NOTA_EN_CARTELES] == true) return CartelesGuardados(OpcionesCarteles.CON_LA_NOTA_DE_ANTES)
            return CartelesGuardados.de(guardados, p[DISENOS_CARTELES])
        }

        /** Solo para borrarla ([MigracionApariencia]). */
        private val APARIENCIA = stringPreferencesKey("apariencia")
        private val CALIDAD = stringPreferencesKey("calidad_descarga")
        private val SOLO_WIFI = booleanPreferencesKey("solo_wifi")
        private val MODO_AVANZADO = booleanPreferencesKey("modo_avanzado")
        private val SOLO_ESTRENO_DIGITAL = booleanPreferencesKey("solo_estreno_digital")
        private val GENEROS_PELICULAS = stringSetPreferencesKey("generos_peliculas")
        private val GENEROS_SERIES = stringSetPreferencesKey("generos_series")
        private val IDIOMA_APLICACION = stringPreferencesKey("idioma_aplicacion")
        private val IDIOMA_CONTENIDO = stringPreferencesKey("idioma_contenido")
        private val IDIOMAS_USADOS = stringSetPreferencesKey("idiomas_usados")
        private val AJUSTE_IMAGEN = stringPreferencesKey("ajuste_imagen")
        /** El ajuste de antes de «Carteles»: solo se lee para conservar la nota de quien la tenía. */
        private val NOTA_EN_CARTELES = booleanPreferencesKey("nota_en_carteles")
        private val CARTELES = stringPreferencesKey("carteles")
        private val DISENOS_CARTELES = stringPreferencesKey("disenos_carteles")
        private val CALIDAD_AUTOMATICA = stringPreferencesKey("calidad_automatica")
        private val AUDIO_ANIME = stringPreferencesKey("audio_anime")
        private val ENLACES_FUENTE = booleanPreferencesKey("enlaces_fuente")
        private val ENLACES_SERVICIO = stringPreferencesKey("enlaces_servicio")
        private val ENLACES_FICHERO = booleanPreferencesKey("enlaces_fichero")
        private val TAMANO_LETRA = stringPreferencesKey("tamano_letra")
        private val TAMANO_DESCRIPCION = stringPreferencesKey("tamano_descripcion")
        private val OCULTAR_VISTOS = booleanPreferencesKey("ocultar_vistos")
        private val DIFUMINAR_SIN_VER = booleanPreferencesKey("difuminar_sin_ver")
        private val SIGUIENTE_AUTOMATICO = booleanPreferencesKey("siguiente_automatico")
        private val PREGUNTAR_SIEMPRE = booleanPreferencesKey("preguntar_siempre")
        /** En claro: la guardaba una versión anterior; solo se lee para migrarla y se borra. */
        private val FUENTES_SUBTITULOS = stringPreferencesKey("fuentes_subtitulos")
        private val FUENTES_SUBTITULOS_CIFRADAS = stringPreferencesKey("fuentes_subtitulos_cifradas")

        private inline fun <reified E : Enum<E>> enumOr(nombre: String?, porDefecto: E): E =
            enumValues<E>().firstOrNull { it.name == nombre } ?: porDefecto
    }
}
