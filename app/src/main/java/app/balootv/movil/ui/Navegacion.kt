package app.balootv.movil.ui

import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.animation.AnimatedContentTransitionScope
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.scaleIn
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.navigation.NavBackStackEntry
import dev.chrisbanes.haze.rememberHazeState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.navigation.NavDestination
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavDestination.Companion.hierarchy
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import app.balootv.movil.ui.ajustes.AjustesScreen
import app.balootv.movil.ui.descargas.PantallaDescargas
import app.balootv.movil.ui.buscar.PantallaBuscar
import app.balootv.movil.ui.ajustes.TraktVinculacionScreen
import app.balootv.movil.ui.componentes.BarraNavegacion
import app.balootv.movil.ui.componentes.RielNavegacion
import app.balootv.movil.ui.tema.LocalDiseno
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.Row
import app.balootv.movil.ui.componentes.LocalCristal
import app.balootv.movil.ui.componentes.rememberCristalOpaco
import app.balootv.movil.ui.componentes.Vacio
import app.balootv.movil.ui.ficha.PantallaFicha
import app.balootv.movil.ui.historial.PantallaHistorial
import app.balootv.movil.ui.ideas.PantallaIdeas
import app.balootv.movil.ui.inicio.PantallaInicio
import app.balootv.movil.ui.lista.PantallaMiLista
import app.balootv.movil.ui.tema.Colores
import app.balootv.movil.ui.bienvenida.BienvenidaViewModel
import app.balootv.movil.ui.bienvenida.PantallaBienvenida
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.balootv.movil.ui.tema.Movimiento
import kotlinx.coroutines.delay

/**
 * La app entera: las rutas con fundidos de 200 ms y la barra inferior flotando encima de las cinco pestañas.
 * Con [fichaPedida] (las capturas y las notificaciones de
 * descargas) abre esa ficha encima de lo que haya y avisa con [onFichaAbierta].
 */
@Composable
fun AppBalooTV(fichaPedida: Ruta? = null, onFichaAbierta: () -> Unit = {}, bienvenida: BienvenidaViewModel = hiltViewModel()) {
    val hecha by bienvenida.hecha.collectAsStateWithLifecycle()
    // Repetirla desde Ajustes: al terminar se vuelve al Inicio (la navegación se crea de nuevo).
    var repetir by rememberSaveable { mutableStateOf(false) }
    when (hecha) {
        null -> Box(Modifier.fillMaxSize().background(Colores.Fondo))
        false -> PantallaBienvenida(onTerminar = bienvenida::terminar)
        true -> if (repetir) {
            PantallaBienvenida(onTerminar = { repetir = false })
        } else {
            NavegacionApp(fichaPedida, onFichaAbierta, onPrimerosPasos = { repetir = true })
        }
    }
}

