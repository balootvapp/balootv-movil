package app.balootv.movil.ui.ficha

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.balootv.cerebro.Hallazgo
import app.balootv.cerebro.MotorFuentes
import app.balootv.cerebro.addons.FallosFuentes
import app.balootv.cerebro.fuentes.Eleccion
import app.balootv.movil.preferencias.AlmacenPreferencias
import kotlinx.coroutines.flow.first
import app.balootv.cerebro.fuentes.LineasFuente
import app.balootv.cerebro.fuentes.mostrables
import app.balootv.cerebro.fuentes.Puntuado
import app.balootv.movil.reproductor.CapacidadesAparato
import app.balootv.movil.reproductor.ClaveServicio
import app.balootv.movil.reproductor.PeticionReproduccion
import androidx.compose.runtime.remember
import app.balootv.cerebro.fuentes.ListasFuentes
import app.balootv.cerebro.fuentes.VistaEnlacesAparato
import app.balootv.movil.ui.componentes.ListaDeFuentes
import app.balootv.movil.tmdb.DatosFuentes
import app.balootv.movil.ui.componentes.Hoja
import app.balootv.movil.ui.tema.Colores
import app.balootv.movil.ui.tema.Texto
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import javax.inject.Inject

/**
 * «Cambiar enlace» desde la ficha (como en la tele y en Windows): la lista de enlaces antes de empezar, para
 * arrancar con el elegido. Reproducir sigue eligiendo solo; esto es lo secundario.
 */
sealed interface FuentesFicha {
    data object Cerrado : FuentesFicha
    data object Buscando : FuentesFicha

    /** [recomendada]: la que pondría Reproducir (null si no pondría ninguna sola). */
    data class Lista(val fuentes: List<Puntuado>, val peticion: PeticionReproduccion, val recomendada: String?) : FuentesFicha
    data class Fallo(val texto: String) : FuentesFicha

    companion object {
        const val SIN_NADA = "Ninguna de tus fuentes tiene este título."

        /** Lo que se enseña tras buscar [p]: la lista (sin repetir la misma publicación) o por qué no hay ninguna. */
        fun de(p: PeticionReproduccion, h: Hallazgo): FuentesFicha {
            val mejor = (h.eleccion as? Eleccion.Elegido)?.mejor?.candidato?.enlace?.url
            val lista = LineasFuente.sinRepetir(h.eleccion.mostrables, mejor)
            return when {
                lista.isNotEmpty() -> Lista(lista, p, mejor)
                h.fallos.isNotEmpty() -> Fallo(FallosFuentes.texto(h.fallos))
                else -> Fallo(SIN_NADA)
            }
        }

        /**
         * La petición para arrancar con [f]: la misma, con su enlace (el reproductor no busca otra), y lo que dice de
         * ella su publicación (para la línea de arriba y los subtítulos). Null si la fuente no trae enlace.
         */
        fun conFuente(p: PeticionReproduccion, f: Puntuado): PeticionReproduccion? {
            val url = f.candidato.enlace?.url ?: return null
            return p.copy(urlAddon = url, textoFuente = f.candidato.texto, bingeGroup = f.candidato.bingeGroup ?: p.bingeGroup)
        }
    }
}

@HiltViewModel
class FuentesFichaViewModel @Inject constructor(
    private val motor: MotorFuentes,
    private val datosFuentes: DatosFuentes,
    private val claveServicio: ClaveServicio,
    private val almacenPreferencias: AlmacenPreferencias,
) : ViewModel() {
    private val _estado = MutableStateFlow<FuentesFicha>(FuentesFicha.Cerrado)
    val estado: StateFlow<FuentesFicha> = _estado.asStateFlow()
    private var trabajo: Job? = null

    /** El servicio en uso, para «En TorBox» de las fuentes que no dicen el suyo. */
    fun servicio(): String = claveServicio.actual().servicio.nombre

    /** Con más de un servicio, cada fuente dice el suyo. */
    fun variosServicios(): Boolean = claveServicio.actuales().orden.size > 1

    fun abrir(p: PeticionReproduccion) {
        trabajo?.cancel()
        _estado.value = FuentesFicha.Buscando
        trabajo = viewModelScope.launch {
            val h = try {
                val ajustes = almacenPreferencias.preferencias.first()
                motor.buscar(datosFuentes.busqueda(p), CapacidadesAparato.preferencias(ajustes.calidadAutomatica).con(ajustes.audioAnime), p.bingeGroup)
            } catch (c: CancellationException) {
                throw c
            } catch (t: Throwable) {
                _estado.value = FuentesFicha.Fallo("No se pudo preguntar a las fuentes (${t.message ?: "sin conexión"}).")
                return@launch
            }
            _estado.value = FuentesFicha.de(p, h)
        }
    }

    fun cerrar() {
        trabajo?.cancel()
        _estado.value = FuentesFicha.Cerrado
    }
}

/** La hoja: buscando, la lista por grupos (arriba la que pondría Reproducir) o por qué no hay ninguna. */
@Composable
fun HojaFuentesFicha(
    estado: FuentesFicha,
    servicio: String,
    variosServicios: Boolean,
    onCerrar: () -> Unit,
    onElegir: (PeticionReproduccion) -> Unit,
) {
    Hoja(visible = estado != FuentesFicha.Cerrado, onCerrar = onCerrar) {
        Texto("Cambiar enlace", estilo = MaterialTheme.typography.titleLarge, modifier = Modifier.padding(bottom = 8.dp))
        when (estado) {
            FuentesFicha.Cerrado -> Unit
            FuentesFicha.Buscando -> Column(Modifier.fillMaxWidth().padding(vertical = 24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                CircularProgressIndicator(color = Colores.Texto)
                Texto("Preguntando a tus fuentes…", color = Colores.Texto2, estilo = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(top = 12.dp))
            }
            is FuentesFicha.Fallo -> Texto(estado.texto, color = Colores.Texto2, estilo = MaterialTheme.typography.bodyLarge, modifier = Modifier.padding(vertical = 8.dp))
            is FuentesFicha.Lista -> {
                val lista = remember(estado, servicio, variosServicios, VistaEnlacesAparato.actual) {
                    ListasFuentes.de(
                        estado.fuentes, estado.recomendada, null, variosServicios, servicio, estado.peticion.anime,
                        grupoAnterior = estado.peticion.grupoDelAnterior,
                    )
                }
                // Sin castellano, el aviso de la lista ya dice lo que hay: esta frase lo contradiría.
                if (!lista.sinCastellano) Texto(
                    "Reproducir elige solo el mejor en castellano. Aquí puedes empezar con el que quieras.",
                    color = Colores.Texto2, estilo = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(bottom = 8.dp),
                )
                ListaDeFuentes(lista, onElegir = { f -> FuentesFicha.conFuente(estado.peticion, f.fuente)?.let(onElegir) })
            }
        }
    }
}
