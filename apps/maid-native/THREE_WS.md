# Integración three.ws

La app integra la API oficial **3D Studio for Teams** de three.ws para crear modelos 3D desde Android y preparar recursos para videojuegos.

## API y autenticación

Servidor MCP remoto:

`https://three.ws/api/mcp-studio/teams`

Se utiliza JSON-RPC 2.0 por HTTP POST con estas cabeceras:

- `Authorization: Bearer <API_KEY>`
- `Content-Type: application/json`
- `Accept: application/json, text/event-stream`

La clave se crea en el panel de three.ws como clave de agente y se guarda cifrada en Android Keystore dentro de Maid Native.

## Herramientas oficiales

- `create_model`: genera un GLB texturizado desde texto, entre 1 y 6 fotos o un boceto con descripción. La app implementa texto y fotos.
- `get_photo_upload_url`: entrega una URL PUT de un solo uso y una URL pública temporal para cada foto.
- `get_job`: consulta trabajos asíncronos. Cuando terminan devuelve el GLB, viewer, AR, imagen de vista previa y estadísticas.
- `make_game_ready`: optimiza polígonos, LOD y texturas para Godot, Unity, Unreal o three.js.
- `rig_and_animate`: auto-rig y aplicación de un movimiento de la biblioteca de 113 clips.
- `make_turntable`: crea un vídeo MP4 y GIF de giro 360°.
- `edit_model`: crea una nueva versión a partir de instrucciones en lenguaje natural; conserva el modelo anterior.
- `restyle_model`: crea una variante low-poly, voxel, brick, voronoi, clay, toon, plush, metallic, wood, marble, glass, gold o custom.
- `list_my_models`: recupera los últimos modelos terminados de la cuenta, con enlaces al visor, AR y GLB.
- `ar_link`: genera el enlace Scene Viewer para Android, Quick Look para iOS y visor web para escritorio.

La aplicación descubre el esquema de `rig_and_animate` mediante `tools/list` antes de invocarlo. Las tareas asíncronas se consultan con `get_job`. Cuando una herramienta de escritura devuelve `busy`, la app espera `retry_after` y repite la misma operación y argumentos; las herramientas que aceptan `idempotency_key` reutilizan esa clave durante el reintento.

## Edición, estilos y biblioteca

- La edición en lenguaje natural crea una versión derivada: no reemplaza el GLB original.
- El cambio de estilo también crea una variante separada. Low-poly, voxel, brick y voronoi son estilos geométricos; toon, clay, plush, metallic, wood, marble, glass y gold cambian el aspecto/material. Los estilos pueden utilizar motores distintos y fallar si el motor remoto no está configurado.
- La biblioteca solo lista modelos de la cuenta autenticada. No busca ni muestra los modelos privados de otros usuarios.
- El enlace AR devuelve una URL que dirige a Scene Viewer en Android, Quick Look en iOS y al visor 3D en escritorio.

## Texto a 3D

La herramienta `create_model` utiliza:

- `prompt`: descripción de un único objeto, entre 3 y 1000 caracteres.
- `quality`: `draft` o `standard` desde la app. `high` puede consumir créditos y no se ofrece en el selector.
- `idempotency_key`: clave única para evitar duplicar una generación al reintentar la misma solicitud.

Draft y Standard son las calidades gratuitas publicadas por Forge. La calidad solo se envía en solicitudes de texto; el servicio determina el motor de las solicitudes basadas en fotos.

## Imagen a 3D

La galería permite seleccionar hasta seis vistas del mismo objeto (frontal primero, luego laterales y trasera). Formatos admitidos: JPG, PNG y WebP; máximo 8 MiB por imagen.

Flujo implementado:

1. Llamar a `get_photo_upload_url` con `content_type` y `size_bytes`.
2. Subir los bytes mediante PUT a la URL firmada.
3. Pasar las URLs resultantes en `photo_urls` y elegir `photo_subject`.
4. Llamar a `create_model`; al terminar, three.ws elimina las fotos temporales.

Categorías admitidas: `product`, `object`, `artwork`, `character_design` y `place_or_scene`. No se admiten fotografías de personas reales; para personajes se usan diseños, ilustraciones o concept art.

## Visor y descargas

- El GLB se previsualiza con `<model-viewer>` dentro de Android WebView.
- Arrastrar permite orbitar; pellizcar permite acercar o alejar.
- El visor se puede ampliar a pantalla completa.
- El GLB se descarga mediante Android Storage Access Framework; el usuario elige ubicación y nombre.
- Se puede compartir el enlace del visor.
- La inspección muestra validez, tamaño, triángulos, vértices, texturas, animaciones, articulaciones, errores y advertencias cuando los datos están disponibles.

## Herramientas para videojuegos

- **Preparar para Godot**: solicita malla optimizada, presupuesto de triángulos, LOD y textura de 1024 px; el motor devuelve notas de importación y archivos cuando están disponibles.
- **Rig + animar**: descubre el esquema del servicio y solicita auto-rig y movimiento disponible.
- **Vídeo 360°**: produce MP4 y GIF. El render puede quedar en cola; la app consulta el job y presenta los enlaces cuando finaliza.

## Seguridad y privacidad

- La API Key se cifra localmente mediante Android Keystore.
- La clave de three.ws está separada de las credenciales de chat y solo se envía a three.ws.
- Las URLs de modelos y visores se validan como HTTPS.
- Las fotos subidas mediante el enlace temporal se eliminan cuando termina el trabajo; si el trabajo no se completa, three.ws indica que las referencias temporales se purgan después de un periodo de expiración.

## Límites gratuitos

El servidor MCP de 3D Studio for Teams es gratuito, pero no ilimitado. Las cuotas publicadas por workspace son:

- 25 modelos nuevos o regenerados al día.
- 120 resultados de herramientas al día (game-ready, imprimibles, posters, turntables, rig & animate y ciertos estilos).
- 60 enlaces de subida de fotos al día.
- También existe un límite global compartido para la generación de modelos en toda la plataforma.

La app no llama deliberadamente a los endpoints de pago `/api/mcp-3d`, a motores externos ni al sistema x402. Las cuotas y disponibilidad pueden cambiar según el proveedor.

## Build

El proyecto Android está en este directorio. Consulta `ANDROID_SETUP.md` para abrirlo y compilarlo en Android Studio.
