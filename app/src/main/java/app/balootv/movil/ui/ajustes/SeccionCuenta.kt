package app.balootv.movil.ui.ajustes

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.balootv.cerebro.ajustes.ResumenAjustes
import app.balootv.cerebro.textos.Frases
import app.balootv.movil.ui.componentes.BotonPrincipal
import app.balootv.movil.ui.componentes.BotonSecundario
import app.balootv.movil.ui.componentes.Esqueleto
import app.balootv.movil.ui.tema.Colores
import app.balootv.movil.ui.tema.Formas
import app.balootv.movil.ui.tema.Texto
import kotlinx.coroutines.delay

/**
 * Ajustes › Cuenta: Trakt y SIMKL (una a la vez; la vinculada, primero), los límites de Trakt y «Desvincular». Debajo,
 * solo si hay algo, «Quitadas de Seguir viendo» y «Sin subir», que abren su lista.
 */
@Composable
fun ColumnScope.SeccionCuenta(acciones: AccionesAjustes, viewModel: AjustesViewModel = hiltViewModel()) {
    val estado by viewModel.estado.collectAsStateWithLifecycle()
    val conSimkl = estado.simkl is EstadoSimkl.Vinculada || estado.simkl is EstadoSimkl.Caducada
    val conTrakt = estado.trakt is EstadoTrakt.Vinculada || estado.trakt is EstadoTrakt.Caducada
    val servicio = if (conSimkl) "SIMKL" else "Trakt"

    ExplicacionAjustes(Frases.cuentas.explica)
    val trakt: @Composable () -> Unit = {
        GrupoAjustes("Trakt") {
            Bloque {
                Trakt(estado.trakt, conSimkl, acciones.onVincular, viewModel::desvincular)
                if (!conSimkl) AvisoDescartadas(estado.avisoVinculacion?.texto, viewModel::avisoVisto)
                // Sin sesión, Trakt respondería 401 a todo. Solo en la de depuración.
                if (estado.puedeGrabar && estado.trakt is EstadoTrakt.Vinculada) {
                    BotonSecundario(Frases.cuentas.guardarRespuestas, viewModel::grabarRespuestas, Modifier.fillMaxWidth().padding(top = 6.dp))
                    estado.grabacion?.let { Texto(it.texto, color = Colores.Texto2, estilo = MaterialTheme.typography.bodyMedium) }
                }
            }
        }
    }
    val simkl: @Composable () -> Unit = {
        GrupoAjustes("SIMKL") {
            Bloque {
                Simkl(estado.simkl, conTrakt, acciones.onVincularSimkl, viewModel::desvincularSimkl)
                if (conSimkl) AvisoDescartadas(estado.avisoVinculacion?.texto, viewModel::avisoVisto)
            }
        }
    }
    if (conSimkl) { simkl(); trakt() } else { trakt(); simkl() }

    val ocultas = estado.ocultas
    val verQuitadas = ResumenAjustes.verQuitadas(estado.trakt is EstadoTrakt.Vinculada && !conSimkl, ocultas.series?.size, ocultas.error)
    val verSinSubir = ResumenAjustes.verSinSubir(estado.aparcadas.size)
    if (verQuitadas || verSinSubir) {
        GrupoAjustes {
            if (verQuitadas) {
                FilaAjuste(
                    PaginaAjustes.QUITADAS.titulo,
                    if (ocultas.error) Frases.cuentas.sinLeerQuitadas else Frases.cuentas.porSiDevuelves,
                    onClick = { acciones.onAbrir(PaginaAjustes.QUITADAS) },
                    final = { Numero(ocultas.series?.size) },
                )
            }
            if (verQuitadas && verSinSubir) SeparadorAjustes(conIcono = false)
            if (verSinSubir) {
                FilaAjuste(
                    PaginaAjustes.SIN_SUBIR.titulo,
                    ResumenAjustes.explicaSinSubir(servicio),
                    onClick = { acciones.onAbrir(PaginaAjustes.SIN_SUBIR) },
                    final = { Numero(estado.aparcadas.size) },
                )
            }
        }
    }
}

/** El número a la derecha de una fila, con la flecha. */
@Composable
private fun Numero(n: Int?) {
    Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
        n?.let { Texto(it.toString(), color = Colores.Texto2, estilo = MaterialTheme.typography.bodyLarge) }
        app.balootv.movil.ui.componentes.Icono(app.balootv.movil.ui.componentes.Iconos.Ir, null, color = Colores.Texto3)
    }
}

/** El contenido de un grupo que no son filas (texto y botones), con el margen de las filas. */
@Composable
internal fun Bloque(contenido: @Composable ColumnScope.() -> Unit) {
    Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp), content = contenido)
}

