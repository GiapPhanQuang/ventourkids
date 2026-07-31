import { axiosClient, unwrap } from './operationPlanHttp'

const base = (planId) => `/v1/operation-plans/${planId}/closing`

export async function getTourClosingChecklist(planId) {
  const response = await axiosClient.get(base(planId))
  return unwrap(response)
}

export async function getTourClosingReadyCheck(planId) {
  const response = await axiosClient.get(`${base(planId)}/ready-check`)
  return unwrap(response)
}

export async function confirmClosingFinalAttendance(planId, payload) {
  const response = await axiosClient.post(`${base(planId)}/final-attendance`, payload)
  return unwrap(response)
}

export async function confirmClosingHandover(planId, payload) {
  const response = await axiosClient.post(`${base(planId)}/handover`, payload)
  return unwrap(response)
}

export async function returnClosingDevices(planId, payload) {
  const response = await axiosClient.post(`${base(planId)}/devices/return`, payload)
  return unwrap(response)
}

export async function inspectClosingDevices(planId) {
  const response = await axiosClient.post(`${base(planId)}/devices/inspect`)
  return unwrap(response)
}

export async function refreshClosingIncidents(planId) {
  const response = await axiosClient.post(`${base(planId)}/incidents/refresh`)
  return unwrap(response)
}

export async function completeTourClosing(planId, payload = {}) {
  const response = await axiosClient.post(`${base(planId)}/complete`, payload)
  return unwrap(response)
}

export async function generateClosingReport(planId) {
  const response = await axiosClient.post(`${base(planId)}/report/generate`)
  return unwrap(response)
}

export async function approveClosingReport(planId) {
  const response = await axiosClient.post(`${base(planId)}/report/approve`)
  return unwrap(response)
}

export async function rejectClosingReport(planId, payload = {}) {
  const response = await axiosClient.post(`${base(planId)}/report/reject`, payload)
  return unwrap(response)
}

export async function submitClosingFeedback(planId, payload) {
  const response = await axiosClient.post(`${base(planId)}/feedback`, payload)
  return unwrap(response)
}
