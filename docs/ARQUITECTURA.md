# Arquitectura

Cómo está hecha la app desde la 1.1.0 (la primera versión pública). Las secciones llevan la versión en la
que llegaron.

## Módulos

- `:cerebro`: **Kotlin/JVM puro, sin Android**. Tiene
  `MotorFuentes` (clasificadores de idioma, calidad y anime, `SelectorBalooTV`, `ValidadorTitulo`; el idioma de cada enlace lo
  decide `TablaIdioma`, con una columna por `IdiomaContenido`, y `idioma/` tiene los tipos de los dos idiomas y `RegionContenido`; ver «Idiomas»), los addons de
  Stremio (`addons/`: `FuentesUsuario` convierte las direcciones pegadas por el usuario en fuentes de nivel 1;
  `PlantillaFuente` entiende `{torbox}`, `{realdebrid}`, `{premiumize}` y `{alldebrid}`; el motor no trae ninguna fuente propia), servicio de descarga (TorBox, Real-Debrid, Premiumize o AllDebrid; `servicio/`: cuenta, comprobación de caché y resolución del enlace) y el `Descargador`
  (`descargas/`, por trozos y reanudable). Desde la 1.1.4 también el **catálogo común** (`catalogo/`): `Catalogo` (las filas de Películas, Series y Anime de TMDB), `ConfigCatalogo` (géneros y
  `OpcionesCatalogo`), `Reparto` (la regla de quién sale en «Dirección y reparto» y qué enseña la pantalla de una persona) y `OpcionesAvanzadas` (las opciones de Catálogo en Ajustes, siempre a la vista; ya no hay
  interruptor de modo avanzado, y quien lo tenía apagado vuelve a lo de siempre una sola vez con
  `AlmacenPreferencias.MigracionModoAvanzado`). Los resúmenes de la lista de Ajustes salen de
  `cerebro/.../ajustes/ResumenAjustes.kt` (`SeccionAjustes`, `ResumenAjustes`) y los créditos de `CreditosBalooTV`. El anime sale siempre de Series (género animación e
  idioma original japonés). `Catalogo.fila` marca la `PaginaTitulos` como `fallida` si no respondió ninguna
  plataforma, y una página que falla no corta la fila. `servicio/AutorizacionAllDebrid` reconoce el bloqueo por
  correo de AllDebrid (500 con `AUTH_BLOCKED` al pedir la lista de una fuente y vídeo de aviso al abrir el enlace) y
  `FallosFuentes` (`addons/ClienteAddons.kt`) lo lleva hasta las apps como un fallo propio.
  Desde la 1.1.5, el vídeo de bloqueo y el 500 con `AUTH_BLOCKED` son fallos de ese enlace (`Resolucion.Fallo` con
  `porAutorizar`, no de la cuenta): se salta al siguiente enlace y `IntentosFuente.textoFinal` da el texto del correo
  solo si fallan todos (también en `ResolverConSalto`, las descargas). El vídeo de error de un enlace no listo
  (`failed_download…`, nombres `failed_` o `error_` en cualquier ruta, o una respuesta de menos de 20 MB,
  `Resolutor.MINIMO_BYTES`) es «<servicio> aún no tiene listo este archivo…» y también salta. `SelectorBalooTV.origen`
  ya no cae al nombre de la fuente (su servidor). Los puntos de imagen y sonido del selector son
  los de la tele, el ajuste «Calidad automática» (Equilibrada o Máxima) decide si pesa el tope de 80 Mbps (antes, 60) y, en
  Máxima, pone delante el remux y el Blu-ray entero (`Preferencias.puestoDeCopia`), el orden de los servicios lo aplica el
  propio selector mirándolo todo junto, y
  `fuentes/ListaFuentes.kt` (`ListasFuentes`) arma la lista de «Cambiar fuente» por grupos (la recomendada, 4K, 1080p y
  menos de 1080p) con las filas repetidas fusionadas. Cada fuente tiene un tope de 10 s
  (`ClienteAddons.TOPE_FUENTE_MS`) y un 429 se repite una vez al cabo de 1 s dentro de ese tope; el motor pregunta a todas
  a la vez y elige cuando han contestado todas. El ajuste «Audio del anime» (Japonés o Castellano) cambia qué fuente se
  elige sola en anime. También es común lo de la cuenta y la reproducción: el cliente de SIMKL (`simkl/`), lo que el
  Inicio saca de lo visto con SIMKL o sin cuenta (`inicio/LoVisto.kt`, `inicio/IdeasDeLoVisto.kt`,
  `simkl/LoVistoSimkl.kt`) y, en `reproduccion/`, las pistas y sus nombres (`Pistas.kt`), los subtítulos de dentro y de
  fuera (OpenSubtitles), los saltos de IntroDB, de AniSkip y de TheIntroDB (`Externos.kt`, `SaltosAnime.kt`,
  `TheIntroDb.kt`), el avance para dar algo por visto (`Avance.kt`) y la cuenta del siguiente episodio (`SiguienteSolo.kt`). Lo que necesita el aparato entra por interfaces que implementa `:app`. Lo
  traído de la tele cita en el commit su origen; es GPL-3.0 y se conserva.
