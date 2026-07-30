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

function buildPackageImagesFormData(payload, images = [], coverIndex, captions = []) {
  const formData = new FormData()
  formData.append('package', new Blob([JSON.stringify(payload)], { type: 'application/json' }))
  images.forEach((image) => formData.append('images', image))
  if (coverIndex !== undefined && coverIndex !== null) {
    formData.append('coverIndex', String(coverIndex))
  }
  if (captions.length > 0) {
    formData.append('captions', JSON.stringify(captions))
  }
  return formData
}

export async function createTourPackageWithImages({ payload, images = [], coverIndex = 0, captions = [] }) {
  const response = await axiosClient.post(
    '/v1/tour-packages/with-images',
    buildPackageImagesFormData(payload, images, coverIndex, captions),
    { headers: { 'Content-Type': 'multipart/form-data' } },
  )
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

export async function listTourPackageImages(packageId) {
  const response = await axiosClient.get(`/v1/tour-packages/${packageId}/images`)
  return unwrap(response, [])
}

export async function addTourPackageImages(packageId, { images = [], coverIndex, captions = [] }) {
  const formData = new FormData()
  images.forEach((image) => formData.append('images', image))
  if (coverIndex !== undefined && coverIndex !== null) {
    formData.append('coverIndex', String(coverIndex))
  }
  if (captions.length > 0) {
    formData.append('captions', JSON.stringify(captions))
  }
  const response = await axiosClient.post(`/v1/tour-packages/${packageId}/images`, formData, {
    headers: { 'Content-Type': 'multipart/form-data' },
  })
  return unwrap(response, [])
}

export async function reorderTourPackageImages(packageId, images) {
  const response = await axiosClient.patch(`/v1/tour-packages/${packageId}/images/reorder`, { images })
  return unwrap(response, [])
}

export async function setTourPackageCoverImage(packageId, imageId) {
  const response = await axiosClient.patch(`/v1/tour-packages/${packageId}/images/${imageId}/cover`)
  return unwrap(response)
}

export async function deleteTourPackageImage(packageId, imageId) {
  const response = await axiosClient.delete(`/v1/tour-packages/${packageId}/images/${imageId}`)
  return unwrap(response, null)
}

export async function addItineraryItem(packageId, payload) {
  const response = await axiosClient.post(`/v1/tour-packages/${packageId}/itinerary-items`, payload)
  return unwrap(response)
}

export async function updateItineraryItem(packageId, itemId, payload) {
  const response = await axiosClient.patch(`/v1/tour-packages/${packageId}/itinerary-items/${itemId}`, payload)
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
