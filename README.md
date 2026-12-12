# Nexa Android — 0.20.0

Nexa es un navegador Android con gestor de descargas integrado y un espacio separado para consultas de IA. La interfaz está inspirada en la organización visual de Seekee/Snaptube que compartiste, pero utiliza nombre, icono y diseño propios.

> **Estado:** proyecto fuente preparado para compilar con GitHub Actions. El workflow de GitHub Actions compila una APK Debug y la publica como artefacto descargable.



## Nexa 0.20.0 — directorio de fuentes externas

- Añade una pantalla **Fuentes de anime** enlazada desde Inicio.
- Incluye siete accesos externos para las fichas de Naruto, Akame ga Kill, My Instant Death Ability Is So Overpowered y Attack on Titan, además de PlaySpelis, PeliculaPlay y Solo Latino.
- Cada acceso abre la página original dentro del navegador WebView de Nexa.
- Los enlaces externos no se presentan como catálogo verificado ni como fuentes de descarga automática.
- Se conserva la política de no extraer reproductores protegidos, DRM ni recursos privados.
- Se incrementa versionCode a 25 y versionName a 0.20.0.

## Funciones incluidas

## Nexa 0.19.0 — Seekee-inspired rebuild

- Reworked the Home and Search flows around a compact browser-style bottom bar with back, Home, search, tabs and a menu.
- Added a dark search-results layout inspired by the user's reference: source favicon/domain, blue title, synopsis, poster, compact episode-number selector and a full-width Play/Open button.
- Added a DramasFree search adapter that restricts discovery to pages indexed under www3.dramasfree.com, then reads public page metadata, poster and same-domain episode links.
- Selecting Play opens the selected episode page in the built-in WebView. This release does not resolve protected players or extract video files from the site.
- The website's HTML could not be inspected from the build environment; episode-link parsing uses conservative public anchor text/URL patterns and is covered by parser tests.

## Nexa 0.18.1

- PeerTube license validation maps the official API IDs exactly: 1=CC BY, 2=CC BY-SA, 3=CC BY-ND, 7=CC0, 8=Public Domain Mark. NonCommercial variants and All Rights Reserved are excluded when the description omits a license URL.
- PeerTube NonCommercial license variants remain excluded from Nexa's automatic archive-download list.
- Added a unit test for license-ID based recognition.

## Nexa 0.18.0

- Added PeerTube search as a public-video source. Nexa accepts only results where the creator has enabled downloads, the public description includes a recognized Creative Commons/public-domain URL, and a direct MP4/WebM/Ogg file is exposed.
- Added Open Images as a direct-video archive source, checking the item page license and retaining attribution.
- Search history now stores web and anime searches separately from visited-link history. The links tab shows the website favicon and lets users reopen pages.
- Added Spanish, English, Portuguese and French options for Home, navigation, Settings and History. Other screens are not fully translated yet.
- AI provider keys entered by the user are stored encrypted using Android Keystore. No shared API key is embedded in the APK.
- Added an on-demand AI summary action to web search; the chat remains a separate conversational assistant. The model summarizes retrieved results only after the user taps the button.
- Added named public-page extractors for Facebook, Instagram, Vimeo, Dailymotion, Reddit, X and TikTok. They only accept direct media URLs exposed by HTML5/Open Graph metadata; protected embeds and private video APIs are not resolved.
- Android share intents can open a shared public Facebook URL in Nexa; a downloadable file appears only when the page exposes a normal direct media URL.
- PeerTube searches public instances and only accepts videos with `downloadEnabled=true`, a recognized license URL, and a direct downloadable video file.
- Direct media detection remains limited to public media URLs and downloads explicitly exposed by the source. No DRM/private-video bypass is included.

### Nexa 0.17.2

- Added Open Images as another archive-discovery option for animation and audiovisual material with item-specific Creative Commons or public-domain licensing.
- The Open Images entry opens the official media catalogue; users must review each item's license, attribution and non-commercial restrictions before downloading.
- This is an archive discovery option, not a new automatic anime-episode extractor.

## Nexa 0.17.1

- Añadidos accesos a archivos oficiales de animación histórica de la Library of Congress y Japanese Animated Film Classics (NFAJ).
- Los archivos históricos se presentan como consulta: se debe verificar el derecho por obra. NFAJ prohíbe la copia no autorizada y no se trata como proveedor de descargas automáticas.
- Se conserva el motor de descarga directa únicamente para archivos con permisos/licencias reconocidos.

