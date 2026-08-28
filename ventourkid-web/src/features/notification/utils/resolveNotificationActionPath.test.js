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
})
