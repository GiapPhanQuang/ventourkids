export const env = {
  appEnv: import.meta.env.VITE_APP_ENV || 'local',
  apiBaseUrl: import.meta.env.VITE_API_BASE_URL,
}

if (!env.apiBaseUrl) {
  throw new Error('Missing required env: VITE_API_BASE_URL')
}
