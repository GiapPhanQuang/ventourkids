import { axiosClient, unwrap } from './resourceHttp'

// Vehicle type catalog — KTBMS-RESOURCE-EDS-003 (danh mục thuần, không activate/deactivate).
export async function listVehicleTypes({ keyword } = {}) {
  const response = await axiosClient.get('/v1/vehicle-types', { params: { keyword } })
  return unwrap(response, [])
}

export async function getVehicleType(id) {
  const response = await axiosClient.get(`/v1/vehicle-types/${id}`)
  return unwrap(response)
}

export async function createVehicleType(payload) {
  const response = await axiosClient.post('/v1/vehicle-types', payload)
  return unwrap(response)
}

export async function updateVehicleType(id, payload) {
  const response = await axiosClient.patch(`/v1/vehicle-types/${id}`, payload)
  return unwrap(response)
}
