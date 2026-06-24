import { axiosClient } from '../../../core/network/axiosClient'

export const trackingApi = {
  sendTelemetry: (payload) => {
    return axiosClient.post('/v1/tracking/location', payload)
  },
  
  getVehicleLocation: (tourId) => {
    return axiosClient.get(`/v1/tracking/tours/${tourId}/vehicle`)
  },
  
  getTargetLocation: (targetId) => {
    return axiosClient.get(`/v1/tracking/target/${targetId}`)
  },
  
  getRawLocation: (trackerId) => {
    return axiosClient.get(`/v1/tracking/raw/${trackerId}`)
  }
}
