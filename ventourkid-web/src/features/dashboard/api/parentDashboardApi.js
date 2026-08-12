import { axiosClient } from '../../../core/network/axiosClient'
import {
  normalizeLinkedChildren,
  normalizeTripCandidates,
} from '../utils/parentLinking'

const unwrap = (response) => response.data?.data ?? response.data

export const getLinkedChildren = async () =>
  normalizeLinkedChildren(unwrap(await axiosClient.get('/v1/parents/children')))

export const searchLinkableChildren = async ({ query = '', studentId = '', name = '', size = 10 } = {}) =>
  unwrap(await axiosClient.get('/v1/parents/link-child/search', {
    params: { query, studentId, name, size },
  }))

export const getParentLinkPrerequisites = async () =>
  unwrap(await axiosClient.get('/v1/parents/link-child/prerequisites'))

export const createParentTripLink = async (payload) =>
  unwrap(await axiosClient.post('/v1/parents/trip-links', payload))

export const getTripLinkCandidates = async () =>
  normalizeTripCandidates(unwrap(await axiosClient.get('/v1/parents/trip-links/candidates')))

export const getPendingTourPackage = async (operationPlanId) =>
  unwrap(await axiosClient.get(`/v1/parents/trip-links/activities/${operationPlanId}/tour-package`))

export const sendTripLinkOtp = async (operationPlanId, payload) =>
  unwrap(await axiosClient.post(`/v1/parents/trip-links/activities/${operationPlanId}/otp`, payload))

export const verifyTripLinkOtp = async (rosterStudentId, otpCode) =>
  unwrap(await axiosClient.post(`/v1/parents/trip-links/${rosterStudentId}/verify`, { otpCode }))

export const getChildCurrentTour = async (rosterStudentId, params = {}) =>
  unwrap(await axiosClient.get(`/v1/parents/children/${rosterStudentId}/tours/current`, { params }))

export const getChildTours = async (rosterStudentId, params = {}) =>
  unwrap(await axiosClient.get(`/v1/parents/children/${rosterStudentId}/tours`, { params }))

export const getChildTourHistory = async (rosterStudentId, params = {}) =>
  unwrap(await axiosClient.get(`/v1/parents/children/${rosterStudentId}/tours/history`, { params }))

export const getChildMedia = async (rosterStudentId, params = {}) =>
  unwrap(await axiosClient.get(`/v1/parents/children/${rosterStudentId}/media`, { params }))

export const submitTripConsents = async (rosterStudentId, payload) =>
  unwrap(await axiosClient.post(`/v1/parents/children/${rosterStudentId}/trip-consents`, payload))

export const sendTripConsentOtp = async (rosterStudentId, operationPlanId) =>
  unwrap(await axiosClient.post(`/v1/parents/children/${rosterStudentId}/trip-consents/otp`, null, {
    params: { operationPlanId },
  }))

const buildFaceMultiAngleFormData = (rosterStudentId, captures = {}) => {
  const formData = new FormData()
  formData.append('studentId', rosterStudentId)
  const poseKeys = ['center', 'right', 'left', 'up', 'down']
  const captureEntries = Object.entries(captures).filter(([, file]) => file)
  if (captureEntries.length === 1 && !captures.center) {
    formData.append('center', captureEntries[0][1], 'center.jpg')
    return formData
  }
  poseKeys.forEach((pose) => {
    if (captures[pose]) {
      formData.append(pose, captures[pose], `${pose}.jpg`)
    }
  })
  return formData
}

export const enrollChildFaceMultiAngle = async (rosterStudentId, captures = {}) => {
  const formData = buildFaceMultiAngleFormData(rosterStudentId, captures)
  return unwrap(await axiosClient.post('/v1/face/enrollments/multi-angle', formData, {
    headers: { 'Content-Type': 'multipart/form-data' },
  }))
}

export const updateChildFaceMultiAngle = async (rosterStudentId, captures = {}) => {
  const formData = buildFaceMultiAngleFormData(rosterStudentId, captures)
  return unwrap(await axiosClient.post('/v1/face/enrollments/multi-angle/update', formData, {
    headers: { 'Content-Type': 'multipart/form-data' },
  }))
}
