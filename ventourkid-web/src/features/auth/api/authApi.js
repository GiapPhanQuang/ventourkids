import { axiosClient } from '../../../core/network/axiosClient'

const DEVICE_ID_KEY = 'ventourkid.deviceId'

function getDeviceId() {
  let deviceId = window.localStorage.getItem(DEVICE_ID_KEY)
  if (!deviceId) {
    deviceId = window.crypto?.randomUUID?.() || `web-${Date.now()}`
    window.localStorage.setItem(DEVICE_ID_KEY, deviceId)
  }
  return deviceId
}

function decodeJwtPayload(token) {
  if (!token) {
    return null
  }

  try {
    const [, payload] = token.split('.')
    const normalized = payload.replace(/-/g, '+').replace(/_/g, '/')
    const decoded = window.atob(normalized.padEnd(Math.ceil(normalized.length / 4) * 4, '='))
    return JSON.parse(decoded)
  } catch {
    return null
  }
}

function userFromTokens(tokens, identifier) {
  const claims = decodeJwtPayload(tokens?.accessToken)
  if (!claims) {
    return null
  }

  return {
    id: claims.sub,
    phoneNumber: claims.phoneNumber || (identifier.includes('@') ? null : identifier),
    email: identifier.includes('@') ? identifier : null,
    role: claims.roles,
    name: identifier,
  }
}

export async function login({ identifier, password }) {
  const normalizedIdentifier = identifier.trim()
  const response = await axiosClient.post('/v1/auth/login', {
    identifier: normalizedIdentifier,
    password,
    deviceId: getDeviceId(),
  })
  const tokens = response.data?.data
  const user = userFromTokens(tokens, normalizedIdentifier)

  if (!tokens?.accessToken || !user) {
    throw new Error('Invalid login response.')
  }

  return { user }
}

export async function sendRegisterOtp({ email }) {
  await axiosClient.post('/v1/auth/register/otp/send', {
    email: email.trim(),
  })
}

export async function registerParent({ phoneNumber, fullName, email, password, otpCode, termsAccepted }) {
  const response = await axiosClient.post('/v1/auth/register', {
    phoneNumber: phoneNumber.trim(),
    fullName: fullName.trim(),
    email: email.trim(),
    password,
    otpCode: otpCode.trim(),
    termsAccepted,
  })

  return response.data?.data
}

export async function logout() {
  await axiosClient.post('/v1/auth/logout')
}

export async function getOwnProfile() {
  const response = await axiosClient.get('/v1/me/profile')
  return response.data?.data
}
