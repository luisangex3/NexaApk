# Integración three.ws

La app integra la generación de modelos 3D desde texto mediante el endpoint de three.ws.

- Generar: POST https://three.ws/api/3d/generate
- Consultar un trabajo pendiente: GET https://three.ws/api/3d/generate?job=<job-id>
- Cuerpo: {"prompt":"...","format":"glb"}
- Autenticación: Authorization: Bearer <API_KEY>
- La clave se guarda cifrada con Android Keystore y separada de las credenciales de proveedores de chat.
- La vista previa usa el componente web model-viewer dentro de Android WebView: arrastrar para orbitar y pellizcar para acercar.
- La descarga usa Android Storage Access Framework, para que la persona elija dónde guardar el archivo GLB.

## Límites del nivel gratuito

El endpoint gratuito devuelve un GLB de calidad draft y no incluye esqueleto/rigging. El rigging y las generaciones de mayor calidad son funciones adicionales de pago en three.ws. Existen límites por cuenta; esta integración no promete uso ilimitado.

El seguimiento de trabajos respeta el valor retryAfter que devuelve el servicio.
