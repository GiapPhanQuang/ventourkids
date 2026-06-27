import { axiosClient } from '../../../core/network/axiosClient'

export const trackingApi = {
  getVehicleLocation: (operationPlanId) => {
    return axiosClient.get('/api/v1/tracking/locations', {
      params: { operationPlanId },
    })
  },

  getTargetLocation: (assignmentId) => {
    return axiosClient.get(`/api/v1/tracking/locations/${assignmentId}`)
  },

  getRouteEta: ({ originLat, originLng, destLat, destLng }) => {
    return axiosClient.get('/api/v1/tracking/route', {
      params: { originLat, originLng, destLat, destLng },
    })
  },

  getRawLocation: () => {
    return axiosClient.get('/api/v1/tracking/raw-telemetry', {
      headers: { 'X-Audit-Reason': 'tracking-dashboard-access' },
    })
  },
}
