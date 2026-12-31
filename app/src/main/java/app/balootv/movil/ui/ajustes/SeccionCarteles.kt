package app.balootv.movil.ui.ajustes

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.balootv.cerebro.carteles.AcabadoCartel
import app.balootv.cerebro.carteles.ArteCartel
import app.balootv.cerebro.carteles.AspectoCartel
import app.balootv.cerebro.carteles.CartelesGuardados
import app.balootv.cerebro.carteles.EjemploCartel
import app.balootv.cerebro.carteles.EscalaNotas
import app.balootv.cerebro.carteles.EstiloCartel
import app.balootv.cerebro.carteles.EtiquetaCartel
import app.balootv.cerebro.carteles.FondoCartel
import app.balootv.cerebro.carteles.FormaNotas
import app.balootv.cerebro.carteles.GeneroEnCartel
import app.balootv.cerebro.carteles.LetraCartel
import app.balootv.cerebro.carteles.NotaEnCartel
import app.balootv.cerebro.carteles.OpcionesCarteles
import app.balootv.cerebro.carteles.ReglaCarteles
import app.balootv.cerebro.carteles.SitioNota
import app.balootv.cerebro.carteles.TamanoCartel
import app.balootv.cerebro.carteles.TextosCarteles
import app.balootv.cerebro.carteles.TipoLetraCartel
import app.balootv.cerebro.carteles.VistoEnCartel
import app.balootv.cerebro.nota.EstadoMdblist
import app.balootv.cerebro.nota.WebNota
import app.balootv.cerebro.textos.Frases
import app.balootv.movil.ui.componentes.BotonPrincipal
import app.balootv.movil.ui.componentes.BotonSecundario
import app.balootv.movil.ui.componentes.Campo
import app.balootv.movil.ui.componentes.Icono
import app.balootv.movil.ui.componentes.Iconos
import app.balootv.movil.ui.tema.Colores
import app.balootv.movil.ui.tema.Texto
import kotlinx.coroutines.delay

/**
 * Ajustes › Catálogo › «Carteles»: el estilo, sus diseños y retoques, el tamaño de los carteles y de su letra, qué
 * datos llevan (con las notas y las etiquetas en su página) y sus marcas. Cada cosa se guarda al elegirla y se ve al
 * momento en el cartel grande de arriba y en toda la app. Lo que con la combinación puesta no se puede cambiar se queda
 * sin menú y dice por qué ([ReglaCarteles]); lo elegido no se pierde. «Restablecer» pide un segundo toque y no borra
 * los diseños guardados.
 */
