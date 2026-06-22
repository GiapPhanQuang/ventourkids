import axios from 'axios'

import { env } from '../config/env'
import { clearAuthState } from '../storage/authStorage'

const HTTP_STATUS_MESSAGES = {
  401: 'Your session has expired. Please sign in again.',
  403: 'You do not have permission to perform this action.',
  500: 'The server is unavailable. Please try again later.',
}

export const axiosClient = axios.create({
  baseURL: env.apiBaseUrl,
  timeout: 15000,
  withCredentials: true,
  headers: {
    'Content-Type': 'application/json',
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
        ? 'The request timed out. Please try again.'
        : 'Network error. Please check your connection.')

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
