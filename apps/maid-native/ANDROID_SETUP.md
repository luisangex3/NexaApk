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

El APK está configurado para ARM64 (`arm64-v8a`) y requiere Android 9 (API 28) o posterior. El código usa Java 17 bytecode. La versión actual es 1.18.1 (versionCode 44), paquete `com.hatsyrei.maidnative`.

## Compilar

Desde la carpeta `apps/maid-native`:

```bash
./gradlew :app:assembleDebug
```

APK de depuración:

`app/build/outputs/apk/debug/app-debug.apk`

El APK Debug queda firmado automáticamente con la clave de depuración de Android Studio y se puede instalar para probar. Si el teléfono ya tiene instalada otra compilación del mismo paquete firmada con otra clave, Android no permitirá actualizarla encima; desinstala la anterior antes de instalar esta.

Pruebas unitarias:

```bash
./gradlew :app:testDebugUnitTest
```

Release:

```bash
./gradlew :app:assembleRelease
```

Gradle genera Release sin firma. El workflow de GitHub Actions publica `app-release-unsigned.apk`; no se puede instalar directamente. Para producir `app-release.apk` firmado, copia `keystore.properties.example` como `keystore.properties` dentro de `apps/maid-native`, configura tu keystore privado y ejecuta `./build.sh release`. El script usa la firma v3 que requiere el mínimo Android 9. No subas el keystore ni `keystore.properties` a GitHub.

## Configuración de three.ws

1. Instala la app en el teléfono.
2. Abre **Studio 3D** desde el botón superior o el menú lateral.
3. Pega tu API Key de three.ws y pulsa **Guardar**.
4. La clave queda cifrada en el teléfono; no la escribas en archivos Kotlin, Gradle, README o GitHub Secrets compartidos.

## Estado de verificación

La compilación automática de Android pasó en GitHub Actions el **31 de diciembre de 2026**: pruebas unitarias, APK Debug y APK Release optimizada. El workflow más reciente de esa verificación es:

`https://github.com/luisangex3/NexaApk/actions/runs/52938807345`

Artefactos publicados por ese run (caducan el 31 de marzo de 2027):

- `maid-native-debug`: APK de prueba, firmada con la clave debug.
- `maid-native-release-unsigned`: APK Release optimizada, minificada y sin firma.

Los cambios posteriores deben pasar otra vez el mismo workflow antes de distribuir una compilación nueva. El CI no prueba el comportamiento en un teléfono real ni confirma que los servidores remotos de three.ws estén disponibles en todo momento.
