#!/data/data/com.termux/files/usr/bin/bash
set -euo pipefail

termux-wake-lock
sleep 8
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
mkdir -p "$APP_HOME"
if ! tmux has-session -t java-app 2>/dev/null; then
  tmux new-session -d -s java-app "$APP_HOME/start-app.sh"
fi
