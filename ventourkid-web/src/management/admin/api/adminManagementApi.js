import { axiosClient } from '../../../core/network/axiosClient'

const BASE_URL = '/v1/admin'

const unwrap = (response) => response.data.data

export const getAdminDashboard = async () => unwrap(await axiosClient.get(`${BASE_URL}/dashboard`))

export const getRoles = async () => unwrap(await axiosClient.get(`${BASE_URL}/roles`))

export const getPermissions = async () => unwrap(await axiosClient.get(`${BASE_URL}/permissions`))

export const updateRolePermissions = async (roleId, permissionIds, reason) =>
  unwrap(await axiosClient.put(`${BASE_URL}/roles/${roleId}/permissions`, { permissionIds, reason }))

export const getAuditLogs = async (params) =>
  unwrap(await axiosClient.get(`${BASE_URL}/audit-logs`, { params }))

export const getSystemPolicies = async () =>
  unwrap(await axiosClient.get(`${BASE_URL}/system-policies`))

export const getPublicAppDistribution = async () =>
  unwrap(await axiosClient.get('/v1/public/app-distribution'))

export const updateSystemPolicy = async (code, value, reason) =>
  unwrap(await axiosClient.put(`${BASE_URL}/system-policies/${code}`, { value, reason }))

export const getRetentionPolicies = async () =>
  unwrap(await axiosClient.get(`${BASE_URL}/retention-policies`))

export const updateRetentionPolicy = async (code, retentionDays, expirationAction, reason) =>
  unwrap(await axiosClient.put(`${BASE_URL}/retention-policies/${code}`, {
    retentionDays,
    expirationAction,
    reason,
  }))

export const getDeveloperMode = async () =>
  unwrap(await axiosClient.get(`${BASE_URL}/dev/mode`))

export const setDeveloperMode = async (enabled) =>
  unwrap(await axiosClient.put(`${BASE_URL}/dev/mode`, { enabled }))

export const getManualJobs = async () =>
  unwrap(await axiosClient.get(`${BASE_URL}/dev/manual-jobs`))

export const getCompletedPlansForDev = async () =>
  unwrap(await axiosClient.get(`${BASE_URL}/dev/completed-plans`))

export const runManualJob = async (jobKey, operationPlanId) =>
  unwrap(await axiosClient.post(`${BASE_URL}/dev/manual-jobs/${jobKey}`, null, {
    params: operationPlanId ? { operationPlanId } : undefined,
  }))

export const runAllManualJobs = async (operationPlanId) =>
  unwrap(await axiosClient.post(`${BASE_URL}/dev/manual-jobs/run-all`, null, {
    params: operationPlanId ? { operationPlanId } : undefined,
  }))

export const getManualJobRun = async (runId) =>
  unwrap(await axiosClient.get(`${BASE_URL}/dev/manual-jobs/runs/${runId}`))

export const getSessions = async (params) =>
  unwrap(await axiosClient.get(`${BASE_URL}/sessions`, { params }))

export const revokeSession = async (sessionId) =>
  unwrap(await axiosClient.delete(`${BASE_URL}/sessions/${encodeURIComponent(sessionId)}`))

export const getSchools = async (params) =>
  unwrap(await axiosClient.get(`${BASE_URL}/schools`, { params }))

export const getS3Objects = async (params) =>
  unwrap(await axiosClient.get(`${BASE_URL}/media/s3/objects`, { params }))

export const getS3DownloadUrl = async (key) =>
  unwrap(await axiosClient.get(`${BASE_URL}/media/s3/download-url`, { params: { key } }))

export const uploadS3Object = async ({ file, prefix }) => {
  const formData = new FormData()
  formData.append('file', file)
  return unwrap(await axiosClient.post(`${BASE_URL}/media/s3/uploads`, formData, {
    params: { prefix: prefix || undefined },
    headers: { 'Content-Type': 'multipart/form-data' },
  }))
}

export const updateS3Object = async (key, payload) =>
  unwrap(await axiosClient.put(`${BASE_URL}/media/s3/objects`, payload, { params: { key } }))

export const deleteS3Object = async (key) =>
  unwrap(await axiosClient.delete(`${BASE_URL}/media/s3/objects`, { params: { key } }))

export const getMediaReviewQueue = async (params) =>
  unwrap(await axiosClient.get('/v1/media/review-queue', { params }))

export const moderateMedia = async (mediaId, payload) =>
  unwrap(await axiosClient.post(`/v1/media/${mediaId}/moderation`, payload))

export const retryMediaFaceProcessing = async (mediaId) =>
  unwrap(await axiosClient.post(`/v1/media/${mediaId}/face-processing/retry`))
