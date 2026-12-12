#!/usr/bin/env sh
# Small Gradle bootstrap for this source bundle. Downloads the pinned Gradle version on first run.
set -eu
APP_HOME=$(CDPATH= cd -- "$(dirname -- "$0")" && pwd)
GRADLE_VERSION="9.5.0"
GRADLE_USER_HOME="${GRADLE_USER_HOME:-$HOME/.gradle}"
INSTALL_DIR="$GRADLE_USER_HOME/nexa-gradle/gradle-$GRADLE_VERSION"
if command -v gradle >/dev/null 2>&1; then
  PATH_GRADLE_VERSION=$(gradle --version 2>/dev/null | sed -n 's/^Gradle //p' | head -n 1 || true)
  if [ "$PATH_GRADLE_VERSION" = "$GRADLE_VERSION" ]; then
    exec gradle -p "$APP_HOME" "$@"
  fi
fi
if [ ! -x "$INSTALL_DIR/bin/gradle" ]; then
  mkdir -p "$GRADLE_USER_HOME/nexa-gradle"
  TMP_DIR=$(mktemp -d)
  trap 'rm -rf "$TMP_DIR"' EXIT HUP INT TERM
  ZIP="$TMP_DIR/gradle-$GRADLE_VERSION-bin.zip"
  URL="https://services.gradle.org/distributions/gradle-$GRADLE_VERSION-bin.zip"
  if command -v curl >/dev/null 2>&1; then
    curl -fL "$URL" -o "$ZIP"
  elif command -v wget >/dev/null 2>&1; then
    wget -O "$ZIP" "$URL"
  else
    echo "Necesitas curl o wget para descargar Gradle." >&2
    exit 1
  fi
  if command -v unzip >/dev/null 2>&1; then
    unzip -q "$ZIP" -d "$TMP_DIR"
  else
    (cd "$TMP_DIR" && jar -xf "$ZIP")
  fi
  rm -rf "$INSTALL_DIR"
  mv "$TMP_DIR/gradle-$GRADLE_VERSION" "$INSTALL_DIR"
fi
exec "$INSTALL_DIR/bin/gradle" -p "$APP_HOME" "$@"