## Nexa 0.17.0

- Buscar pasa a ser un destino permanente de la barra inferior; Perfil sigue accesible desde el encabezado de Inicio.
- Se añaden transiciones breves entre pantallas y un fundido más suave al entrar o salir del navegador.
- Se elimina una tarjeta de Anime que repetía un acceso ya disponible en Inicio.
- Para búsquedas por episodio, Nexa preselecciona el archivo abierto autorizado de menor tamaño y muestra una acción clara para descargar esa versión tras revisar la licencia.
- Las consultas como “Naruto capítulo 1” abren directamente el episodio; si no existe una copia descargable autorizada, se muestran opciones oficiales.


### Navegador
- WebView con JavaScript, DOM Storage y Safe Browsing.
- Campo de dirección que también permite buscar en Google.
- Navegación atrás/recargar, marcadores e historial local.
- Acepta enlaces `http`/`https` abiertos desde otras aplicaciones.
- Acepta texto compartido desde el menú Compartir de Android; si contiene una URL HTTP/HTTPS, Nexa abre esa página.
- Activa cookies de terceros para mejorar la compatibilidad de algunos sitios con reproductores embebidos. Las cookies permanecen en el almacenamiento de WebView.
- Permite páginas HTTP y contenido mixto en modo de compatibilidad para ampliar el acceso a sitios antiguos. Las conexiones HTTP no están cifradas; evita introducir contraseñas o datos privados en páginas que no usen HTTPS.

### Descargas
- Descargas HTTP/HTTPS administradas por el servicio nativo `DownloadManager` de Android.
- Captura del evento de descarga de WebView, enlaces directos comunes y fuentes de vídeo/audio que la página exponga directamente.
- Conserva User-Agent, cookies y Referer de la sesión web cuando están disponibles.
- Nombres de archivo únicos para evitar sobreescrituras por descargas repetidas.
- Notificaciones del sistema visibles durante la descarga y después de completarse.
- La lista actualiza el porcentaje y traduce códigos de error/pausa a mensajes entendibles.
- Permite descargas en segundo plano y varias tareas en cola.
- Preferencia **Solo Wi-Fi** para nuevas descargas. Permite Wi-Fi incluso cuando la red Wi-Fi está marcada como medida; excluye datos móviles.
- Ubicación de destino: `Descargas/Nexa`.

### Detección de archivos y multimedia
- Clasifica extensiones y tipos MIME: vídeo, audio, imágenes, documentos, archivos comprimidos, APK, código y otros.
- Analiza fuentes HTML5, etiquetas `<source>`, enlaces, recursos cargados y atributos `data-*` habituales.
- Observa solicitudes de recursos de la WebView sin bloquearlas ni modificarlas.
- Consulta APIs públicas disponibles de JW Player, Video.js y DPlayer.
- Cuando hay varias fuentes directas diferenciadas, permite elegir entre ellas. Solo muestra calidad si la página o el reproductor publica metadatos de resolución/calidad.
- Muestra un botón inferior de descarga cuando encuentra una fuente directa compatible.

