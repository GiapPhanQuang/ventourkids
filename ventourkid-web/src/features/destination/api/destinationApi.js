import { axiosClient } from '../../../core/network/axiosClient'

// Same envelope contract as bookingApi: backend returns failures with HTTP 200
// and success:false in the body — the `success` flag is authoritative.
function unwrap(response, fallback) {
  const body = response.data
  if (!body?.success) {
    throw {
      status: body?.status,
      message: body?.message || 'Yêu cầu không thành công.',
      details: body,
    }
  }
  return body.data ?? fallback
}

export async function listDestinations({ status, keyword } = {}) {
  const response = await axiosClient.get('/v1/destinations', { params: { status, keyword } })
  return unwrap(response, [])
}

export async function getDestination(destinationId) {
  const response = await axiosClient.get(`/v1/destinations/${destinationId}`)
  return unwrap(response)
}

export async function createDestination(payload) {
  const response = await axiosClient.post('/v1/destinations', payload)
  return unwrap(response)
}

export async function updateDestination(destinationId, payload) {
  const response = await axiosClient.patch(`/v1/destinations/${destinationId}`, payload)
  return unwrap(response)
}

export async function activateDestination(destinationId) {
  const response = await axiosClient.patch(`/v1/destinations/${destinationId}/activate`)
  return unwrap(response)
}

export async function deactivateDestination(destinationId) {
  const response = await axiosClient.patch(`/v1/destinations/${destinationId}/deactivate`)
  return unwrap(response)
}

export async function checkDestinationDuplicates(payload) {
  const response = await axiosClient.post('/v1/destinations/duplicates', payload)
  return unwrap(response, [])
}
