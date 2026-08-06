import { axiosClient, unwrap } from './operationPlanHttp'

/** Group travel insurance (G16) — scan upload; TM verify → VERIFIED. */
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