### Búsqueda, temporadas y descargas de anime
- Búsqueda de un catálogo amplio de anime usando AniList GraphQL (hasta 30 resultados por consulta), con títulos alternativos, portada, sinopsis, formato, año, cantidad de episodios, géneros y puntuación cuando están disponibles.
- Si AniList no devuelve coincidencias, Nexa amplía la búsqueda de metadatos con Kitsu y Jikan (MyAnimeList). Estas fuentes ayudan a descubrir títulos y completar fichas, pero no proporcionan permiso ni enlaces para descargar episodios.
- Las listas de episodios admiten hasta 2.000 episodios por título y usan carga perezosa para que las series largas no generen una lista completa en memoria.
- Pantalla de detalle por título con episodios registrados en el catálogo y selector de temporadas/precuela-secuela cuando AniList publica esas relaciones.
- Búsqueda de vídeos con licencia abierta en Internet Archive y Wikimedia Commons; Nexa conserva la página de descripción y solo acepta archivos directos con licencias CC BY, CC BY-SA, CC BY-ND, CC0 o dominio público reconocidas.
- Commons puede aportar cortos, animaciones y material audiovisual libre; no garantiza episodios de anime comercial ni la disponibilidad de una temporada completa.
- Nexa solo muestra para descarga directa archivos MP4, M4V, WebM, OGV, MOV o MKV cuyo registro incluya una URL reconocida de Creative Commons BY, BY-SA, BY-ND, CC0 o Public Domain Mark.
- Muestra la ficha original, el nombre del archivo, formato, tamaño y licencia declarada.
- Cuando el nombre del archivo contiene una marca de episodio reconocible (por ejemplo, `S01E01`, `Episode 01` o `Capitulo 03`), Nexa lo asocia al episodio correspondiente y permite seleccionarlo individualmente o marcar todos los capítulos disponibles. Los archivos sin número aparecen como archivos completos/extra.
- Requiere que el usuario revise la ficha original y confirme que la licencia permite la descarga antes de habilitar la descarga individual o por lotes.
- Los archivos encontrados se añaden al gestor nativo de descargas de Android, en `Descargas/Nexa`, con notificación y soporte para la preferencia Solo Wi-Fi.
- La lista de episodios de AniList es información de catálogo; solo se puede descargar un episodio cuando el proveedor devuelve un archivo concreto que se puede asociar al episodio por el nombre del archivo (por ejemplo, `S01E01` o `Episode 01`). No se inventan enlaces ni episodios descargables.
- Si no se encuentra un archivo con licencia reconocida, Nexa ofrece consultar JustWatch para ver la disponibilidad legal según el país. Crunchyroll y otros servicios gestionan las descargas sin conexión dentro de sus propias aplicaciones.

**Importante sobre derechos:** Internet Archive indica que no garantiza el estado de copyright ni la exactitud de la información de derechos que aporta quien sube cada elemento. La licencia que Nexa muestra es una declaración del registro, no una verificación legal independiente. El usuario debe abrir la ficha original y revisar los términos antes de descargar o reutilizar el contenido. La búsqueda del catálogo AniList no significa que un título esté disponible para descarga.

### IA
- Pantalla de preguntas separada del navegador.
- Configuración local de endpoint compatible con OpenAI Chat Completions, modelo y clave API.
- La acción **Buscar en la web** abre una búsqueda de Google. La respuesta de IA por sí sola no está fundamentada en resultados web ni presenta citas automáticas.
- No se incluye ninguna clave API compartida dentro del proyecto.

## Compatibilidad y límites importantes

Nexa no es un descargador universal y no puede garantizar la descarga desde todas las páginas. La descarga funciona cuando el sitio entrega un archivo o una fuente HTTP/HTTPS directa que la sesión del navegador puede utilizar. Algunos sitios usan enlaces temporales, tokens, reproductores en contextos aislados, DRM, manifiestos HLS/DASH o controles de acceso propios.

Esta versión **no** reconstruye ni descarga streams HLS/DASH (`.m3u8` / `.mpd`), segmentos `.ts`/`.m4s`, direcciones `blob:`, ni contenido protegido por DRM. No evita paywalls, inicios de sesión, restricciones de acceso ni controles de derechos. Las calidades no se inventan: se ofrecen únicamente las variantes directas que el reproductor publique.

La app no incluye reproductor multimedia, funciones de subida ni integración con Google Drive en esta versión. Tampoco incluye todavía un sistema real de varias pestañas independientes.

## Compilar en GitHub (recomendado)

El repositorio ya incluye `.github/workflows/android.yml`.

1. Descarga y descomprime este ZIP.
2. Crea un repositorio nuevo en GitHub.
3. Sube **todo el contenido de la carpeta `NexaAndroid`** a la raíz del repositorio. La carpeta `.github/workflows` debe quedar en esa raíz; no dejes el proyecto dentro de una segunda carpeta `NexaAndroid/NexaAndroid`.
4. Abre la pestaña **Actions** del repositorio. Si GitHub pregunta, habilita GitHub Actions para el repositorio.
5. Selecciona **Build Android APK** y pulsa **Run workflow**. También se ejecuta al hacer `push` a `main` o `master` y en pull requests.
6. Cuando termine el workflow, abre la ejecución y descarga el artefacto **`nexa-debug-apk`**. Dentro está `app-debug.apk`.

