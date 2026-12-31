# Compilar Maid Native en Android

Esta rama mantiene el proyecto Android separado del compilador CS que vive en la raíz de NexaApk.

## Abrir el proyecto

1. Descarga o clona la rama `maid-native-redesign`.
2. En Android Studio, selecciona **Open**.
3. Elige la carpeta `apps/maid-native` (no la raíz de NexaApk).
4. Acepta la sincronización de Gradle.

## Requisitos del proyecto

- JDK 21.
- Android SDK Platform 37.2 (el proyecto compila con API 37 minor 2).
- Android SDK Build-Tools compatible con AGP 9.5.3.
- NDK 27.1.12297006.
- Gradle Wrapper 9.9.4 (se descarga automáticamente la primera vez si no está en caché).
- Kotlin 2.5.0 y Jetpack Compose BOM 2026.12.00.

El APK está configurado para ARM64 y requiere Android 9 (API 28) o posterior. El código usa Java 17 bytecode.

## Compilar

Desde la carpeta `apps/maid-native`:

```bash
./gradlew :app:assembleDebug
```

APK de depuración:

`app/build/outputs/apk/debug/app-debug.apk`

Pruebas unitarias:

```bash
./gradlew :app:testDebugUnitTest
```

Release:

```bash
./gradlew :app:assembleRelease
```

El build Release de upstream se genera sin firmar. Para distribuirlo, configura una clave de firma local siguiendo `keystore.properties.example` y el proceso descrito en el README upstream. No subas keystores ni API Keys al repositorio.

## Configuración de three.ws

1. Instala la app en el teléfono.
2. Abre **Studio 3D** desde el botón superior o el menú lateral.
3. Pega tu API Key de three.ws y pulsa **Guardar**.
4. La clave queda cifrada en el teléfono; no la escribas en archivos Kotlin, Gradle, README o GitHub Secrets compartidos.

## Estado de verificación

La integración fuente y la rama se publicaron en GitHub. El build local de esta sesión no pudo completarse porque Gradle Wrapper necesita descargar Gradle 9.9.4 y el entorno de compilación no pudo resolver `services.gradle.org`. Por tanto, no se afirma que esta revisión ya haya pasado una compilación completa. Compílala en Android Studio o en un entorno con acceso al repositorio de Gradle antes de distribuir el APK.
