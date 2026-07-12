import { axiosClient } from '../../../core/network/axiosClient'

// Trường "managed" (ADR-ALT-01): trường KHÔNG dùng hệ thống, sale tạo cùng người liên hệ
// (profile không tài khoản) để tạo booking kênh OFFLINE. Envelope check giống bookingApi.
function unwrap(response, fallback) {
  const body = response.data
  if (!body?.success) {
    throw { status: body?.status, message: body?.message || 'Yêu cầu không thành công.', details: body }
  }
  return body.data ?? fallback
}

// Tìm trường theo tên (kèm danh sách người liên hệ) — chọn-trước-tạo-sau để tránh trùng.
export async function searchManagedSchools(query) {
  const response = await axiosClient.get('/v1/managed-schools', { params: { query } })
  return unwrap(response, [])
}

// Tạo trường mới + người liên hệ. Trùng tên → lỗi 409 kèm thông tin trường có sẵn.
export async function createManagedSchool(payload) {
  const response = await axiosClient.post('/v1/managed-schools', payload)
  return unwrap(response)
}
