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

export const getSessions = async (params) =>
  unwrap(await axiosClient.get(`${BASE_URL}/sessions`, { params }))

export const revokeSession = async (sessionId) =>
  unwrap(await axiosClient.delete(`${BASE_URL}/sessions/${sessionId}`))

export const getSchools = async (params) =>
  unwrap(await axiosClient.get(`${BASE_URL}/schools`, { params }))