- `:app`: todo lo demás del móvil.

## Idiomas

Hay dos idiomas separados, el de la aplicación (`IdiomaAplicacion`) y el del contenido (`IdiomaContenido`). `IdiomasGuardados` tiene las reglas de lo
guardado (lo que falta o no se entiende es castellano) e `IdiomasEnUso`, los dos con los que va la app ahora. Android espera a leerlos antes de pintar la
primera pantalla.

- **El contenido viaja como dato**, en `Preferencias` y en `IdiomasDelVideo`, sin valor por defecto. Un vídeo abierto y una descarga conservan el suyo
  aunque cambie el ajuste; el episodio siguiente ya usa el nuevo.
- **Enlaces.** `TablaIdioma` da el veredicto. El castellano lo elige `SelectorBalooTV`, y el latino y la versión original, `SelectorPorContenido`. Lo
  comprobado y lo descartado se guardan en un fichero por idioma, y «No es este título» vale para todos.
- **Pistas y subtítulos.** `PistasDelVideo` y `SubtitulosPorContenido`; los de otro idioma, `SubtitulosAMano`.
- **Datos de TMDB.** `RegionContenido` dice idioma, país y clave de lo guardado, y `TmdbDeLaRegion` completa lo que falta. Un trabajo largo se hace entero
  con la región con la que empezó (`enUnaRegion`). Lo que llega a medias se enseña y no se guarda.
- **Textos.** Salen de `textos/`, una clase por zona; el latino hereda del castellano. `Frases` lleva el idioma en uso. Los avisos que se guardan son
  `Escrito`, que pide la frase al pintarla. Nadie decide leyendo una frase.

En castellano, las claves, los ficheros y las direcciones a TMDB son los de siempre.

## Capas

- `trakt/` y `tmdb/`: clientes Retrofit + Moshi (codegen KSP; sin `moshi-kotlin`) solo para los DTOs de red, y los
  repositorios que los usan.
- `dominio/`: modelos puros y reglas (`Titulo`, `Inicio`, `Apuntado`, `Operacion`, `Limites`…), serializables
  con kotlinx-serialization y probados en JVM. No conoce Android.
- `datos/`: Room como **fuente de verdad local**.
- `ui/`: Compose con tema propio oscuro; un `ViewModel` por pantalla con `StateFlow`.

**Lectura:** las pantallas leen Room (`Flow`). Los `refrescar*` de `RepositorioTrakt` piden a Trakt (y las fichas a
TMDB) y escriben en Room. Sin red, Room sigue ahí y la pantalla dice «Sin conexión · actualizado hace 2 h».