@Composable
fun ColumnScope.SeccionCarteles(acciones: AccionesAjustes, viewModel: PreferenciasViewModel = hiltViewModel(), previa: VistaPreviaViewModel = hiltViewModel()) {
    val prefs by viewModel.preferencias.collectAsStateWithLifecycle()
    val estadoMdblist by previa.estadoMdblist.collectAsStateWithLifecycle()
    val g = prefs.carteles
    val o = g.actual
    val ejemplo = LocalVistaPrevia.current
    var restablecidos by remember { mutableStateOf(false) }
    val cambiar: (EjemploCartel, (OpcionesCarteles) -> OpcionesCarteles) -> Unit = { caso, cambio ->
        restablecidos = false
        ejemplo?.caso = caso
        viewModel.cambiarCarteles(cambio)
    }
    val ver: (EjemploCartel) -> () -> Unit = { caso -> { ejemplo?.caso = caso } }

    ExplicacionAjustes(TextosCarteles.CARTELES)
    GrupoAjustes {
        FilaConMenu(
            TextosCarteles.N_ESTILO, o.resumenEstilo, null, EstiloCartel.entries.map { it.nombre }, o.estilo.ordinal,
            { restablecidos = false; ejemplo?.caso = EjemploCartel.SIN_EMPEZAR; viewModel.estiloDeCarteles(EstiloCartel.entries[it]) },
            ayuda = o.estilo.descripcion, onAbrir = ver(EjemploCartel.SIN_EMPEZAR),
        )
        SeparadorAjustes(conIcono = false)
        FilaQueAbre(TextosCarteles.N_DISENOS, g.resumen, TextosCarteles.DISENOS) { acciones.onAbrir(PaginaAjustes.CARTELES_DISENOS) }
        SeparadorAjustes(conIcono = false)
        val nadaQueRetocar = ReglaCarteles.retocarApagado(o)
        FilaQueAbre(
            TextosCarteles.N_RETOCAR, nadaQueRetocar ?: o.resumenRetoques, TextosCarteles.RETOCAR,
            onClick = if (nadaQueRetocar == null) ({ acciones.onAbrir(PaginaAjustes.CARTELES_RETOCAR) }) else null,
        )
        SeparadorAjustes(conIcono = false)
        FilaConMenu(
            TextosCarteles.N_TAMANO, o.tamano.nombre, null, TamanoCartel.entries.map { it.nombre }, o.tamano.ordinal,
            { i -> cambiar(EjemploCartel.SIN_EMPEZAR) { it.copy(tamano = TamanoCartel.entries[i]) } }, ayuda = TextosCarteles.TAMANO,
        )
        SeparadorAjustes(conIcono = false)
        FilaQueSeApaga(
            TextosCarteles.N_LETRA, ReglaCarteles.letraApagada(o), o.letra.nombre, LetraCartel.entries.map { it.nombre }, o.letra.ordinal,
            TextosCarteles.letra(o), ver(EjemploCartel.LETRA),
        ) { i -> cambiar(EjemploCartel.LETRA) { it.copy(letra = LetraCartel.entries[i]) } }
    }
    GrupoAjustes(TextosCarteles.N_DATOS) {
        FilaQueSeApaga(
            TextosCarteles.N_CARTEL, ReglaCarteles.cartelApagado(o), o.arte.nombre, ArteCartel.entries.map { it.nombre }, o.arte.ordinal,
            TextosCarteles.cartel(o), ver(EjemploCartel.SIN_EMPEZAR),
        ) { i -> cambiar(EjemploCartel.SIN_EMPEZAR) { it.copy(aspecto = it.aspecto.copy(arte = ArteCartel.entries[i])) } }
        SeparadorAjustes(conIcono = false)
        FilaConMenu(
            TextosCarteles.N_GENERO, o.aspecto.genero.nombre, null, GeneroEnCartel.entries.map { it.nombre }, o.aspecto.genero.ordinal,
            // Con un género largo, para que se vea qué hace «Abreviado».
            { i -> cambiar(EjemploCartel.GENERO_LARGO) { it.copy(aspecto = it.aspecto.copy(genero = GeneroEnCartel.entries[i])) } },
            ayuda = TextosCarteles.GENERO, onAbrir = ver(EjemploCartel.GENERO_LARGO),
        )
        SeparadorAjustes(conIcono = false)
        FilaInterruptor(TextosCarteles.N_ANO, TextosCarteles.ANO, o.aspecto.ano) { si -> cambiar(EjemploCartel.SIN_EMPEZAR) { it.copy(aspecto = it.aspecto.copy(ano = si)) } }
        SeparadorAjustes(conIcono = false)
        FilaQueAbre(TextosCarteles.N_NOTAS, o.resumenNotas(estadoMdblist != EstadoMdblist.SIN_CLAVE), TextosCarteles.NOTAS) { acciones.onAbrir(PaginaAjustes.CARTELES_NOTAS) }
        SeparadorAjustes(conIcono = false)
        FilaQueAbre(TextosCarteles.N_ETIQUETAS, o.resumenEtiquetas, TextosCarteles.ETIQUETAS) { acciones.onAbrir(PaginaAjustes.CARTELES_ETIQUETAS) }
    }
    GrupoAjustes(TextosCarteles.N_MARCAS) {
        FilaInterruptor(TextosCarteles.N_PLATAFORMA, TextosCarteles.PLATAFORMA, o.plataforma) { si -> cambiar(EjemploCartel.SIN_EMPEZAR) { it.copy(plataforma = si) } }
        SeparadorAjustes(conIcono = false)
        FilaInterruptor(TextosCarteles.N_PROGRESO, TextosCarteles.POR_DONDE_VAS, o.porDondeVas) { si -> cambiar(EjemploCartel.A_MEDIAS) { it.copy(porDondeVas = si) } }
        SeparadorAjustes(conIcono = false)
        FilaInterruptor(TextosCarteles.N_MI_LISTA, TextosCarteles.MI_LISTA, o.enMiLista) { si -> cambiar(EjemploCartel.EN_MI_LISTA) { it.copy(enMiLista = si) } }
        SeparadorAjustes(conIcono = false)
        FilaConMenu(
            TextosCarteles.N_VISTO, o.visto.nombre, null, VistoEnCartel.entries.map { it.nombre }, o.visto.ordinal,
            { i -> cambiar(EjemploCartel.VISTO) { it.copy(visto = VistoEnCartel.entries[i]) } }, ayuda = TextosCarteles.VISTO, onAbrir = ver(EjemploCartel.VISTO),
        )
    }
    DosToques(TextosCarteles.N_RESTABLECER, TextosCarteles.confirmarRestablecer(tactil = true), {
        viewModel.restablecerCarteles()
        ejemplo?.caso = EjemploCartel.SIN_EMPEZAR
        restablecidos = true
    })
    Texto(TextosCarteles.RESTABLECER, color = Colores.Texto3, estilo = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(horizontal = 4.dp))
    if (restablecidos) AvisoCarteles(TextosCarteles.RESTABLECIDOS)
}

