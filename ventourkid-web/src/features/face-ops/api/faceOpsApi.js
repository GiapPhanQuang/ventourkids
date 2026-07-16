import { axiosClient } from '../../../core/network/axiosClient'

const unwrap = (response) => response.data?.data ?? response.data

export const startAttendanceSession = async (payload) =>
  unwrap(await axiosClient.post('/v1/attendance/sessions/start', payload))

export const listActiveAttendanceTours = async () =>
  unwrap(await axiosClient.get('/v1/attendance/active-tours'))

export const listActiveAttendanceTourStudents = async (tourId) =>
  unwrap(await axiosClient.get(`/v1/attendance/active-tours/${tourId}/students`))

export const getAttendanceResults = async (sessionId) =>
  unwrap(await axiosClient.get(`/v1/attendance/sessions/${sessionId}/results`))

export const captureFaceAttendance = async (payload) =>
  unwrap(await axiosClient.post('/v1/face/attendance/captures', payload))

export const overrideAttendanceRecord = async (sessionId, studentId, payload) =>
  unwrap(await axiosClient.put(`/v1/attendance/sessions/${sessionId}/records/${studentId}/override`, payload))

export const closeAttendanceSession = async (sessionId) =>
  unwrap(await axiosClient.post(`/v1/attendance/sessions/${sessionId}/close`))

export const syncOfflineAttendance = async (payload) =>
  unwrap(await axiosClient.post('/v1/offline/sync', payload))

export const enrollFace = async (payload) =>
  unwrap(await axiosClient.post('/v1/face/enrollments', payload))

export const uploadFaceEnrollmentImage = async (studentId, file) => {
  const formData = new FormData()
  formData.append('studentId', studentId)
  formData.append('file', file)
  return unwrap(await axiosClient.post('/v1/face/enrollments/images', formData, {
    headers: { 'Content-Type': 'multipart/form-data' },
  }))
}

export const enrollFaceWithImage = async (payload, file) => {
  const formData = new FormData()
  Object.entries(payload).forEach(([key, value]) => {
    if (value === undefined || value === null || value === '') return
    if (Array.isArray(value)) {
      formData.append(`${key}Json`, JSON.stringify(value))
      return
    }
    formData.append(key, value)
  })
  formData.append('file', file)
  return unwrap(await axiosClient.post('/v1/face/enrollments/upload', formData, {
    headers: { 'Content-Type': 'multipart/form-data' },
  }))
}

export const linkChild = async (payload) =>
  unwrap(await axiosClient.post('/v1/parents/link-child', payload))

export const searchParentChildren = async (params) =>
  unwrap(await axiosClient.get('/v1/parents/link-child/search', { params }))

export const linkChildByStudentId = async (studentId, payload = {}) =>
  unwrap(await axiosClient.post(`/v1/parents/link-child/${studentId}`, payload))

export const linkChildByFace = async (payload) =>
  unwrap(await axiosClient.post('/v1/parents/link-child/face', payload))

export const getChildProfile = async (studentId) =>
  unwrap(await axiosClient.get(`/v1/parents/children/${studentId}`))

export const submitParentFaceSample = async (studentId, payload) =>
  unwrap(await axiosClient.post(`/v1/parents/children/${studentId}/face/samples`, payload))

export const uploadParentFaceSample = async (studentId, file) => {
  const formData = new FormData()
  formData.append('file', file)
  formData.append('capturedAt', new Date().toISOString())
  return unwrap(await axiosClient.post(`/v1/parents/children/${studentId}/face/samples/upload`, formData, {
    headers: { 'Content-Type': 'multipart/form-data' },
  }))
}

export const getChildCurrentTour = async (studentId) =>
  unwrap(await axiosClient.get(`/v1/parents/children/${studentId}/tours/current`))

export const getChildTourHistory = async (studentId, params = {}) =>
  unwrap(await axiosClient.get(`/v1/parents/children/${studentId}/tours/history`, { params }))

export const getChildMedia = async (studentId, params = {}) =>
  unwrap(await axiosClient.get(`/v1/parents/children/${studentId}/media`, { params }))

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

export const getTripMedia = async (mediaId) =>
  unwrap(await axiosClient.get(`/v1/media/${mediaId}`))

export const moderateTripMedia = async (mediaId, payload) =>
  unwrap(await axiosClient.post(`/v1/media/${mediaId}/moderation`, payload))

export const retryTripMediaFaceProcessing = async (mediaId) =>
  unwrap(await axiosClient.post(`/v1/media/${mediaId}/face-processing/retry`))
