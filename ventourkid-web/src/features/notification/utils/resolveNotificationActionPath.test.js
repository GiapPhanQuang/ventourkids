import { describe, expect, it } from 'vitest'

import { USER_ROLES } from '../../auth/accessControl'
import { resolveNotificationActionPath } from './resolveNotificationActionPath'

const INCIDENT_ID = 'aaaaaaaa-aaaa-aaaa-aaaa-aaaaaaaaaaaa'
const TOUR_ID = '11111111-1111-1111-1111-111111111111'

describe('resolveNotificationActionPath', () => {
  it('keeps tour-manager incident path for staff', () => {
    const path = resolveNotificationActionPath(
      {
        incidentId: INCIDENT_ID,
        actionPath: `/tour-manager/incidents?incidentId=${INCIDENT_ID}`,
        schoolActionPath: `/school-rep/incidents?incidentId=${INCIDENT_ID}&tourId=${TOUR_ID}`,
      },
      USER_ROLES.TOUR_MANAGER,
    )
    expect(path).toBe(`/tour-manager/incidents?incidentId=${INCIDENT_ID}`)
  })

  it('uses school incident path for school representatives', () => {
    const path = resolveNotificationActionPath(
      {
        incidentId: INCIDENT_ID,
        tourId: TOUR_ID,
        actionPath: `/tour-manager/incidents?incidentId=${INCIDENT_ID}`,
        schoolActionPath: `/school-rep/incidents?incidentId=${INCIDENT_ID}&tourId=${TOUR_ID}`,
      },
      USER_ROLES.SCHOOL_REPRESENTATIVE,
    )
    expect(path).toContain('/school-rep/incidents')
    expect(path).toContain(`incidentId=${INCIDENT_ID}`)
    expect(path).toContain(`tourId=${TOUR_ID}`)
  })

  it('falls back to deepLink for vehicle inspection notifications', () => {
    const path = resolveNotificationActionPath(
      {
        deepLink: '/operator/operation-plans/abc?tab=resources&resource=vehicles',
      },
      USER_ROLES.TOUR_OPERATOR_STAFF,
    )
    expect(path).toBe('/operator/operation-plans/abc?tab=resources&resource=vehicles')
  })

  it('prefers schoolActionPath for school reps on vehicle inspection fail', () => {
    const path = resolveNotificationActionPath(
      {
        actionPath: '/operator/operation-plans/abc?tab=resources&resource=vehicles',
        schoolActionPath: '/school-rep/bookings/bbb/plan',
        bookingId: 'bbb',
      },
      USER_ROLES.SCHOOL_REPRESENTATIVE,
    )
    expect(path).toBe('/school-rep/bookings/bbb/plan')
  })
})
