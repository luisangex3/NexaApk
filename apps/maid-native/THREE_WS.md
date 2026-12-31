# Integración three.ws

La app integra tres.ws para modelado 3D desde Android y producción de recursos para videojuegos. Las llamadas se realizan directamente desde el teléfono a los servidores oficiales de three.ws.

## Generación de modelos

- Estado del servicio: GET `https://three.ws/api/forge?status=1`.
- Generación de texto/fotos: POST `https://three.ws/api/forge`.
- Estado de trabajos Forge: GET `https://three.ws/api/forge?job=<job_id>`.
- Subida de referencias: POST `https://three.ws/api/forge-upload` para obtener una URL temporal, seguido de PUT a la URL firmada.
- Inspección GLB: GET `https://three.ws/api/3d/inspect?url=<encoded_glb_url>`.

La generación usa `Authorization: Bearer <API_KEY>` y los tiers `draft` o `standard`. La app envía una clave de idempotencia por solicitud para reducir duplicados accidentales.

### Texto a 3D

El cuerpo incluye `prompt`, `tier` y `output_format: "glb"`.

### Imagen a 3D

La galería permite seleccionar hasta seis fotos del mismo objeto (frontal primero, luego laterales/trasera). Formatos admitidos: JPG, PNG y WebP; máximo 8 MiB por foto.

El flujo es:

1. Solicitar una URL de subida temporal con `content_type` y `size_bytes`.
2. Subir los bytes mediante PUT firmado.
3. Enviar las URLs públicas temporales como `image_urls` junto con `photo_subject`.
4. three.ws procesa el trabajo y elimina las referencias temporales una vez finalizada la generación.

Categorías admitidas: `product`, `object`, `artwork`, `character_design` y `place_or_scene`. La ruta de fotos no admite fotografías de personas reales; para personajes se deben usar diseños de personaje, ilustraciones o concept art.

## Visor y archivos

- El GLB se previsualiza con `<model-viewer>` dentro de Android WebView.
- Arrastrar permite orbitar; pellizcar permite acercar/alejar.
- El visor se puede ampliar a pantalla completa.
- El GLB se descarga mediante Android Storage Access Framework; la persona elige ubicación y nombre.
- Se puede compartir el enlace del visor.
- La inspección muestra validez, tamaño, triángulos, vértices, texturas, animaciones, skins/articulaciones, errores y advertencias cuando esos datos están disponibles.

## Herramientas 3D para videojuegos

La app utiliza el servidor MCP gratuito de 3D Studio for Teams:

`POST https://three.ws/api/mcp-studio/teams`

Cabeceras: `Authorization: Bearer <API_KEY>`, `Content-Type: application/json`, `Accept: application/json, text/event-stream`.

Las operaciones usan JSON-RPC 2.0 (`tools/call`):

- `make_game_ready`: crea una versión optimizada para Godot (presupuesto de polígonos, LOD y textura). El servidor devuelve el paquete/archivos y notas de importación cuando están disponibles.
- `rig_and_animate`: descubre primero el esquema vivo de la herramienta y solicita auto-rig más un movimiento de la biblioteca cuando el servicio lo admite.
- `make_turntable`: crea un vídeo MP4 y un GIF de giro 360°.
- `get_job`: consulta trabajos asíncronos iniciados por esas operaciones.

Las tareas largas se consultan mediante `get_job`; no se inicia de nuevo el trabajo mientras exista un `job_id` pendiente.

## Seguridad

- La API Key se cifra localmente mediante el mecanismo Android Keystore utilizado por Maid Native.
- La clave de three.ws se guarda separada de las credenciales de chat y se envía solo a `three.ws`.
- Las URLs devueltas se validan como HTTPS antes de mostrarlas o abrirlas.
- La subida de fotos se limita a seis imágenes por generación y 8 MiB por imagen.

## Límites y disponibilidad

La generación depende de una cuenta gratuita de three.ws, del estado de sus motores y de los límites de uso aplicados por el proveedor. La aplicación consulta la disponibilidad y presenta los errores del servicio. No anuncia generación ilimitada.

Las funciones de mayor calidad, proveedores externos o herramientas que no pertenezcan al servidor gratuito pueden tener coste. La app no invoca deliberadamente los endpoints de pago `/api/mcp-3d` ni el sistema x402.

## Build

El proyecto Android está dentro de este directorio. Consulta `ANDROID_SETUP.md` para abrirlo y compilarlo en Android Studio.