El workflow instala JDK 21, Android SDK Platform 37 y Gradle 9.5.0; ejecuta lint, pruebas unitarias y `assembleDebug`. Se añadieron pruebas para el filtrado de licencias, detección de números de episodio y ordenación de recomendaciones por géneros compartidos/puntuación. Las versiones están fijadas para que la compilación no dependa de una versión aleatoria del entorno.

## Compilar localmente

Requisitos: JDK 21 y Android SDK Platform 37.

```bash
./gradlew --version
./gradlew --no-daemon :app:lintDebug :app:testDebugUnitTest :app:assembleDebug
```

En Windows:

```bat
gradlew.bat --version
gradlew.bat --no-daemon :app:lintDebug :app:testDebugUnitTest :app:assembleDebug
```

La APK Debug se genera en `app/build/outputs/apk/debug/app-debug.apk`.

## Versiones del proyecto

| Componente | Versión |
|---|---:|
| Android Gradle Plugin | 9.3.1 |
| Gradle | 9.5.0 |
| Kotlin / Compose compiler plugin | 2.5.0 |
| Compose BOM | 2026.12.00 |
| compileSdk | 37.1 |
| targetSdk | 36 |
| minSdk | 26 (Android 8.0) |
| versionCode / versionName | 18 / 0.16.1 |

## Seguridad de la clave de IA

La clave se guarda localmente en las preferencias privadas de la app. Eso es adecuado para una prueba personal, pero cada persona que controle su propio teléfono puede extraerla. Para distribuir Nexa a muchos usuarios, configura un backend y conserva la clave del proveedor únicamente en el servidor; no publiques una clave maestra en la APK ni en el repositorio.


## Fuentes de la búsqueda y descargas de anime

- **AniList** — API GraphQL para buscar títulos, formatos, años y cantidades de episodios: https://docs.anilist.co/guide/graphql/queries/media y https://docs.anilist.co/guide/graphql/.
- **Wikimedia Commons** — MediaWiki Action API busca archivos con `filetype:video` y devuelve la URL original y los metadatos `imageinfo/extmetadata` para comprobar la licencia: https://commons.wikimedia.org/w/api.php y https://commons.wikimedia.org/wiki/Commons:Machine-readable_data.
- **Internet Archive** — Advanced Search y Metadata API para localizar elementos y consultar los metadatos/archivos: https://archive.org/advancedsearch.php y https://archive.org/metadata/. Nexa solo acepta licencias CC reconocidas en el campo `licenseurl`, pero la declaración pertenece al uploader y debe verificarse en la ficha: https://archive.org/details/IDENTIFIER.
- **JustWatch** — guía de disponibilidad por región: https://www.justwatch.com/.
- **Crunchyroll** — búsqueda oficial: https://www.crunchyroll.com/search. Las descargas offline de sus títulos permanecen dentro de su propia aplicación y dependen de los términos del servicio.

Las descargas autorizadas de anime utilizan Internet Archive y Wikimedia Commons; ambas fuentes pueden devolver cero resultados para un título comercial. La metadata del catálogo no representa una autorización de descarga. Nexa no está afiliada ni certificada por AniList, Internet Archive, Wikimedia Commons, JustWatch o Crunchyroll. Nexa no aloja episodios ni garantiza que la mayoría de anime comercial tenga una descarga directa autorizada. Para ofrecer descargas directas de catálogos comerciales hará falta integrar proveedores que concedan una licencia o API de distribución.


## Nexa 0.8.0 — Recomendaciones y descubrimiento de anime

- La pantalla Anime carga una sección **En tendencia** desde AniList al abrirse.
- Añade una segunda estantería de **Populares**, independiente de la lista de tendencias y sin duplicados.
- La ficha de cada anime muestra **Animes relacionados** usando las recomendaciones comunitarias de AniList.
- Si AniList no devuelve recomendaciones para un título, Nexa ofrece una alternativa basada en géneros compartidos y puntuación del catálogo.
- Tras una búsqueda se muestra una fila adicional de títulos para seguir explorando, excluyendo duplicados visibles.
- Las tarjetas de sugerencias abren directamente la ficha de Nexa para consultar temporadas, episodios y fuentes de descarga disponibles.
- Los datos de recomendaciones y tendencias son públicos y no requieren iniciar sesión. No son recomendaciones personalizadas por historial del usuario.

Las llamadas GraphQL se realizan mediante POST a `https://graphql.anilist.co`. AniList documenta las relaciones entre obras, recomendaciones y búsquedas en https://docs.anilist.co/guide/graphql/queries/media y https://docs.anilist.co/reference/object/recommendation.


