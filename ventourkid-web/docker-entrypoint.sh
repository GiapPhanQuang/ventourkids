#!/bin/sh
# This script is executed by the official Nginx docker-entrypoint.sh
# It dynamically creates env-config.js at runtime based on environment variables.

ENV_FILE="/usr/share/nginx/html/env-config.js"

echo "Creating runtime environment configuration in ${ENV_FILE}..."

cat <<EOF > "${ENV_FILE}"
window.__VENTOURKID_ENV__ = {
  APP_ENV: "${APP_ENV:-${WEB_APP_ENV:-local}}",
  WEB_APP_ENV: "${WEB_APP_ENV:-production}",
  API_BASE_URL: "${API_BASE_URL:-${WEB_API_BASE_URL:-/api}}",
  WEB_API_BASE_URL: "${WEB_API_BASE_URL:-/api}",
  SUPABASE_URL: "${SUPABASE_URL:-${WEB_SUPABASE_URL:-${VITE_SUPABASE_URL}}}",
  WEB_SUPABASE_URL: "${WEB_SUPABASE_URL:-}",
  VITE_SUPABASE_URL: "${VITE_SUPABASE_URL:-}",
  SUPABASE_ANON_KEY: "${SUPABASE_ANON_KEY:-${WEB_SUPABASE_ANON_KEY:-${VITE_SUPABASE_ANON_KEY:-${SUPABASE_PUBLISHABLE_KEY:-${WEB_SUPABASE_PUBLISHABLE_KEY:-${VITE_SUPABASE_PUBLISHABLE_KEY}}}}}",
  WEB_SUPABASE_ANON_KEY: "${WEB_SUPABASE_ANON_KEY:-}",
  VITE_SUPABASE_ANON_KEY: "${VITE_SUPABASE_ANON_KEY:-}",
  SUPABASE_PUBLISHABLE_KEY: "${SUPABASE_PUBLISHABLE_KEY:-}",
  WEB_SUPABASE_PUBLISHABLE_KEY: "${WEB_SUPABASE_PUBLISHABLE_KEY:-}",
  VITE_SUPABASE_PUBLISHABLE_KEY: "${VITE_SUPABASE_PUBLISHABLE_KEY:-}"
};
EOF

echo "Content of ${ENV_FILE}:"
cat "${ENV_FILE}"