**Escritura:** apuntar, «Visto» y quitar pasan por `AccionesLista`. Lo apuntado desde Buscar queda además en la
tabla local `apuntados`. En Hilt es `AccionesConCola`: guarda el cambio
en Room (`AccionesSoloRoom`), lo encola (`ColaEscrituras`, tabla `operaciones_pendientes`) y programa la subida.
`SubidaTrabajo` es una tarea única de WorkManager (urgente, con red, `APPEND_OR_REPLACE`) que vacía la cola y termina.
Cada operación sube por pasos y recuerda el progreso, así que un reintento no duplica nada. Al abrir la app se
programa la subida si queda algo.

**Pulsación larga (0.5.0):** la hoja de Inicio (con sus filas de ideas), Mi lista y el «⋯» de la ficha pasa por `AccionesTitulo`
(`AccionesTituloConCola`). Las opciones salen de lo guardado (`OpcionesTitulo`, puro): en Mi lista o no, película
vista o no, a medias en Seguir viendo o no. Al tocar, primero el móvil: lo quitado sale de `inicio_cache` al momento
y, al refrescar, no vuelven las entradas de reproducción que su `QuitarDeSeguirViendo` aún tiene en la cola (ni la
serie entera si se oculta su progreso); lo marcado visto se anota en `ideas_cache` y cuenta como visto al refrescar
Ideas mientras espera (la copia local manda). Después, la cola. Cada acción tiene su contraria en la misma hoja
, y lo que está en Seguir viendo no sale en Ideas.

## Room

`BaseDatos`, `balootv.db`, **versión 13** (la 12 añade el servicio de cada escritura de la cola, para SIMKL; la 13, la región en la clave de `fichas`), con
`AutoMigration` o `Migration` escrita y el esquema exportado en `app/schemas/` (`1.json`–`13.json`; `ModuloDatos`
registra las dos migraciones escritas, la 10 → 11 y la 12 → 13):

| Tabla | Qué guarda | ¿De la cuenta? |
|---|---|---|
| `fichas` | fichas de TMDB por región, 7 días | no |
| `inicio_cache` | Inicio y Pendientes de Trakt, con «sin conexión» en su columna | sí: se vacía al desvincular y al vincular |
| `apuntados` | lo apuntado desde Buscar: tipo, id de TMDB, título, cuándo, estado (11) | no: es del aparato |
| `operaciones_pendientes` | la cola de subida, con el usuario con el que se encoló | lo de otra cuenta se borra antes de subir |
| `ideas_cache` | las filas de Ideas, una vez al día de Madrid | sí |
| `estrenos_cache` | la fecha de estreno de cada temporada de las series vistas (TMDB), una vez al día de Madrid | sí |
| `historial` | cada vez que se vio algo (`sync/history`), con su id de Trakt y el título con ficha | sí |
| `descargas` | cada descarga: título, episodio, fuente, estado, bytes, ruta y subtítulos | no: es del aparato |

La migración 10 → 11 (`MIGRACION_10_11`, a mano) pasa las filas de `recomendaciones` a `apuntados` (sin «quién», canal
ni enlace; lo apuntado y pendiente se conserva) y borra `avisos` y `tele_pareada`.

**Cada cambio de esquema sube la versión y lleva su migración** (`AutoMigration` exportada o `Migration` escrita),
también en la debug, que no es destructiva.

## Trakt

Misma app de Trakt que la tele, sin secreto. Vinculación por código de dispositivo (`client_secret` vacío; la URL es
`https://auth.trakt.tv/activate`), renovación con `refresh_token` y `redirect_uri=http://localhost`, una sola a la vez
(mutex en `AutenticadorTrakt`); si Trakt la rechaza, la sesión queda caducada. «Desvincular» es solo local. Tokens
cifrados con AES-GCM del Keystore en DataStore (`AlmacenSesion`).