## Nexa 0.8.1 — ajuste de compilación (histórico)

- Incrementa `versionCode` a 9 y `versionName` a `0.8.1`.
- El workflow instala `platforms;android-37.0` y crea un alias `platforms/android-37` para evitar el desajuste de nombre observado en algunos runners Ubuntu 24.04 de GitHub Actions.
- Mantiene AGP 9.3.1 con Gradle 9.5.0 y Kotlin/Compose 2.5.0. La tabla oficial de Android indica que AGP 9.3 requiere Gradle 9.5.0; la matriz de Kotlin indica que KGP 2.5.0 admite AGP 9.4.1 o inferior y Gradle 8.14–9.8.1.
- Este ajuste no equivale a una compilación verificada: el build debe completarse en GitHub Actions cuando el repositorio esté disponible.


## Nexa 0.9.0 — navegador, temporadas y transferencias

- Nueva portada centrada en Anime, Navegador, IA, Descargas, Historial y Marcadores; se quitaron los accesos de demostración a fútbol, noticias, subida y Drive.
- Las búsquedas de texto de la portada abren resultados web. El acceso Anime lleva al catálogo especializado.
- WebView usa caché normal, vista adaptable y un escaneo menos frecuente de recursos multimedia para evitar trabajo de JavaScript repetido.
- El ajuste Ahorro de datos permite bloquear imágenes de las páginas. Las portadas del catálogo solicitan la variante medium de AniList cuando está disponible.
- La ficha de anime muestra la cantidad completa de episodios registrada aunque no haya un archivo descargable para cada uno. Solo los capítulos con un archivo directo permitido activan la casilla.
- La relación de temporadas sigue vínculos de precuela/secuela hasta dos niveles; los chips muestran el título real y no un número de temporada inventado.
- Los archivos de anime se ordenan por tamaño dentro de cada episodio. Seleccionar todos preselecciona la versión más ligera de cada capítulo y evita incluir varias calidades del mismo episodio por defecto.
- El historial muestra fecha y hora de visita.
- El gestor de transferencias actualiza el porcentaje con mayor frecuencia y muestra causas de error/pausa usando DownloadManager.COLUMN_REASON.
- GitHub Actions se ejecuta al cambiar el código de app/, las pruebas o la configuración Gradle, además de permitir ejecución manual.

Límite de fuentes: el catálogo puede mostrar temporadas y episodios aunque no haya un archivo descargable autorizado. Nexa mantiene la descarga directa de anime en proveedores con licencias abiertas declaradas y no desbloquea DRM, reproductores protegidos ni restricciones de sitios. La búsqueda en JustWatch y Crunchyroll sirve para descubrir disponibilidad de reproducción; sus planes offline permanecen dentro de sus aplicaciones oficiales.


## Nexa 0.10.0 — descargas persistentes y reanudables

- Se incorpora un motor de descargas basado en WorkManager y OkHttp para URLs HTTP/HTTPS que entregan archivos directos.
- Cada transferencia se registra localmente y sigue visible al cerrar y volver a abrir Nexa. Al iniciar la app se recuperan tareas que quedaron en cola o interrumpidas.
- Las descargas largas muestran una notificación de progreso de Android y actualizan su porcentaje, tamaño recibido y estado.
- Se añaden controles en la pantalla de Transferencias: pausar, continuar, reintentar, abrir y eliminar.
- La pausa cancela la conexión activa y conserva el archivo parcial `.part`.
- En una interrupción de red, WorkManager reintenta cuando vuelve a haber conectividad. Si el servidor responde con HTTP Range/206, Nexa continúa desde el último byte y comprueba `ETag`, `Last-Modified` y `Content-Range`.
- Si el servidor no acepta Range o cambió el recurso, Nexa reinicia esa descarga en vez de concatenar fragmentos incompatibles.
- El archivo final se publica en `Descargas/Nexa` cuando la transferencia llega a EOF y supera la comprobación de tamaño. El archivo parcial no se muestra como un vídeo terminado.
- Para descargas de episodios, Nexa construye nombres del tipo `[Doblaje Español] Tokyo Revengers - Capítulo 01.mp4` cuando el título o nombre de archivo de origen identifica el idioma. Cuando no hay metadatos de idioma, usa `[Anime]` y no inventa el doblaje.
- Las descargas antiguas hechas por Android DownloadManager siguen apareciendo en una sección separada para conservar el historial previo.
- Al entrar o volver a primer plano, Nexa lee el portapapeles en busca de una URL HTTP/HTTPS copiada y ofrece abrirla con un diálogo de confirmación. No navega automáticamente, ignora el diálogo al abrir un enlace compartido por Intent y recuerda los enlaces descartados para no repetir el aviso.

