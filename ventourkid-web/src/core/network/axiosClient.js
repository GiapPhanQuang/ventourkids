import axios from 'axios'

import { env } from '../config/env'
import { clearUser } from '../storage/userStorage'
import { getAppLanguage } from '../../shared/i18n/languageStore'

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
    'Accept-Language': getAppLanguage(),
  },
})

const apiBaseUrls = [env.apiBaseUrl, ...env.apiFallbackBaseUrls]
  .map((url) => String(url || '').replace(/\/$/, ''))
  .filter((url, index, urls) => url && urls.indexOf(url) === index)

const refreshClient = axios.create({
  baseURL: env.apiBaseUrl,
  timeout: 15000,
  withCredentials: true,
  headers: { 'Content-Type': 'application/json', 'Accept-Language': getAppLanguage() },
})

let refreshRequest = null

function shouldTryFallback(error) {
  if (!error.config || error.config._baseUrlFallbackIndex >= apiBaseUrls.length - 1) return false
  if (!error.response) return true
  return [404, 405, 502, 503, 504].includes(error.response.status)
}

async function retryWithNextBaseUrl(error, client = axiosClient) {
  const request = error.config
  const configuredBaseUrl = String(request.baseURL || env.apiBaseUrl).replace(/\/$/, '')
  const currentIndex = Number.isInteger(request._baseUrlFallbackIndex)
    ? request._baseUrlFallbackIndex
    : Math.max(0, apiBaseUrls.indexOf(configuredBaseUrl))
  const nextIndex = currentIndex + 1

  if (nextIndex >= apiBaseUrls.length) return null

  request._baseUrlFallbackIndex = nextIndex
  request.baseURL = apiBaseUrls[nextIndex]
  return client(request)
}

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

const TRIP_LINK_ERROR_MESSAGES = {
  PAR_TRIP_OTP_LOCKED: 'Bạn đã nhập sai OTP quá nhiều lần. Vui lòng chờ rồi gửi lại mã mới.',
  PAR_TRIP_OTP_INVALID: 'Mã OTP không đúng. Vui lòng kiểm tra lại.',
  PAR_TRIP_OTP_EXPIRED: 'Mã OTP đã hết hạn. Vui lòng gửi lại mã mới.',
  PAR_TRIP_ALREADY_LINKED: 'Bạn đã liên kết học sinh này. Vui lòng làm mới danh sách con.',
  PAR_TRIP_OTP_RESEND_TOO_SOON: 'Vui lòng chờ thêm giây lát trước khi gửi lại OTP.',
  PAR_TRIP_CANDIDATE_NOT_FOUND: 'Không tìm thấy học sinh phù hợp với số điện thoại / thông tin đã nhập.',
  PAR_TRIP_STUDENT_NOT_FOUND: 'Không tìm thấy học sinh phù hợp với số điện thoại / thông tin đã nhập.',
  PAR_TRIP_ACTIVITY_NOT_FOUND: 'Không tìm thấy hoạt động phù hợp để liên kết.',
  PAR_TRIP_LINK_OTP_REQUIRED: 'Liên kết chuyến phải xác thực bằng OTP.',
  PAR_CHILD_LINK_DEPRECATED: 'Liên kết dài hạn đã ngừng hỗ trợ. Vui lòng liên kết theo chuyến bằng OTP.',
}

function toClientError(error) {
  const status = error.response?.status
  const code = error.response?.data?.code
  return {
    status,
    code,
    message:
      TRIP_LINK_ERROR_MESSAGES[code] ||
      error.response?.data?.message ||
      HTTP_STATUS_MESSAGES[status] ||
      (error.code === 'ECONNABORTED'
        ? 'Yêu cầu đã hết thời gian chờ. Vui lòng thử lại.'
        : 'Không thể kết nối máy chủ. Vui lòng kiểm tra kết nối mạng.'),
    details: error.response?.data,
    originalError: error,
  }
}

function attachLanguage(config) {
  config.headers = config.headers ?? {}
  config.headers['Accept-Language'] = getAppLanguage()
  return config
}

axiosClient.interceptors.request.use(attachLanguage)
refreshClient.interceptors.request.use(attachLanguage)
refreshClient.interceptors.response.use(
  (response) => response,
  async (error) => {
    if (shouldTryFallback(error)) {
      const fallbackResponse = await retryWithNextBaseUrl(error, refreshClient)
      if (fallbackResponse) return fallbackResponse
    }

    return Promise.reject(error)
  },
)

axiosClient.interceptors.response.use(
  (response) => response,
  async (error) => {
    if (shouldTryFallback(error)) {
      const fallbackResponse = await retryWithNextBaseUrl(error)
      if (fallbackResponse) return fallbackResponse
    }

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
