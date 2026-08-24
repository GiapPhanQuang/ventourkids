const INCIDENT_WEB_PATH = '/tour-manager/incidents'

export function resolveNotificationActionPath(payload) {
  if (!payload || typeof payload !== 'object') return null
  const raw = payload.actionPath || payload.actionUrl || payload.path
  const incidentId = payload.incidentId || payload.incident_id
  if (incidentId) {
    const base = typeof raw === 'string' && raw.startsWith('/tour-manager/incidents')
      ? raw.split('?')[0]
      : INCIDENT_WEB_PATH
    const params = new URLSearchParams(typeof raw === 'string' && raw.includes('?') ? raw.split('?')[1] : '')
    params.set('incidentId', String(incidentId))
    return `${base}?${params.toString()}`
  }
  return typeof raw === 'string' && raw.trim() ? raw.trim() : null
}
