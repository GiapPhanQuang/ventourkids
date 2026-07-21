import { axiosClient, unwrap } from './operationPlanHttp'

// Nhóm hiện trường trong 1 operation plan — KTBMS-OPPLAN-EDS-002 §7.
export async function listOperationGroups(planId) {
  const response = await axiosClient.get(`/v1/operation-plans/${planId}/groups`)
  return unwrap(response, [])
}

export async function createOperationGroup(planId, payload) {
  const response = await axiosClient.post(`/v1/operation-plans/${planId}/groups`, payload)
  return unwrap(response)
}

export async function updateOperationGroup(planId, groupId, payload) {
  const response = await axiosClient.patch(`/v1/operation-plans/${planId}/groups/${groupId}`, payload)
  return unwrap(response)
}

export async function deleteOperationGroup(planId, groupId) {
  const response = await axiosClient.delete(`/v1/operation-plans/${planId}/groups/${groupId}`)
  return unwrap(response)
}

export async function assignOperationGroupVehicle(planId, groupId, payload) {
  const response = await axiosClient.patch(`/v1/operation-plans/${planId}/groups/${groupId}/vehicle`, payload)
  return unwrap(response)
}

export async function assignOperationGroupGuide(planId, groupId, payload) {
  const response = await axiosClient.patch(`/v1/operation-plans/${planId}/groups/${groupId}/guide`, payload)
  return unwrap(response)
}

export async function assignOperationGroupTracker(planId, groupId, payload) {
  const response = await axiosClient.patch(`/v1/operation-plans/${planId}/groups/${groupId}/tracker`, payload)
  return unwrap(response)
}
