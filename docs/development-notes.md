# ZeroEdition — MVP (Fases 1 a 5)

Hub local de noticias. Esta entrega incluye persistencia, red, parsing, extracción, ranking local, preferencias y actualización bajo demanda. Incluye pantallas Compose y actividad launcher desde Fase 4.

## Estructura

- `domain/model`: tipos independientes de Android.
- `data/local/entity`: cinco tablas Room y modelos con relaciones.
- `data/local/dao`: Flow, filtros, búsqueda, lectura, guardados y mantenimiento.
- `data/local/seed`: catálogo serializable y carga transaccional idempotente.
- `di`: Room, DAOs y seeder mediante Koin.
- `ui`: navegación tipada, componentes, pantallas y ViewModels Compose.
- `app/schemas`: esquema exportado por KSP, versionado para futuras migraciones.
- `tools/Verify-Catalog.ps1`: comprobación manual de feeds públicos.
- `docs/feed-validation.json`: resultados HTTP/XML de la última comprobación.

## Persistencia

Fechas en milisegundos UTC. IDs estables de texto. Cada fuente tiene idioma y una clave de medio (`publisherKey`): bloquear un medio desactiva su aparición en todos sus feeds. Temas muchos-a-muchos tanto para fuentes como para artículos. Los temas de un artículo son una instantánea independiente de futuros cambios en la fuente.

La identidad de artículo es única por fuente: GUID/Atom ID, o URL normalizada si falta. RoomNewsStore genera IDs SHA-256 estables y reutiliza el ID persistido para las relaciones. La normalización elimina fragmentos y parámetros de tracking conocidos conservando los parámetros funcionales. La agrupación entre medios conserva cada artículo y sus estados, asignando clusterKey y número de medios distintos. Las inserciones ignoran duplicados para preservar lectura, guardado y texto extraído. No usar REPLACE con artículos ni fuentes.

`observeEdition` limita a 200 resultados y combina fecha en horas con boost persistido. El boost añade 0,5 horas por medio adicional, hasta dos horas. `observeSaved` incluye artículos de medios silenciados y busca texto local con coincidencia literal insensible a mayúsculas ASCII (SQLite lower no hace normalización de acentos). Las búsquedas y el ranking tienen límites explícitos; no hay carga ilimitada de artículos en la UI. `deleteOldUnsaved` conserva los guardados y elimina relaciones por cascada. El mantenimiento aplica siete días de retención y un máximo adicional de 10.000 artículos no guardados.

Los textos extraídos se almacenan en `contentText` como texto plano. LoadArticle extrae y persiste contenido, o el resumen RSS como fallback, y confirma el guardado en la misma transacción. El texto queda disponible offline; las imágenes remotas no se descargan para uso offline. Las fuentes no se borran físicamente mientras tengan artículos (RESTRICT), para conservar guardados.

## Inicialización

La Application registra Koin sin lanzar trabajo. En el arranque en primer plano, `RefreshNews` invoca `CatalogSeeder.seed()` antes de consultar fuentes/preferencias. MainActivity conecta el coordinador mediante repeatOnLifecycle(STARTED). Lee assets en IO y hace una sola transacción; repetirlo no reactiva ni desbloquea fuentes existentes. No hay callbacks con carreras de inicialización, servicios, jobs ni WorkManager. El seed no accede a Internet.

MainActivity es la actividad launcher. No se usa fallbackToDestructiveMigration; cualquier cambio desde versión 1 requerirá migración y verificación con el esquema exportado.

## Catálogo

29 feeds comprobados con HTTP 200, XML RSS/Atom y al menos una entrada, el 3 de diciembre de 2026. Incluye ES/EN y los diez temas base. Cada feed temático cuenta como fuente; varios pertenecen al mismo medio y comparten publisherKey. BBC documenta sus feeds y Guardian documenta el sufijo `/rss`: https://support.bbc.co.uk/platform/feeds/LastFifty.htm y https://www.theguardian.com/help/feeds.

Las URLs de RTVE, El Economista y Crunchyroll que fallaron se excluyen del catálogo. La comprobación no garantiza disponibilidad futura, acceso al artículo completo ni licencia para redistribuir contenido.