@Composable
private fun AvisoDescartadas(aviso: String?, onVisto: () -> Unit) {
    aviso ?: return
    Texto(aviso, color = Colores.Texto2, estilo = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(top = 8.dp))
    BotonSecundario(Frases.novedades.entendido, onVisto, Modifier.fillMaxWidth().padding(top = 4.dp))
}

@Composable
private fun Trakt(trakt: EstadoTrakt?, conSimkl: Boolean, onVincular: () -> Unit, onDesvincular: () -> Unit) {
    when (trakt) {
        null -> {
            Esqueleto(RoundedCornerShape(Formas.Marca), Modifier.fillMaxWidth(0.5f).height(22.dp))
            Esqueleto(RoundedCornerShape(Formas.Marca), Modifier.fillMaxWidth(0.8f).height(18.dp))
        }
        EstadoTrakt.SinVincular -> {
            Texto(Frases.ajustes.sinVincular)
            Texto(
                if (conSimkl) Frases.cuentas.usasSimkl
                else Frases.cuentas.vinculaTrakt,
                color = Colores.Texto2, estilo = MaterialTheme.typography.bodyMedium,
            )
            if (conSimkl) BotonSecundario(Frases.cuentas.vincular("Trakt"), onVincular, Modifier.fillMaxWidth().padding(top = 6.dp))
            else BotonPrincipal(Frases.cuentas.vincular("Trakt"), onVincular, modifier = Modifier.fillMaxWidth().padding(top = 6.dp))
        }
        is EstadoTrakt.Caducada -> {
            Texto(trakt.usuario.ifBlank { "Trakt" }, fontWeight = FontWeight.SemiBold)
            Texto(Frases.cuentas.sesionCerrada("Trakt"), color = Colores.Texto2, estilo = MaterialTheme.typography.bodyMedium)
            BotonPrincipal(Frases.cuentas.vincularOtraVez, onVincular, modifier = Modifier.fillMaxWidth().padding(top = 6.dp))
        }
        is EstadoTrakt.Vinculada -> {
            Texto(trakt.usuario.ifBlank { Frases.ajustes.cuentaVinculada }, fontWeight = FontWeight.SemiBold)
            Texto(trakt.limites?.resumen() ?: Frases.cuentas.limitesSinLeer, color = Colores.Texto2, estilo = MaterialTheme.typography.bodyMedium)
            Desvincular("Trakt", onDesvincular)
        }
    }
}

/** SIMKL, como Trakt (sin límites que enseñar). Sin su identificador al compilar, solo lo dice. */
@Composable
private fun Simkl(simkl: EstadoSimkl?, conTrakt: Boolean, onVincular: () -> Unit, onDesvincular: () -> Unit) {
    when (simkl) {
        null -> Esqueleto(RoundedCornerShape(Formas.Marca), Modifier.fillMaxWidth(0.5f).height(22.dp))
        EstadoSimkl.NoDisponible ->
            Texto(Frases.cuentas.simklNoDisponible, color = Colores.Texto2, estilo = MaterialTheme.typography.bodyMedium)
        EstadoSimkl.SinVincular -> {
            Texto(Frases.ajustes.sinVincular)
            Texto(
                if (conTrakt) Frases.cuentas.usasTrakt
                else Frases.cuentas.otraOpcion,
                color = Colores.Texto2, estilo = MaterialTheme.typography.bodyMedium,
            )
            BotonSecundario(Frases.cuentas.vincular("SIMKL"), onVincular, Modifier.fillMaxWidth().padding(top = 6.dp))
        }
        is EstadoSimkl.Caducada -> {
            Texto(simkl.usuario.ifBlank { "SIMKL" }, fontWeight = FontWeight.SemiBold)
            Texto(Frases.cuentas.sesionCerrada("SIMKL"), color = Colores.Texto2, estilo = MaterialTheme.typography.bodyMedium)
            BotonPrincipal(Frases.cuentas.vincularOtraVez, onVincular, modifier = Modifier.fillMaxWidth().padding(top = 6.dp))
        }
        is EstadoSimkl.Vinculada -> {
            Texto(simkl.usuario.ifBlank { Frases.ajustes.cuentaVinculada }, fontWeight = FontWeight.SemiBold)
            Desvincular("SIMKL", onDesvincular)
        }
    }
}

/** Dos toques: el primero pide confirmación durante 3 s. Solo en este aparato; la cuenta del servicio no cambia. */
@Composable
internal fun Desvincular(servicio: String, onDesvincular: () -> Unit) {
    DosToques(Frases.ajustes.desvincular, Frases.cuentas.otraVezParaDesvincular, onDesvincular)
    Texto(Frases.cuentas.soloEsteDispositivo(servicio), color = Colores.Texto3, estilo = MaterialTheme.typography.bodySmall)
}

