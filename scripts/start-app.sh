#!/data/data/com.termux/files/usr/bin/bash
set -euo pipefail

APP_ENV="${APP_ENV:-$HOME/apps/.env}"
if [[ ! -f "$APP_ENV" ]]; then
  printf 'Application environment file not found: %s\n' "$APP_ENV" >&2
  exit 1
fi
set -a
# shellcheck disable=SC1091
source "$APP_ENV"
set +a
: "${APP_HOME:?Set APP_HOME in $APP_ENV}"
: "${PREFIX:?Set PREFIX in $APP_ENV}"
export PREFIX
export PATH="$PREFIX/bin:$PATH"
JAR="$APP_HOME/app.jar"
: "${LAB_USERNAME:?Set LAB_USERNAME in $APP_ENV}"
: "${LAB_PASSWORD_HASH:?Set LAB_PASSWORD_HASH in $APP_ENV}"
: "${LAB_REMEMBER_ME_KEY:?Set LAB_REMEMBER_ME_KEY in $APP_ENV}"
: "${LAB_GALLERY_ROOT:?Set LAB_GALLERY_ROOT in $APP_ENV}"
: "${LAB_THUMB_CACHE:?Set LAB_THUMB_CACHE in $APP_ENV}"
: "${SERVER_PORT:?Set SERVER_PORT in $APP_ENV}"
: "${SERVER_ADDRESS:?Set SERVER_ADDRESS in $APP_ENV}"
: "${JAVA_XMS:?Set JAVA_XMS in $APP_ENV}"
: "${JAVA_XMX:?Set JAVA_XMX in $APP_ENV}"
: "${JAVA_TMPDIR:?Set JAVA_TMPDIR in $APP_ENV}"
DEVICE_HEALTH_AUDIT_DIR="${DEVICE_HEALTH_AUDIT_DIR:-$APP_HOME/device-health-audit}"
export DEVICE_HEALTH_AUDIT_DIR
if [[ ! -r "$JAR" ]]; then
  printf 'Application JAR not found: %s\n' "$JAR" >&2
  exit 1
fi

exec java \
  "-Xms${JAVA_XMS}" "-Xmx${JAVA_XMX}" -XX:+UseSerialGC \
  -Djava.awt.headless=true \
  -Djava.io.tmpdir="$JAVA_TMPDIR" \
  -Dspring.profiles.active=prod \
  -jar "$JAR"