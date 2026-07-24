#!/bin/sh
set -eu

ENV_CONFIG_FILE="/usr/share/nginx/html/env-config.js"

js_escape() {
  printf '%s' "$1" | sed 's/\\/\\\\/g; s/"/\\"/g'
}

write_value() {
  key="$1"
  value="$(js_escape "${2:-}")"
  printf '  %s: "%s",\n' "$key" "$value"
}

{
  printf 'window.__VENTOURKID_ENV__ = {\n'
  write_value APP_ENV "${APP_ENV:-}"
  write_value WEB_APP_ENV "${WEB_APP_ENV:-}"
  write_value API_BASE_URL "${API_BASE_URL:-}"
  write_value WEB_API_BASE_URL "${WEB_API_BASE_URL:-}"
  write_value GOOGLE_CLIENT_ID "${GOOGLE_CLIENT_ID:-}"
  write_value MAP4D_WEB_API_KEY "${MAP4D_WEB_API_KEY:-${WEB_MAP4D_API_KEY:-}}"
  write_value APK_DOWNLOAD_URL "${APK_DOWNLOAD_URL:-${VITE_APK_DOWNLOAD_URL:-}}"
  write_value VITE_APK_DOWNLOAD_URL "${VITE_APK_DOWNLOAD_URL:-${APK_DOWNLOAD_URL:-}}"
  printf '}\n'
} > "$ENV_CONFIG_FILE"
