const runtimeEnv = typeof window === 'undefined' ? {} : window.__VENTOURKID_ENV__ || {}

export const env = {
  appEnv: runtimeEnv.APP_ENV || runtimeEnv.WEB_APP_ENV || import.meta.env.VITE_APP_ENV || 'local',
  apiBaseUrl: runtimeEnv.API_BASE_URL || runtimeEnv.WEB_API_BASE_URL || import.meta.env.VITE_API_BASE_URL || '/api',
  googleClientId:
    runtimeEnv.VITE_GOOGLE_CLIENT_ID ||
    runtimeEnv.GOOGLE_CLIENT_ID ||
    runtimeEnv.WEB_GOOGLE_CLIENT_ID ||
    import.meta.env.VITE_GOOGLE_CLIENT_ID ||
    '',
  supabaseUrl:
    runtimeEnv.SUPABASE_URL ||
    runtimeEnv.WEB_SUPABASE_URL ||
    runtimeEnv.VITE_SUPABASE_URL ||
    import.meta.env.SUPABASE_URL ||
    import.meta.env.WEB_SUPABASE_URL ||
    import.meta.env.VITE_SUPABASE_URL ||
    '',
  supabaseAnonKey:
    runtimeEnv.SUPABASE_ANON_KEY ||
    runtimeEnv.WEB_SUPABASE_ANON_KEY ||
    runtimeEnv.VITE_SUPABASE_ANON_KEY ||
    runtimeEnv.SUPABASE_PUBLISHABLE_KEY ||
    runtimeEnv.WEB_SUPABASE_PUBLISHABLE_KEY ||
    runtimeEnv.VITE_SUPABASE_PUBLISHABLE_KEY ||
    import.meta.env.SUPABASE_ANON_KEY ||
    import.meta.env.WEB_SUPABASE_ANON_KEY ||
    import.meta.env.VITE_SUPABASE_ANON_KEY ||
    import.meta.env.SUPABASE_PUBLISHABLE_KEY ||
    import.meta.env.WEB_SUPABASE_PUBLISHABLE_KEY ||
    import.meta.env.VITE_SUPABASE_PUBLISHABLE_KEY ||
    '',
  trackAsiaApiKey:
    runtimeEnv.TRACKASIA_API_KEY ||
    import.meta.env.VITE_TRACKASIA_API_KEY ||
    '',
  trackAsiaStyleUrl:
    runtimeEnv.TRACKASIA_STYLE_URL ||
    import.meta.env.VITE_TRACKASIA_STYLE_URL ||
    '',
}

if (!env.apiBaseUrl) {
  throw new Error('Missing required env: API_BASE_URL')
}