- **Lee:** `/users/settings` (usuario y límites), `/sync/playback` (Seguir viendo), `/sync/history` (lo último visto),
  `/calendars/my/shows/{ayer}/8` (Episodios de esta semana, filtrada a siete días de Madrid), `/sync/watchlist/{movies,shows}`
  (Pendientes). Ya no lee las listas personales: «Recomendadas» salió en la 1.1.0.
- **Lee para Ideas** (como mucho 12 GET, una vez al día de Madrid): `/sync/watched/{movies,shows}`,
  `/recommendations/{movies,shows}`, `/{movies,shows}/{id}/related` de las semillas del día y `/{movies,shows}/watched/
  {weekly,monthly}`. Lo de la lista de seguimiento sale de lo ya guardado.
- **Lee para estrenos** (una vez al día de Madrid, al abrir Inicio): `/sync/watched/shows`,
  `/shows/{id}/progress/watched` de cada serie que sigue y TMDB `tv/{id}` (`seasons[].air_date`, `next_episode_to_air`).
- **Lee para Historial:** `/sync/history?page=N&limit=100`, todas las páginas la primera vez
  (`X-Pagination-Page-Count`) y después solo desde lo más reciente guardado (`start_at`). Lo borrado en trakt.tv no se
  entera hasta desvincular.
- **Escribe:** apuntar un título lo añade a la lista de seguimiento (Pendientes) y a la tabla local `apuntados`; la
  app ya no crea ni toca listas personales. «Visto» en una película escribe en `/sync/history`; en una serie solo la quita de las listas,
  salvo «Marcar serie entera vista» de la hoja, que la manda sin temporadas a `/sync/history`. Un episodio va
  con su temporada. «Quitar de Seguir viendo» es `DELETE /sync/playback/{id}` de cada entrada del título (404 = ya
  borrada) y, en una serie, `POST /users/hidden/progress_watched` (deja de salir en el progreso y en la tele).
  «Marcar como no visto» del Historial quita esa vez sola: `POST /sync/history/remove` con `{"ids":[id]}`
  (`QuitarDelHistorial`, con clave propia en la cola).
- **Límites** de una cuenta gratuita de Trakt: 1000 ítems en la lista de seguimiento, 5 listas, 100 notas. `420` es límite: la operación queda «sin subir, límite de Trakt» y no se reintenta sola. Una
  escritura (`POST` o `DELETE`) por segundo (`RitmoEscrituras`, interceptor de red).

## SIMKL

La otra cuenta posible, en lugar de Trakt (una sola a la vez por aparato). El cliente está en `:cerebro` (`simkl/`) y
lo usan el móvil y Windows; en el móvil, `simkl/` (`Vinculaciones`, que espera el código de
Trakt o de SIMKL en el ámbito de la aplicación; almacén, `RepositorioSimkl`, `SubidaSimkl`) y
`RepositorioDeCuenta`, que reparte entre Trakt y SIMKL. Escribe por la misma cola y la misma tarea de subida que Trakt.
Su límite diario se trata como el 420 de Trakt (se avisa, no se reintenta en bucle), antes de pedir nada se mira
`/sync/activities` y solo se trae lo que cambió, y como SIMKL guarda un solo estado por título, apuntar o quitar algo
ya visto mira antes para no borrar lo visto. Los tokens no se registran nunca.

## TMDB

El idioma y el país los pone `RegionContenido` (en castellano, `language=es-ES` y `watch_region=ES`), con `include_adult=false`; carteles `w342`, fondos `w780`, logos `w92`, nunca
`original`. En castellano, las ocho plataformas de España en el orden de la tele (`Plataformas`); en las otras regiones, las suyas. Caché HTTP de 6 h (solo
respuestas buenas) y fichas en Room; sin red, una ficha vieja antes que nada.

## Pantallas

