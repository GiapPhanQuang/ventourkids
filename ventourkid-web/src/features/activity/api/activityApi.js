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

export async function listActivities({ status, destinationId, keyword } = {}) {
  const response = await axiosClient.get('/v1/activities', { params: { status, destinationId, keyword } })
  return unwrap(response, [])
}

export async function getActivity(activityId) {
  const response = await axiosClient.get(`/v1/activities/${activityId}`)
  return unwrap(response)
}

export async function createActivity(payload) {
  const response = await axiosClient.post('/v1/activities', payload)
  return unwrap(response)
}

export async function updateActivity(activityId, payload) {
  const response = await axiosClient.patch(`/v1/activities/${activityId}`, payload)
  return unwrap(response)
}

export async function activateActivity(activityId) {
  const response = await axiosClient.patch(`/v1/activities/${activityId}/activate`)
  return unwrap(response)
}

export async function deactivateActivity(activityId) {
  const response = await axiosClient.patch(`/v1/activities/${activityId}/deactivate`)
  return unwrap(response)
}