@Composable
private fun NavegacionApp(fichaPedida: Ruta?, onFichaAbierta: () -> Unit, onPrimerosPasos: () -> Unit) {
    val navegador = rememberNavController()
    LaunchedEffect(fichaPedida) {
        if (fichaPedida != null) {
            if (fichaPedida in Ruta.PESTANAS) {
                navegador.navigate(fichaPedida) {
                    popUpTo(navegador.graph.findStartDestination().id) { saveState = true }
                    launchSingleTop = true
                }
            } else {
                navegador.navigate(fichaPedida)
            }
            onFichaAbierta()
        }
    }
    val entrada by navegador.currentBackStackEntryAsState()
    val pestana = entrada?.destination?.let(::pestanaDe)
    // Con una hoja abierta la barra se aparta: la hoja sube desde abajo por encima de todo.
    var hojaAbierta by rememberSaveable { mutableStateOf(false) }
    val irAPestana: (Ruta) -> Unit = { ruta ->
        navegador.navigate(ruta) {
            popUpTo(navegador.graph.findStartDestination().id) { saveState = true }
            launchSingleTop = true
            restoreState = true
        }
    }

    val cristal = rememberHazeState()
    val densidad = LocalDensity.current
    var huecoBarra by remember { mutableStateOf(80.dp) }
    val ejePx = with(densidad) { Movimiento.Eje.roundToPx() }
    val esPestana: (NavBackStackEntry) -> Boolean = { e -> pestanaDe(e.destination) != null }
    val entrar: AnimatedContentTransitionScope<NavBackStackEntry>.() -> EnterTransition = {
        if (esPestana(initialState) && esPestana(targetState)) entradaPestana() else entradaPantalla(ejePx)
    }
    val salir: AnimatedContentTransitionScope<NavBackStackEntry>.() -> ExitTransition = {
        if (esPestana(initialState) && esPestana(targetState)) salidaPestana() else salidaPantalla(-ejePx)
    }

    // En la tablet, la navegación va al lado (riel) y abajo no se tapa nada.
    val lateral = LocalDiseno.current.navegacionLateral
    CompositionLocalProvider(
        // Sin estado de cristal, las barras pintan su relleno opaco (`cristalBarra`).
        LocalCristal provides if (rememberCristalOpaco()) null else cristal,
        LocalHuecoInferior provides if (pestana != null && !hojaAbierta && !lateral) huecoBarra else 0.dp,
    ) {
    Row(Modifier.fillMaxSize().background(Colores.Fondo)) {
    if (lateral) {
        // Fuera de una pestaña (una ficha), la última pestaña en la que se estuvo, que es desde la que se llegó; por su
        // posición, para que sobreviva al giro.
        var ultimaRiel by rememberSaveable { mutableIntStateOf(0) }
        if (pestana != null) ultimaRiel = Ruta.PESTANAS.indexOf(pestana).coerceAtLeast(0)
        RielNavegacion(actual = Ruta.PESTANAS[ultimaRiel], onElegir = irAPestana)
    }
    Box(Modifier.weight(1f).fillMaxHeight()) {
        NavHost(
            navController = navegador,
            startDestination = Ruta.Inicio,
            modifier = Modifier.fillMaxSize(),
            enterTransition = entrar,
            exitTransition = salir,
            popEnterTransition = {
                if (esPestana(initialState) && esPestana(targetState)) entradaPestana() else entradaPantalla(-ejePx)
            },
            popExitTransition = {
                if (esPestana(initialState) && esPestana(targetState)) salidaPestana() else salidaPantalla(ejePx)
            },
        ) {
            composable<Ruta.Inicio> {
                PantallaInicio(
                    onAjustes = { navegador.navigate(Ruta.Ajustes) },
                    // Por Ajustes, para que al vincular la vinculación vuelva a Ajustes como siempre.
                    onVincular = {
                        navegador.navigate(Ruta.Ajustes)
                        navegador.navigate(Ruta.TraktVinculacion)
                    },
                    onFicha = { navegador.navigate(it) },
                    onHoja = { hojaAbierta = it },
                    onHistorial = { navegador.navigate(Ruta.Historial) },
                )
            }
            composable<Ruta.Historial> {
                PantallaHistorial(
                    onAtras = { navegador.popBackStack() },
                    onFicha = { navegador.navigate(it) },
                    onAjustes = { navegador.navigate(Ruta.Ajustes) },
                    onVincular = {
                        navegador.navigate(Ruta.Ajustes)
                        navegador.navigate(Ruta.TraktVinculacion)
                    },
                )
            }
            composable<Ruta.Ideas> {
                PantallaIdeas(
                    onAjustes = { navegador.navigate(Ruta.Ajustes) },
                    onVincular = {
                        navegador.navigate(Ruta.Ajustes)
                        navegador.navigate(Ruta.TraktVinculacion)
                    },
                    onFicha = { navegador.navigate(it) },
                    onHoja = { hojaAbierta = it },
                )
            }
            composable<Ruta.MiLista> {
                PantallaMiLista(
                    onAjustes = { navegador.navigate(Ruta.Ajustes) },
                    onVincular = {
                        navegador.navigate(Ruta.Ajustes)
                        navegador.navigate(Ruta.TraktVinculacion)
                    },
                    onFicha = { navegador.navigate(it) },
                    onHoja = { hojaAbierta = it },
                )
            }
            composable<Ruta.Buscar> {
                PantallaBuscar(onFicha = { navegador.navigate(it) })
            }
            composable<Ruta.Descargas> {
                PantallaDescargas(onHoja = { hojaAbierta = it })
            }
            composable<Ruta.Ajustes> {
                AjustesScreen(
                    onAtras = { navegador.popBackStack() },
                    onVincular = { navegador.navigate(Ruta.TraktVinculacion) },
                    onPrimerosPasos = onPrimerosPasos,
                )
            }
            composable<Ruta.TraktVinculacion> {
                TraktVinculacionScreen(onAtras = { navegador.popBackStack(Ruta.Ajustes, inclusive = false) })
            }
            composable<Ruta.Ficha> {
                PantallaFicha(
                    onAtras = { navegador.popBackStack() },
                    onAjustes = { navegador.navigate(Ruta.Ajustes) },
                    onFicha = { navegador.navigate(it) },
                )
            }
        }
        androidx.compose.animation.AnimatedVisibility(
            visible = pestana != null && !hojaAbierta && !lateral,
            modifier = Modifier.align(Alignment.BottomCenter),
            enter = fadeIn(Movimiento.transicion()),
            exit = fadeOut(Movimiento.transicion()),
        ) {
            // Lo último elegido mientras se funde, para que la barra no cambie de pestaña al irse.
            var ultima by remember { mutableStateOf<Ruta>(Ruta.Inicio) }
            if (pestana != null) ultima = pestana
            BarraNavegacion(
                actual = ultima, onElegir = irAPestana,
                modifier = Modifier.onSizeChanged { huecoBarra = with(densidad) { it.height.toDp() } },
            )
        }
    }
    }
    }
}

