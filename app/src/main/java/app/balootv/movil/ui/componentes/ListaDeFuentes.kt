package app.balootv.movil.ui.componentes

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.balootv.cerebro.fuentes.AvisoFuente
import app.balootv.cerebro.fuentes.FilaFuente
import app.balootv.cerebro.fuentes.ListaFuentes
import app.balootv.cerebro.fuentes.ListasFuentes
import app.balootv.movil.ui.tema.Colores
import app.balootv.movil.ui.tema.Formas
import app.balootv.movil.ui.tema.Texto

/**
 * «Cambiar enlace» por grupos (regla común con la tele y Windows, `ListasFuentes`): arriba la recomendada, destacada
 * en su tarjeta, y después un bloque por resolución con su cabecera y «Sin preparar» (o, sin castellano seguro, el aviso
 * y los bloques «En duda» y «Versión original»). Cada fila, dos líneas (la segunda dice el tipo de copia, la fuente y el
 * servicio según Ajustes › Fuentes; si se pide, una tercera con el nombre del archivo) y el tamaño a la derecha;
 * las marcas («Suena ahora», «Hay que prepararla», «¿Castellano?») solo cuando tocan. Con castellano seguro y algo en
 * duda, al final una línea discreta «Ver N en duda» que despliega ese bloque debajo; cada vez que se abre la hoja
 * vuelve plegada. La usan la hoja del reproductor y la de la ficha.
 */
@Composable
fun ListaDeFuentes(lista: ListaFuentes, onElegir: (FilaFuente) -> Unit, modifier: Modifier = Modifier, alto: Dp = 480.dp) {
    var desplegado by remember { mutableStateOf(false) }
    LazyColumn(modifier.heightIn(max = alto), verticalArrangement = Arrangement.spacedBy(2.dp)) {
        lista.aviso?.let { aviso ->
            item(key = "aviso-sin-castellano") {
                Texto(
                    aviso, color = Colores.Texto2, estilo = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.padding(start = 12.dp, end = 12.dp, top = 4.dp, bottom = 4.dp),
                )
            }
        }
        lista.recomendada?.let { r ->
            item(key = "cabecera-recomendada") { Cabecera(ListasFuentes.RECOMENDADA, primera = true) }
            item(key = "recomendada") {
                Box(
                    Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(Formas.Medio))
                        .background(Colores.SuperficieAlta)
                        .border(1.dp, Colores.Borde, RoundedCornerShape(Formas.Medio)),
                ) { Fila(r, destacada = true) { onElegir(r) } }
            }
        }
        lista.bloques.forEachIndexed { i, b ->
            item(key = "cabecera-${b.titulo}") { Cabecera(b.titulo, primera = i == 0 && lista.recomendada == null && !lista.sinCastellano) }
            items(b.filas, key = { it.clave }) { f -> Fila(f, destacada = false) { onElegir(f) } }
        }
        lista.enDuda?.let { b ->
            item(key = "ver-en-duda") { FilaPlegada(lista.textoEnDuda(desplegado)!!, desplegado) { desplegado = !desplegado } }
            if (desplegado) {
                item(key = "cabecera-plegada-${b.titulo}") { Cabecera(b.titulo, primera = false) }
                items(b.filas, key = { "en-duda-" + it.clave }) { f -> Fila(f, destacada = false) { onElegir(f) } }
            }
        }
    }
}

/** «Ver N en duda» / «Ocultar en duda», y «Ver otros idiomas» en los subtítulos: una sola línea, más discreta que una fila. */
@Composable
internal fun FilaPlegada(texto: String, desplegado: Boolean, onClick: () -> Unit) {
    Row(
        Modifier
            .padding(top = 8.dp)
            .fillMaxWidth()
            .clip(RoundedCornerShape(Formas.Pequeno))
            .clickable(role = Role.Button, onClick = onClick)
            .heightIn(min = 48.dp)
            .padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Texto(texto, color = Colores.Texto2, estilo = MaterialTheme.typography.bodyMedium, maxLines = 1, modifier = Modifier.weight(1f))
        Icono(Iconos.Desplegar, null, color = Colores.Texto2, tamano = 20.dp, modifier = Modifier.rotate(if (desplegado) 180f else 0f))
    }
}

@Composable
private fun Cabecera(texto: String, primera: Boolean) {
    Texto(
        texto, color = Colores.Texto2, estilo = MaterialTheme.typography.titleSmall,
        modifier = Modifier
            .padding(start = 12.dp, top = if (primera) 4.dp else 16.dp, bottom = 6.dp)
            .semantics { heading() },
    )
}

/**
 * Las filas de ejemplo de Ajustes › Fuentes › «Cómo mostrar los enlaces»: las mismas filas de la lista, sin tocar, en
 * el recuadro de la recomendada.
 */
@Composable
fun EjemploDeFuentes(filas: List<FilaFuente>, modifier: Modifier = Modifier) {
    val forma = RoundedCornerShape(Formas.Medio)
    Column(modifier.fillMaxWidth().clip(forma).background(Colores.SuperficieAlta).border(1.dp, Colores.Borde, forma)) {
        filas.forEach { Fila(it, destacada = false, onClick = null) }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Fila(f: FilaFuente, destacada: Boolean, onClick: (() -> Unit)?) {
    val descripcion = listOfNotNull(f.linea1, f.linea2, f.linea3, f.tamano, *f.avisos.map { it.texto }.toTypedArray()).joinToString(", ")
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(Formas.Pequeno))
            .then(if (onClick != null) Modifier.clickable(role = Role.Button, onClick = onClick) else Modifier)
            .semantics(mergeDescendants = true) { contentDescription = descripcion }
            .heightIn(min = 56.dp)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            // Sin tope de renglones: con la letra grande el idioma se cortaba, y es lo que distingue una fila de otra.
            Texto(
                f.linea1, estilo = MaterialTheme.typography.bodyLarge,
                fontWeight = if (destacada) FontWeight.SemiBold else null,
            )
            if (f.linea2 != null || f.avisos.isNotEmpty()) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                    itemVerticalAlignment = Alignment.CenterVertically,
                ) {
                    // Tampoco aquí hay tope: lo último es el servicio, que es lo único que distingue dos iguales, y con la letra del sistema al
                    // 200 % se cortaba («TorB…»). La recomendada dice además por qué lo es.
                    f.linea2?.let { Texto(it, color = Colores.Texto2, estilo = MaterialTheme.typography.bodySmall) }
                    f.avisos.forEach { Marca(it) }
                }
            }
            f.linea3?.let {
                Texto(it, color = Colores.Texto3, estilo = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
        f.tamano?.let {
            Spacer(Modifier.width(12.dp))
            Texto(it, color = Colores.Texto2, estilo = MaterialTheme.typography.bodyMedium, maxLines = 1)
        }
    }
}

/** La marca pequeña de un aviso. «Suena ahora» va en el color de lo elegido; las demás, translúcidas con borde. */
@Composable
private fun Marca(a: AvisoFuente) {
    val forma = RoundedCornerShape(Formas.Marca)
    val suena = a == AvisoFuente.SUENA_AHORA
    Texto(
        a.texto,
        color = if (suena) Colores.SobreElegido else Colores.Texto,
        estilo = MaterialTheme.typography.labelSmall,
        maxLines = 1,
        modifier = Modifier
            .clip(forma)
            .background(if (suena) Colores.Elegido else Colores.Translucido)
            .then(if (suena) Modifier else Modifier.border(1.dp, Colores.Borde, forma))
            .padding(horizontal = 6.dp, vertical = 2.dp),
    )
}