### Límites de reanudación

La reanudación byte a byte requiere que el servidor ofrezca HTTP Range, devuelva una respuesta 206 coherente y aporte un validador estable (ETag fuerte o Last-Modified). Si el servidor solo entrega una respuesta completa 200, no aporta un validador estable o los rangos no coinciden, Nexa vuelve a descargar desde cero para evitar archivos dañados. Enlaces temporales, sesiones caducadas, DRM y listas de streaming (HLS/DASH) no se convierten en archivos directos. WorkManager puede continuar tareas después de cerrar la interfaz o de que Android termine el proceso; si el usuario fuerza la detención de la aplicación desde Ajustes, Android detiene las tareas hasta que la vuelva a abrir.


## Nexa 0.11.0 — rediseño de búsqueda, anime y navegador

- La portada ahora es una pantalla de búsqueda propia, con accesos rápidos a Anime, Series, Vídeos, Web, Descargas, Historial, Marcadores y Navegador.
- Las búsquedas de texto se resuelven dentro de Nexa: el motor combina en paralelo el catálogo AniList (títulos, portadas, temporadas, episodios y recomendaciones) con resultados web de DuckDuckGo. No abre Google como destino por defecto.
- Los resultados se agrupan en tarjetas de anime y páginas web; los nombres de dominio de las páginas no se muestran en las tarjetas.
- La ficha de anime muestra temporadas relacionadas y la cantidad de episodios registrada por el catálogo. Cada episodio se puede usar para lanzar una búsqueda web específica y ver páginas relacionadas.
- La ficha ya no muestra como elemento principal el bloque de “archivos con licencia abierta” de Internet Archive. La búsqueda de páginas y la búsqueda de archivos directos se separan: una página relacionada no se presenta falsamente como un vídeo descargable.
- El navegador tiene una barra de dirección compacta, progreso de carga, controles atrás/adelante y un panel de descarga que aparece solo cuando se detecta un archivo directo de vídeo/audio compatible.
- Los enlaces de reproductor que son archivos directos pueden mostrar variantes de calidad si la propia página las expone. No se inventan calidades; los manifiestos HLS/DASH, segmentos, blobs y recursos protegidos no se tratan como MP4.
- Las descargas del navegador siguen usando el motor reanudable de Nexa (WorkManager/OkHttp), con pausa, reintento, progreso, notificaciones, nombre del archivo y comprobación antes de publicar el archivo final.

### Límites reales de detección

Los resultados web son páginas para abrir dentro del navegador de Nexa. Que una página trate de una serie no significa que proporcione un archivo descargable. El panel de descarga aparece solo cuando el navegador expone una URL HTTP/HTTPS directa que se puede tratar como archivo. Algunos sitios entregan vídeo mediante reproductores protegidos, DRM, HLS/DASH o sesiones de corta duración; Nexa no convierte esos recursos en archivos descargables ni garantiza que todas las páginas ofrezcan descarga directa.


## Nexa 0.12.0 — navegador y espacio personal renovados

- El inicio tiene un buscador propio que combina resultados del catálogo AniList con páginas web relacionadas.
- La búsqueda de páginas usa resultados web dentro de Nexa; los resultados se abren en el navegador integrado.
- Fichas de anime conservan temporadas y episodios del catálogo y muestran páginas relacionadas. Las descargas solo aparecen cuando el navegador detecta un archivo multimedia directo compatible expuesto por la página.
- Se incorpora el modelo de pestañas con una WebView persistente por pestaña, contador visible y acceso rápido a la cuadrícula de pestañas.
- La vista de pestañas separa Normal e Incógnito; el modo privado usa un perfil WebView aislado cuando Android System WebView admite MULTI_PROFILE.
- Se elimina la limpieza duplicada que destruía la WebView activa al cambiar de pantalla o pestaña; la actividad libera las pestañas al salir.
- El perfil Mi Nexa se centra en funciones reales: historial, marcadores, descargas, páginas recientes, pestañas y ajustes. No muestra puntos, VIP ni Drive ficticios.
- Se muestran el modo de navegación y las acciones de nueva pestaña, pestañas y marcadores en el navegador.

