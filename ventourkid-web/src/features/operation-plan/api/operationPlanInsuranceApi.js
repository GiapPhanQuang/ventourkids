import { axiosClient, unwrap } from './operationPlanHttp'

// Bảo hiểm du lịch trong 1 operation plan (G16) — chỉ là file scan/PDF đính kèm, giống cơ chế
// signed-file của Contract (KTBMS-OPPLAN-EDS-002 §6, V57, 2026-07-24).
export async function listOperationPlanInsurances(planId) {
  const response = await axiosClient.get(`/v1/operation-plans/${planId}/insurances`)
  return unwrap(response, [])
}

export async function uploadOperationPlanInsurance(planId, file) {
  const formData = new FormData()
  formData.append('file', file)
  const response = await axiosClient.post(`/v1/operation-plans/${planId}/insurances`, formData, {
    headers: { 'Content-Type': 'multipart/form-data' },
  })
  return unwrap(response)
}

export async function deleteOperationPlanInsurance(planId, insuranceDocumentId) {
  const response = await axiosClient.delete(`/v1/operation-plans/${planId}/insurances/${insuranceDocumentId}`)
  return unwrap(response)
}

export async function verifyOperationPlanInsurance(planId, insuranceDocumentId) {
  const response = await axiosClient.patch(
    `/v1/operation-plans/${planId}/insurances/${insuranceDocumentId}/verify`,
  )
  return unwrap(response)
}
