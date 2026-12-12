@echo off
setlocal
set GRADLE_VERSION=9.5.0
set INSTALL_DIR=%USERPROFILE%\.gradle\nexa-gradle\gradle-%GRADLE_VERSION%

where gradle >nul 2>nul
if not errorlevel 1 (
  gradle --version | findstr /c:"Gradle %GRADLE_VERSION%" >nul
  if not errorlevel 1 (
    gradle -p "%~dp0" %*
    if errorlevel 1 exit /b 1
    exit /b 0
  )
)

if not exist "%INSTALL_DIR%\bin\gradle.bat" (
  if not exist "%USERPROFILE%\.gradle\nexa-gradle" mkdir "%USERPROFILE%\.gradle\nexa-gradle"
  set ZIP=%TEMP%\gradle-%GRADLE_VERSION%-bin.zip
  powershell -NoProfile -ExecutionPolicy Bypass -Command "Invoke-WebRequest -Uri 'https://services.gradle.org/distributions/gradle-%GRADLE_VERSION%-bin.zip' -OutFile '%TEMP%\gradle-%GRADLE_VERSION%-bin.zip'; Expand-Archive -Force '%TEMP%\gradle-%GRADLE_VERSION%-bin.zip' '%USERPROFILE%\.gradle\nexa-gradle'"
  if errorlevel 1 exit /b 1
)
call "%INSTALL_DIR%\bin\gradle.bat" -p "%~dp0" %*
endlocal