**Fuentes web y medios:** Nexa puede abrir páginas web normales y detectar archivos directos que la página exponga. No convierte reproductores protegidos en archivos descargables ni integra descargadores específicos para fuentes que distribuyen capítulos sin autorización. La detección no garantiza que todas las páginas expongan MP4 descargables.


## Nexa 0.17.0

- Rediseño de Inicio con búsqueda principal, accesos simplificados y navegación inferior reorganizada.
- Las búsquedas del tipo “Naruto capítulo 1” desde Inicio abren directamente el episodio solicitado en el catálogo de anime.
- Cuando hay archivos con licencia abierta coincidentes, Nexa preselecciona la versión más ligera; la revisión de licencia sigue siendo obligatoria antes de descargar.
- Si no existe una descarga directa autorizada, se muestran alternativas oficiales en lugar de enlaces inventados.

## Nexa 0.16.1 — búsqueda directa por episodio

- Interpreta consultas como `Naruto capítulo 1`, `Solo Leveling temporada 1 episodio 2`, `S1E1` y `1x01`, y busca el título sin las palabras del capítulo.
- Abre directamente la búsqueda de archivos autorizados para el episodio solicitado y preselecciona la versión de menor tamaño cuando hay variantes.
- Al seleccionar un episodio desde la ficha del anime, consulta directamente las fuentes autorizadas para ese capítulo.
- Si no existe un archivo descargable con licencia abierta, muestra disponibilidad oficial en lugar de fabricar un enlace.

## Nexa 0.16.0 — fuentes audiovisuales abiertas

- Conecta el flujo de detalle del anime con la pantalla de búsqueda de archivos autorizados.
- Combina Internet Archive y Wikimedia Commons para localizar archivos originales de vídeo con licencias abiertas reconocidas.
- Añade pruebas unitarias que rechazan vídeos sin licencia, licencias no compatibles, MIME que no sea vídeo y URLs no HTTPS.
- Conserva la ficha de cada proveedor para que el usuario revise autoría y condiciones antes de confirmar la descarga.
- Esta integración no extrae enlaces de reproductores protegidos ni promete episodios comerciales; Kitsu/Jikan/AniList siguen siendo catálogos de metadatos.

## Nexa 0.13.0 — extractores multimedia modulares

- Se crea `MediaExtractorRegistry`, un registro que ejecuta módulos independientes y unifica candidatos por URL.
- Extractores incluidos: fuentes HTML5 (`video/audio/source` y atributos `data-*`), metadatos Open Graph/Twitter, JSON-LD (`contentUrl`), URLs directas legibles dentro de JavaScript, enlaces HTML con descarga explícita y candidatos publicados por APIs de reproductores accesibles desde la página (JW Player, Video.js, DPlayer y HTML5).
- Los módulos implementan `MediaExtractor` y pueden registrarse o retirarse dentro de la aplicación sin modificar el navegador.
- Los candidatos se normalizan contra la URL de la página; se aceptan solo URLs HTTP/HTTPS que anuncian un archivo multimedia directo por extensión o MIME exacto.
- Se rechazan expresamente `blob:`, `data:`, manifiestos HLS/DASH (`m3u8`, `mpd`), segmentos (`ts`, `m4s`) y otros formatos de streaming que no son archivos directos.
- El WebView entrega una instantánea HTML acotada y las fuentes que publica el reproductor; el registro Kotlin realiza el análisis y deduplicación.
- Se elimina una segunda llamada redundante al final de carga de página para evitar escaneos duplicados.
- El gestor de descargas existente sigue siendo el motor principal para las URLs directas compatibles.

### Búsqueda de plataformas

- Se añaden pestañas de búsqueda de YouTube y Facebook en los resultados de Nexa.
- Utilizan resultados web públicos por dominio y abren la página dentro del navegador.
- No requieren una API Key ni consumen la cuota de YouTube Data API, pero su cobertura depende del buscador público.
- La búsqueda no ofrece por sí misma archivos descargables: solo los recursos directos compatibles que la página exponga pueden pasar al gestor.

