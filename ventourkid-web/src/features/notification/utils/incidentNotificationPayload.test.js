import { describe, expect, it } from 'vitest'

import {
  incidentLinkFromNotification,
  isIncidentNotification,
} from './incidentNotificationPayload'

const INCIDENT_ID = 'aaaaaaaa-aaaa-aaaa-aaaa-aaaaaaaaaaaa'
const TOUR_ID = '11111111-1111-1111-1111-111111111111'

describe('incidentNotificationPayload', () => {
  it('recognizes school incident SSE payloads', () => {
    const detail = {
      type: 'NOTIFICATION_CREATED',
      notification: {
        type: 'INCIDENT_ALERT',
        payload: {
          incidentId: INCIDENT_ID,
          tourId: TOUR_ID,
          schoolActionPath: `/school-rep/incidents?incidentId=${INCIDENT_ID}&tourId=${TOUR_ID}`,
        },
      },
    }
    expect(isIncidentNotification(detail)).toBe(true)
    expect(incidentLinkFromNotification(detail)).toEqual({
      incidentId: INCIDENT_ID,
      tourId: TOUR_ID,
    })
  })

  it('ignores booking notifications', () => {
    expect(isIncidentNotification({
      notification: {
        type: 'BOOKING_STATUS',
        payload: { actionPath: '/school-rep/bookings/abc', bookingId: 'abc' },
      },
    })).toBe(false)
  })
})
