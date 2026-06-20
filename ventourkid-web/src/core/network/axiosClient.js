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
  withCredentials: true, // Cho phép tự động gửi HttpOnly Cookie lên API
  headers: {
    'Content-Type': 'application/json',
    'Accept-Language': 'vi',
  },
})

// Không cần Request Interceptor gắn Token nữa vì Cookie tự động được đính kèm!

axiosClient.interceptors.response.use(
  (response) => response,
  (error) => {
    const status = error.response?.status
    const message =
      error.response?.data?.message ||
      HTTP_STATUS_MESSAGES[status] ||
      (error.code === 'ECONNABORTED'
        ? 'Yêu cầu đã hết thời gian chờ. Vui lòng thử lại.'
        : 'Không thể kết nối máy chủ. Vui lòng kiểm tra kết nối mạng.')

    if (status === 401) {
      clearUser()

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
