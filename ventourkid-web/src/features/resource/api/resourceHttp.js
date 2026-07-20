import { axiosClient } from '../../../core/network/axiosClient'

/**
 * Unwrap the ApiResponse<T> envelope (success/data) used by every backend endpoint.
 * Mirrors the helper in each feature api module (kept shared here since the 5 resource
 * registries all consume the same envelope). See KTBMS-RESOURCE-EDS-000 §R2.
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