Pestañas del móvil y la tablet: Inicio, Catálogo, Mi lista, Buscar y Descargas (Ajustes, desde el engranaje del
Inicio). Bienvenida (primer arranque), Inicio (`ui/inicio/PantallaInicio.kt`: Seguir viendo y, debajo, las filas de
recomendaciones de la cuenta (Trakt o SIMKL) que antes eran la pestaña Ideas, siempre películas y series juntas y sin filtro; después
Episodios de esta semana, Próximos estrenos y Lo último; si no hay nada a medias pero sí ideas, salen las ideas;
`IdeasViewModel` y `TextosIdeas` están en `ui/inicio/`, movidos desde `ui/ideas/`, y `PantallaIdeas` se borró),
Catálogo (pestaña propia, icono `movie`: `PantallaCatalogo` y `CatalogoViewModel` en `ui/catalogo/`, movidos desde
`ui/buscar/`, con Películas · Series · Anime y las plataformas fijos arriba, las filas debajo y carteles de 104, 120
o 136 dp en la tablet según el ancho), Historial (desde «Lo último que has visto
›» y, con Trakt, desde Mi lista: por meses, buscador y filtro «Todo · Películas · Series», `ui/historial/FiltrosHistorial.kt`, el único sitio
donde queda ese filtro), Mi lista (Pendientes, Vistas hace poco), Ficha (con «⋯» y, en las series, «Episodios»),
Buscar (solo búsqueda en TMDB; con el campo vacío, Baloo y una frase, y el teclado se abre al entrar), Descargas,
Reproductor y Ajustes (lista corta con Cuenta, Servicios, Fuentes, Idioma (`SeccionIdioma.kt`), Descargas, Almacenamiento
(`ui/ajustes/SeccionAlmacenamiento.kt`), Catálogo, Configuración avanzada y Acerca de, cada una con su pantalla; en ≥ 840 dp, dos paneles). `EstadoForzado` (solo debug) fuerza los cinco estados de `revisar-pantalla`, y el extra
`balootv.ficha` abre una ficha. La pulsación larga en Inicio y Mi lista y el «⋯» de la ficha abren la misma
hoja de acciones (`HojaAccionesTitulo`; Mi lista le añade «Quitar de Mi lista»).

**Bienvenida (`ui/bienvenida/`):** cinco pasos dentro de la app, sin navegación aparte (los dos idiomas, servicio y clave, fuentes, Trakt o
SIMKL opcional), que se saltan y se repiten desde Ajustes; `AlmacenBienvenida` recuerda que ya se vio. **Clave y fuentes:**
`ClaveServicio` y `AlmacenFuentes` (`reproductor/`) las guardan cifradas con el `Cifrador` del Keystore (una dirección
pegada puede llevar la clave dentro); `ui/ajustes/ClavesYFuentes.kt` es la pantalla. Sin clave o sin fuentes,
Reproducir y Descargar dicen qué falta y llevan a Ajustes (`HojaFalta`). **Actualización (`actualizador/`):** mira
`releases/latest` del repositorio de `app/build.gradle.kts` (la dirección está solo ahí), avisa en Inicio y se
instala con un toque tras el permiso de instalar apps; lo puro (versiones, aplazamiento, notas) se prueba en JVM.

## Solo en debug

`GrabadorRespuestas` (guarda respuestas reales de Trakt para las pruebas; en `src/release/` es una versión vacía) y
`DeshacerVisto` (receptor que solo puede llamar adb, para quitar del historial lo que marcó una prueba).

## Lo mismo que la tele (0.7.0)

Ideas en el móvil y el Inicio de la tele salen de las mismas reglas, copiadas a mano en las dos apps y fijadas con los
mismos casos de prueba en las dos: **C1** `Semillas.elegir` (una película y una
serie de lo visto en 42 días, por la fecha), **C2** `Ideas.componer` y `Ideas.ordenDelDia` (filas, sin repetidos, «Para
ti» en el orden del día) y **C3** `TemporadaNueva` y `ProximosEstrenos`. Cambiar una es cambiarla en las dos con sus
casos.

