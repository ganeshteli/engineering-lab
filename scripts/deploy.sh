#!/usr/bin/env bash
set -euo pipefail

ROOT_DIR="$(cd -- "$(dirname -- "${BASH_SOURCE[0]}")/.." && pwd)"
ENV_FILE="${DEPLOY_ENV_FILE:-$ROOT_DIR/.env}"
if [[ -f "$ENV_FILE" ]]; then
  set -a
  # shellcheck disable=SC1090
  source "$ENV_FILE"
  set +a
fi
: "${PHONE_USER:?Set PHONE_USER in $ENV_FILE}"
: "${PHONE_HOST:?Set PHONE_HOST in $ENV_FILE}"
: "${SSH_PORT:?Set SSH_PORT in $ENV_FILE}"
: "${REMOTE_DIR:?Set REMOTE_DIR in $ENV_FILE}"
: "${HEALTH_WAIT_ATTEMPTS:?Set HEALTH_WAIT_ATTEMPTS in $ENV_FILE}"
: "${HEALTH_INTERVAL_SECONDS:?Set HEALTH_INTERVAL_SECONDS in $ENV_FILE}"
: "${APP_HEALTH_PORT:?Set APP_HEALTH_PORT in $ENV_FILE}"
: "${APP_HEALTH_ADDRESS:?Set APP_HEALTH_ADDRESS in $ENV_FILE}"

JAR="$ROOT_DIR/lab-app/target/engineering-lab.jar"
START_SCRIPT="$ROOT_DIR/scripts/start-app.sh"
APP_ENV="$ROOT_DIR/.env"

cd "$ROOT_DIR"
mvn clean package -DskipTests
[[ -s "$JAR" ]] || { printf 'Build did not create %s\n' "$JAR" >&2; exit 1; }

ssh -p "$SSH_PORT" "$PHONE_USER@$PHONE_HOST" "mkdir -p \"\$HOME/$REMOTE_DIR\""

# Sync start-app.sh if present in repo, and upload new JAR atomically
if [[ -f "$START_SCRIPT" ]]; then
  scp -P "$SSH_PORT" "$START_SCRIPT" "$PHONE_USER@$PHONE_HOST:$REMOTE_DIR/start-app.sh"
fi
if [[ -f "$APP_ENV" ]]; then
  scp -P "$SSH_PORT" "$APP_ENV" "$PHONE_USER@$PHONE_HOST:$REMOTE_DIR/.env"
else
  printf 'Application environment file not found: %s\n' "$APP_ENV" >&2
  exit 1
fi
scp -P "$SSH_PORT" "$JAR" "$PHONE_USER@$PHONE_HOST:$REMOTE_DIR/app.jar.new"

ssh -p "$SSH_PORT" "$PHONE_USER@$PHONE_HOST" \
  "chmod +x \$HOME/$REMOTE_DIR/start-app.sh && \
   mv \$HOME/$REMOTE_DIR/app.jar.new \$HOME/$REMOTE_DIR/app.jar && \
   if tmux has-session -t java-app 2>/dev/null; then tmux kill-session -t java-app; fi && \
   tmux new-session -d -s java-app \$HOME/$REMOTE_DIR/start-app.sh"

printf 'Waiting for Spring Boot to start...\n'
for ((attempt=1; attempt<=HEALTH_WAIT_ATTEMPTS; attempt++)); do
  if ssh -p "$SSH_PORT" "$PHONE_USER@$PHONE_HOST" \
    "curl --fail --silent 'http://${APP_HEALTH_ADDRESS}:${APP_HEALTH_PORT}/health'"; then
    printf '\nDeployment healthy (attempt %d/%d).\n' "$attempt" "$HEALTH_WAIT_ATTEMPTS"
    exit 0
  fi
  sleep "$HEALTH_INTERVAL_SECONDS"
done

printf '\nHealth check failed. Run on phone: tmux attach -t java-app\n' >&2
exit 1