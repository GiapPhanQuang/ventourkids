const runtimeEnv = typeof window === 'undefined' ? {} : window.__VENTOURKID_ENV__ || {}

function splitUrls(value) {
  return String(value || '')
    .split(',')
    .map((item) => item.trim())
    .filter(Boolean)
}

export const env = {
  appEnv: runtimeEnv.APP_ENV || runtimeEnv.WEB_APP_ENV || import.meta.env.VITE_APP_ENV || 'local',
  apiBaseUrl: runtimeEnv.API_BASE_URL || runtimeEnv.WEB_API_BASE_URL || import.meta.env.VITE_API_BASE_URL || '/api',
  apiFallbackBaseUrls: splitUrls(
    runtimeEnv.API_FALLBACK_BASE_URLS ||
      runtimeEnv.WEB_API_FALLBACK_BASE_URLS ||
      import.meta.env.VITE_API_FALLBACK_BASE_URLS ||
      '',
  ),
  googleClientId:
    runtimeEnv.GOOGLE_CLIENT_ID ||
    runtimeEnv.WEB_GOOGLE_CLIENT_ID ||
    runtimeEnv.VITE_GOOGLE_CLIENT_ID ||
    import.meta.env.VITE_GOOGLE_CLIENT_ID ||
    import.meta.env.WEB_GOOGLE_CLIENT_ID ||
    import.meta.env.GOOGLE_CLIENT_ID ||
    '',
  map4dWebApiKey:
    runtimeEnv.MAP4D_WEB_API_KEY ||
    runtimeEnv.WEB_MAP4D_API_KEY ||
    runtimeEnv.VITE_MAP4D_WEB_API_KEY ||
    import.meta.env.VITE_MAP4D_WEB_API_KEY ||
    import.meta.env.WEB_MAP4D_API_KEY ||
    import.meta.env.MAP4D_WEB_API_KEY ||
    '',
}

if (!env.apiBaseUrl) {
  throw new Error('Missing required env: API_BASE_URL')
}
