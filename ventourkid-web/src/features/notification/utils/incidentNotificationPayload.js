/**
 * Detect incident-related in-app notifications from an SSE `notifications-created` detail
 * (or a raw notification / payload object).
 */
export function notificationFromCreatedDetail(detail) {
  if (!detail || typeof detail !== 'object') return null
  if (detail.notification && typeof detail.notification === 'object') {
    return detail.notification
  }
  if (detail.recipientId || detail.payload || detail.referenceType) {
    return detail
  }
  return null
}

export function payloadFromCreatedDetail(detail) {
  const notification = notificationFromCreatedDetail(detail)
  const payload = notification?.payload ?? detail?.payload
  return payload && typeof payload === 'object' ? payload : null
}

export function isIncidentNotification(detail) {
  const notification = notificationFromCreatedDetail(detail)
  const payload = payloadFromCreatedDetail(detail)
  const type = String(notification?.type ?? payload?.type ?? payload?.eventType ?? '').toUpperCase()
  if (type.includes('INCIDENT') || type === 'MISSING_STUDENT') return true
  const path = [
    payload?.actionPath,
    payload?.schoolActionPath,
    payload?.mobileActionPath,
    payload?.actionUrl,
  ].filter(Boolean).join(' ')
  return /incident/i.test(path)
}

export function incidentLinkFromNotification(detail) {
  const notification = notificationFromCreatedDetail(detail)
  const payload = payloadFromCreatedDetail(detail) ?? {}
  const incidentId = payload.incidentId || payload.incident_id || notification?.referenceId || null
  const tourId = payload.tourId || payload.operationPlanId || payload.tour_id || null
  return {
    incidentId: incidentId ? String(incidentId) : null,
    tourId: tourId ? String(tourId) : null,
  }
}
