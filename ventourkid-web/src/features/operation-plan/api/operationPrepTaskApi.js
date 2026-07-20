import { axiosClient, unwrap } from './operationPlanHttp'

// Việc chuẩn bị (checklist) của 1 operation plan — KTBMS-OPPLAN-EDS-002 §7.
export async function listPrepTasks(planId) {
  const response = await axiosClient.get(`/v1/operation-plans/${planId}/prep-tasks`)
  return unwrap(response, [])
}

export async function createPrepTask(planId, payload) {
  const response = await axiosClient.post(`/v1/operation-plans/${planId}/prep-tasks`, payload)
  return unwrap(response)
}

export async function updatePrepTaskStatus(planId, taskId, payload) {
  const response = await axiosClient.patch(`/v1/operation-plans/${planId}/prep-tasks/${taskId}`, payload)
  return unwrap(response)
}
