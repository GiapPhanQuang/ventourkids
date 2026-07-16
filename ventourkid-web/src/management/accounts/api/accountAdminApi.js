import { axiosClient } from '../../../core/network/axiosClient'

const BASE_URL = '/v1/admin/accounts'

export const getAccounts = async (params) => {
  const response = await axiosClient.get(BASE_URL, { params })
  return response.data.data
}

export const createStaffAccount = async (payload) => {
  const response = await axiosClient.post(`${BASE_URL}/staff`, payload)
  return response.data.data
}

export const lockAccount = async (accountId, reason) => {
  const response = await axiosClient.post(`${BASE_URL}/${accountId}/lock`, { reason })
  return response.data.data
}

export const unlockAccount = async (accountId, reason) => {
  const response = await axiosClient.post(`${BASE_URL}/${accountId}/unlock`, { reason })
  return response.data.data
}

export const changeRole = async (accountId, role) => {
  const response = await axiosClient.patch(`${BASE_URL}/${accountId}/role`, { role })
  return response.data.data
}