/** «Carteles» › «Notas»: qué nota se ve, cómo va la de cada web, «Tus webs» y la clave de MDBList que trae las demás. */
@Composable
fun ColumnScope.SeccionNotasCarteles(acciones: AccionesAjustes, viewModel: PreferenciasViewModel = hiltViewModel(), previa: VistaPreviaViewModel = hiltViewModel()) {
    val prefs by viewModel.preferencias.collectAsStateWithLifecycle()
    val estado by previa.estadoMdblist.collectAsStateWithLifecycle()
    val o = prefs.carteles.actual
    val conClave = estado != EstadoMdblist.SIN_CLAVE
    val cambiar = viewModel::cambiarCarteles

    ExplicacionAjustes(TextosCarteles.NOTAS)
    GrupoAjustes {
        FilaConMenu(
            TextosCarteles.N_QUE_NOTA, o.aspecto.nota.nombre, null, NotaEnCartel.entries.map { it.nombre }, o.aspecto.nota.ordinal,
            { i -> cambiar { it.copy(aspecto = it.aspecto.copy(nota = NotaEnCartel.entries[i])) } }, ayuda = TextosCarteles.nota(o.aspecto.nota),
        )
    }
    GrupoAjustes(TextosCarteles.N_CADA_WEB) {
        FilaQueSeApaga(
            TextosCarteles.N_SITIO, ReglaCarteles.sitioApagado(o), o.aspecto.sitioNotas.nombre, SitioNota.ELEGIBLES.map { it.nombre },
            SitioNota.ELEGIBLES.indexOf(o.aspecto.sitioNotas), TextosCarteles.sitioNotas(o.aspecto.sitioNotas),
        ) { i -> cambiar { it.copy(aspecto = it.aspecto.copy(sitioNotas = SitioNota.ELEGIBLES[i])) } }
        SeparadorAjustes(conIcono = false)
        val formas = FormaNotas.de(o.aspecto.sitioNotas)
        FilaQueSeApaga(
            TextosCarteles.N_FORMA, ReglaCarteles.formaNotasApagada(o), o.formaNotas.nombre, formas.map { it.nombre }, formas.indexOf(o.formaNotas),
            TextosCarteles.formaNotas(o),
        ) { i -> cambiar { it.copy(aspecto = it.aspecto.copy(formaNotas = formas[i])) } }
        SeparadorAjustes(conIcono = false)
        FilaQueSeApaga(
            TextosCarteles.N_ESCALA, ReglaCarteles.sitioApagado(o), o.escala.nombre, EscalaNotas.entries.map { it.nombre }, o.escala.ordinal,
            TextosCarteles.ESCALA,
        ) { i -> cambiar { it.copy(escala = EscalaNotas.entries[i]) } }
    }
    GrupoAjustes(TextosCarteles.N_TUS_WEBS) {
        val enUso = o.websEnUso(conClave)
        WebNota.entries.forEach { w ->
            val porque = ReglaCarteles.webApagada(o, w, conClave)
            val ayuda = TextosCarteles.web(o, w, conClave)
            if (porque == ReglaCarteles.SIN_CLAVE) {
                // La explicación diría lo mismo: basta con el motivo.
                FilaAjuste(w.nombre, porque)
            } else if (porque != null) {
                FilaAjuste(w.nombre, ayuda, valorArriba = true, final = { Texto(porque, color = Colores.Texto3, estilo = MaterialTheme.typography.bodyMedium, maxLines = 2) })
            } else {
                val siCabe = o.aspecto.nota == NotaEnCartel.CADA && enUso.indexOf(w) >= o.maximoNotas
                FilaInterruptor(w.nombre, if (siCabe) "${TextosCarteles.SI_CABE} · $ayuda" else ayuda, w in o.webs) { si ->
                    cambiar { it.copy(webs = if (si) it.webs + w else it.webs - w) }
                }
            }
            SeparadorAjustes(conIcono = false)
        }
        FilaQueAbre(
            if (conClave) TextosCarteles.N_MDBLIST else TextosCarteles.N_MAS_WEBS, TextosCarteles.valorMdblist(estado),
            TextosCarteles.estadoMdblist(estado) ?: if (conClave) TextosCarteles.CLAVE else TextosCarteles.MAS_WEBS,
        ) { acciones.onAbrir(PaginaAjustes.CARTELES_MDBLIST) }
    }
}