/**
 * Lo que tapa la barra de navegación por abajo (con la barra del sistema dentro): las pantallas lo dejan de margen al
 * final de sus listas para que lo último no quede debajo. Cero donde no hay barra.
 */
val LocalHuecoInferior = compositionLocalOf<Dp> { 0.dp }

/** Pantallas: eje X de M3, 30 dp con fundido (Cristal §3). */
private fun entradaPantalla(desdePx: Int): EnterTransition =
    slideInHorizontally(tween(Movimiento.MEDIO, easing = Movimiento.Estandar)) { desdePx } +
        fadeIn(tween(Movimiento.MEDIO, easing = Movimiento.Estandar))

private fun salidaPantalla(haciaPx: Int): ExitTransition =
    slideOutHorizontally(tween(Movimiento.MEDIO, easing = Movimiento.Estandar)) { haciaPx } +
        fadeOut(tween(Movimiento.CORTO / 2, easing = Movimiento.Estandar))

/** Pestañas: *fade through* de M3 (la que sale se apaga rápido; la nueva entra después, desde el 92 %). */
private fun entradaPestana(): EnterTransition =
    fadeIn(tween(Movimiento.PESTANA_ENTRA, delayMillis = Movimiento.PESTANA_SALE, easing = Movimiento.Entrada)) +
        scaleIn(
            tween(Movimiento.PESTANA_ENTRA, delayMillis = Movimiento.PESTANA_SALE, easing = Movimiento.Entrada),
            initialScale = Movimiento.ESCALA_PESTANA,
        )

private fun salidaPestana(): ExitTransition = fadeOut(tween(Movimiento.PESTANA_SALE, easing = Movimiento.Estandar))

/** Lo que dura el aviso «Apuntada en Mi lista» en la ficha. */
internal const val AVISO_MS = 2_500L

/** La pestaña a la que pertenece un destino, o `null` si no es de primer nivel (Ajustes, ficha…). */
private fun pestanaDe(destino: NavDestination): Ruta? =
    Ruta.PESTANAS.firstOrNull { ruta -> destino.hierarchy.any { it.hasRoute(ruta::class) } }
