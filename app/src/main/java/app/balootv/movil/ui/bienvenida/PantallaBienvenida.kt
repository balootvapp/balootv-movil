package app.balootv.movil.ui.bienvenida

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.balootv.cerebro.idioma.IdiomaAplicacion
import app.balootv.cerebro.idioma.IdiomaContenido
import app.balootv.cerebro.textos.Frases
import app.balootv.movil.R
import app.balootv.movil.ui.ajustes.Aviso
import app.balootv.movil.ui.ajustes.BloqueClave
import app.balootv.movil.ui.ajustes.IdiomaViewModel
import app.balootv.movil.ui.ajustes.OpcionesDeIdioma
import app.balootv.cerebro.addons.ServicioIncluido
import app.balootv.movil.ui.ajustes.BloqueFuentes
import app.balootv.movil.ui.ajustes.ClavesViewModel
import app.balootv.movil.dominio.Servicio
import app.balootv.movil.ui.ajustes.SimklVinculacionScreen
import app.balootv.movil.ui.ajustes.SimklVinculacionViewModel
import app.balootv.movil.ui.ajustes.TraktVinculacionScreen
import app.balootv.movil.ui.ajustes.TextosFuentes
import app.balootv.movil.ui.ajustes.TraktVinculacionViewModel
import app.balootv.movil.ui.componentes.BotonPrincipal
import app.balootv.movil.ui.componentes.BotonSecundario
import app.balootv.movil.ui.tema.Colores
import app.balootv.movil.ui.tema.Formas
import app.balootv.movil.ui.tema.Texto

/** Lo que dice cada paso: el título y una o dos frases llanas. Sin nombres de addons ni de webs de fuentes. */
private fun titulo(p: PasoBienvenida): String = when (p) {
    PasoBienvenida.IDIOMA_APLICACION -> Frases.bienvenida.queIdioma
    PasoBienvenida.CONTENIDO -> Frases.bienvenida.comoVer
    PasoBienvenida.SERVICIO -> Frases.bienvenida.tuServicio
    PasoBienvenida.FUENTES -> Frases.bienvenida.tusFuentes
    PasoBienvenida.TRAKT -> Frases.bienvenida.cuentaSiQuieres
}

private fun explicacion(p: PasoBienvenida): String = when (p) {
    PasoBienvenida.IDIOMA_APLICACION -> Frases.bienvenida.explicaIdioma
    PasoBienvenida.CONTENIDO -> Frases.bienvenida.explicaContenido
    PasoBienvenida.SERVICIO ->
        Frases.bienvenida.explicaServicio(ServicioIncluido.EN_BIENVENIDA)
    PasoBienvenida.FUENTES ->
        "${TextosFuentes.QUE_SON_FUENTES} ${TextosFuentes.FUENTES_LUEGO}"
    PasoBienvenida.TRAKT ->
        Frases.bienvenida.explicaCuenta
}

/**
 * La bienvenida: cinco pasos (idioma de la aplicación, el del contenido, servicio, fuentes y Trakt o SIMKL), cada uno con «Saltar». Sale
 * sola la primera vez ([nueva]) y se repite desde Ajustes, con lo que haya puesto. [onTerminar] se llama al acabar o al saltarla; Atrás vuelve al paso anterior y, en el primero,
 * llama a [onAtrasAlPrincipio] (sin él, Atrás es el del sistema y sale de la app sin darla por vista). Trakt y SIMKL
 * se vinculan aquí mismo, con la pantalla de siempre.
 */
