import { axiosClient } from '../../../core/network/axiosClient'
import { createUserFromAccessToken } from '../accessControl'

const DEVICE_ID_KEY = 'ventourkid.deviceId'

function getDeviceId() {
  let deviceId = window.localStorage.getItem(DEVICE_ID_KEY)
  if (!deviceId) {
    deviceId = window.crypto?.randomUUID?.() || `web-${Date.now()}`
    window.localStorage.setItem(DEVICE_ID_KEY, deviceId)
  }
  return deviceId
}

export async function login({ identifier, password }) {
  const response = await axiosClient.post('/v1/auth/login', {
    identifier: identifier.trim(),
    password,
    deviceId: getDeviceId(),
  })
  const tokens = response.data?.data
  const user = createUserFromAccessToken(tokens?.accessToken, identifier.trim())

  if (!tokens?.accessToken || !tokens?.refreshToken || !user) {
    throw new Error('Phản hồi đăng nhập không hợp lệ.')
  }

  return { ...tokens, user }
}
