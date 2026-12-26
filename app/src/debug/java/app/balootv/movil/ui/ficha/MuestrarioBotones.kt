package app.balootv.movil.ui.ficha

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import app.balootv.movil.dominio.Tipo
import app.balootv.movil.ui.componentes.BotonDescarga
import app.balootv.movil.ui.tema.Colores
import app.balootv.movil.ui.tema.TemaBalooTV
import app.balootv.movil.ui.tema.Texto

/**
 * Solo en la debug: los botones Visto y Apuntar de la ficha en todos sus estados, para verlos encendidos en un aparato
 * sin cuenta de Trakt ni de SIMKL (con la cuenta de desarrollo salen apagados). Solo lo abre adb (permiso `DUMP`):
 * `am start -n app.balootv.movil.debug/app.balootv.movil.ui.ficha.MuestrarioBotones`.
 */
class MuestrarioBotones : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { Muestrario() }
    }
}

@Composable
private fun Muestrario() = TemaBalooTV {
    Column(
        Modifier.fillMaxSize().background(Colores.Fondo).safeDrawingPadding().padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        listOf(
            Triple("Sin cuenta", false to false, false),
            Triple("Por hacer", false to false, true),
            Triple("Vista", true to false, true),
            Triple("Apuntada", false to true, true),
            Triple("Vista y apuntada", true to true, true),
        ).forEach { (nombre, estado, habilitado) ->
            Texto(nombre, color = Colores.Texto2, estilo = MaterialTheme.typography.labelMedium, modifier = Modifier.padding(top = 6.dp))
            Row(Modifier.widthIn(max = 560.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                BotonesVistoYLista(Tipo.SERIE, estado.first, estado.second, habilitado, {}, {}, {})
                BotonDescarga(null, "la serie", {}, {}, tamano = 48.dp)
            }
        }
    }
}

@Preview(showBackground = true, backgroundColor = 0xFF0E0E10)
@Composable
private fun VistaMuestrario() = Muestrario()