Para repetir la comprobación manual: `pwsh -File tools/Verify-Catalog.ps1`. Requiere Internet; regenera catálogo e informe con las URLs que pasen la comprobación. Revisar el diff antes de aceptar cambios.

## Validación

`./gradlew.bat :app:assembleDebug :app:testDebugUnitTest`

`./gradlew.bat :app:connectedDebugAndroidTest` requiere dispositivo o emulador. Las pruebas instrumentadas comprueban claves únicas, relaciones, conservación de guardados, bloqueo y seed repetido. Parser, extractor, red HTTPS local, sincronización concurrente, cancelación, validación de fuentes y lectura offline tienen pruebas JVM. También hay pruebas JVM de ranking, preferencias reales en disco y actualización al abrir.

## Fase 2: red y casos de uso

- `data/remote/HttpNewsNetwork`: Retrofit + OkHttp, sin caché HTTP ni cookies persistentes. HTTPS obligatorio, credenciales en URLs rechazadas y redirecciones a HTTP desactivadas. Timeouts: conexión/escritura 8 s, lectura 10 s, llamada completa 20 s. Máximo de 4 MiB por respuesta, incluso transferencias chunked/gzip. Respuestas y streams se cierran; cancelar la coroutine cancela la llamada, también durante lectura del cuerpo. Los cuerpos de error se descartan antes de que Retrofit intente almacenarlos completos.
- `FeedParser`: XML tolerante de Jsoup, RSS 2, RSS/RDF y Atom, CDATA, namespaces habituales, xml:base y enlaces relativos, fechas RFC/ISO, autor y miniaturas. No resuelve entidades externas. Hasta 200 entradas por fuente; ignora entradas sin título/URL utilizable y duplicados por identidad. Fecha ausente/inválida usa hora de descarga y fechas futuras se limitan a esa hora. Una página HTML de error no es un feed válido.
- `ReadabilityExtractor`: puntúa contenedores por párrafos y densidad de enlaces, prioriza article/articleBody y elimina navegación, scripts, anuncios, comentarios y otros bloques accesorios. Devuelve título, autor, imagen y texto plano con párrafos. Si el contenido es insuficiente, falla para activar el resumen RSS. No ejecuta JavaScript ni elude paywalls; es una heurística, no garantiza extracción de todos los sitios.
- `domain/repository`: puertos independientes de Room/Android para red, parsing y persistencia.
- `RoomNewsStore`: inserción de artículos y relaciones, estado por fuente, caché de lectura y guardado transaccional. Sin cambios en tablas/esquema v1.
- `di/NetworkModule`: servicios registrados en Koin, sin iniciar descargas.

### Integración posterior

La UI usará `RefreshNews.onOpen()` o `RefreshNews.manual()`. Internamente inicializa el catálogo y llama a `SyncFeeds(languages)` desde una coroutine de primer plano. Un conjunto vacío selecciona todos los idiomas. El caso de uso usa `supervisorScope`, `async/awaitAll`, semáforo de cuatro y mutex para serializar sincronizaciones simultáneas. Cada fuente tiene un presupuesto de 25 s después de adquirir permiso. Devuelve `SyncReport` con insertados, no modificados y errores por fuente; ningún error de red/parsing de una fuente aborta las otras. Los fallos de lectura inicial del catálogo/BD se propagan al coordinador para mostrar un error global. La cancelación del llamador se propaga y no se registra como fallo de red.

ETag/Last-Modified se envían en siguientes consultas. Un 304 conserva artículos y validadores previos si el servidor no envía otros. La fecha de intento/éxito se actualiza al procesar cada respuesta. Room permanece como fuente de verdad.

`LoadArticle(id)` marca leído e intenta extraer contenido; si falla, persiste un fallback RSS. `LoadArticle(id, save = true, markRead = false)` permite guardar desde una tarjeta sin marcar leído. El contenido extraído se reutiliza sin red. Un fallback guardado también se reutiliza offline; uno no guardado vuelve a intentar extracción al abrirlo de nuevo. Un guardado solo finaliza cuando texto y estado están persistidos. Cancelar no convierte la petición en fallback ni confirma un nuevo guardado.

