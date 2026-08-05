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

const BASE = '/v1/admin/contact-site'

export async function getAdminContactSite() {
  return unwrap(await axiosClient.get(BASE))
}

export async function updateAdminContactSite(payload) {
  return unwrap(await axiosClient.put(BASE, payload))
}
