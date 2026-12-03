# Compilación y distribución

## APK de desarrollo

Con JDK 25 (o descarga automática del toolchain por Gradle), Android SDK 37 y Build Tools 36.0.0 disponibles:

```sh
./gradlew :app:assembleDebug :app:testDebugUnitTest :app:lintDebug
```

Android Studio incluye un JDK adecuado. Configura `sdk.dir` en tu archivo **local** `local.properties` o usa `ANDROID_HOME`. El SDK y las dependencias se descargan desde sus repositorios oficiales.

## APK pública firmada

Exporta estas variables desde tu gestor de secretos o tu sesión local:

- `ZEROEDITION_KEYSTORE_PATH`: ruta de tu keystore privado.
- `ZEROEDITION_STORE_PASSWORD`: contraseña del keystore.
- `ZEROEDITION_KEY_ALIAS`: alias de la clave.
- `ZEROEDITION_KEY_PASSWORD`: contraseña de la clave.

```sh
./gradlew :app:assembleRelease :app:testDebugUnitTest :app:lintRelease --no-configuration-cache
```

La APK se genera en `app/build/outputs/apk/release/app-release.apk`. Sin variables de firma, la variante release se genera sin firmar y no se debe distribuir como una APK instalable. No se usa la clave de desarrollo para las releases públicas.

Verifica la firma con `apksigner verify --verbose --print-certs`, calcula SHA-256 y adjunta a GitHub Releases `ZeroEdition.apk` y `SHA256SUMS.txt`. Se mantienen nombres estables para que el enlace `releases/latest/download/ZeroEdition.apk` siga funcionando en la landing. El código de la APK debe corresponder al commit etiquetado de su release.

## Metadatos de actualización de la aplicación

Desde la versión 1.1.0, la app consulta la última release estable de `jotapriet/ZeroEdition` al iniciarse, sin cuenta ni token. No descarga automáticamente la APK. Los errores de la consulta automática son silenciosos; Ajustes permite repetirla y muestra su resultado. Las notas de la release forman la lista de cambios del aviso.

Incrementa siempre `versionCode` y `versionName` al preparar una APK nueva. Genera además **update.json** a partir de esa misma APK firmada y adjúntalo a la release:

```powershell
./tools/Create-UpdateManifest.ps1 -ApkPath ./ZeroEdition.apk -AaptPath /ruta/al/sdk/build-tools/36.0.0/aapt.exe -OutputPath ./update.json
```

El manifiesto contiene el paquete, `versionCode`, `versionName`, nombre del asset y SHA-256 extraídos de la APK; no contiene credenciales. Permite comparar el código real de versión sin descargar todo el instalador. Para releases antiguas sin manifiesto se compara la etiqueta numérica, normalizando `1.0` y `1.0.0`; la versión interna real se verifica obligatoriamente después de descargar.

Solo se admiten releases estables con el asset `ZeroEdition.apk`, tamaño limitado y SHA-256 publicado por GitHub o en el manifiesto. Antes de instalar se comprueban tamaño, hash, identidad del paquete, versión superior, Android compatible y continuidad de firma. Una build de desarrollo no acepta una APK con firma de distribución distinta. No se sugiere desinstalar ni se borran datos para resolver esa diferencia.

La descarga vive en la caché privada y se cancela al salir de primer plano. No usa servicios ni tareas periódicas. Se comparte únicamente la URI temporal del instalador mediante FileProvider. Android solicita el permiso de instalación de esta fuente cuando el usuario pulsa Instalar, y confirma la instalación final. Pulsar «Más tarde» conserva el aviso en Ajustes durante esa sesión.

La primera APK pública y las compilaciones de desarrollo tienen firmas distintas. No se puede instalar una sobre la otra. Desinstalar elimina los datos locales; no se recomienda hacerlo sin valorar esa pérdida.

## Landing en Vercel

La web pública está en **https://zeroedition.vercel.app/**. Proyecto Vercel: `zeroedition`. La primera publicación se hizo con Drop to Deploy, subiendo exclusivamente HTML, CSS, logo y configuración estática, sin conectar la cuenta de GitHub a Vercel. Los pushes al repositorio no redespliegan automáticamente esta publicación.

Para actualizarla sin integración Git, prepara una carpeta con el contenido de `landing/` y una copia de `vercel.json` cuyo `outputDirectory` sea `.`. Usa Drop to Deploy sobre el proyecto existente `zeroedition`, conservando la configuración de cabeceras. No subas la raíz del proyecto Android ni los archivos de firma. La importación Git descrita a continuación es una alternativa para configurar despliegues automáticos.

Importa `jotapriet/ZeroEdition` con la raíz del repositorio como Root Directory y Framework Preset **Other**. `vercel.json` establece `landing` como directorio estático y omite instalación y compilación. Solo se sirve esa carpeta; el código Android y los archivos locales no son contenido web.

La landing no usa dependencias, JavaScript, cookies ni analítica. Para verla localmente:

```sh
node tools/preview-landing.mjs
```

Abre `http://127.0.0.1:4173`. No despliegues la raíz del repositorio sin respetar `outputDirectory`.
