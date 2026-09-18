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

const primaryApiBaseUrl = String(env.apiBaseUrl || '/api').replace(/\/$/, '')

function isAbsoluteHttpUrl(url) {
  return /^https?:\/\//i.test(String(url || ''))
}

function resolveUrlOrigin(url) {
  try {
    if (isAbsoluteHttpUrl(url)) return new URL(url).origin
    if (typeof window !== 'undefined' && window.location?.origin) return window.location.origin
  } catch {
    // ignore invalid URL
  }
  return null
}

// Credentialed cookie auth (SameSite=Strict) must not fall back across origins —
// a 401 from a cookieless fallback would force logout.
const apiBaseUrls = [primaryApiBaseUrl, ...env.apiFallbackBaseUrls]
  .map((url) => String(url || '').replace(/\/$/, ''))
  .filter((url, index, urls) => url && urls.indexOf(url) === index)
  .filter((url) => {
    if (!isAbsoluteHttpUrl(url)) return true
    const primaryOrigin = resolveUrlOrigin(primaryApiBaseUrl)
    const fallbackOrigin = resolveUrlOrigin(url)
    return Boolean(primaryOrigin && fallbackOrigin && primaryOrigin === fallbackOrigin)
  })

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

function shouldExpireSessionOn401(request) {
  if (!request || request.skipAuthRefresh) return false
  // Never treat cookieless cross-origin fallback 401 as "session expired".
  if (Number(request._baseUrlFallbackIndex) > 0) return false
  return true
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

    if (status === 401 && request && !request._authRetry && shouldExpireSessionOn401(request)) {
      request._authRetry = true
      try {
        await refreshSession()
      } catch {
        // Only clear session when token refresh itself fails — not when the
        // retried business request fails (timeout/5xx on Word export, etc.).
        expireLocalSession()
        return Promise.reject(toClientError(error))
      }
      // Retry against the primary API base — not a cookieless fallback host.
      request.baseURL = primaryApiBaseUrl
      request._baseUrlFallbackIndex = 0
      return axiosClient(request)
    }

    if (status === 401 && shouldExpireSessionOn401(request)) expireLocalSession()
    return Promise.reject(toClientError(error))
  },
)
