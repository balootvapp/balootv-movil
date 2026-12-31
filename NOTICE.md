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
| [FFmpeg](https://ffmpeg.org) 7.1.1, solo el decodificador MPEG-4 Parte 2 (`app/src/main/jniLibs/*/libmpeg4JNI.so`; código y forma de compilarlo en `app/nativo/mpeg4/`) | Decodificar la imagen de los vídeos DivX y Xvid | LGPL-2.1 o posterior |
| [OkHttp](https://lysine.dev/okhttp/), [Moshi](https://github.com/square/moshi), [Retrofit](https://lysine.dev/retrofit/) | Red y JSON | Apache-2.0 |
| [Coil](https://coil-kt.github.io/coil/) | Imágenes | Apache-2.0 |
| [Haze](https://github.com/chrisbanes/haze) | Desenfoque de las barras | Apache-2.0 |
| Jetpack Compose, Material 3, Room, WorkManager, DataStore, Hilt y demás bibliotecas de AndroidX | Interfaz y base de la app | Apache-2.0 |
| [Google Sans Flex](https://fonts.google.com/specimen/Google+Sans+Flex) (`app/src/main/res/font/`) | Tipografía | SIL Open Font License 1.1 |
| [Inter](https://rsms.me/inter/) (`app/src/main/res/font/inter_variable.ttf`; licencia en `app/src/main/assets/licencias/Inter-OFL.txt`) | Letra de los carteles con estilo. Copyright 2016 The Inter Project Authors | SIL Open Font License 1.1 |
| [Oswald](https://github.com/googlefonts/OswaldFont) (`app/src/main/res/font/oswald_semibold.ttf`, fijada en el peso 600; licencia en `app/src/main/assets/licencias/Oswald-OFL.txt`) | Letra marcada de los carteles (estilos Editorial y Noir). Copyright 2016 The Oswald Project Authors | SIL Open Font License 1.1 |
| Material Symbols | Iconos | Apache-2.0 |

La lista completa de dependencias está en `gradle/libs.versions.toml` y `app/build.gradle.kts`.

### FFmpeg del decodificador MPEG-4

`libmpeg4JNI.so` lleva enlazadas estáticas `libavcodec` y `libavutil` de **FFmpeg 7.1.1** sin cambios, con licencia
LGPL-2.1 o posterior. Su código fuente es el oficial,
[ffmpeg-7.1.1.tar.xz](https://ffmpeg.org/releases/ffmpeg-7.1.1.tar.xz) (firma en
[ffmpeg-7.1.1.tar.xz.asc](https://ffmpeg.org/releases/ffmpeg-7.1.1.tar.xz.asc)). La receta para volver a compilarla
y las opciones exactas de compilación están en `app/nativo/mpeg4/` (`compilar.sh` y `ffmpeg-contenedor.sh`), junto al
código propio que la une a la app (`mpeg4_jni.c`). Con eso cualquiera puede compilar la biblioteca con otra versión
de FFmpeg o con cambios suyos y ponerla en `app/src/main/jniLibs/`.

## Datos y servicios

- Este producto usa la API de TMDB, pero TMDB no lo respalda ni lo certifica.
- Trakt y SIMKL son servicios de terceros; BalooTV solo se conecta a ellos con la cuenta de cada usuario.
- Las notas de otras webs en los carteles son datos de MDBList (mdblist.com), con la clave de cada usuario. Los
  logotipos de esas webs son dibujos propios y sencillos; las marcas son de sus dueños.
- Otros servicios públicos a los que se conecta, sin cuenta y sin que ninguno respalde ni certifique BalooTV:
  AniList (anilist.co, las filas de Anime), IntroDB (introdb.app, saltos de intro y de créditos), AniSkip
  (aniskip.com), TheIntroDB (theintrodb.org) y ARM (arm.haglund.dev), para los saltos del anime y las correspondencias de episodios, Cinemeta, el
  catálogo público de Stremio (stremio.com, episodios, premios y nota de IMDb), y OpenSubtitles (opensubtitles.com) por el
  servicio público de Stremio (subtítulos de fuera). Qué se les envía, en [`LEGAL.md`](LEGAL.md).
- BalooTV no aloja, guarda ni proporciona contenido: cada usuario es responsable de lo que conecta y reproduce.
