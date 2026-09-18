import { axiosClient } from '../../../core/network/axiosClient'

const unwrap = (response) => response.data?.data ?? response.data

export const startAttendanceSession = async (payload) =>
  unwrap(await axiosClient.post('/v1/attendance/sessions/start', payload))

export const listActiveAttendanceTours = async () =>
  unwrap(await axiosClient.get('/v1/attendance/active-tours'))

export const listActiveAttendanceTourStudents = async (tourId) =>
  unwrap(await axiosClient.get(`/v1/attendance/active-tours/${tourId}/students`))

export const listActiveAttendanceTourCheckpoints = async (tourId) =>
  unwrap(await axiosClient.get(`/v1/attendance/active-tours/${tourId}/checkpoints`))

export const listActiveAttendanceTourSessions = async (tourId) =>
  unwrap(await axiosClient.get(`/v1/attendance/active-tours/${tourId}/sessions`))

export const getAttendanceResults = async (sessionId) =>
  unwrap(await axiosClient.get(`/v1/attendance/sessions/${sessionId}/results`))

export const captureFaceAttendance = async (payload) =>
  unwrap(await axiosClient.post('/v1/face/attendance/captures', payload))

export const captureFaceAttendanceImage = async (payload, file) => {
  const formData = new FormData()
  formData.append('file', file)
  return unwrap(await axiosClient.post('/v1/face/attendance/captures/image', formData, {
    headers: { 'Content-Type': 'multipart/form-data' },
    params: payload,
  }))
}

export const overrideAttendanceRecord = async (sessionId, studentId, payload) =>
  unwrap(await axiosClient.put(`/v1/attendance/sessions/${sessionId}/records/${studentId}/override`, payload))

export const closeAttendanceSession = async (sessionId) =>
  unwrap(await axiosClient.post(`/v1/attendance/sessions/${sessionId}/close`))

export const syncOfflineAttendance = async (payload) =>
  unwrap(await axiosClient.post('/v1/offline/sync', payload))

export const searchStudentImages = async (params) =>
  unwrap(await axiosClient.get('/v1/search/students/images', { params }))

export const searchMedia = async (params) =>
  unwrap(await axiosClient.get('/v1/search/media', { params }))

export const getMediaReviewQueue = async (params = {}) =>
  unwrap(await axiosClient.get('/v1/media/review-queue', { params }))

export const uploadTripMedia = async (payload, file) => {
  const formData = new FormData()
  formData.append('file', file)
  return unwrap(await axiosClient.post('/v1/media/uploads', formData, {
    headers: { 'Content-Type': 'multipart/form-data' },
    params: payload,
  }))
}

export const listTripMedia = async (tourId, params = {}) =>
  unwrap(await axiosClient.get(`/v1/media/tours/${tourId}`, { params }))

export const deleteTripMedia = async (mediaId) =>
  unwrap(await axiosClient.delete(`/v1/media/${mediaId}`))

export const getTripMedia = async (mediaId) =>
  unwrap(await axiosClient.get(`/v1/media/${mediaId}`))

/** Authenticated blob download (backend proxies S3 so the browser can save the file). */
export const downloadTripMediaFile = async (mediaId) => {
  const response = await axiosClient.get(`/v1/media/${mediaId}/download`, {
    responseType: 'blob',
  })
  const disposition = response.headers?.['content-disposition'] || response.headers?.['Content-Disposition'] || ''
  const match = /filename\*?=(?:UTF-8''|")?([^";]+)"?/i.exec(disposition)
  const filename = match
    ? decodeURIComponent(match[1].replace(/"/g, '').trim())
    : `tour-media-${String(mediaId).slice(0, 8)}.jpg`
  return { blob: response.data, filename }
}

export const moderateTripMedia = async (mediaId, payload) =>
  unwrap(await axiosClient.post(`/v1/media/${mediaId}/moderation`, payload))

export const retryTripMediaFaceProcessing = async (mediaId) =>
  unwrap(await axiosClient.post(`/v1/media/${mediaId}/face-processing/retry`))
