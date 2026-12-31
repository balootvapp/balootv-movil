package app.balootv.movil.datos

import androidx.room.AutoMigration
import androidx.room.Database
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import app.balootv.movil.datos.entidades.ApuntadoEntidad
import app.balootv.movil.datos.entidades.DescargaEntidad
import app.balootv.movil.datos.entidades.EstrenosCacheEntidad
import app.balootv.movil.datos.entidades.FichaCacheEntidad
import app.balootv.movil.datos.entidades.HistorialEntidad
import app.balootv.movil.datos.entidades.IdeasCacheEntidad
import app.balootv.movil.datos.entidades.InicioCacheEntidad
import app.balootv.movil.datos.entidades.OperacionPendienteEntidad

/**
 * La base de datos local, fuente de verdad de lo que enseña la app. Esquema exportado en `app/schemas/`. Hasta la
 * 0.3.0 la debug la rehace al cambiar de versión (`ModuloDatos`); desde ahí, `AutoMigration` exportadas.
 */
@Database(
    entities = [
        FichaCacheEntidad::class,
        InicioCacheEntidad::class,
        ApuntadoEntidad::class,
        OperacionPendienteEntidad::class,
        IdeasCacheEntidad::class,
        EstrenosCacheEntidad::class,
        HistorialEntidad::class,
        DescargaEntidad::class,
    ],
    version = 13,
    exportSchema = true,
    // 5: la tabla de avisos. 6: la caché de Ideas. 7: la tele emparejada.
    // 8: los estrenos. 9: el historial. 10: las descargas. 11: la app pública
    //, a mano en [MIGRACION_10_11]. 12: el servicio de cada escritura de la cola (SIMKL).
    // 13: la región de cada ficha, a mano en [MIGRACION_12_13].
    autoMigrations = [
        AutoMigration(from = 4, to = 5),
        AutoMigration(from = 5, to = 6),
        AutoMigration(from = 6, to = 7),
        AutoMigration(from = 7, to = 8),
        AutoMigration(from = 8, to = 9),
        AutoMigration(from = 9, to = 10),
        AutoMigration(from = 11, to = 12),
    ],
)
abstract class BaseDatos : RoomDatabase() {
    abstract fun fichas(): FichaCacheDao
    abstract fun inicio(): InicioCacheDao
    abstract fun apuntados(): ApuntadoDao
    abstract fun operaciones(): OperacionPendienteDao
    abstract fun ideas(): IdeasCacheDao
    abstract fun estrenos(): EstrenosCacheDao
    abstract fun historial(): HistorialDao
    abstract fun descargas(): DescargaDao
}

/**
 * 10 → 11 (la app pública): fuera los avisos diarios y la tele emparejada, y las recomendaciones pasan a
 * ser solo lo apuntado en Mi lista (`apuntados`, sin «quién», canal ni enlace). Lo apuntado y pendiente se conserva.
 */
val MIGRACION_10_11 = object : Migration(10, 11) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `apuntados` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `tipo` TEXT NOT NULL, " +
                "`tmdbId` INTEGER NOT NULL, `titulo` TEXT NOT NULL, `fecha` INTEGER NOT NULL, `estado` TEXT NOT NULL)",
        )
        db.execSQL(
            "INSERT INTO `apuntados` (`id`, `tipo`, `tmdbId`, `titulo`, `fecha`, `estado`) " +
                "SELECT `id`, `tipo`, `tmdbId`, `titulo`, `fecha`, `estado` FROM `recomendaciones`",
        )
        db.execSQL("DROP TABLE `recomendaciones`")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_apuntados_tipo_tmdbId` ON `apuntados` (`tipo`, `tmdbId`)")
        db.execSQL("DROP TABLE IF EXISTS `avisos`")
        db.execSQL("DROP TABLE IF EXISTS `tele_pareada`")
    }
}

/**
 * 12 → 13: la ficha de un título se guarda una vez por región, así que la región entra en la clave de la tabla. SQLite no deja cambiar una
 * clave, y la tabla se rehace con todo lo que tenía, que es del castellano (región vacía).
 */
val MIGRACION_12_13 = object : Migration(12, 13) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `fichas_nueva` (`tipo` TEXT NOT NULL, `tmdbId` INTEGER NOT NULL, `json` TEXT NOT NULL, " +
                "`guardadoEn` INTEGER NOT NULL, `region` TEXT NOT NULL, PRIMARY KEY(`tipo`, `tmdbId`, `region`))",
        )
        db.execSQL(
            "INSERT INTO `fichas_nueva` (`tipo`, `tmdbId`, `json`, `guardadoEn`, `region`) " +
                "SELECT `tipo`, `tmdbId`, `json`, `guardadoEn`, '' FROM `fichas`",
        )
        db.execSQL("DROP TABLE `fichas`")
        db.execSQL("ALTER TABLE `fichas_nueva` RENAME TO `fichas`")
    }
}
