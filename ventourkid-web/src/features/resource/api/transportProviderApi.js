import { axiosClient, unwrap } from './resourceHttp'

// Transport provider registry — KTBMS-RESOURCE-EDS-002.
export async function listTransportProviders({ status, keyword } = {}) {
  const response = await axiosClient.get('/v1/transport-providers', { params: { status, keyword } })
  return unwrap(response, [])
}

export async function getTransportProvider(id) {
  const response = await axiosClient.get(`/v1/transport-providers/${id}`)
  return unwrap(response)
}

export async function createTransportProvider(payload) {
  const response = await axiosClient.post('/v1/transport-providers', payload)
  return unwrap(response)
}

export async function updateTransportProvider(id, payload) {
  const response = await axiosClient.patch(`/v1/transport-providers/${id}`, payload)
  return unwrap(response)
}

export async function activateTransportProvider(id) {
  const response = await axiosClient.patch(`/v1/transport-providers/${id}/activate`)
  return unwrap(response)
}

export async function deactivateTransportProvider(id) {
  const response = await axiosClient.patch(`/v1/transport-providers/${id}/deactivate`)
  return unwrap(response)
}