/**
 * «Notas» › la clave gratuita de MDBList: se pega, se comprueba antes de guardarla y se guarda cifrada. Nunca se enseña.
 * Quitarla pide un segundo toque.
 */
@Composable
fun ColumnScope.SeccionClaveMdblist(previa: VistaPreviaViewModel = hiltViewModel()) {
    val estado by previa.estadoMdblist.collectAsStateWithLifecycle()
    val conClave = estado != EstadoMdblist.SIN_CLAVE
    var escrita by rememberSaveable { mutableStateOf("") }
    var comprobando by remember { mutableStateOf(false) }
    var motivo by remember { mutableStateOf<String?>(null) }
    var aviso by remember { mutableStateOf<String?>(null) }
    val guardar = {
        if (!comprobando && escrita.isNotBlank()) {
            comprobando = true
            motivo = null
            aviso = null
            previa.probarClave(escrita) { porque ->
                comprobando = false
                motivo = porque
                if (porque == null) { escrita = ""; aviso = TextosCarteles.CLAVE_GUARDADA }
            }
        }
    }
    ExplicacionAjustes(if (conClave) TextosCarteles.CLAVE else TextosCarteles.MAS_WEBS)
    TextosCarteles.estadoMdblist(estado)?.let { Texto(it, color = Colores.Texto, estilo = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(horizontal = 4.dp)) }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Campo(
            escrita, { escrita = it.trim(); motivo = null }, TextosCarteles.PISTA_CLAVE,
            capitalizacion = KeyboardCapitalization.None, teclado = KeyboardType.Password, oculto = PasswordVisualTransformation(), onListo = { guardar() },
        )
        if (conClave) Texto(TextosCarteles.CAMBIAR_CLAVE, color = Colores.Texto3, estilo = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(horizontal = 4.dp))
        motivo?.let { Texto(it, color = Colores.Texto, estilo = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(horizontal = 4.dp).semantics { liveRegion = LiveRegionMode.Polite }) }
        BotonPrincipal(
            if (comprobando) TextosCarteles.COMPROBANDO else TextosCarteles.GUARDAR, { guardar() },
            habilitado = !comprobando && escrita.isNotBlank(), modifier = Modifier.fillMaxWidth(),
        )
    }
    aviso?.let { AvisoCarteles(it) }
    if (conClave) {
        Column {
            DosToques(TextosCarteles.N_QUITAR_CLAVE, TextosCarteles.confirmarQuitarClave(tactil = true), {
                previa.quitarClave { aviso = TextosCarteles.CLAVE_QUITADA }
            })
            Texto(TextosCarteles.QUITAR_CLAVE, color = Colores.Texto3, estilo = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(start = 4.dp, end = 4.dp, top = 8.dp))
        }
    }
}

