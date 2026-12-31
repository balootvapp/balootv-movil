package app.balootv.movil.ui.ficha

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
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
import app.balootv.cerebro.reproduccion.EnlaceElegido
import app.balootv.cerebro.reproduccion.EnlacesElegidos
import app.balootv.cerebro.textos.Escrito
import app.balootv.cerebro.textos.Frases
import app.balootv.movil.preferencias.AlmacenPreferencias
import kotlinx.coroutines.flow.first
import app.balootv.cerebro.fuentes.LineasFuente
import app.balootv.cerebro.fuentes.mostrables
import app.balootv.cerebro.fuentes.Preferencias
import app.balootv.cerebro.fuentes.Puntuado
import app.balootv.movil.reproductor.CapacidadesAparato
import app.balootv.movil.reproductor.ClaveServicio
import app.balootv.movil.reproductor.PeticionReproduccion
import app.balootv.movil.reproductor.idiomasEnUso
import androidx.compose.runtime.remember
import app.balootv.cerebro.fuentes.ListasFuentes
import app.balootv.cerebro.fuentes.VistaEnlacesAparato
import app.balootv.movil.ui.componentes.ListaDeFuentes
import app.balootv.movil.tmdb.DatosFuentes
import app.balootv.movil.ui.componentes.Hoja
import app.balootv.movil.ui.tema.LocalCatalogo
import app.balootv.movil.ui.tema.Colores
import app.balootv.movil.ui.tema.Texto
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

/**
 * «Cambiar enlace» desde la ficha (como en la tele y en Windows): la lista de enlaces antes de empezar, para
 * arrancar con el elegido. Reproducir sigue eligiendo solo, salvo con «Preguntar siempre», que abre esta misma lista.
 */
sealed interface FuentesFicha {
    data object Cerrado : FuentesFicha
    data object Buscando : FuentesFicha

    /** [recomendada]: la que pondría Reproducir (null si no pondría ninguna sola). */
    data class Lista(val fuentes: List<Puntuado>, val peticion: PeticionReproduccion, val recomendada: String?) : FuentesFicha
    data class Fallo(val escrito: Escrito) : FuentesFicha {
        val texto: String get() = escrito.texto
    }