/** Un botón que pide un segundo toque en 3 s antes de hacer algo que no se deshace solo (desvincular, quitar). */
@Composable
internal fun DosToques(texto: String, confirmar: String, onHacer: () -> Unit, modifier: Modifier = Modifier.fillMaxWidth().padding(top = 6.dp)) {
    var pidiendo by remember { mutableStateOf(false) }
    LaunchedEffect(pidiendo) {
        if (pidiendo) {
            delay(3_000)
            pidiendo = false
        }
    }
    if (pidiendo) {
        BotonPrincipal(confirmar, { pidiendo = false; onHacer() }, modifier = modifier)
    } else {
        BotonSecundario(texto, { pidiendo = true }, modifier)
    }
}

/** Ajustes › Cuenta › Quitadas de Seguir viendo: las series quitadas en Trakt (aquí o en otra app), con «Devolver». */
@Composable
fun ColumnScope.SeccionQuitadas(viewModel: AjustesViewModel = hiltViewModel()) {
    val estado by viewModel.estado.collectAsStateWithLifecycle()
    val ocultas = estado.ocultas
    val series = ocultas.series
    when {
        estado.trakt !is EstadoTrakt.Vinculada -> ExplicacionAjustes(Frases.cuentas.vinculaParaQuitadas)
        ocultas.error -> GrupoAjustes {
            Bloque {
                Texto(Frases.cuentas.sinQuitadas, color = Colores.Texto2, estilo = MaterialTheme.typography.bodyMedium)
                BotonSecundario(Frases.cuentas.reintentar, viewModel::leerOcultas, Modifier.fillMaxWidth().padding(top = 6.dp))
            }
        }
        series == null -> GrupoAjustes {
            Bloque {
                Esqueleto(RoundedCornerShape(Formas.Marca), Modifier.fillMaxWidth(0.6f).height(20.dp))
                Esqueleto(RoundedCornerShape(Formas.Marca), Modifier.fillMaxWidth(0.4f).height(20.dp))
            }
        }
        series.isEmpty() -> ExplicacionAjustes(Frases.cuentas.nadaQuitado)
        else -> {
            ExplicacionAjustes(Frases.cuentas.explicaQuitadas)
            GrupoAjustes {
                series.forEachIndexed { i, serie ->
                    if (i > 0) SeparadorAjustes(conIcono = false)
                    FilaAjuste(
                        serie.titulo + (serie.anio?.let { " ($it)" } ?: ""),
                        final = {
                            BotonSecundario(Frases.cuentas.devolver, { viewModel.devolver(serie) }, Modifier.semantics { contentDescription = Frases.cuentas.devolverla(serie.titulo) })
                        },
                    )
                }
            }
        }
    }
}

/** Ajustes › Cuenta › Sin subir: los cambios que el servicio no ha admitido varias veces, para reintentar o descartar. */
@Composable
fun ColumnScope.SeccionSinSubir(viewModel: AjustesViewModel = hiltViewModel()) {
    val estado by viewModel.estado.collectAsStateWithLifecycle()
    val servicio = if (estado.simkl is EstadoSimkl.Vinculada || estado.simkl is EstadoSimkl.Caducada) "SIMKL" else "Trakt"
    if (estado.aparcadas.isEmpty()) {
        ExplicacionAjustes(Frases.cuentas.nadaPendiente(servicio))
        return
    }
    ExplicacionAjustes(Frases.cuentas.explicaNoAdmitidos(servicio))
    GrupoAjustes {
        estado.aparcadas.forEachIndexed { i, a ->
            if (i > 0) SeparadorAjustes(conIcono = false)
            Bloque {
                Texto(a.que, fontWeight = FontWeight.SemiBold)
                Texto(a.motivo, color = Colores.Texto2, estilo = MaterialTheme.typography.bodyMedium)
                Row(Modifier.padding(top = 4.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    // Con TalkBack, cada botón dice de qué es: hay uno por cada cambio.
                    BotonSecundario(Frases.cuentas.reintentar, { viewModel.reintentarAparcada(a.id) }, Modifier.weight(1f).semantics { contentDescription = Frases.cuentas.reintentarEste(a.que) })
                    BotonSecundario(Frases.cuentas.descartar, { viewModel.descartarAparcada(a.id) }, Modifier.weight(1f).semantics { contentDescription = Frases.cuentas.descartarEste(a.que) })
                }
            }
        }
    }
}
