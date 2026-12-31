package app.balootv.movil

import app.balootv.cerebro.idioma.RegionEnUso
import app.balootv.movil.ui.componentes.LocalRegion
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.CompositionLocalProvider
import app.balootv.cerebro.catalogo.LogosPlataforma
import app.balootv.movil.ui.componentes.LocalLogos
import app.balootv.movil.carteles.AvancesCarteles
import app.balootv.movil.carteles.CartelesEnUso
import app.balootv.movil.carteles.LocalCarteles
import app.balootv.cerebro.carteles.DatosCarteles
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.balootv.movil.preferencias.AlmacenPreferencias
import app.balootv.movil.preferencias.Preferencias
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import dagger.hilt.android.AndroidEntryPoint
import app.balootv.movil.ui.AppBalooTV
import app.balootv.movil.ui.Ruta
import app.balootv.movil.ui.ajustes.PaginaAjustes
import app.balootv.movil.ui.tema.EnElIdiomaEnUso
import app.balootv.movil.ui.tema.TemaBalooTV
import app.balootv.movil.ui.componentes.ClavesEnTuLista
import app.balootv.movil.ui.componentes.LocalEnTuLista
import app.balootv.movil.ui.componentes.LocalDifuminarSinVer
import app.balootv.movil.ui.componentes.LocalVistos
import app.balootv.movil.trakt.RepositorioVistos
import app.balootv.movil.ui.inicio.DemoInicio
import javax.inject.Inject

/**
 * Única actividad (`singleTop`): el tema (siempre oscuro, con iconos claros en las barras del sistema) y la navegación. En la debug, recoge el estado forzado por
 * `revisar-pantalla`. La ficha del extra `balootv.ficha` (capturas y notificaciones de descargas) llega al arrancar o, con
 * la app ya abierta, por [onNewIntent], sin abrir otra actividad.
 */
@AndroidEntryPoint
class MainActivity : ComponentActivity() {

    @Inject lateinit var estadoForzado: EstadoForzado
    @Inject lateinit var preferencias: AlmacenPreferencias
    @Inject lateinit var logos: LogosPlataforma
    @Inject lateinit var datosCarteles: DatosCarteles
    @Inject lateinit var avancesCarteles: AvancesCarteles
    @Inject lateinit var mdblist: app.balootv.movil.carteles.MdblistEnUso
    @Inject lateinit var enTuLista: ClavesEnTuLista
    @Inject lateinit var vistos: RepositorioVistos

    /** La ficha (o Descargas, desde su notificación) que falta por abrir; la navegación la abre y la vacía. */
    private var fichaPedida by mutableStateOf<Ruta?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
        )
        super.onCreate(savedInstanceState)
        if (vuelveDesdeElIcono()) {
            finish()
            return
        }
        requestedOrientation = Orientacion.fueraDelReproductor(resources.configuration.smallestScreenWidthDp)
        estadoForzado.valor = EstadoForzado.leer(intent.getStringExtra(EstadoForzado.EXTRA), BuildConfig.DEBUG)
        // Al recrearse (giro, letra) el intent sigue trayendo la ficha, y el navegador ya la tiene.
        if (savedInstanceState == null) fichaPedida = pedida(intent)
        setContent {
            val prefs by preferencias.preferencias.collectAsStateWithLifecycle(Preferencias())
            val deLaCuenta by enTuLista.claves.collectAsStateWithLifecycle(emptySet())
            // En el Inicio de muestra de la debug (capturas), unos cuantos marcados sin cuenta.
            val claves = if (estadoForzado.valor == "demo") DemoInicio.enTuLista else deLaCuenta
            val vistosDeLaCuenta by vistos.claves.collectAsStateWithLifecycle(emptySet())
            val vistas = if (estadoForzado.valor == "demo") DemoInicio.vistos else vistosDeLaCuenta
            val avances by avancesCarteles.avances.collectAsStateWithLifecycle(emptyMap())
            val region by RegionEnUso.flujo.collectAsStateWithLifecycle()
            val estadoMdblist by mdblist.estado.collectAsStateWithLifecycle()
            CompositionLocalProvider(
                LocalLogos provides logos, LocalRegion provides region, LocalEnTuLista provides claves, LocalVistos provides vistas,
                LocalCarteles provides remember(prefs.carteles.actual, avances, estadoMdblist) { CartelesEnUso(prefs.carteles.actual, datosCarteles, avances, estadoMdblist) },
                LocalDifuminarSinVer provides prefs.difuminarSinVer,
            ) {
                TemaBalooTV(prefs.tamanoLetra, prefs.tamanoDescripcion) {
                    EnElIdiomaEnUso { AppBalooTV(fichaPedida, onFichaAbierta = { fichaPedida = null }) }
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        pedida(intent)?.let { fichaPedida = it }
    }

    /**
     * El icono con la app ya abierta. Si la tarea no la empezó el icono (una notificación, el instalador), el sistema no
     * la reconoce y crea otro Inicio encima de lo que hubiera, por ejemplo el reproductor en pausa. Este sobra: se
     * cierra y queda a la vista donde se estaba.
     */
    private fun vuelveDesdeElIcono(): Boolean =
        !isTaskRoot && intent?.action == Intent.ACTION_MAIN && intent.hasCategory(Intent.CATEGORY_LAUNCHER)

    private fun pedida(intent: Intent): Ruta? =
        if (intent.getBooleanExtra(EXTRA_DESCARGAS, false)) Ruta.Descargas
        else if (intent.getBooleanExtra(EXTRA_FUENTES, false)) Ruta.AjustesDetalle(PaginaAjustes.FUENTES.name)
        else EstadoForzado.leerFicha(intent.getStringExtra(EstadoForzado.EXTRA_FICHA))

    companion object {
        /** Desde las notificaciones de Descargas: abre esa pestaña. */
        const val EXTRA_DESCARGAS = "balootv.descargas"

        /** Desde el reproductor, cuando no hay castellano y puede faltar una fuente: abre Ajustes › Fuentes. */
        const val EXTRA_FUENTES = "balootv.fuentes"
    }
}
