# Zero Edition

<img src="docs/branding/zero-edition-icon.png" width="120" alt="Logo de Zero Edition">

Tu edición personal de noticias para Android. Un lector RSS local, offline-first, sin cuentas, sin servidores propios y sin tareas periódicas en segundo plano.

**[Web de descarga](https://zeroedition.vercel.app/)** · **[Descargar APK](https://github.com/jotapriet/ZeroEdition/releases/latest/download/ZeroEdition.apk)** · **[Versiones y SHA-256](https://github.com/jotapriet/ZeroEdition/releases/latest)**

Android 10 o superior. Descarga la APK y autoriza la instalación desde tu navegador cuando Android lo solicite. La versión pública usa una firma de distribución distinta de las builds de desarrollo: Android no permite actualizar entre ambas firmas. Desinstalar una app elimina sus datos locales.

## Qué incluye

- 37 feeds en español e inglés, 11 temas —incluida Música— y fuentes RSS personalizadas.
- Actualización manual o al abrir la aplicación según el intervalo elegido; sin WorkManager ni servicios periódicos.
- Lectura limpia con ajuste de letra, resumen RSS de respaldo, compartir y apertura en el navegador original.
- Guardados con texto disponible offline, búsqueda local y filtro por tema. Las imágenes remotas requieren conexión.
- Noticias similares agrupadas con acceso a la cobertura de otros medios y ranking local por frescura y similitud de titulares.
- Estados de lectura, ocultación con Deshacer, recuperación de noticias ocultas y bloqueo de medios.
- Temas claro/oscuro y colores dinámicos.
- Actualizaciones desde Ajustes y comprobación silenciosa al iniciar, con cambios de GitHub, descarga voluntaria y verificación de la APK antes de abrir el instalador.

## Proyecto

Kotlin, Jetpack Compose, Material 3, MVVM y capas aisladas. Room v3 con migraciones y consultas Flow; DataStore; Coroutines/StateFlow; Koin; Navigation Compose tipada; OkHttp/Retrofit; Jsoup.

```text
app/src/main/java/com/example/zeroedition/
  domain/   Modelos, contratos y casos de uso
  data/     Room, catálogo, red, parsing y extracción
  di/       Inyección de dependencias
  ui/       Navegación, pantallas y ViewModels
app/src/main/assets/catalog/  Fuentes iniciales
app/src/test/                 Pruebas JVM
app/src/androidTest/          Room, migraciones, UI y regresiones Android
app/schemas/                  Esquemas Room versionados
landing/                      Web estática de descarga
```

## Compilar

JDK 25 (o descarga automática del toolchain por Gradle), Android SDK 37 y Build Tools 36.0.0. Puedes usar el JDK incluido en Android Studio. Configura tu SDK mediante `ANDROID_HOME` o un archivo local `local.properties`.

```sh
./gradlew :app:assembleDebug :app:testDebugUnitTest :app:lintDebug
```

En Windows usa `gradlew.bat`. La APK de desarrollo aparece en `app/build/outputs/apk/debug/`.

La firma de distribución usa exclusivamente variables de entorno. Consulta [compilación y distribución](docs/RELEASING.md) y [seguridad](SECURITY.md). No se incluyen claves, contraseñas, bases de datos del dispositivo ni configuración local.

## Web de descarga

HTML/CSS sin dependencias, cookies ni analítica. La configuración raíz `vercel.json` sirve únicamente `landing/`.

```sh
node tools/preview-landing.mjs
```

Abre `http://localhost:4173`. Para Vercel, importa este repositorio con Framework Preset **Other** y la raíz del repositorio como Root Directory.

## Detalles y límites

La extracción de contenido depende de cada medio; no evita muros de pago. Si falla, se muestra el resumen RSS. Las fuentes pueden cambiar sus feeds o restringir su acceso. El ranking y la agrupación son heurísticos locales, no verifican la veracidad de las noticias.

Los artículos guardados se conservan; los no guardados se limpian por antigüedad y límite de caché. Los datos se almacenan en el dispositivo. Las descargas contactan directamente con los medios; el sistema operativo puede aplicar sus propias políticas de copia de seguridad.

[Notas de arquitectura y desarrollo](docs/development-notes.md) · [Identidad visual](docs/branding/README.md)
