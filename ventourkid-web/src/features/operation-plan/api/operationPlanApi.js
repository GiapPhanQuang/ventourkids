import { axiosClient, unwrap } from './operationPlanHttp'

// Operation Plan core — KTBMS-OPPLAN-EDS-002/003.
export async function findOperationPlanQueue({ status, unassigned, mine } = {}) {
  const response = await axiosClient.get('/v1/operation-plans', { params: { status, unassigned, mine } })
  return unwrap(response, [])
}

export async function findVehicleInspectionFailures() {
  const response = await axiosClient.get('/v1/operation-plans/vehicle-inspection-failures')
  return unwrap(response, [])
}

export async function getOperationPlan(id) {
  const response = await axiosClient.get(`/v1/operation-plans/${id}`)
  return unwrap(response)
}

export async function getOperationPlanByBooking(bookingId) {
  const response = await axiosClient.get(`/v1/operation-plans/by-booking/${bookingId}`)
  return unwrap(response)
}

export async function claimOperationPlan(id) {
  const response = await axiosClient.patch(`/v1/operation-plans/${id}/claim`)
  return unwrap(response)
}

export async function assignOperationPlanLead(id, payload) {
  const response = await axiosClient.patch(`/v1/operation-plans/${id}/assign`, payload)
  return unwrap(response)
}

export async function submitOperationPlanForReview(id) {
  const response = await axiosClient.patch(`/v1/operation-plans/${id}/submit`)
  return unwrap(response)
}

export async function reviewOperationPlan(id, payload) {
  const response = await axiosClient.patch(`/v1/operation-plans/${id}/review`, payload)
  return unwrap(response)
}

export async function lockOperationPlan(id) {
  const response = await axiosClient.patch(`/v1/operation-plans/${id}/lock`)
  return unwrap(response)
}

/** List ACTIVE tour guides with busy/overlap flags relative to this plan's PICKUP→DROPOFF window. Keyword filters the list. */
export async function searchTourGuideAvailability(planId, { keyword, intent = 'SEARCH' } = {}) {
  const response = await axiosClient.get(`/v1/operation-plans/${planId}/tour-guide-availability`, {
    params: { keyword, intent },
  })
  return unwrap(response, [])
}

export async function getGuideAssignmentBoard(planId) {
  const response = await axiosClient.get(`/v1/operation-plans/${planId}/guide-assignment-board`)
  return unwrap(response)
}

export async function lockOperationPlanRoster(id, payload = {}) {
  const response = await axiosClient.patch(`/v1/operation-plans/${id}/lock-roster`, payload)
  return unwrap(response)
}

export async function confirmOperationPlanRoster(id) {
  const response = await axiosClient.post(`/v1/operation-plans/${id}/confirm-roster`)
  return unwrap(response)
}

export async function startOperationPlan(id, payload = {}) {
  const response = await axiosClient.patch(`/v1/operation-plans/${id}/start`, payload)
  return unwrap(response)
}

export async function completeOperationPlan(id, payload = {}) {
  const response = await axiosClient.patch(`/v1/operation-plans/${id}/complete`, payload)
  return unwrap(response)
}

export async function getOperationPlanReadyCheck(id) {
  const response = await axiosClient.get(`/v1/operation-plans/${id}/ready-check`)
  return unwrap(response)
}

export async function assignStudentToVehicle(planId, rosterStudentId, payload) {
  const response = await axiosClient.post(
    `/v1/operation-plans/${planId}/students/${rosterStudentId}/vehicle`,
    payload,
  )
  return unwrap(response)
}

export async function updateOperationCheckpoint(planId, checkpointId, payload) {
  const response = await axiosClient.patch(
    `/v1/operation-plans/${planId}/checkpoints/${checkpointId}`,
    payload,
  )
  return unwrap(response)
}

export async function createOperationCheckpoint(planId, payload) {
  const response = await axiosClient.post(`/v1/operation-plans/${planId}/checkpoints`, payload)
  return unwrap(response)
}

export async function deleteOperationCheckpoint(planId, checkpointId) {
  const response = await axiosClient.delete(
    `/v1/operation-plans/${planId}/checkpoints/${checkpointId}`,
  )
  return unwrap(response)
}

export async function createOperationPlanItem(planId, payload) {
  const response = await axiosClient.post(`/v1/operation-plans/${planId}/plan-items`, payload)
  return unwrap(response)
}

export async function updateOperationPlanItem(planId, itemId, payload) {
  const response = await axiosClient.patch(
    `/v1/operation-plans/${planId}/plan-items/${itemId}`,
    payload,
  )
  return unwrap(response)
}

export async function deleteOperationPlanItem(planId, itemId) {
  const response = await axiosClient.delete(`/v1/operation-plans/${planId}/plan-items/${itemId}`)
  return unwrap(response)
}
