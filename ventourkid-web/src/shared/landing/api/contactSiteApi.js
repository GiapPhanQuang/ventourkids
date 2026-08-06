import { axiosClient } from '../../../core/network/axiosClient'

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

/** @returns {Promise<Record<string, unknown>>} */
export async function getPublicContactSite() {
  return unwrap(
    await axiosClient.get('/v1/public/contact-site', { skipAuthRefresh: true }),
    null,
  )
}
