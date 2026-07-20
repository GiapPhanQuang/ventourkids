import { axiosClient } from '../../../core/network/axiosClient'

/**
 * Backend wraps every response as {success, code, message, data, status, timestamp} and returns
 * some failures with HTTP 200 (only the body's `success` field says it failed) — see bookingApi.js
 * for the same pattern. This helper makes the envelope's `success` flag authoritative.
 */
export function unwrap(response, fallback) {
  const body = response.data
  if (!body?.success) {
    throw {
      status: body?.status,
      message: body?.message || 'Yêu cầu không thành công.',
      details: body,
    }
  }
  return body.data ?? fallback
}

export { axiosClient }
