# Créditos y licencias

BalooTV en el móvil se distribuye bajo la **GPL-3.0** (ver [`LICENSE`](LICENSE)). Si repartes una versión modificada,
tiene que seguir siendo GPL-3.0 y con su código disponible.

## De dónde viene

El motor de `:cerebro` (motor de reproducción y descargas) y los AAR de Media3 de `app/libs/` vienen de
[BalooTV para Android TV](https://github.com/balootvapp/balootv), que es a su vez un fork de
[NuvioTV](https://github.com/NuvioMedia/NuvioTV) 1.1.0-beta.7, GPL-3.0. Cada fichero traído cita en su cabecera el
commit de origen. La interfaz del móvil y de la tablet es propia. Gracias a quienes hacen NuvioTV.

## Componentes de terceros

| Componente | Para qué | Licencia |
|---|---|---|
| [AndroidX Media3 / ExoPlayer](https://github.com/androidx/media) (incluidas las AAR de `app/libs/`) | Reproductor | Apache-2.0 |
| [FFmpeg](https://ffmpeg.org) (extensión de decodificadores de Media3) | Decodificar audio | LGPL-2.1 o posterior |
| [OkHttp](https://square.github.io/okhttp/), [Moshi](https://github.com/square/moshi), [Retrofit](https://square.github.io/retrofit/) | Red y JSON | Apache-2.0 |
| [Coil](https://coil-kt.github.io/coil/) | Imágenes | Apache-2.0 |
| [Haze](https://github.com/chrisbanes/haze) | Desenfoque de las barras | Apache-2.0 |
| Jetpack Compose, Material 3, Room, WorkManager, DataStore, Hilt y demás bibliotecas de AndroidX | Interfaz y base de la app | Apache-2.0 |
| [Google Sans Flex](https://fonts.google.com/specimen/Google+Sans+Flex) (`app/src/main/res/font/`) | Tipografía | SIL Open Font License 1.1 |
| Material Symbols | Iconos | Apache-2.0 |

La lista completa de dependencias está en `gradle/libs.versions.toml` y `app/build.gradle.kts`.

## Datos y servicios

- Este producto usa la API de TMDB, pero TMDB no lo respalda ni lo certifica.
- Trakt es un servicio de terceros; BalooTV solo se conecta a él con la cuenta de cada usuario.
- BalooTV no aloja, guarda ni proporciona contenido: cada usuario es responsable de lo que conecta y reproduce.