/** «Carteles» › «Etiquetas»: los avisos de arriba del cartel. Al tocar una, el cartel grande pasa a un título que la lleva. */
@Composable
fun ColumnScope.SeccionEtiquetasCarteles(viewModel: PreferenciasViewModel = hiltViewModel()) {
    val prefs by viewModel.preferencias.collectAsStateWithLifecycle()
    val o = prefs.carteles.actual
    val ejemplo = LocalVistaPrevia.current
    // Al entrar, un título recién salido: es en el que antes se ve una etiqueta.
    LaunchedEffect(Unit) { ejemplo?.caso = EjemploCartel.NOVEDAD }
    ExplicacionAjustes(TextosCarteles.ETIQUETAS)
    GrupoAjustes {
        FilaInterruptor(TextosCarteles.N_NOVEDADES, TextosCarteles.NOVEDADES, o.novedades) { si ->
            ejemplo?.caso = EjemploCartel.NOVEDAD
            viewModel.cambiarCarteles { it.copy(novedades = si) }
        }
        SeparadorAjustes(conIcono = false)
        FilaInterruptor(TextosCarteles.N_PREMIOS, TextosCarteles.PREMIOS, o.premios) { si ->
            ejemplo?.caso = EjemploCartel.PREMIO
            viewModel.cambiarCarteles { it.copy(premios = si) }
        }
        SeparadorAjustes(conIcono = false)
        FilaInterruptor(EtiquetaCartel.PROXIMAMENTE.nombre, TextosCarteles.POR_SALIR, o.proximamente) { si ->
            ejemplo?.caso = EjemploCartel.POR_SALIR
            viewModel.cambiarCarteles { it.copy(proximamente = si) }
        }
    }
}

/** «Carteles» › «Retocar el estilo»: el fondo, la letra, la forma, el acabado y el color del estilo puesto, y la vuelta a como viene. */
@Composable
fun ColumnScope.SeccionRetocarCarteles(viewModel: PreferenciasViewModel = hiltViewModel()) {
    val prefs by viewModel.preferencias.collectAsStateWithLifecycle()
    val o = prefs.carteles.actual
    var restablecido by remember { mutableStateOf(false) }
    val retocar: ((AspectoCartel) -> AspectoCartel) -> Unit = { cambio ->
        restablecido = false
        viewModel.cambiarCarteles { it.copy(aspecto = cambio(it.aspecto)) }
    }
    ExplicacionAjustes(TextosCarteles.RETOCAR)
    GrupoAjustes {
        FilaQueSeApaga(
            TextosCarteles.N_FONDO, ReglaCarteles.fondoApagado(o), TextosCarteles.nombreFondo(o, o.aspecto.fondo),
            FondoCartel.entries.map { TextosCarteles.nombreFondo(o, it) }, o.aspecto.fondo.ordinal, TextosCarteles.FONDO,
        ) { i -> retocar { it.copy(fondo = FondoCartel.entries[i]) } }
        SeparadorAjustes(conIcono = false)
        FilaQueSeApaga(
            TextosCarteles.N_TIPO_LETRA, ReglaCarteles.tipoLetraApagado(o), o.aspecto.letra.nombre, TipoLetraCartel.entries.map { it.nombre },
            o.aspecto.letra.ordinal, TextosCarteles.TIPO_LETRA,
        ) { i -> retocar { it.copy(letra = TipoLetraCartel.entries[i]) } }
    }
    GrupoAjustes(TextosCarteles.N_GENERO_NOTA_ANO) {
        val formas = ReglaCarteles.formas(o)
        FilaQueSeApaga(
            TextosCarteles.N_FORMA, ReglaCarteles.formaApagada(o), o.forma.nombre, formas.map { it.nombre }, formas.indexOf(o.forma), TextosCarteles.forma(o),
        ) { i -> retocar { it.copy(forma = formas[i]) } }
        SeparadorAjustes(conIcono = false)
        val acabados = AcabadoCartel.de(o.forma)
        val acabado = o.acabado ?: o.aspecto.acabado
        FilaQueSeApaga(
            TextosCarteles.N_ACABADO, ReglaCarteles.acabadoApagado(o), acabado.nombre, acabados.map { it.nombre }, acabados.indexOf(acabado), TextosCarteles.ACABADO,
        ) { i -> retocar { it.copy(acabado = acabados[i]) } }
        SeparadorAjustes(conIcono = false)
        val colores = ReglaCarteles.colores(o)
        FilaQueSeApaga(
            TextosCarteles.nombreColor(o), ReglaCarteles.colorApagado(o), o.aspecto.color.nombre, colores.map { it.nombre }, colores.indexOf(o.aspecto.color),
            TextosCarteles.color(o),
        ) { i -> retocar { it.copy(color = colores[i]) } }
    }
    Column {
        BotonSecundario(
            TextosCarteles.N_RESTABLECER_ESTILO, { viewModel.cambiarCarteles { it.conEstiloDeSerie() }; restablecido = true },
            Modifier.fillMaxWidth(), habilitado = o.retocado,
        )
        Texto(TextosCarteles.restablecerEstilo(o), color = Colores.Texto3, estilo = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(start = 4.dp, end = 4.dp, top = 8.dp))
    }
    if (restablecido) AvisoCarteles(TextosCarteles.ESTILO_RESTABLECIDO)
}

