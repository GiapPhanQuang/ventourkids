import axios from 'axios'

import { env } from '../config/env'
import { clearUser } from '../storage/userStorage'

const HTTP_STATUS_MESSAGES = {
  401: 'Phiên đăng nhập đã hết hạn. Vui lòng đăng nhập lại.',
  403: 'Bạn không có quyền thực hiện thao tác này.',
  500: 'Máy chủ đang tạm thời gián đoạn. Vui lòng thử lại sau.',
}

export const axiosClient = axios.create({
  baseURL: env.apiBaseUrl,
  timeout: 15000,
  withCredentials: true,
  headers: {
    'Content-Type': 'application/json',
    'Accept-Language': 'vi',
  },
})

const refreshClient = axios.create({
  baseURL: env.apiBaseUrl,
  timeout: 15000,
  withCredentials: true,
  headers: { 'Content-Type': 'application/json', 'Accept-Language': 'vi' },
})

let refreshRequest = null

function refreshSession() {
  // A shared promise prevents concurrent 401 responses from rotating the same
  // refresh token more than once.
  refreshRequest ??= refreshClient
    .post('/v1/auth/refresh')
    .then((response) => {
      window.dispatchEvent(new Event('auth:session-refreshed'))
      return response
    })
    .finally(() => { refreshRequest = null })
  return refreshRequest
}

function expireLocalSession() {
  clearUser()
  if (window.location.pathname !== '/login') {
    window.location.assign('/login')
  }
}

function toClientError(error) {
  const status = error.response?.status
  return {
    status,
    message:
      error.response?.data?.message ||
      HTTP_STATUS_MESSAGES[status] ||
      (error.code === 'ECONNABORTED'
        ? 'Yêu cầu đã hết thời gian chờ. Vui lòng thử lại.'
        : 'Không thể kết nối máy chủ. Vui lòng kiểm tra kết nối mạng.'),
    details: error.response?.data,
    originalError: error,
  }
}

axiosClient.interceptors.response.use(
  (response) => response,
  async (error) => {
    const status = error.response?.status
    const request = error.config

    if (status === 401 && request && !request._authRetry && !request.skipAuthRefresh) {
      request._authRetry = true
      try {
        await refreshSession()
        return await axiosClient(request)
      } catch {
        expireLocalSession()
      }
    }

    if (status === 401 && !request?.skipAuthRefresh) expireLocalSession()
    return Promise.reject(toClientError(error))
  },
)
