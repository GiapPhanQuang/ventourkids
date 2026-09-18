import { getUserRole, USER_ROLES } from '../../auth/accessControl'
import { useAuthStore } from '../../auth/store/authStore'

const INCIDENT_WEB_PATH = '/tour-manager/incidents'
const SCHOOL_INCIDENT_WEB_PATH = '/school-rep/incidents'

export function resolveNotificationActionPath(payload, roleOverride) {
  if (!payload || typeof payload !== 'object') return null
  const role = roleOverride ?? getUserRole(useAuthStore.getState()?.user)
  const raw = payload.actionPath || payload.actionUrl || payload.path || payload.deepLink
  const incidentId = payload.incidentId || payload.incident_id
  if (incidentId) {
    const schoolRaw = payload.schoolActionPath
    const useSchool = role === USER_ROLES.SCHOOL_REPRESENTATIVE
    const chosen = useSchool
      ? (typeof schoolRaw === 'string' && schoolRaw.startsWith('/school-rep')
          ? schoolRaw
          : SCHOOL_INCIDENT_WEB_PATH)
      : (typeof raw === 'string' && raw.startsWith('/tour-manager/incidents')
          ? raw
          : INCIDENT_WEB_PATH)
    const [base, query = ''] = chosen.split('?')
    const params = new URLSearchParams(query)
    params.set('incidentId', String(incidentId))
    const tourId = payload.tourId || payload.operationPlanId
    if (useSchool && tourId && !params.get('tourId')) {
      params.set('tourId', String(tourId))
    }
    return `${base}?${params.toString()}`
  }

  if (role === USER_ROLES.SCHOOL_REPRESENTATIVE) {
    const schoolRaw = payload.schoolActionPath
    if (typeof schoolRaw === 'string' && schoolRaw.trim().startsWith('/school-rep')) {
      return schoolRaw.trim()
    }
    const bookingId = payload.bookingId || payload.booking_id
    if (bookingId) {
      return `/school-rep/bookings/${bookingId}/plan`
    }
  }

  return typeof raw === 'string' && raw.trim() ? raw.trim() : null
}