/**
 * «Carteles» › «Tus diseños»: hasta cinco, con nombre. Tocar uno lo pone (y lo que había sin guardar queda en «Sin
 * guardar», para volver); el puesto se puede guardar con sus cambios, cambiar de nombre o borrar, que pide un segundo toque.
 */
@Composable
fun ColumnScope.SeccionDisenosCarteles(viewModel: PreferenciasViewModel = hiltViewModel()) {
    val prefs by viewModel.preferencias.collectAsStateWithLifecycle()
    val g = prefs.carteles
    var aviso by remember { mutableStateOf<String?>(null) }
    var renombrando by rememberSaveable { mutableStateOf(false) }
    val hacer: (String?, (CartelesGuardados) -> CartelesGuardados) -> Unit = { dicho, cambio ->
        aviso = dicho
        renombrando = false
        viewModel.cambiarDisenos(cambio)
    }
    ExplicacionAjustes(TextosCarteles.DISENOS)
    if (g.disenos.isNotEmpty() || g.sueltas != null) {
        GrupoAjustes {
            g.disenos.forEachIndexed { i, d ->
                if (i > 0) SeparadorAjustes(conIcono = false)
                val puesto = d.id == g.activo
                FilaAjuste(
                    d.nombre, TextosCarteles.diseno(d, g, tactil = true), onClick = { hacer(null) { it.usar(d.id) } },
                    final = when {
                        puesto && g.conCambios -> ({ Texto(TextosCarteles.CON_CAMBIOS, color = Colores.Texto2, estilo = MaterialTheme.typography.bodyMedium) })
                        puesto -> ({ Icono(Iconos.Hecho, Frases.ajustes.enUso, color = Colores.Texto) })
                        else -> null
                    },
                )
            }
            if (g.sueltas != null) {
                if (g.disenos.isNotEmpty()) SeparadorAjustes(conIcono = false)
                FilaAjuste(TextosCarteles.N_SIN_GUARDAR, TextosCarteles.SIN_GUARDAR, onClick = { hacer(null) { it.usarSueltas() } }, final = null)
            }
        }
    }
    g.puesto?.let { d ->
        GrupoAjustes(d.nombre) {
            if (g.conCambios) {
                FilaAjuste(TextosCarteles.N_GUARDAR_CAMBIOS, TextosCarteles.GUARDAR_CAMBIOS, onClick = { hacer(TextosCarteles.CAMBIOS_GUARDADOS) { it.guardarCambios() } }, final = null)
                SeparadorAjustes(conIcono = false)
            }
            FilaAjuste(TextosCarteles.N_CAMBIAR_NOMBRE, TextosCarteles.ahoraSeLlama(d.nombre), onClick = { renombrando = !renombrando; aviso = null }, final = null)
            if (renombrando) NombreDeDiseno(d.nombre) { escrito -> hacer(null) { it.renombrar(escrito) } }
            SeparadorAjustes(conIcono = false)
            FilaDosToques(TextosCarteles.N_BORRAR, TextosCarteles.confirmarBorrar(tactil = true), TextosCarteles.BORRAR) { hacer(TextosCarteles.BORRADO) { it.borrar() } }
        }
    }
    GrupoAjustes {
        val porque = g.nuevoApagado
        FilaAjuste(
            TextosCarteles.N_GUARDAR_NUEVO, TextosCarteles.GUARDAR_NUEVO,
            onClick = if (porque == null) ({ hacer(TextosCarteles.GUARDADO) { it.guardarNuevo() } }) else null, valorArriba = true,
            final = { Texto(porque ?: TextosCarteles.huecosDeDisenos(g), color = if (porque == null) Colores.Texto2 else Colores.Texto3, estilo = MaterialTheme.typography.bodyMedium) },
        )
    }
    aviso?.let { AvisoCarteles(it) }
}

