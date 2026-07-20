import { axiosClient, unwrap } from './resourceHttp'

// Tracker (GPS device) registry — KTBMS-RESOURCE-EDS-004. Status thay đổi qua transition table.
export async function listTrackers({ status, keyword } = {}) {
  const response = await axiosClient.get('/v1/trackers', { params: { status, keyword } })
  return unwrap(response, [])
}

export async function getTracker(id) {
  const response = await axiosClient.get(`/v1/trackers/${id}`)
  return unwrap(response)
}

export async function getTrackerByCode(deviceCode) {
  const response = await axiosClient.get(`/v1/trackers/by-code/${encodeURIComponent(deviceCode)}`)
  return unwrap(response)
}

export async function registerTracker(payload) {
  const response = await axiosClient.post('/v1/trackers', payload)
  return unwrap(response)
}

export async function changeTrackerStatus(id, payload) {
  const response = await axiosClient.patch(`/v1/trackers/${id}/status`, payload)
  return unwrap(response)
}
