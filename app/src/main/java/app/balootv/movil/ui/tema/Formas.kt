package app.balootv.movil.ui.tema

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Shapes
import androidx.compose.ui.unit.dp

/**
 * Radios de Cristal (§5), concéntricos: el de dentro es el de fuera menos el margen. Marca 6 · pequeño 12 · medio 18 ·
 * grande 22 · tarjeta 28 · píldora. Los carteles y las miniaturas van en «pequeño».
 */
object Formas {
    val Marca = 6.dp
    val Pequeno = 12.dp
    val Medio = 18.dp
    val Grande = 22.dp
    val Tarjeta = 28.dp

    /** Píldora completa: botones, chips y el indicador de la barra. */
    val Pildora = RoundedCornerShape(percent = 50)

    /** Las formas de Material con los radios de la casa. */
    val material = Shapes(
        extraSmall = RoundedCornerShape(Marca),
        small = RoundedCornerShape(Pequeno),
        medium = RoundedCornerShape(Medio),
        large = RoundedCornerShape(Grande),
        extraLarge = RoundedCornerShape(Tarjeta),
    )
}