    companion object {
        val SIN_NADA: String get() = Frases.fuentes.ningunaTiene

        /** Busca los enlaces de [p] y dice lo que hay que enseñar. */
        suspend fun buscar(motor: MotorFuentes, datos: DatosFuentes, p: PeticionReproduccion, pref: Preferencias): FuentesFicha = try {
            de(p, motor.buscar(datos.busqueda(p, pref.contenido), pref, p.bingeGroup))
        } catch (c: CancellationException) {
            throw c
        } catch (t: Throwable) {
            Fallo(Escrito { Frases.fuentes.sinPreguntar(t.message) })
        }

        /** Lo que se enseña tras buscar [p]: la lista (sin repetir la misma publicación) o por qué no hay ninguna. */
        fun de(p: PeticionReproduccion, h: Hallazgo): FuentesFicha {
            val mejor = (h.eleccion as? Eleccion.Elegido)?.mejor?.candidato?.enlace?.url
            val lista = LineasFuente.sinRepetir(h.eleccion.mostrables, mejor)
            return when {
                lista.isNotEmpty() -> Lista(lista, p, mejor)
                h.fallos.isNotEmpty() -> Fallo(Escrito { FallosFuentes.texto(h.fallos) })
                else -> Fallo(Escrito { SIN_NADA })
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
    private val enlacesElegidos: EnlacesElegidos,
) : ViewModel() {
    /** Cambia cuando se recuerda o se olvida un enlace elegido a mano. */
    val elegidos: StateFlow<Map<String, EnlaceElegido>> = enlacesElegidos.cambios

    /** «Al pulsar Reproducir» está en «Preguntar siempre». */
    val preguntar: StateFlow<Boolean> =
        almacenPreferencias.preferencias.map { it.preguntarSiempre }.stateIn(viewModelScope, SharingStarted.Eagerly, false)

    /** Si [p] se va a ver con el enlace que la persona eligió la otra vez. */
    fun conElElegido(p: PeticionReproduccion): Boolean = p.conElegido(enlacesElegidos, idiomasEnUso().contenido).recordado

    private val _estado = MutableStateFlow<FuentesFicha>(FuentesFicha.Cerrado)
    val estado: StateFlow<FuentesFicha> = _estado.asStateFlow()
    private var trabajo: Job? = null

    /** El servicio en uso, para «En TorBox» de las fuentes que no dicen el suyo. */
    fun servicio(): String = claveServicio.actual().servicio.nombre

    /** Con más de un servicio, cada fuente dice el suyo. */
    fun variosServicios(): Boolean = claveServicio.actuales().orden.size > 1

    /** Lo que se va a ver, arriba de la lista, si la ha abierto Reproducir. Null con «Cambiar enlace». */
    var titulo: String? = null
        private set

    /** Reproducir [p]: con «Preguntar siempre» se abre la lista de sus enlaces; si no, [empezar]. */
    fun reproducir(p: PeticionReproduccion, empezar: (PeticionReproduccion) -> Unit) {
        viewModelScope.launch {
            // Del disco y no de [preguntar], que recién abierta la app puede no haberse leído aún.
            if (almacenPreferencias.preferencias.first().preguntarSiempre) abrir(p, titulo = p.subtitulo ?: p.titulo) else empezar(p)
        }
    }

    fun abrir(p: PeticionReproduccion) = abrir(p, titulo = null)

    private fun abrir(p: PeticionReproduccion, titulo: String?) {
        trabajo?.cancel()
        this.titulo = titulo
        _estado.value = FuentesFicha.Buscando
        trabajo = viewModelScope.launch {
            val ajustes = almacenPreferencias.preferencias.first()
            val pref = CapacidadesAparato.preferencias(ajustes.calidadAutomatica).con(ajustes.audioAnime)
            _estado.value = FuentesFicha.buscar(motor, datosFuentes, p, pref)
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
    /** Qué se va a ver, si la abre Reproducir con «Preguntar siempre»; null, «Cambiar enlace». */
    titulo: String? = null,
    /** «Al pulsar Reproducir» está en «Preguntar siempre»: entonces Reproducir no elige solo. */
    preguntar: Boolean = false,
    onCerrar: () -> Unit,
    onElegir: (PeticionReproduccion) -> Unit,
) {
    Hoja(visible = estado != FuentesFicha.Cerrado, onCerrar = onCerrar) {
        ElegirFuente(estado, titulo ?: Frases.ficha.cambiarEnlace, servicio, variosServicios, ayuda = if (titulo != null) null else ayudaDeEnlaces(preguntar), onElegir)
    }
}

/** Encima de los enlaces de «Cambiar enlace»: qué hace Reproducir, según «Al pulsar Reproducir». */
fun ayudaDeEnlaces(preguntar: Boolean): String =
    if (preguntar) Frases.ficha.reproducirPregunta else Frases.contenido(idiomasEnUso().contenido).reproducirEligeSolo

/** Lo de dentro de esa hoja, que con «Preguntar siempre» vale también para el siguiente episodio. [ayuda]: qué hace Reproducir ([ayudaDeEnlaces]). */
@Composable
fun ColumnScope.ElegirFuente(
    estado: FuentesFicha,
    titulo: String,
    servicio: String,
    variosServicios: Boolean,
    ayuda: String?,
    onElegir: (PeticionReproduccion) -> Unit,
) {
    Texto(titulo, estilo = MaterialTheme.typography.titleLarge, modifier = Modifier.padding(bottom = 8.dp))
    when (estado) {
        FuentesFicha.Cerrado -> Unit
        FuentesFicha.Buscando -> Column(Modifier.fillMaxWidth().padding(vertical = 24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            CircularProgressIndicator(color = Colores.Texto)
            Texto(Frases.fuentes.preguntandoATusFuentes, color = Colores.Texto2, estilo = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(top = 12.dp))
        }
        is FuentesFicha.Fallo -> Texto(estado.texto, color = Colores.Texto2, estilo = MaterialTheme.typography.bodyLarge, modifier = Modifier.padding(vertical = 8.dp))
        is FuentesFicha.Lista -> {
            val lista = remember(estado, servicio, variosServicios, VistaEnlacesAparato.actual, LocalCatalogo.current) {
                ListasFuentes.de(
                    estado.fuentes, estado.recomendada, null, variosServicios, servicio, estado.peticion.anime,
                    grupoAnterior = estado.peticion.grupoDelAnterior,
                )
            }
            // Sin castellano, el aviso de la lista ya dice lo que hay: esta frase lo contradiría.
            if (ayuda != null && !lista.sinCastellano) Texto(
                ayuda,
                color = Colores.Texto2, estilo = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(bottom = 8.dp),
            )
            ListaDeFuentes(lista, onElegir = { f -> FuentesFicha.conFuente(estado.peticion, f.fuente)?.let(onElegir) })
        }
    }
}
