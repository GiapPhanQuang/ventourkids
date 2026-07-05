import { axiosClient } from '../../../core/network/axiosClient'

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

// ===== Staff-side (requires TOURPACKAGE_VIEW / TOURPACKAGE_MANAGE) =====

export async function listTourPackages({ status, keyword } = {}) {
  const response = await axiosClient.get('/v1/tour-packages', { params: { status, keyword } })
  return unwrap(response, [])
}

export async function getTourPackage(packageId) {
  const response = await axiosClient.get(`/v1/tour-packages/${packageId}`)
  return unwrap(response)
}

export async function createTourPackage(payload) {
  const response = await axiosClient.post('/v1/tour-packages', payload)
  return unwrap(response)
}

export async function updateTourPackage(packageId, payload) {
  const response = await axiosClient.patch(`/v1/tour-packages/${packageId}`, payload)
  return unwrap(response)
}

export async function publishTourPackage(packageId) {
  const response = await axiosClient.patch(`/v1/tour-packages/${packageId}/publish`)
  return unwrap(response)
}

export async function deactivateTourPackage(packageId) {
  const response = await axiosClient.patch(`/v1/tour-packages/${packageId}/deactivate`)
  return unwrap(response)
}

export async function reactivateTourPackage(packageId) {
  const response = await axiosClient.patch(`/v1/tour-packages/${packageId}/reactivate`)
  return unwrap(response)
}

export async function archiveTourPackage(packageId) {
  const response = await axiosClient.patch(`/v1/tour-packages/${packageId}/archive`)
  return unwrap(response)
}

export async function listItineraryItems(packageId) {
  const response = await axiosClient.get(`/v1/tour-packages/${packageId}/itinerary-items`)
  return unwrap(response, [])
}

export async function addItineraryItem(packageId, payload) {
  const response = await axiosClient.post(`/v1/tour-packages/${packageId}/itinerary-items`, payload)
  return unwrap(response)
}

export async function removeItineraryItem(packageId, itemId) {
  const response = await axiosClient.delete(`/v1/tour-packages/${packageId}/itinerary-items/${itemId}`)
  return unwrap(response, null)
}

export async function listTags() {
  const response = await axiosClient.get('/v1/tags')
  return unwrap(response, [])
}

export async function attachTag(packageId, tagId) {
  const response = await axiosClient.post(`/v1/tour-packages/${packageId}/tags/${tagId}`)
  return unwrap(response, null)
}

export async function detachTag(packageId, tagId) {
  const response = await axiosClient.delete(`/v1/tour-packages/${packageId}/tags/${tagId}`)
  return unwrap(response, null)
}
