package app.balootv.movil

import app.balootv.cerebro.idioma.IdiomasEnUso
import app.balootv.cerebro.idioma.IdiomasGuardados
import app.balootv.cerebro.idioma.RegionEnUso
import android.app.Application
import androidx.hilt.work.HiltWorkerFactory
import androidx.work.Configuration
import dagger.hilt.android.HiltAndroidApp
import app.balootv.movil.carteles.CartelCompuesto
import coil3.ImageLoader
import coil3.PlatformContext
import coil3.SingletonImageLoader
import app.balootv.cerebro.fuentes.AlmacenComprobacionesFichero
import app.balootv.cerebro.fuentes.ComprobacionesIdioma
import app.balootv.cerebro.fuentes.Origenes
import app.balootv.cerebro.reproduccion.SubtitulosDeFuera
import app.balootv.movil.datos.OperacionPendienteDao
import app.balootv.movil.descargas.RepositorioDescargas
import app.balootv.movil.preferencias.AlmacenPreferencias
import app.balootv.movil.reproductor.AlmacenFuentes
import app.balootv.movil.reproductor.CapacidadesAparato
import app.balootv.movil.reproductor.ClaveServicio
import app.balootv.movil.reproductor.carpetaSubtitulos
import app.balootv.movil.trakt.ProgramadorSubida
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeoutOrNull
import javax.inject.Inject

/**
 * Aplicación de BalooTV en el móvil: punto de entrada de Hilt. WorkManager se crea aquí con la fábrica de Hilt (en el
 * manifest se quita su arranque automático) y, al abrir, se programa la subida si quedó algo por subir y siguen
 * las descargas que quedaron a medias.
 */
@HiltAndroidApp
class BalooTVMovil : Application(), Configuration.Provider, SingletonImageLoader.Factory {

    /** Lo que llevan escrito los carteles con estilo; se lee del disco al arrancar para pintarlos a la primera. */
    @Inject lateinit var datosCarteles: app.balootv.cerebro.carteles.DatosCarteles

    /** El cargador de imágenes de toda la app, que además sabe componer un cartel con estilo en una sola imagen. */
    override fun newImageLoader(context: PlatformContext): ImageLoader = ImageLoader.Builder(context)
        .components {
            add(CartelCompuesto.Clave())
            add(CartelCompuesto.Factoria { datosCarteles.fichas })
        }
        .build()

    @Inject lateinit var mdblist: app.balootv.movil.carteles.MdblistEnUso

    @Inject lateinit var fabricaTrabajos: HiltWorkerFactory
    // El DAO y no la cola: al arrancar no hace falta montar el cliente de Trakt en el hilo principal.
    @Inject lateinit var operaciones: OperacionPendienteDao
    @Inject lateinit var subida: ProgramadorSubida
    @Inject lateinit var claveServicio: ClaveServicio
    @Inject lateinit var fuentes: AlmacenFuentes
    @Inject lateinit var preferencias: AlmacenPreferencias
    @Inject @javax.inject.Named("fuentes") lateinit var httpFuentes: okhttp3.OkHttpClient
    @Inject lateinit var descargas: RepositorioDescargas

    /** Se pide aquí para que los enlaces descartados estén leídos antes de la primera búsqueda. */
    @Inject lateinit var listaNegra: app.balootv.cerebro.fuentes.AlmacenListaNegra

    override val workManagerConfiguration: Configuration
        get() = Configuration.Builder().setWorkerFactory(fabricaTrabajos).build()

    override fun onCreate() {
        // Antes que nada del motor: la lista de orígenes configurable al compilar.
        Origenes.fijar(Origenes.leer(BuildConfig.ORIGENES))
        // Lo comprobado al reproducir (qué audio traía de verdad cada enlace), en los datos de la app.
        ComprobacionesIdioma.fijar(AlmacenComprobacionesFichero.deCarpeta(filesDir))
        super.onCreate()
        // En qué idioma se lee la app y se ve todo. Se espera a leerlo, para que la primera pantalla no parpadee en otro. Si el fichero
        // tarda o falla, castellano, y lo guardado se pone en cuanto llegue.
        IdiomasEnUso.poner(runBlocking { withTimeoutOrNull(ESPERA_IDIOMA_MS) { runCatching { preferencias.idiomas.first() }.getOrNull() } } ?: IdiomasGuardados())
        // Lo que se ha visto que este aparato no decodifica (Dolby Vision que falló), antes de la primera búsqueda.
        CapacidadesAparato.fijar(this)
        val arranque = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        // Lo que se cambie en Ajustes › Idioma o en los primeros pasos, al momento.
        arranque.launch { preferencias.idiomas.collect(IdiomasEnUso::poner) }
        // Los subtítulos leídos de otras veces no sirven ya; aparte, por si lo demás falla.
        arranque.launch { SubtitulosDeFuera.vaciar(carpetaSubtitulos(this@BalooTVMovil)) }
        arranque.launch { RegionEnUso.flujo.collect { datosCarteles.fichas?.cargar() } }
        // La clave de MDBList, si la persona la puso, y las notas ya guardadas de «Tus webs».
        arranque.launch { mdblist.cargar() }
        // «Cómo mostrar los enlaces», al día con lo guardado para todas las listas de enlaces.
        arranque.launch {
            preferencias.preferencias.collect { app.balootv.cerebro.fuentes.VistaEnlacesAparato.actual = it.vistaEnlaces }
        }
        // El nombre visible de cada fuente (el suyo o el que le puso el usuario), al día para enlaces y subtítulos.
        arranque.launch {
            kotlinx.coroutines.flow.combine(
                fuentes.plantillas, claveServicio.servicios, fuentes.nombres, preferencias.preferencias,
            ) { plantillas, servicios, nombres, p ->
                app.balootv.cerebro.fuentes.NombresPropios.mapa(plantillas, servicios, nombres, p.fuentesSubtitulos)
            }.collect { app.balootv.cerebro.fuentes.NombresPropios.actual = it }
        }
        arranque.launch {
            claveServicio.cargar()
            fuentes.cargar()
            // El nombre de cada fuente se pide a su manifiesto una vez, y otra si cambian las fuentes o los servicios.
            arranque.launch {
                val pedir = app.balootv.cerebro.reproduccion.FuentesSubtitulos.pedirCon(httpFuentes, app.balootv.movil.reproductor.ModuloReproductor.AGENTE)
                kotlinx.coroutines.flow.combine(fuentes.plantillas, claveServicio.servicios) { _, s -> s }
                    .collect { fuentes.pedirNombres(it, pedir) }
            }
            // Las fuentes de subtítulos que la versión anterior guardó en claro pasan a ir cifradas.
            preferencias.migrarFuentesSubtitulos()
            if (operaciones.porSubir() > 0) subida.programar()
            // Lo que quedó a medias o en cola (la app se cerró, el móvil se reinició) sigue bajando.
            descargas.seguirSiHace()
        }
    }

    private companion object {
        const val ESPERA_IDIOMA_MS = 2_000L
    }
}