`AddCustomSource(url, language, topics)` descarga y comprueba RSS/Atom antes de guardar, detecta título, valida temas y rechaza duplicados. Admite feeds vacíos válidos con título. Una fuente nueva hereda el bloqueo de su publisherKey si ya existe un feed bloqueado con la misma clave (host sin www). No hay descubrimiento automático de feeds desde páginas HTML: el formulario recibirá una URL RSS/Atom.

La Fase 4 conecta estos casos de uso a ViewModels, reader y acciones. No hay servicios ni sincronización programada.

## Fase 3: preferencias y mantenimiento local

### Preferencias

`UserPreferencesRepository` expone un Flow con ajustes tipados y fechas de actualización. `DataStoreUserPreferences` usa Preferences DataStore como instancia única mediante el delegado de Context. Valores iniciales: ES, intervalo 3 h, tema del sistema, Dynamic Color activo, tamaño de lectura 1,0 y mostrar leídos. Los intervalos admitidos son 1, 3 y 6 h; el tamaño de lectura admite 0,8–1,6. La selección de temas e idiomas queda persistida y se aplica a filtros/onboarding.

`completeOnboarding(UserSettings(...))` valida idiomas, al menos un tema y tamaño de lectura, y escribe todo atómicamente. `updateSettings { it.copy(...) }` aplica una transformación pura sobre el último valor para no sobrescribir cambios concurrentes ni fechas de sincronización. Cambiar idiomas invalida el intervalo pendiente para permitir actualizar el contenido de los nuevos idiomas al abrir. Los IDs de temas deben proceder del catálogo Room; DataStore valida su formato, no consulta Room.

Lecturas/escrituras que fallen por IO se propagan para que el coordinador/UI muestre el error. Un fichero protobuf corrupto se reemplaza por preferencias vacías mediante ReplaceFileCorruptionHandler; esto restablece los ajustes y vuelve a mostrar onboarding, conservando la base de datos de artículos. Valores enum desconocidos usan valores iniciales y el tamaño de lectura se acota. Las pruebas JVM escriben y reabren un DataStore real en un directorio temporal.

### Agrupación y ordenación

`HeadlineRanker` normaliza mayúsculas, acentos, puntuación y palabras vacías ES/EN. Usa conjuntos de tokens y Jaccard >= 0,55, con al menos tres tokens útiles, mismo idioma y distancia máxima de seis horas entre todos los miembros del grupo. El enlace completo evita unir por una cadena de similitudes cuyos extremos no coinciden. Diferencias en negaciones o tokens puramente numéricos impiden agrupar.

Solo cuenta publishers distintos, no feeds, para el badge y el boost. Los feeds del mismo medio comparten publisherKey. El clusterKey es un hash del ID menor del grupo: resulta determinista para el mismo conjunto de candidatos, aunque puede cambiar si cambia la composición del grupo. No se traduce ni se detecta semántica: paráfrasis y variantes morfológicas pueden quedar separadas y sigue habiendo posibilidad de falsos positivos. No se borran ni fusionan artículos similares, para preservar la elección de fuente y los estados de lectura/guardado.

Room ordena por `publishedAt / 3600000.0 + relevanceBoost`, con desempate por ID. El boost es `min(2, 0.5 * (mediosDistintos - 1))`. Por eso una noticia más de dos horas más nueva gana incluso frente a cobertura extensa. Los repetidos de una misma fuente ya se deduplican por identidad en Fase 2; aquí se agrupan coberturas entre fuentes.

### Limpieza y rendimiento

`MaintainLocalNews` calcula rankings fuera del hilo principal a partir de una proyección ligera de hasta 1.000 artículos activos/no bloqueados de las últimas 48 h; no lee cuerpos extraídos. El coste de comparación está acotado y se ejecuta en Dispatchers.Default. Después, `RoomMaintenanceStore` hace una transacción que resetea rankings antiguos (incluidos medios ahora bloqueados), aplica el cálculo, elimina no guardados con fecha anterior a siete días y conserva como máximo los 10.000 no guardados más recientes. Las relaciones se eliminan por cascada. Los guardados quedan exentos de ambos límites. Los artículos fuera de la ventana/límite de cálculo mantienen orden cronológico sin boost.

