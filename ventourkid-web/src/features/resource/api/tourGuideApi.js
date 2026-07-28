import { axiosClient, unwrap } from './resourceHttp'

// Tour guide registry — KTBMS-RESOURCE-EDS-001. Backend base is /api; axiosClient adds it.
export async function listTourGuides({ status, keyword } = {}) {
  const response = await axiosClient.get('/v1/tour-guides', { params: { status, keyword } })
  return unwrap(response, [])
}

export async function getTourGuide(id) {
  const response = await axiosClient.get(`/v1/tour-guides/${id}`)
  return unwrap(response)
}

export async function listUnregisteredTourGuideAccounts() {
  const response = await axiosClient.get('/v1/tour-guides/unregistered-accounts')
  return unwrap(response, [])
}

export async function registerTourGuide(payload) {
  const response = await axiosClient.post('/v1/tour-guides', payload)
  return unwrap(response)
}

// HDV không thuộc biên chế công ty — chỉ cần tên+SĐT, không cần mật khẩu (2026-07-24).
export async function quickAddTourGuide(payload) {
  const response = await axiosClient.post('/v1/tour-guides/quick-add', payload)
  return unwrap(response)
}

export async function updateTourGuide(id, payload) {
  const response = await axiosClient.patch(`/v1/tour-guides/${id}`, payload)
  return unwrap(response)
}

export async function activateTourGuide(id) {
  const response = await axiosClient.patch(`/v1/tour-guides/${id}/activate`)
  return unwrap(response)
}

export async function deactivateTourGuide(id) {
  const response = await axiosClient.patch(`/v1/tour-guides/${id}/deactivate`)
  return unwrap(response)
}
