#!/bin/sh
set -eu

ENV_CONFIG_FILE=/usr/share/nginx/html/env-config.js

js_escape() {
  printf '%s' "$1" | sed 's/\\/\\\\/g; s/"/\\"/g'
}

write_env_var() {
  name="$1"
  value="$(js_escape "$2")"
  printf '  %s: "%s",\n' "$name" "$value" >> "$ENV_CONFIG_FILE"
}

cat > "$ENV_CONFIG_FILE" <<'EOF'
window.__VENTOURKID_ENV__ = {
EOF

write_env_var APP_ENV "${APP_ENV:-${WEB_APP_ENV:-local}}"
write_env_var WEB_APP_ENV "${WEB_APP_ENV:-${APP_ENV:-local}}"
write_env_var API_BASE_URL "${API_BASE_URL:-${WEB_API_BASE_URL:-/api}}"
write_env_var WEB_API_BASE_URL "${WEB_API_BASE_URL:-${API_BASE_URL:-/api}}"
write_env_var GOOGLE_CLIENT_ID "${GOOGLE_CLIENT_ID:-${VITE_GOOGLE_CLIENT_ID:-${WEB_GOOGLE_CLIENT_ID:-}}}"
write_env_var WEB_GOOGLE_CLIENT_ID "${WEB_GOOGLE_CLIENT_ID:-${GOOGLE_CLIENT_ID:-${VITE_GOOGLE_CLIENT_ID:-}}}"
write_env_var VITE_GOOGLE_CLIENT_ID "${VITE_GOOGLE_CLIENT_ID:-${GOOGLE_CLIENT_ID:-${WEB_GOOGLE_CLIENT_ID:-}}}"
write_env_var SUPABASE_URL "${SUPABASE_URL:-}"
write_env_var SUPABASE_ANON_KEY "${SUPABASE_ANON_KEY:-}"
write_env_var SUPABASE_PUBLISHABLE_KEY "${SUPABASE_PUBLISHABLE_KEY:-}"
write_env_var WEB_SUPABASE_URL "${WEB_SUPABASE_URL:-}"
write_env_var WEB_SUPABASE_ANON_KEY "${WEB_SUPABASE_ANON_KEY:-}"
write_env_var WEB_SUPABASE_PUBLISHABLE_KEY "${WEB_SUPABASE_PUBLISHABLE_KEY:-}"
write_env_var VITE_SUPABASE_URL "${VITE_SUPABASE_URL:-}"
write_env_var VITE_SUPABASE_ANON_KEY "${VITE_SUPABASE_ANON_KEY:-}"
write_env_var VITE_SUPABASE_PUBLISHABLE_KEY "${VITE_SUPABASE_PUBLISHABLE_KEY:-}"

cat >> "$ENV_CONFIG_FILE" <<'EOF'
}
EOF