Las pruebas instrumentadas comprueban conservación de guardados, límite por antigüedad y número, exclusión de medios bloqueados/desactivados y eliminación de rankings obsoletos. Se han ejecutado correctamente en el emulador Android de la Fase 4. El esquema Room sigue en v1: solo se han añadido consultas/proyecciones.

### Coordinación de primer plano

Inyectar `RefreshNews` en el ViewModel y llamar `onOpen()` al entrar en primer plano, usando una coroutine ligada a ese primer plano; llamar `manual()` para pull-to-refresh. La UI observará `state: StateFlow<RefreshState>` para progreso y último resultado. Construir el coordinador u observar su estado no inicia trabajo. La primera llamada carga el seed, una sola vez por instancia, antes de consultar preferencias.

Antes de completar onboarding, ambos métodos devuelven ONBOARDING_REQUIRED y no acceden a la red. Después, `onOpen()` comprueba el intervalo desde el último intento completado; `manual()` lo omite. Se serializa toda la operación y se vuelve a leer DataStore dentro del mutex, evitando varias sincronizaciones por aperturas concurrentes. Si el reloj retrocede respecto a la fecha guardada, se permite actualizar. No hay temporizadores, jobs ni trabajo al construir Application.

Tras completar una sincronización con al menos una fuente se registra la fecha del intento, incluso si todas fallan, para evitar insistir en cada apertura offline. El usuario puede reintentar manualmente. El último éxito solo avanza si al menos una fuente respondió correctamente (incluye 304). No se registra intento ni éxito para una sincronización cancelada o sin fuentes. La fecha usada es la de finalización. Los resultados parciales por fuente permanecen disponibles en `RefreshResult.sync`.

El mantenimiento se ejecuta también cuando aún no toca red o todas las fuentes fallan. Un fallo global de red/BD o mantenimiento devuelve FAILED con detalles y conserva cualquier resultado parcial ya obtenido. COMPLETED significa que la operación acabó; para avisar de feeds fallidos, la UI debe consultar `sync.failures`. La cancelación se propaga y quita el estado de carga. Las preferencias del usuario determinan los idiomas de sincronización; la selección de temas se aplicará al feed de la UI, sin desactivar automáticamente fuentes.

Después de bloquear/desactivar fuentes, la UI puede invocar `LocalMaintenance` para recalcular badges inmediatamente sin red. No llamar directamente a `SyncFeeds` desde las pantallas: omitiría el control de intervalo y el mantenimiento. El coordinador está conectado al ciclo de vida desde Fase 4.

## Fase 4: aplicación Compose

La aplicación ya se puede instalar y abrir. `MainActivity` configura edge-to-edge y recibe `HubViewModel` mediante Koin. La UI depende de modelos y puertos de dominio; Room se adapta mediante `RoomHubRepository`. `HubState` representa arranque, error recuperable y contenido preparado. Navigation Compose usa destinos @Serializable (`Edition`, `Saved`, `Sources`, `Settings`, `Reader(id)`); no concatena IDs en rutas.

- **Onboarding**: idiomas ES/EN y los de fuentes personalizadas, temas y actualización cada 1/3/6 h; preferencias atómicas y botón deshabilitado sin selecciones. Solo aparece antes de completarlo.
- **Edición**: última actualización, chips de temas elegidos, filtro persistente de leídas, botón accesible de actualizar y PullToRefreshBox. Las tarjetas muestran medio, idioma, antigüedad, imagen opcional, cobertura y acciones para guardar, cambiar lectura y silenciar el medio completo. Marcar todo como leído afecta a todos los artículos de fuentes activas/no bloqueadas.
- **Lector**: marca leído al abrir, muestra texto extraído en párrafos seleccionables y tipografía serif, guarda sin conexión, comparte mediante ACTION_SEND y abre la URL original con CustomTabsIntent. Incluye A−/A+ persistentes y explica cuándo muestra un resumen RSS. El guardado solo se confirma tras persistir el texto. Las imágenes no forman parte de la garantía offline.
- **Guardados**: búsqueda local en título y contenido, filtro por todos los temas del catálogo y acceso a los guardados incluso cuando su medio esté silenciado. Quitar de guardados vuelve a someter el artículo a la política de limpieza.
- **Fuentes**: filtros por tema/idioma, switches de activación, listado de silenciados y desbloqueo por medio. El formulario permite URL RSS/Atom HTTPS, código de idioma y varios temas, y valida la descarga antes de insertar. El título se detecta automáticamente. Los errores se muestran sin cerrar el formulario. Tras añadir o activar fuentes, se puede actualizar manualmente la edición.
- **Ajustes**: idiomas, intereses, intervalo, tema claro/oscuro/sistema, Dynamic Color desde Android 12 y tamaño de lectura. Los cambios se guardan en DataStore.