## Episodios (0.6.0)

La lista sale de Cinemeta por IMDb, como en la tele; los nombres en castellano de TMDB, por número o, si TMDB reparte
las temporadas de otra forma, por posición; lo de Trakt pasa a la numeración de la tele con `NumeracionTele` (copia de
`TraktEpisodeMapping` de la tele). Todo en memoria mientras vive la app (`episodios/`).

## Reproducir y descargar (0.12.0)

- **`reproductor/`**: pantalla propia, táctil y en horizontal (`ActividadReproductor`, `PantallaReproductor`,
  `ReproductorViewModel`, gestos, hojas de audio, subtítulos y fuente) con Media3 y los AAR del motor de la tele.
  `Reproducir` pide a `:cerebro` la fuente (`MotorFuentes` → `Resolutor` del servicio) y la lanza.
  `CapacidadesAparato` pregunta a los decodificadores qué se puede ver (regla de 4K; Dolby Vision solo si un
  decodificador admite los perfiles de las fuentes, `DolbyVisionAdmitido`, y no ha fallado ya en este aparato).
  `Seguimiento` (`SeguimientoTrakt`, `SeguimientoSimkl`, y `SeguimientoDeCuenta`, que elige la de la cuenta vinculada)
  guarda el punto y avisa a la cuenta (empezar, pausa, parar, visto), con la cola sin red de `operaciones_pendientes`.
  `AvisosConPunto` anota antes el punto en `RecienVistos` (en memoria, para que «Seguir viendo» y la ficha lo enseñen
  al salir aunque la cuenta tarde) y manda los avisos de uno en uno y por orden. `ServicioReproduccion` da los
  controles del sistema mientras se ve algo.
- **`descargas/`**: `RepositorioDescargas` (Room `descargas`), `TrabajoDescargas` (WorkManager, tipo `dataSync`, en
  primer plano con notificación; cola única `descargas` con `KEEP`, `REPLACE` al cambiar «solo wifi»), `Descarga`
  (estados: en cola, bajando, pausada, fallida con su causa, completa) y `NotificacionDescargas`. Escribe en
  `getExternalFilesDir/descargas` con el `Descargador` de `:cerebro`; si el enlace de TorBox caduca, lo vuelve a
  pedir y reanuda. Guarda también los subtítulos y el cartel para ver sin red. La tarea muere al vaciarse la cola.
- **Tablet:** `ui/tema/Adaptable.kt` calcula la clase de ancho (compacto < 600 dp, medio 600–839, expandido ≥ 840).
  Riel de navegación y ficha a dos columnas en expandido; hojas centradas desde medio.

## Pila

JDK 21, Gradle 8.13, AGP 8.13.2, Kotlin 2.3.0 + KSP, Compose BOM 2026.05.01 (Material 3 el que resuelva el BOM, sin
Expressive), Hilt 2.58 (+ `hilt-work`), Navigation Compose 2.8.8 con rutas `@Serializable`, Retrofit 2.9.0, Moshi
1.15.1, OkHttp 4.12.0, Coil 3.3.0, Room 2.8, WorkManager 2.10.1, DataStore 1.1.1, `androidx.browser`, Coroutines +
Turbine. `minSdk` 26, `targetSdk` 36; JVM 17; release con `arm64-v8a` y `armeabi-v7a` (la debug también `x86_64`); Material 3
1.4.0, Media3 con los AAR del motor de la tele. `applicationId` `app.balootv.movil` (debug `app.balootv.movil.debug`);
el paquete del código también es `app.balootv.movil` (y `app.balootv.cerebro` el del motor). La versión, en
`app/build.gradle.kts`.

## Presupuesto

