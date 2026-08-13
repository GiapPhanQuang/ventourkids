import { axiosClient } from '../../../core/network/axiosClient'

const BASE_URL = '/v1/tracking'

const unwrap = (response) => response.data.data

export const listGpsDevices = async (params) =>
  unwrap(await axiosClient.get(`${BASE_URL}/devices`, { params }))

export const registerGpsDevice = async (deviceCode) =>
  unwrap(await axiosClient.post(`${BASE_URL}/devices`, { deviceCode }))

export const getGpsDevice = async (deviceCode) =>
  unwrap(await axiosClient.get(`${BASE_URL}/devices/${encodeURIComponent(deviceCode)}`))

export const rotateGpsDeviceCredential = async (deviceCode) =>
  unwrap(await axiosClient.patch(`${BASE_URL}/devices/${encodeURIComponent(deviceCode)}/credential`))

export const getGpsProvisioningBundle = async (deviceCode) =>
  unwrap(await axiosClient.get(`${BASE_URL}/devices/${encodeURIComponent(deviceCode)}/provisioning-bundle`))

export const retryGpsBrokerSync = async (deviceCode) =>
  unwrap(await axiosClient.post(`${BASE_URL}/devices/${encodeURIComponent(deviceCode)}/broker-sync/retry`))

export const revokeGpsDevice = async (deviceCode) =>
  unwrap(await axiosClient.post(`${BASE_URL}/devices/${encodeURIComponent(deviceCode)}/revoke`))

export const assignGpsDevice = async (payload) =>
  unwrap(await axiosClient.post(`${BASE_URL}/assignments`, payload))

export const replaceGpsDevice = async (assignmentId, payload) =>
  unwrap(await axiosClient.post(`${BASE_URL}/assignments/${encodeURIComponent(assignmentId)}/replace-device`, payload))

export const handOverBackupGpsDevices = async (payload) =>
  unwrap(await axiosClient.post(`${BASE_URL}/assignments/backup-custody`, payload))

export const listBackupGpsDevices = async (operationPlanId) =>
  unwrap(await axiosClient.get(`${BASE_URL}/assignments/operations/${encodeURIComponent(operationPlanId)}/backup-custody`))
