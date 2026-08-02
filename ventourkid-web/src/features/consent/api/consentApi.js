import { axiosClient } from '../../../core/network/axiosClient'

const unwrap = (response) => response.data?.data ?? response.data

export const getPublicConsent = async (token) => unwrap(await axiosClient.get(`/v1/public/consents/${token}`))
export const sendPublicConsentOtp = async (token) => unwrap(await axiosClient.post(`/v1/public/consents/${token}/otp`))
export const submitPublicConsent = async (token, payload) => unwrap(await axiosClient.post(`/v1/public/consents/${token}/submit`, payload))
export const dispatchConsentPackage = async (planId, payload) => unwrap(await axiosClient.post(`/v1/operation-plans/${planId}/consent-package/dispatch`, payload))
export const getConsentStatuses = async (planId) => unwrap(await axiosClient.get(`/v1/operation-plans/${planId}/consent-statuses`))
export const getSchoolConsentStatuses = async (planId) => unwrap(await axiosClient.get(`/v1/school/operation-plans/${planId}/consent-statuses`))