Las listas consultan proyecciones ligeras sin `contentText` y se cargan en bloques de 200 mediante «Cargar más»: máximo 2.000 tarjetas en Edición y 10.000 en Guardados. Búsqueda con debounce de 250 ms y consultas canceladas al cambiar filtros. Los cambios de preferencias se combinan con Room; cambiar los idiomas de lectura invalida el intervalo pendiente para la siguiente apertura o actualización manual. La UI en esta versión está en español; los filtros ES/EN se refieren al idioma del contenido.

`HubViewModel.foreground()` se ejecuta en el scope de repeatOnLifecycle(STARTED). Sincronizaciones manuales, extracción al guardar desde tarjetas y validación de fuentes son hijos de ese scope; se cancelan al detenerse la actividad. El lector aplica el mismo contrato con el lifecycle del destino de navegación. Las operaciones locales de preferencias/lectura permanecen en viewModelScope. El reloj relativo se actualiza una vez por minuto solo mientras su pantalla está visible. No se registra ningún trabajo periódico ni se abre una conexión desde Application.

Coil muestra miniaturas y oculta imágenes que fallen. Reutiliza un cliente OkHttp con timeouts estrictos y HTTPS; la caché de miniaturas tiene un máximo de 32 MiB y puede ser eliminada por Android. El texto de guardados continúa en Room independientemente de esa caché.

### Validación de Fase 4

- Compilación debug, compilación del APK de pruebas, suite JVM y Android Lint.
- Pruebas Room ejecutadas en un AVD Android API 37: seed idempotente, conservación de guardados, metadatos HTTP, limpieza por edad/cantidad y recálculo de relevancia tras bloquear medios.
- Recorrido Compose con red controlada exclusivamente en el APK de pruebas: onboarding, sincronización, lector, guardado, A+, lectura offline, recreación de la actividad, activación/silenciado/desbloqueo de fuentes y tema oscuro. La aplicación de producción sigue usando las fuentes reales.
- Capturas de revisión en `app/build/ui-check/`. El ejecutor Gradle desinstala las apps de prueba al terminar; para conservar capturas se puede instalar ambos APKs y ejecutar el runner directamente con adb en un emulador de pruebas.

APK instalable: `app/build/outputs/apk/debug/app-debug.apk`. Para compilar: `./gradlew.bat :app:assembleDebug`. Para pruebas con emulador: `./gradlew.bat :app:connectedDebugAndroidTest`. La Fase 5 completa skeletons, estados de recuperación y pruebas de regresión.

Resultado de la verificación de esta entrega: **42 pruebas JVM y 6 pruebas instrumentadas correctas** (5 Room + 1 recorrido Compose). `lintDebug`: 0 errores; quedan 31 avisos no bloqueantes, principalmente versiones de dependencias y recursos heredados de la plantilla. Se han revisado capturas de onboarding, Edición, lector, fuentes y ajustes claro/oscuro. El log del runner directo está en `app/build/ui-check/instrumentation.txt`.

## Fase 5: cierre del MVP

### Estados de carga, error y vacío

`presentList` es una política de presentación pura y probada que distingue biblioteca vacía, búsqueda/tema sin coincidencias, fuentes desactivadas, primera edición todavía sin noticias y fallos de actualización. Cada estado ofrece una acción concreta: explorar Edición, limpiar filtros, revisar fuentes o reintentar. Una búsqueda formada solo por espacios se trata como vacía.