@Composable
fun PantallaBienvenida(
    onTerminar: () -> Unit,
    onAtrasAlPrincipio: (() -> Unit)? = null,
    nueva: Boolean = onAtrasAlPrincipio == null,
    viewModel: BienvenidaViewModel = hiltViewModel(),
    claves: ClavesViewModel = hiltViewModel(),
    idiomas: IdiomaViewModel = hiltViewModel(),
) {
    var paso by rememberSaveable { mutableStateOf(PasoBienvenida.entries.first()) }
    // El servicio que se está vinculando (Trakt o SIMKL); null si ninguno.
    var vinculando by rememberSaveable { mutableStateOf<Servicio?>(null) }
    // Un modelo por apertura (vive lo que la actividad): al crearse, sigue con el código que haya o pide otro.
    var intento by rememberSaveable { mutableIntStateOf(0) }
    val servicio by claves.servicio.collectAsStateWithLifecycle()
    val plantillas by claves.plantillas.collectAsStateWithLifecycle()
    val nombres by claves.nombres.collectAsStateWithLifecycle()
    val vinculado by viewModel.vinculado.collectAsStateWithLifecycle()
    val idiomasGuardados by idiomas.guardados.collectAsStateWithLifecycle()
    val avisoIdioma by idiomas.aviso.collectAsStateWithLifecycle()
    // Lo escrito y aún no guardado: «Siguiente» lo guarda, para no perderlo si no se pulsó «Guardar».
    var borradorClave by rememberSaveable { mutableStateOf("") }
    var borradorServicio by rememberSaveable { mutableStateOf(servicio.servicio) }
    var borradorFuentes by rememberSaveable { mutableStateOf<String?>(null) }
    val pasar = {
        borradorClave = ""
        borradorFuentes = null
        idiomas.olvidarAviso()
        paso.siguiente()?.let { paso = it } ?: onTerminar()
    }
    val avanzar: () -> Unit = avanzar@{
        // Mientras se comprueba una clave, «Siguiente» espera: al acabar, avanza solo si vale.
        if (servicio.comprobando) return@avanzar
        when (paso) {
            PasoBienvenida.IDIOMA_APLICACION -> Unit
            PasoBienvenida.CONTENIDO -> idiomas.aceptarSenalado(nueva)
            PasoBienvenida.SERVICIO -> if (borradorClave.length >= TextosFuentes.LARGO_MINIMO) {
                // Todos menos TorBox se comprueban antes de guardar: solo se pasa si la clave vale.
                claves.guardarClave(borradorServicio, borradorClave) { guardada -> if (guardada) pasar() }
                return@avanzar
            }
            PasoBienvenida.FUENTES -> {
                val b = borradorFuentes
                // Lo pegado y aún sin añadir se añade al pasar.
                if (!b.isNullOrBlank()) claves.anadirFuentes(b)
            }
            PasoBienvenida.TRAKT -> Unit
        }
        pasar()
    }

    when (vinculando) {
        Servicio.TRAKT -> {
            BackHandler { vinculando = null }
            TraktVinculacionScreen(
                onAtras = { vinculando = null },
                viewModel = hiltViewModel<TraktVinculacionViewModel>(key = "bienvenida-$intento"),
            )
            return
        }
        Servicio.SIMKL -> {
            BackHandler { vinculando = null }
            SimklVinculacionScreen(
                onAtras = { vinculando = null },
                viewModel = hiltViewModel<SimklVinculacionViewModel>(key = "bienvenida-simkl-$intento"),
            )
            return
        }
        null -> Unit
    }
    // En el primer paso, Atrás no la da por vista: la primera vez sale de la app (y vuelve a salir al abrirla);
    // repetida desde Ajustes, vuelve a la app.
    BackHandler(enabled = paso.anterior() != null || onAtrasAlPrincipio != null) {
        idiomas.olvidarAviso()
        paso.anterior()?.let { paso = it } ?: onAtrasAlPrincipio?.invoke()
    }

    Box(Modifier.fillMaxSize().background(Colores.Fondo).safeDrawingPadding().imePadding(), contentAlignment = Alignment.TopCenter) {
        Column(
            Modifier.widthIn(max = 560.dp).fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 24.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Box(Modifier.size(44.dp).clip(RoundedCornerShape(Formas.Pequeno))) {
                    Image(painterResource(R.drawable.balootv_icono_fondo), null, Modifier.fillMaxSize())
                    Image(painterResource(R.drawable.balootv_icono_glifo), null, Modifier.fillMaxSize())
                }
                Column {
                    Texto(Frases.bienvenida.configura, estilo = MaterialTheme.typography.titleMedium)
                    Texto(Frases.bienvenida.paso(paso.numero, PasoBienvenida.entries.size), color = Colores.Texto2, estilo = MaterialTheme.typography.bodySmall)
                }
            }
            Spacer(Modifier.height(4.dp))
            Texto(titulo(paso), estilo = MaterialTheme.typography.headlineSmall, modifier = Modifier.semantics { heading() })
            Texto(explicacion(paso), color = Colores.Texto2, estilo = MaterialTheme.typography.bodyLarge)
            when (paso) {
                PasoBienvenida.IDIOMA_APLICACION -> OpcionesDeIdioma(
                    IdiomaAplicacion.entries.map(Frases.ajustes::nombreIdioma), idiomasGuardados?.deLaAplicacion?.ordinal ?: -1,
                ) { idiomas.aplicacion(IdiomaAplicacion.entries[it]) }
                PasoBienvenida.CONTENIDO -> {
                    OpcionesDeIdioma(
                        IdiomaContenido.entries.map(Frases.ajustes::nombreDelContenido), idiomasGuardados?.contenidoSenalado(nueva)?.ordinal ?: -1,
                    ) { idiomas.contenido(IdiomaContenido.entries[it]) }
                    Aviso(avisoIdioma?.texto)
                }
                PasoBienvenida.SERVICIO -> BloqueClave(
                    servicio, { s, c -> claves.guardarClave(s, c) { if (it) borradorClave = "" } }, claves.borradores,
                    onBorrador = { s, c -> borradorServicio = s; borradorClave = c; claves.olvidarAviso() }, guardarPrincipal = false,
                )
                PasoBienvenida.FUENTES -> BloqueFuentes(
                    plantillas, nombres, servicio, { claves.anadirFuentes(it); borradorFuentes = null }, claves::quitarFuente, claves::nombrarFuente,
                    claves.borradores, onBorrador = { borradorFuentes = it }, guardarPrincipal = false,
                )
                PasoBienvenida.TRAKT -> {
                    val v = vinculado
                    if (v != null) {
                        Texto(v.texto, color = Colores.Texto2, estilo = MaterialTheme.typography.bodyMedium)
                    } else {
                        BotonSecundario(Frases.cuentas.vincular("Trakt"), { intento++; vinculando = Servicio.TRAKT }, Modifier.fillMaxWidth())
                        if (viewModel.simklDisponible) {
                            BotonSecundario(Frases.cuentas.vincular("SIMKL"), { intento++; vinculando = Servicio.SIMKL }, Modifier.fillMaxWidth())
                        }
                    }
                }
            }
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                if (!paso.ultimo) BotonSecundario(Frases.bienvenida.saltar, { idiomas.aceptarSenalado(nueva); onTerminar() }, Modifier.weight(1f))
                BotonPrincipal(
                    if (paso.ultimo) Frases.bienvenida.empezar else Frases.bienvenida.siguiente,
                    avanzar,
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }
}