| Métrica | Objetivo | 0.3.0 en un emulador | 0.6.0-pre2 en un móvil físico (29-10) |
|---|---|---|---|
| Arranque en frío hasta Inicio con caché | ≤ 800 ms | mediana 618 ms | mediana 121 ms |
| Memoria (PSS) | ≤ 150 MB | 60 MB | 83 MB |
| APK | ≤ 15 MB | 4,0 MB | 4,4 MB (0.6.0) |
| Consumo con la app cerrada | cero | solo la tarea de subida, si queda algo |

Medidas anteriores al reproductor y a las descargas (0.12); no se han vuelto a tomar.

## Estructura

```
balootv-movil/
  cerebro/      módulo JVM puro: MotorFuentes · fuentes/ · addons/ · servicio/ · catalogo/ · descargas/Descargador ·
                reproduccion/ · ajustes/ · inicio/ · simkl/ · idioma/ · textos/
  settings.gradle.kts · build.gradle.kts · gradle.properties · gradle/libs.versions.toml · gradle/wrapper/
  app/build.gradle.kts · app/proguard-rules.pro · app/schemas/ · app/libs/ (AAR de Media3 del motor de la tele)
  app/src/main/AndroidManifest.xml
  app/src/main/java/app/balootv/movil/
    BalooTVMovil.kt · MainActivity.kt · EstadoForzado.kt
    dominio/       modelos y reglas puras: Titulo · Inicio · Apuntado · Operacion · Ideas · Estrenos · Historial · …
    actualizador/  Actualizador · AvisoActualizacion · Publicacion · Reglas · Version
    reproductor/   ActividadReproductor · PantallaReproductor · ReproductorViewModel · Reproducir · ClaveServicio ·
                   AlmacenFuentes · CapacidadesAparato · LecturaPistasTexto (lee las pistas de subtítulos sin verlas) ·
                   Seguimiento* · ServicioReproduccion · …
    almacenamiento/ Almacenamiento (mide y vacía la caché; `TextosAlmacenamiento`)
    descargas/     Descarga · RepositorioDescargas · TrabajoDescargas · NotificacionDescargas · Preparacion
    episodios/     Cinemeta · EntradasDeTrakt · RepositorioEpisodios · RepositorioNotas
    estrenos/      FuenteEstrenos · RepositorioEstrenos
    historial/     RepositorioHistorial
    preferencias/  AlmacenPreferencias
    trakt/         TraktApi · dto/ · Sesion · Vinculacion · AutenticadorTrakt · RitmoEscrituras · RepositorioTrakt ·
                   RepositorioIdeas · ColaEscrituras · AccionesConCola · SubidaTrabajo
    simkl/         VinculacionSimkl · AlmacenSimkl · RepositorioSimkl · HistorialGuardado · SubidaSimkl · RepositorioDeCuenta
    tmdb/          TmdbApi · TmdbDtos · RepositorioTitulos · RepositorioSagas · RepositorioPoscreditos · RepositorioPersonas
    datos/         BaseDatos · entidades/ · los DAO · AccionesSoloRoom · CachesDeCuenta · ModuloDatos
    ui/            Navegacion · Rutas · tema/ (con Adaptable.kt) · componentes/ · bienvenida/ · inicio/ ·
                   catalogo/ · lista/ · ficha/ · buscar/ · ajustes/ · historial/ · descargas/
  app/src/debug/    …/trakt/GrabadorRespuestas.kt · DeshacerVisto.kt · AndroidManifest.xml
  app/src/release/  …/trakt/GrabadorRespuestas.kt (vacío)
  app/src/main/res/  font/ · drawable/ · mipmap-anydpi-v26/ · values/
  scripts/      comprobar.sh
  LICENSE · NOTICE.md · README.md
```

## Lista de orígenes

`Origenes` (en `:cerebro`) lleva una lista de orígenes configurable al compilar (`origenes.local.txt`, opcional); sin
ella, el idioma sale de las marcas del nombre del enlace.