La carga inicial de listas y del lector utiliza skeletons estáticos, anunciados como una única región de progreso para TalkBack. No añaden animaciones ni temporizadores. Mientras se descargan las primeras noticias se muestra la carga, sin declarar que la edición está al día. Cuando ya hay artículos locales, un fallo remoto mantiene las tarjetas visibles y añade un aviso con reintento y acceso a las fuentes. El aviso se basa en los errores persistidos por fuente, por lo que sigue disponible tras volver al primer plano, y permanece fuera del scroll para que no quede oculto al conservar la posición de la lista.

El lector mantiene el texto tras un error de guardado y «Reintentar acción» repite la operación que falló. Los errores iniciales del lector siguen ofreciendo reintento. Los errores de lectura de DataStore/Room en las listas se convierten en estados recuperables, sin terminar el proceso de la app; la acción de reintento vuelve a suscribirse a los flujos.

### Regresiones corregidas

- Atom con prefijo (`atom:feed`, `atom:entry`, etc.), bases XML heredadas y preferencia por la alternativa HTML cuando hay varios links.
- Imágenes relativas en contenido/resumen y RSS/RDF con codificación declarada diferente de UTF-8.
- Las entradas inválidas o duplicadas no consumen el cupo de 200 artículos válidos. La exploración está limitada a 2.000 nodos de entrada por respuesta, además del límite HTTP de 4 MiB.
- El extractor elimina bloques ocultos mediante estilo inline, conserva el título de documento si h1 está vacío y prioriza un article/articleBody sustancial frente a párrafos ajenos de un main más amplio.
- Al cambiar los intereses se ignora un chip antiguo que ya no pertenece a la selección actual.

### Pruebas y alcance

La suite JVM cubre parser, extractor, ranking, HTTP HTTPS/304/límites/cancelación, sincronización concurrente, DataStore real en disco, política de actualización, guardado offline y recuperación de ViewModels. Las pruebas de ranking comprueban límite temporal inclusivo, identidad repetida, refuerzo acotado y ausencia de boost por repetir feeds del mismo medio.

Las pruebas Android incluyen las cinco pruebas Room y pruebas Compose de skeleton accesible, vacío de búsqueda, aviso con caché visible y botones de recuperación. El recorrido completo verifica además fallo de actualización sin perder artículos, búsqueda sin coincidencias y limpieza de filtros, rechazo de una respuesta HTML como feed y posterior alta del feed corregido sin perder el formulario. La red de este recorrido está controlada y la base de datos está en memoria exclusivamente en el APK de pruebas.

Los APKs, capturas y logs de verificación son artefactos de build, no datos de ejemplo incorporados a la app. Las capturas de esta fase están en `app/build/phase5-check/`. Para regenerar los checks:

```powershell
./gradlew.bat :app:assembleDebug :app:testDebugUnitTest :app:assembleDebugAndroidTest :app:lintDebug
./gradlew.bat :app:connectedDebugAndroidTest
```

La segunda orden necesita un dispositivo/emulador. El catálogo público puede cambiar de disponibilidad; `tools/Verify-Catalog.ps1` permite comprobar sus URLs bajo demanda. La extracción continúa siendo heurística: páginas que dependan de JavaScript o no ofrezcan texto suficiente usan el resumen RSS. No se garantiza descargar la imagen para lectura offline. El APK debug está firmado para desarrollo; no se ha publicado ni configurado una firma de distribución.

**Verificación final del MVP:** 57 pruebas JVM y 10 instrumentadas correctas (5 Room, 1 recorrido completo y 4 pruebas de componentes/estados). Compilación debug y del APK de pruebas correctas. Android Lint: 0 errores y 31 avisos no bloqueantes. Log final del runner: `app/build/phase5-check/instrumentation-final.txt`. Se revisaron las capturas de skeletons, edición con fallos remotos, búsqueda vacía y validación de fuentes.

### Diagnóstico opcional de Microsiervos

`MicrosiervosLiveTest` comprueba la descarga y el parsing con el cliente real y una segunda petición condicional. Está omitido por defecto para mantener la suite normal sin dependencia de Internet. Para ejecutarlo manualmente:

```powershell
$env:ZEROEDITION_LIVE_FEED_TEST='1'
./gradlew.bat :app:testDebugUnitTest --tests com.example.zeroedition.MicrosiervosLiveTest --rerun-tasks
Remove-Item Env:ZEROEDITION_LIVE_FEED_TEST
```

