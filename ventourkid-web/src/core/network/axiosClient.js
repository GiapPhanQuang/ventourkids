import axios from 'axios'

import { env } from '../config/env'
import { clearAuthState } from '../storage/authStorage'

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

axiosClient.interceptors.response.use(
  (response) => response,
  async (error) => {
    const status = error.response?.status
    const originalRequest = error.config
    const requestUrl = originalRequest?.url || ''

    if (
      status === 401 &&
      originalRequest &&
      !originalRequest._retry &&
      !requestUrl.includes('/v1/auth/login') &&
      !requestUrl.includes('/v1/auth/refresh') &&
      !requestUrl.includes('/v1/auth/logout')
    ) {
      originalRequest._retry = true
      try {
        await axiosClient.post('/v1/auth/refresh')
        return axiosClient(originalRequest)
      } catch {
        clearAuthState()
      }
    }

    const message =
      error.response?.data?.message ||
      HTTP_STATUS_MESSAGES[status] ||
      (error.code === 'ECONNABORTED'
        ? 'Yêu cầu đã hết thời gian chờ. Vui lòng thử lại.'
        : 'Không thể kết nối máy chủ. Vui lòng kiểm tra kết nối mạng.')

    if (status === 401) {
      clearAuthState()

      if (window.location.pathname !== '/login') {
        window.location.assign('/login')
      }
    }

    return Promise.reject({
      status,
      message,
      details: error.response?.data,
      originalError: error,
    })
  },
)
