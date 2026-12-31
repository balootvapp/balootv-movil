package app.balootv.movil.trakt

import app.balootv.movil.dominio.EpisodioVisto
import app.balootv.movil.dominio.TarjetaSeguir
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import javax.inject.Inject
import javax.inject.Singleton

/**
 * El siguiente de cada serie que Inicio ha encontrado (C8), por `Titulo.clave` y lo visto de donde sale. Lo busca
 * Inicio y lo mira la hoja para ofrecer «Quitar de Seguir viendo». Solo en memoria: al abrir la app se vuelve a buscar.
 */
@Singleton
class SiguientesEncontrados @Inject constructor() {
    private val _porVisto = MutableStateFlow<Map<Pair<String, EpisodioVisto>, TarjetaSeguir.Siguiente>>(emptyMap())
    val porVisto: StateFlow<Map<Pair<String, EpisodioVisto>, TarjetaSeguir.Siguiente>> = _porVisto.asStateFlow()

    fun anotar(visto: Pair<String, EpisodioVisto>, tarjeta: TarjetaSeguir.Siguiente) = _porVisto.update { it + (visto to tarjeta) }
}