/** El campo del nombre de un diseño, dentro de su grupo: no deja pasar del largo que cabe. */
@Composable
private fun NombreDeDiseno(actual: String, onGuardar: (String) -> Unit) {
    var escrito by rememberSaveable(actual) { mutableStateOf(actual) }
    Column(Modifier.padding(horizontal = 16.dp).padding(bottom = 12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Campo(
            escrito, { escrito = CartelesGuardados.recortar(it) }, actual, capitalizacion = KeyboardCapitalization.Sentences, onListo = { onGuardar(escrito) },
        )
        Texto(TextosCarteles.NOMBRE, color = Colores.Texto3, estilo = MaterialTheme.typography.bodySmall)
        BotonPrincipal(TextosCarteles.GUARDAR, { onGuardar(escrito) }, habilitado = escrito.isNotBlank(), modifier = Modifier.fillMaxWidth())
    }
}

/** Lo que se acaba de hacer («Diseño guardado»), que TalkBack lee solo. */
@Composable
private fun AvisoCarteles(texto: String) {
    Texto(
        texto, color = Colores.Texto, estilo = MaterialTheme.typography.bodyMedium,
        modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp).semantics { liveRegion = LiveRegionMode.Polite },
    )
}

/** Una fila que abre otra página, con su resumen a la derecha. Sin [onClick] está apagada y [valor] dice por qué. */
@Composable
private fun FilaQueAbre(titulo: String, valor: String, ayuda: String, onClick: (() -> Unit)?) {
    FilaAjuste(
        titulo, ayuda, onClick = onClick, lineasResumen = 8, valorArriba = true,
        final = {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                Texto(valor, color = if (onClick != null) Colores.Texto2 else Colores.Texto3, estilo = MaterialTheme.typography.bodyMedium, maxLines = 2)
                if (onClick != null) Icono(Iconos.Ir, null, color = Colores.Texto3)
            }
        },
    )
}

/** Una fila que pide un segundo toque en 3 s antes de hacer algo que no se deshace (borrar un diseño). */
@Composable
private fun FilaDosToques(titulo: String, confirmar: String, ayuda: String, onHacer: () -> Unit) {
    var pidiendo by remember { mutableStateOf(false) }
    LaunchedEffect(pidiendo) {
        if (pidiendo) {
            delay(3_000)
            pidiendo = false
        }
    }
    FilaAjuste(if (pidiendo) confirmar else titulo, ayuda, onClick = { if (pidiendo) { pidiendo = false; onHacer() } else pidiendo = true }, final = null)
}

/**
 * Un desplegable que puede quedar apagado: con [porque], en lugar de lo elegido dice el motivo y no se abre. Lo
 * elegido se conserva para cuando vuelva a poderse.
 */
@Composable
private fun FilaQueSeApaga(
    titulo: String, porque: String?, valor: String, opciones: List<String>, elegida: Int, ayuda: String, onAbrir: (() -> Unit)? = null, onElegir: (Int) -> Unit,
) {
    if (porque != null) FilaConMenu(titulo, porque, null, emptyList(), -1, {}, ayuda = ayuda)
    else FilaConMenu(titulo, valor, null, opciones, elegida, onElegir, ayuda = ayuda, onAbrir = onAbrir)
}
