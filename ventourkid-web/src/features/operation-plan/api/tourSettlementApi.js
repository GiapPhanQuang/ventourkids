import { axiosClient, unwrap } from './operationPlanHttp'

export async function getTourSettlement(planId) {
  const response = await axiosClient.get(`/v1/operation-plans/${planId}/settlement`)
  return unwrap(response)
}

export async function saveTourSettlement(planId, payload) {
  const response = await axiosClient.put(`/v1/operation-plans/${planId}/settlement`, payload)
  return unwrap(response)
}

export async function downloadSettlementAppendix(planId) {
  const response = await axiosClient.get(`/v1/operation-plans/${planId}/settlement/appendix`, {
    responseType: 'blob',
  })
  const blob = new Blob([response.data], {
    type: 'application/vnd.openxmlformats-officedocument.wordprocessingml.document',
  })
  const url = window.URL.createObjectURL(blob)
  const link = document.createElement('a')
  link.href = url
  link.download = `phu-luc-hop-dong-${planId}.docx`
  document.body.appendChild(link)
  link.click()
  link.remove()
  window.URL.revokeObjectURL(url)
}
