import { axiosClient } from '../../../core/network/axiosClient'
import { displayPersonName } from '../../roster/constants'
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
  }, { skipAuthRefresh: true })
  const tokens = response.data?.data

  if (!tokens?.accessToken || !tokens?.refreshToken) {
    throw new Error('Phản hồi đăng nhập không hợp lệ.')
  }

  return { ...tokens, user: await getSession({ accessToken: tokens.accessToken, skipAuthRefresh: true }) }
}

export async function googleLogin({ googleToken }) {
  const response = await axiosClient.post('/v1/auth/google-login', {
    googleToken,
    deviceId: getDeviceId(),
  }, { skipAuthRefresh: true })
  const tokens = response.data?.data

  if (!tokens?.accessToken || !tokens?.refreshToken) {
    throw new Error('Phản hồi đăng nhập không hợp lệ.')
  }

  return { ...tokens, user: await getSession({ accessToken: tokens.accessToken, skipAuthRefresh: true }) }
}

export async function getSession({ skipAuthRefresh = false, accessToken } = {}) {
  const response = await axiosClient.get('/v1/auth/session', {
    skipAuthRefresh,
    ...(accessToken ? { headers: { Authorization: `Bearer ${accessToken}` } } : {}),
  })
  const session = response.data?.data
  const role = session?.role ?? session?.roles?.[0]
  if (!session?.accountId || !role || !Array.isArray(session.permissions)) {
    throw new Error('Phản hồi phiên đăng nhập không hợp lệ.')
  }
  return {
    id: session.accountId,
    phoneNumber: session.phoneNumber,
    email: session.email,
    name: displayPersonName(session.fullName, null, ''),
    role,
    roles: session.roles ?? [role],
    permissions: session.permissions,
    schoolId: session.schoolId ?? null,
    schoolName: session.schoolName ?? null,
    positionTitle: session.positionTitle ?? null,
  }
}

export async function sendRegisterOtp({ identifier }) {
  await axiosClient.post('/v1/auth/register/otp/send', {
    identifier: identifier.trim(),
  }, { skipAuthRefresh: true })
}

export async function sendPasswordResetOtp({ email }) {
  await axiosClient.post('/v1/auth/password-reset/otp/send', {
    email: email.trim(),
  }, { skipAuthRefresh: true })
}

export async function registerParent({ identifier, fullName, password, confirmPassword, otpCode, termsAccepted }) {
  const response = await axiosClient.post('/v1/auth/register', {
    identifier: identifier.trim(),
    fullName: fullName.trim(),
    password,
    confirmPassword,
    otpCode: otpCode.trim(),
    termsAccepted,
  }, { skipAuthRefresh: true })
  return response.data?.data
}

export async function resetPassword({ email, otpCode, newPassword, confirmPassword }) {
  await axiosClient.post('/v1/auth/password-reset', {
    email: email.trim(),
    otpCode: otpCode.trim(),
    newPassword,
    confirmPassword,
  }, { skipAuthRefresh: true })
}

export async function getOwnProfile() {
  const response = await axiosClient.get('/v1/me/profile')
  return response.data?.data
}

export async function updateOwnProfile(payload) {
  const response = await axiosClient.patch('/v1/me/profile', payload)
  return response.data?.data
}

export async function logout() {
  await axiosClient.post('/v1/auth/logout', null, { skipAuthRefresh: true })
}
