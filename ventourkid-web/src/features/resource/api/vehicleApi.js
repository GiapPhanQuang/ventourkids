import { axiosClient, unwrap } from './resourceHttp'

// Vehicle registry — KTBMS-RESOURCE-EDS-003.
export async function listVehicles({ status, providerId, vehicleTypeId, keyword } = {}) {
  const response = await axiosClient.get('/v1/vehicles', {
    params: { status, providerId, vehicleTypeId, keyword },
  })
  return unwrap(response, [])
}

export async function getVehicle(id) {
  const response = await axiosClient.get(`/v1/vehicles/${id}`)
  return unwrap(response)
}

export async function createVehicle(payload) {
  const response = await axiosClient.post('/v1/vehicles', payload)
  return unwrap(response)
}

export async function updateVehicle(id, payload) {
  const response = await axiosClient.patch(`/v1/vehicles/${id}`, payload)
  return unwrap(response)
}

export async function activateVehicle(id) {
  const response = await axiosClient.patch(`/v1/vehicles/${id}/activate`)
  return unwrap(response)
}

export async function deactivateVehicle(id) {
  const response = await axiosClient.patch(`/v1/vehicles/${id}/deactivate`)
  return unwrap(response)
}
