import { axiosClient } from '../../../core/network/axiosClient'

// Public endpoints (BR-69 — no authentication). The shared axiosClient is safe
// here: auth is cookie-based (no Authorization-header interceptor), so with no
// session the request simply carries no credentials and the backend's
// permitAll() whitelist for GET /api/v1/public/** serves it anyway. Callers
// pass skipAuthRefresh so a stray 401 never triggers the login redirect flow
// for guests browsing publicly.
function unwrap(response, fallback) {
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

export async function listPublicTourPackages(filters = {}) {
  const response = await axiosClient.get('/v1/public/tour-packages', {
    params: { summary: true, ...filters },
    skipAuthRefresh: true,
  })
  return unwrap(response, [])
}

export async function getPublicTourPackage(packageId) {
  const response = await axiosClient.get(`/v1/public/tour-packages/${packageId}`, {
    skipAuthRefresh: true,
  })
  return unwrap(response)
}
