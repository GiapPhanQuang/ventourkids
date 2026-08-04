import { axiosClient, unwrap } from './operationPlanHttp'

// Dòng xe trong 1 operation plan (khác registry xe ở features/resource) — KTBMS-OPPLAN-EDS-002 §7.
export async function listOperationVehicles(planId) {
  const response = await axiosClient.get(`/v1/operation-plans/${planId}/vehicles`)
  return unwrap(response, [])
}

export async function createOperationVehicle(planId, payload) {
  const response = await axiosClient.post(`/v1/operation-plans/${planId}/vehicles`, payload)
  return unwrap(response)
}

export async function updateOperationVehicle(planId, vehicleRowId, payload) {
  const response = await axiosClient.patch(`/v1/operation-plans/${planId}/vehicles/${vehicleRowId}`, payload)
  return unwrap(response)
}

export async function deleteOperationVehicle(planId, vehicleRowId) {
  const response = await axiosClient.delete(`/v1/operation-plans/${planId}/vehicles/${vehicleRowId}`)
  return unwrap(response)
}

export async function linkOperationVehicleToRegistry(planId, vehicleRowId, payload) {
  const response = await axiosClient.patch(`/v1/operation-plans/${planId}/vehicles/${vehicleRowId}/link`, payload)
  return unwrap(response)
}

export async function assignOperationVehicleGuide(planId, vehicleRowId, payload) {
  const response = await axiosClient.patch(`/v1/operation-plans/${planId}/vehicles/${vehicleRowId}/guide`, payload)
  return unwrap(response)
}

export async function assignOperationVehicleTracker(planId, vehicleRowId, payload) {
  const response = await axiosClient.patch(`/v1/operation-plans/${planId}/vehicles/${vehicleRowId}/tracker`, payload)
  return unwrap(response)
}

export async function assignAccompanyingVehicle(planId, accompanyingId, payload) {
  const response = await axiosClient.post(
    `/v1/operation-plans/${planId}/accompanying/${accompanyingId}/vehicle`,
    payload,
  )
  return unwrap(response)
}

export async function placeVehicleGuide(planId, vehicleRowId, payload) {
  const response = await axiosClient.post(
    `/v1/operation-plans/${planId}/vehicles/${vehicleRowId}/guide-placement`,
    payload,
  )
  return unwrap(response)
}

export async function clearVehicleGuidePlacement(planId, vehicleRowId) {
  const response = await axiosClient.delete(
    `/v1/operation-plans/${planId}/vehicles/${vehicleRowId}/guide-placement`,
  )
  return unwrap(response)
}
