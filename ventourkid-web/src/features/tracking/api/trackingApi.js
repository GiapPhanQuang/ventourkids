import { axiosClient } from '../../../core/network/axiosClient'

export const trackingApi = {
  getOperations: (params = {}) => {
    return axiosClient.get('/v1/tracking/operations', { params })
  },

  getSnapshot: (operationPlanId) => {
    return axiosClient.get(`/v1/tracking/operations/${operationPlanId}/snapshot`)
  },

  createRealtimeTicket: (operationPlanId) => {
    return axiosClient.post('/v1/tracking/realtime-tickets', { operationPlanId })
  },

  claimOperation: (operationPlanId) => {
    return axiosClient.post(`/v1/tracking/operations/${operationPlanId}/claim`)
  },

  getVehicleLocation: (operationPlanId) => {
    return axiosClient.get('/v1/tracking/locations', {
      params: { operationPlanId },
    })
  },

  getTargetLocation: (assignmentId) => {
    return axiosClient.get(`/v1/tracking/locations/${assignmentId}`)
  },

  getRouteEta: ({ originLat, originLng, destLat, destLng }) => {
    return axiosClient.get('/v1/tracking/route', {
      params: { originLat, originLng, destLat, destLng },
    })
  },

  getRawLocation: () => {
    return axiosClient.get('/v1/tracking/raw-telemetry', {
      headers: { 'X-Audit-Reason': 'tracking-dashboard-access' },
    })
  },

  acknowledgeAlert: (operationPlanId, alertId) => {
    return axiosClient.post(`/v1/tracking/operations/${operationPlanId}/alerts/${alertId}/acknowledge`)
  },

  resolveAlert: (operationPlanId, alertId, note) => {
    return axiosClient.post(`/v1/tracking/operations/${operationPlanId}/alerts/${alertId}/resolve`, { note })
  },
}
