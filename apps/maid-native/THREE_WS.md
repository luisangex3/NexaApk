# Integración three.ws

La app integra el servicio **three.ws Forge** para crear objetos 3D a partir de texto, inspeccionar los GLB resultantes y descargarlos desde Android.

## Endpoints usados

- Estado del servicio: GET `https://three.ws/api/forge?status=1` (sin API Key).
- Generar modelo: POST `https://three.ws/api/forge`.
- Consultar trabajo en cola: GET `https://three.ws/api/forge?job=<job_id>` (el identificador devuelto por la creación es suficiente).
- Inspeccionar un GLB: GET `https://three.ws/api/3d/inspect?url=<encoded_glb_url>` (sin API Key).

## Generación desde texto

La aplicación envía JSON con `prompt`, `tier` (`draft` o `standard`) y `output_format: "glb"`, con autenticación `Authorization: Bearer <API_KEY>`.

La pantalla permite elegir:

- **Draft**: generación de borrador, pensada para rapidez.
- **Standard**: mayor detalle, disponible en el nivel gratuito según la página de Forge.
- **High**: no se ofrece en el selector gratuito de la aplicación porque puede tener coste.

Los límites y la disponibilidad dependen del servicio remoto. La app consulta su estado y muestra el mensaje devuelto. No se anuncia uso ilimitado.

## Visor 3D y descarga

- El GLB se previsualiza con `<model-viewer>` dentro de un Android WebView.
- Arrastrar permite orbitar; pellizcar permite acercar/alejar.
- Un visor ampliado utiliza toda la pantalla.
- La descarga usa Android Storage Access Framework: la persona elige carpeta y nombre.
- El botón Compartir envía el enlace al visor.

## Inspección técnica

La pantalla llama al endpoint de inspección y muestra validez, tamaño, triángulos, vértices, texturas, animaciones, articulaciones, errores y advertencias cuando el servicio entrega esos campos.

## Seguridad

La API Key se almacena de forma cifrada usando el mecanismo Android Keystore que ya usa Maid Native para otras credenciales. Se mantiene separada de las claves de proveedores de chat y solo se incluye en solicitudes dirigidas a three.ws.

## Funciones aún no integradas

La versión actual no ofrece todavía carga de imágenes, conversión de imágenes a 3D, auto-rigging ni generación de animaciones. Esas funciones requieren flujos/endpoint y formatos distintos; no se deben confundir con la generación de un GLB estático.
