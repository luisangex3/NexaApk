# Publicar Nexa 0.8.1 en GitHub

La conexión GitHub detectada por ChatGPT identifica el perfil `luisangex3`, pero actualmente no enumera repositorios ni instalaciones autorizadas. No se ha creado ningún repositorio remoto ni se ha subido código.

## Crear el repositorio

1. Abre https://github.com/new e inicia sesión en tu cuenta.
2. Nombre sugerido: `NexaAndroid`.
3. Elige **Public** o **Private** según prefieras.
4. No marques la opción de crear README, `.gitignore` o licencia: este proyecto ya incluye archivos iniciales.
5. Pulsa **Create repository**.

## Subir el proyecto

1. Descomprime el ZIP.
2. Sube el contenido completo de la carpeta del proyecto a la raíz del repositorio (incluida la carpeta oculta `.github`).
3. Confirma el commit en la rama `main`.
4. Abre **Actions** y habilita GitHub Actions si GitHub lo solicita.
5. Selecciona **Build Android APK** y pulsa **Run workflow**.
6. Al finalizar, descarga el artefacto `nexa-debug-apk`; contiene `app-debug.apk`.

## Para que ChatGPT pueda trabajar directamente en el repositorio

Después de crear el repositorio, instala/autoriza la aplicación de GitHub para ese repositorio desde:
https://github.com/apps/chatgpt-codex-connector/installations/select_target

Luego comparte la URL del repositorio. La conexión deberá mostrar ese repositorio antes de que se puedan aplicar cambios desde aquí.
