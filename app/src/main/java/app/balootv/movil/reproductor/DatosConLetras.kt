package app.balootv.movil.reproductor

import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.PlaybackException
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DataSourceException
import androidx.media3.datasource.DataSourceUtil
import androidx.media3.datasource.DataSpec
import app.balootv.cerebro.reproduccion.LetrasSubtitulo

/**
 * Los datos de un subtítulo de fuera, en UTF-8 y con sus tildes bien ([LetrasSubtitulo]). Los que no se han leído antes de empezar los
 * baja el reproductor de su dirección, tal como los manda la fuente. Se bajan enteros al abrir, que es lo que hace también quien los lee.
 */
@OptIn(UnstableApi::class)
internal class DatosConLetras(private val dentro: DataSource) : DataSource by dentro {
    private var texto = TrozoDeBytes(ByteArray(0))

    override fun open(dataSpec: DataSpec): Long {
        dentro.open(dataSpec.buildUpon().setPosition(0).setLength(C.LENGTH_UNSET.toLong()).build())
        val bien = LetrasSubtitulo.de(DataSourceUtil.readToEnd(dentro)).toByteArray()
        if (dataSpec.position > bien.size) throw DataSourceException(PlaybackException.ERROR_CODE_IO_READ_POSITION_OUT_OF_RANGE)
        texto = TrozoDeBytes(bien, dataSpec.position.toInt(), dataSpec.length)
        return texto.quedan.toLong()
    }

    override fun read(buffer: ByteArray, offset: Int, length: Int): Int = texto.leer(buffer, offset, length)
}

/** [bytes] desde [desde], y como mucho [cuantos] (negativo, hasta el final), leídos poco a poco. */
internal class TrozoDeBytes(private val bytes: ByteArray, private var desde: Int = 0, cuantos: Long = -1) {
    var quedan: Int = (bytes.size - desde).let { if (cuantos < 0) it else minOf(it.toLong(), cuantos).toInt() }
        private set

    /** Cuántos ha puesto en [destino], o -1 si no quedan. */
    fun leer(destino: ByteArray, en: Int, maximo: Int): Int {
        if (maximo == 0) return 0
        if (quedan == 0) return -1
        val n = minOf(maximo, quedan)
        bytes.copyInto(destino, en, desde, desde + n)
        desde += n
        quedan -= n
        return n
    }
}