### Evaluación de yt-dlp-android

No se añade todavía el wrapper `youtubedl-android`: el proyecto consultado publica la librería bajo GPL-3.0 y empaqueta yt-dlp/Python; FFmpeg y Aria2 son componentes adicionales. Nexa no tiene aún una licencia raíz propia definida y la inclusión afectaría las obligaciones de distribución y el tamaño de la APK. Se conserva la arquitectura modular para evaluar un motor externo separado cuando se definan licencia, alcance y formatos autorizados.

### Pruebas añadidas

- HTML5 y calidad declarada.
- Open Graph y JSON-LD.
- URLs directas literales en scripts legibles.
- Rechazo de HLS/DASH, segmentos, blob y data URLs.
- Recursos de APIs públicas de reproductores.
- Deduplicación, MIME exacto, y registro/retirada de módulos.
- Construcción de consultas para YouTube y Facebook.
- Smoke tests HTTP reales con el ejemplo de vídeo CC0 de MDN (MP4/WebM) y el archivo WebM original de Wikimedia Commons.
- Comprobación con `Range: bytes=0-0` para verificar que los archivos anunciados responden como vídeo sin descargar el contenido completo.


### Pruebas contra páginas reales

GitHub Actions ejecuta `NexaLiveMediaSmokeTest` con `NEXA_LIVE_MEDIA_TESTS=true`:

- MDN: valida las URLs públicas del vídeo Flower MP4/WebM bajo CC0 y comprueba que los archivos responden con MIME de vídeo. En CI, el HTML del ejemplo puede omitir el marcado multimedia dinámico, así que este test no afirma que haya extraído etiquetas `<video>` de esa respuesta.
- Wikimedia Commons: comprueba el WebM original público en `upload.wikimedia.org` mediante una petición de un solo byte y valida que Nexa reconoce el tipo de archivo. La ficha HTML de Commons puede responder con restricciones temporales en CI, por lo que su extracción HTML se valida con las pruebas unitarias locales. El material declara CC BY-SA 4.0; respeta la atribución y los términos de esa licencia si reutilizas el archivo.

Las comprobaciones de archivos usan una petición de un solo byte para confirmar que responden como vídeo sin descargar el contenido completo. Si el proveedor externo está temporalmente fuera de servicio, la prueba puede fallar aunque las pruebas unitarias locales sigan funcionando.

### Descargas HLS/DASH offline

Nexa ya separa los manifiestos HLS (`.m3u8`) y DASH (`.mpd`) de los archivos directos MP4/WebM. El navegador busca estos manifiestos en atributos y enlaces del DOM, APIs públicas de reproductores (JW Player, Video.js y DPlayer), literales de JavaScript y Resource Timing.

Cuando encuentra un manifiesto, Nexa hace una comprobación previa del contenido. Rechaza listas HLS que declaren claves/cifrado y manifiestos DASH que declaren ContentProtection/DRM. No intenta obtener claves, descifrar ni sortear protecciones.

Las descargas offline usan AndroidX Media3 `DownloadService` + `DownloadManager`, con los módulos HLS/DASH. El estado y los segmentos se guardan en una caché persistente dentro del almacenamiento privado de Nexa; la cola se muestra separada en Transferencias y admite pausa, reanudación, reintentos y eliminación. El servicio muestra notificaciones de progreso y tiene soporte de programación de Android para reanudar cuando vuelven a cumplirse los requisitos de red.

**Importante:** una descarga HLS/DASH se guarda como contenido segmentado en la caché privada de Nexa, no como un único archivo MP4 exportable ni en la carpeta pública de Descargas. Los enlaces directos MP4/WebM sí se guardan como archivos normales mediante el descargador reanudable. Nexa sigue sin incluir una pantalla de reproductor multimedia.

### Decisión sobre yt-dlp

yt-dlp todavía no está integrado. El código fuente del proyecto yt-dlp se publica bajo Unlicense, pero el wrapper Android `yausername/youtubedl-android` declara GPL-3.0; ciertos ejecutables PyInstaller distribuidos por yt-dlp también tienen obligaciones GPLv3+. No son la misma pieza ni deben describirse como si todo yt-dlp fuera GPL. Antes de empaquetar un wrapper o runtime hay que auditar las licencias de los binarios y dependencias concretas y decidir la licencia de distribución de Nexa.
