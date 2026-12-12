# Cómo colaborar

Gracias por echar una mano. BalooTV para móvil se diseña para el móvil y la tablet: pantalla táctil, con el dedo,
y una distribución propia para la pantalla ancha.

## Qué se acepta

- Fallos, con pasos para reproducirlos.
- Mejoras pequeñas y acotadas.
- Para cambios grandes o de diseño, abre antes una propuesta y lo hablamos.

No se aceptan enlaces a contenido ni a servicios que lo proporcionen.

## Compilar

Kotlin y Jetpack Compose. Requisitos: JDK 21 y el SDK de Android (`compileSdk` 36).

1. La clave de TMDB y los ids de Trakt y SIMKL (`TMDB_API_KEY`, `TRAKT_CLIENT_ID`, `SIMKL_CLIENT_ID`) se leen de
   `local.properties` en la raíz (ignorado por Git) o de variables de entorno. Pon los tuyos: sin ellos compila igual,
   pero no carga las fichas. Quien compile pone su propio identificador de app de SIMKL (se crea gratis en
   simkl.com/settings/developer); sin él, la app compila y SIMKL sale como «no disponible».
2. Pasa las pruebas y compila:

```bash
bash scripts/comprobar.sh          # pruebas JVM y lint
./gradlew :app:assembleDebug
```

- **debug** (`app.balootv.movil.debug`): para el emulador y las pruebas; convive con la versión publicada.
- **release** (`app.balootv.movil`): minificada, con `arm64-v8a` y `armeabi-v7a`. Para firmarla hacen falta las cuatro
  `BALOOTV_MOVIL_RELEASE_*`, con tu propia clave.

El motor de reproducción (`:cerebro`) viene de BalooTV para la tele. El paquete del código es `app.balootv.movil`,
igual que el `applicationId`.

## Estilo

- Código nuevo, comentarios y textos en castellano de España.
- Commits cortos y en castellano.
- Nada de claves, correos, IPs ni rutas personales en el repositorio.

## Licencia

Al enviar una contribución aceptas que se publique bajo la [GPL-3.0](LICENSE), como el resto del proyecto.
