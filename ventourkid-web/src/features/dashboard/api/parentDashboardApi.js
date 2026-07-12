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

export const sendTripLinkOtp = async (operationPlanId, payload) =>
  unwrap(await axiosClient.post(`/v1/parents/trip-links/activities/${operationPlanId}/otp`, payload))

export const verifyTripLinkOtp = async (rosterStudentId, otpCode) =>
  unwrap(await axiosClient.post(`/v1/parents/trip-links/${rosterStudentId}/verify`, { otpCode }))

export const getChildCurrentTour = async (rosterStudentId) =>
  unwrap(await axiosClient.get(`/v1/parents/children/${rosterStudentId}/tours/current`))

export const getChildTourHistory = async (rosterStudentId, params = {}) =>
  unwrap(await axiosClient.get(`/v1/parents/children/${rosterStudentId}/tours/history`, { params }))

export const getChildMedia = async (rosterStudentId, params = {}) =>
  unwrap(await axiosClient.get(`/v1/parents/children/${rosterStudentId}/media`, { params }))
