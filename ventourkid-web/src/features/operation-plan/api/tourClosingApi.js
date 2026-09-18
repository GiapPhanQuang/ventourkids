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

/** Reject JSON error payloads that arrived as blobs (common with responseType: 'blob'). */
async function ensureDownloadBlob(blob, fallbackMessage) {
  if (!(blob instanceof Blob)) {
    return new Blob([blob], { type: 'application/msword' })
  }
  const type = String(blob.type || '').toLowerCase()
  const mayBeJson = type.includes('json') || type.includes('text/') || type === '' || type.includes('octet-stream')
  if (mayBeJson) {
    const head = (await blob.slice(0, 1).text()).trim()
    if (head === '{' || head === '[') {
      const text = await blob.text()
      try {
        const body = JSON.parse(text)
        throw {
          status: body?.status,
          code: body?.code,
          message: body?.message || fallbackMessage,
          details: body,
        }
      } catch (error) {
        if (error?.details !== undefined || error?.code) throw error
      }
    }
  }
  return blob.type ? blob : new Blob([blob], { type: 'application/msword' })
}

export async function exportClosingReportDoc(planId) {
  const response = await axiosClient.get(`${base(planId)}/report/export`, {
    responseType: 'blob',
    // Enrich + render HTML-as-.doc can exceed the default 15s axios timeout.
    timeout: 60000,
  })
  const file = await ensureDownloadBlob(response.data, 'Không tải được file Word báo cáo.')
  const url = window.URL.createObjectURL(file)
  const link = document.createElement('a')
  link.href = url
  link.download = `bao-cao-sau-tour-${planId}.doc`
  document.body.appendChild(link)
  link.click()
  link.remove()
  window.URL.revokeObjectURL(url)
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
