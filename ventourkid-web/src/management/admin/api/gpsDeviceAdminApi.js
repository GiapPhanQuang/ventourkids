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

export const assignGpsDevice = async (payload) =>
  unwrap(await axiosClient.post(`${BASE_URL}/assignments`, payload))

export const replaceGpsDevice = async (assignmentId, payload) =>
  unwrap(await axiosClient.post(`${BASE_URL}/assignments/${encodeURIComponent(assignmentId)}/replace-device`, payload))