La comprobación real del 3 de diciembre de 2026 obtuvo 15 noticias. También se verificó la app actualizada en Android: 15 artículos persistidos para `es-microsiervos` y `lastError` vacío. Si reaparece «Feed sin entradas utilizables», comprobar primero que el APK instalado incluya la normalización de enlaces HTTP antiguos a HTTPS; actualizar el código del workspace no actualiza automáticamente una app ya instalada.

### Ocultar noticias (Room v2)

Cada tarjeta de Edición incluye un botón con el icono de ojo tachado y la etiqueta accesible «Ocultar noticia». Al pulsarlo, el artículo desaparece del feed de forma reactiva y se confirma con «Noticia oculta».

La decisión se guarda en `hidden_articles`, identificada por fuente + identidad RSS/Atom. Es independiente del cuerpo del artículo: la limpieza de la caché no la elimina y la sincronización ignora esas identidades aunque vuelva a recibirlas. Las consultas de Edición y los candidatos de ranking excluyen las noticias ocultas. La noticia conserva su estado de lectura; si estaba guardada, continúa en Guardados para lectura offline. El botón de ocultar se ofrece en Edición.

La migración `MIGRATION_1_2` crea la nueva tabla sin borrar ni reconstruir fuentes, artículos o guardados. Se exporta el esquema v2 y se conserva el v1 para verificar actualizaciones. Las pruebas cubren migración con contenido guardado, persistencia al reabrir la base de datos, sincronización repetida, limpieza de artículos antiguos y ocultación desde la UI seguida de actualización y recreación de la actividad.

Verificación de ocultación: 59 pruebas JVM correctas (la prueba opcional con Internet se omite), 12 pruebas Android correctas y Lint sin errores. La prueba de UI oculta una noticia, vuelve a sincronizar y recrea la actividad; la noticia sigue excluida. También se instaló la compilación validada en el emulador de uso, con migración de sus datos existentes, y se comprobó la presencia de «Ocultar noticia».

### Deshacer y recuperar noticias ocultas (Room v3)

Al ocultar una noticia, el aviso incluye **Deshacer**. La acción apunta a la identidad concreta de esa noticia, incluso cuando se ocultan varias seguidas. Cada aviso tiene su propio identificador para que el cierre de un aviso anterior no borre uno nuevo.

En **Ajustes → Noticias ocultas** se pueden consultar los títulos, medios y fecha de ocultación y pulsar **Restaurar**. La lista se actualiza al restaurar y muestra un estado vacío cuando ya no quedan noticias ocultas. La restauración es local, no reactiva medios bloqueados y respeta los filtros de Edición. Las operaciones duplicadas se evitan y los errores dejan disponible un nuevo intento.

Room v3 conserva en cada ocultación una copia breve del título, URL, resumen (hasta 2.000 caracteres), idioma, fecha de publicación e identidad/estado de lectura. Esto permite reconstruir la tarjeta si se eliminó su caché. Si la noticia aún existe, se conserva su contenido completo y los estados de leído/guardado. La fecha de publicación no cambia al restaurarla. Se renueva la antigüedad de su copia local para evitar que la limpieza por edad la elimine inmediatamente; esta limpieza exige ahora que tanto la publicación como la copia local sean anteriores al umbral de siete días, manteniendo el límite adicional de artículos no guardados.

`MIGRATION_2_3` añade estos datos y completa las ocultaciones previas cuando el artículo todavía está disponible. Si una ocultación antigua de v2 ya había perdido todo su contenido antes de actualizar, se explica en la lista: restaurarla retira el bloqueo y permite recibirla cuando vuelva a aparecer en su fuente. No se inventan títulos ni contenido de artículos ya eliminados.

Las pruebas comprueban Deshacer asociado a la noticia correcta, ocultaciones rápidas, cierre de avisos obsoletos, reintentos, migraciones desde v1/v2, reconstrucción tras limpieza y conservación del contenido offline guardado. El recorrido Android verifica tanto Deshacer en el aviso como Restaurar desde Ajustes después de recrear la actividad.

