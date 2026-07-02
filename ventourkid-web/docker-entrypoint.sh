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
  write_value WEB_GOOGLE_CLIENT_ID "${WEB_GOOGLE_CLIENT_ID:-}"
  write_value VITE_GOOGLE_CLIENT_ID "${VITE_GOOGLE_CLIENT_ID:-}"
  write_value SUPABASE_URL "${SUPABASE_URL:-}"
  write_value SUPABASE_ANON_KEY "${SUPABASE_ANON_KEY:-}"
  write_value SUPABASE_PUBLISHABLE_KEY "${SUPABASE_PUBLISHABLE_KEY:-}"
  write_value WEB_SUPABASE_URL "${WEB_SUPABASE_URL:-}"
  write_value WEB_SUPABASE_ANON_KEY "${WEB_SUPABASE_ANON_KEY:-}"
  write_value WEB_SUPABASE_PUBLISHABLE_KEY "${WEB_SUPABASE_PUBLISHABLE_KEY:-}"
  write_value VITE_SUPABASE_URL "${VITE_SUPABASE_URL:-}"
  write_value VITE_SUPABASE_ANON_KEY "${VITE_SUPABASE_ANON_KEY:-}"
  write_value VITE_SUPABASE_PUBLISHABLE_KEY "${VITE_SUPABASE_PUBLISHABLE_KEY:-}"
  printf '}\n'
} > "$ENV_CONFIG_FILE"