Verificación de Deshacer/recuperación: 61 pruebas JVM correctas (una prueba de red real opcional omitida), 15 pruebas Android correctas y Lint sin errores. Se verificaron ambas rutas de restauración, las migraciones a v3 y la recuperación offline tras limpiar la caché. Se conserva el log en `app/build/undo-check/instrumentation.txt` y una captura de la nueva pantalla en `app/build/undo-check/hidden-recovery.png`.

### Agrupación visual y cobertura

Edición muestra una tarjeta por grupo del ranking local. La representante es la versión más reciente que cumple los filtros (desempate por ID); se agrupa antes del límite de resultados. «Ver cobertura de otros medios» abre las versiones del acontecimiento, incluyendo las ya leídas. Si todas pertenecen al mismo medio, la acción se llama «Ver versiones de esta noticia».

La cobertura respeta idiomas, temas, fuentes activas, bloqueos y ocultaciones. Cada versión mantiene sus propios estados de leído y guardado. Guardados conserva las versiones por separado. «Ocultar esta versión» retira esa noticia: otro medio puede seguir representando el acontecimiento. Restaurar puede devolverla a Cobertura sin convertirla en la tarjeta principal.

Se reutiliza la agrupación de titulares del ranking: similitud de tokens, mismo idioma y ventana de seis horas, sobre hasta 1.000 candidatos de las últimas 48 horas. No se agrupan automáticamente noticias fuera de esos candidatos. No se necesita una nueva migración; Room sigue en v3.

### Música y catálogo v2

El catálogo incorpora el tema **Música** y ocho fuentes: JENESAISPOP, MondoSonoro, Muzikalia y EFE EME (ES); Pitchfork, Stereogum, The Guardian Music y NME Music (EN). El total es de 37 fuentes: 21 ES y 16 EN. Las ocho URLs devolvieron entradas válidas, verificadas también con el cliente y parser de producción; el informe está en `docs/music-feed-validation.json`.

El catálogo se amplía de forma idempotente al abrir la app. Conserva las preferencias y estados existentes y los nuevos feeds heredan los bloqueos del mismo editor. La descarga continúa siendo bajo demanda. Música está disponible en onboarding, ajustes y filtros. Todos los temas aparecen como filtros rápidos: «Mis temas» usa los intereses configurados y elegir un tema concreto permite consultarlo aunque no esté entre esos intereses.

`MusicFeedsLiveTest` es una comprobación opcional de los ocho feeds con Internet, activada mediante `ZEROEDITION_LIVE_FEED_TEST=1`. La suite normal no depende de la red.

Verificación de agrupación/Música: compilación y Lint correctos; 61 pruebas JVM correctas y dos comprobaciones de red opcionales omitidas en la suite normal. La comprobación opcional de Música se ejecutó aparte y validó los ocho feeds. En Android pasan las 19 pruebas: las 18 ajenas al recorrido de UI en la primera ejecución y el recorrido completo tras ajustar su expectativa de restauración a la nueva agrupación. Logs: `app/build/coverage-check/instrumentation.txt` y `journey-retry.txt`. Capturas revisadas: `event-coverage.png` y `music-edition.png`. APK instalado en el emulador de uso conservando sus datos.

### Corrección de JENESAISPOP en Android

Se reprodujo `NetworkOnMainThreadException` al consumir el cuerpo RSS en el callback por defecto de Retrofit en Android. El mensaje de esa excepción es nulo, por lo que la interfaz mostraba «Error de sincronización». Las pruebas JVM no lo detectaban porque no usan el ejecutor principal de Android.

`NewsHttpService.get` usa ahora `@SkipCallbackExecutor`: OkHttp entrega el callback en su trabajador y el cuerpo streaming se lee fuera del hilo principal, conservando límites de tamaño, tiempos de espera y cancelación. La URL del feed no cambia.

Regresión Android sin Internet: `StreamingNetworkTest` descarga una respuesta HTTPS local con cuerpo fragmentado y retrasado. Diagnóstico real optativo: `JenesaispopLiveTest`, con `-e liveFeeds 1`. Ambas pruebas pasan; compilación, suite JVM y Lint también. Tras instalar y actualizar manualmente la app del emulador, JENESAISPOP tiene 10 artículos y `lastError = null`. Log: `app/build/jenesaispop-android-check.txt`.
