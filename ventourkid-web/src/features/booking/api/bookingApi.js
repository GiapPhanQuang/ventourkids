import { axiosClient } from '../../../core/network/axiosClient'

/**
 * Backend wraps every response as {success, code, message, data, status, timestamp} and,
 * per GlobalExceptionHandler.responseStatus(), returns 401/403/500 failures with HTTP 200
 * (only the body's `success`/`status` fields say it failed). Axios only rejects on non-2xx,
 * so those failures were silently unwrapped as `data: undefined` here — callers then crashed
 * on `booking.id` with a misleading "Cannot read properties of undefined" instead of ever
 * seeing the real backend error. This helper makes the envelope's `success` flag authoritative.
 */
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

export async function createBooking(payload) {
  const response = await axiosClient.post('/v1/bookings', payload)
  return unwrap(response)
}

export async function listBookings() {
  const response = await axiosClient.get('/v1/bookings')
  return unwrap(response, [])
}

export async function getBooking(bookingId) {
  const response = await axiosClient.get(`/v1/bookings/${bookingId}`)
  return unwrap(response)
}

export async function getBookingHistory(bookingId) {
  const response = await axiosClient.get(`/v1/bookings/${bookingId}/history`)
  return unwrap(response, [])
}

export async function claimBooking(bookingId) {
  const response = await axiosClient.patch(`/v1/bookings/${bookingId}/claim`)
  return unwrap(response)
}

// Sale từ chối booking được phân cho mình → hệ thống chuyển cho sale kế tiếp trong round-robin.
export async function declineBooking(bookingId) {
  const response = await axiosClient.patch(`/v1/bookings/${bookingId}/decline`)
  return unwrap(response)
}

// Kênh OFFLINE — sale ghi nhận hộ việc trường TỪ CHỐI đề xuất (lý do bắt buộc).
// Chiều chấp nhận KHÔNG có API riêng: bản hợp đồng ký chính là sự chấp nhận (finalize).
export async function recordRejection(bookingId, reason) {
  const response = await axiosClient.patch(`/v1/bookings/${bookingId}/record-rejection`, { reason })
  return unwrap(response)
}

export async function cancelBooking(bookingId, reason) {
  const response = await axiosClient.patch(`/v1/bookings/${bookingId}/cancel`, { reason })
  return unwrap(response)
}

export async function getActiveProposal(bookingId) {
  const response = await axiosClient.get(`/v1/bookings/${bookingId}/versions/active`)
  return unwrap(response)
}

// Tất cả phiên bản đề xuất (mới nhất trước) — sale xem lại các bản đã gửi.
export async function listProposalVersions(bookingId) {
  const response = await axiosClient.get(`/v1/bookings/${bookingId}/versions`)
  return unwrap(response, [])
}

export async function getProposalTemplate(bookingId) {
  const response = await axiosClient.get(`/v1/bookings/${bookingId}/proposal-template`)
  return unwrap(response, null)
}

export async function createProposal(bookingId, payload) {
  const response = await axiosClient.post(`/v1/bookings/${bookingId}/versions`, payload)
  return unwrap(response)
}

export async function acceptProposal(versionId) {
  const response = await axiosClient.patch(`/v1/booking-versions/${versionId}/accept`)
  return unwrap(response)
}

export async function rejectProposal(versionId, reason) {
  const response = await axiosClient.patch(`/v1/booking-versions/${versionId}/reject`, { reason })
  return unwrap(response)
}

// Contract creation is 2 steps: tạo nội dung hợp đồng trước (chưa cần file, để in ra ký tay với
// nhà trường), rồi đính kèm bản scan đã ký sau — xem ContractServiceImpl.createDraft()/attachSignedFile().
export async function createContractDraft(bookingVersionId, { contractTemplateId, content } = {}) {
  const response = await axiosClient.post(`/v1/booking-versions/${bookingVersionId}/contracts`, {
    contractTemplateId: contractTemplateId || undefined,
    content: content || undefined,
  })
  return unwrap(response)
}

export async function attachSignedFile(contractId, file) {
  const formData = new FormData()
  formData.append('file', file)
  const response = await axiosClient.patch(`/v1/contracts/${contractId}/signed-file`, formData, {
    headers: { 'Content-Type': 'multipart/form-data' },
  })
  return unwrap(response)
}

// Mặc định PENDING_REVIEW — hàng chờ TM duyệt NỘI DUNG trước khi ký (vòng đời mới).
export async function listContracts(status = 'PENDING_REVIEW') {
  const response = await axiosClient.get('/v1/contracts', { params: { status } })
  return unwrap(response, [])
}

// Hợp đồng đang có (không REJECTED) của một BookingVersion — null nếu chưa tạo.
export async function getContractForVersion(bookingVersionId) {
  const response = await axiosClient.get(`/v1/booking-versions/${bookingVersionId}/contract`)
  return unwrap(response, null)
}

// Gửi duyệt NỘI DUNG trước khi ký — routing có điều kiện: khớp mẫu chuẩn + dưới ngưỡng + kênh
// ONLINE thì auto APPROVED_FOR_SIGNING, ngược lại PENDING_REVIEW chờ Quản lý duyệt.
export async function submitContractReview(contractId) {
  const response = await axiosClient.patch(`/v1/contracts/${contractId}/submit-review`)
  return unwrap(response)
}

// Sửa câu chữ điều khoản khi hợp đồng còn DRAFT (chỉ clause editable=true) — thay tải Word về sửa
// tay rồi upload lại; clauseBodies khớp thứ tự với contract.clauses hiện có.
export async function updateContractClauses(contractId, clauseBodies) {
  const response = await axiosClient.patch(`/v1/contracts/${contractId}/clauses`, { clauseBodies })
  return unwrap(response)
}

// Hoàn tất hợp đồng ĐÃ KÝ (SIGNED). Kênh OFFLINE: bản ký = trường chấp nhận đề xuất
// (contract-as-acceptance) → booking ACCEPTED rồi CONFIRMED + tạo operation plan.
// Yêu cầu đã confirm amounts (OCR + Sales xác nhận).
export async function finalizeContract(contractId) {
  const response = await axiosClient.patch(`/v1/contracts/${contractId}/finalize`)
  return unwrap(response)
}

/** VietOCR local service — gợi ý tổng/cọc từ PDF đã ký. */
export async function extractContractAmounts(contractId) {
  const response = await axiosClient.post(`/v1/contracts/${contractId}/extract-amounts`)
  return unwrap(response)
}

/** Sales xác nhận số tiền trước finalize — nguồn sự thật doanh thu. */
export async function confirmContractAmounts(contractId, { confirmedTotalAmount, confirmedDepositAmount, currency = 'VND' }) {
  const response = await axiosClient.patch(`/v1/contracts/${contractId}/confirm-amounts`, {
    confirmedTotalAmount,
    confirmedDepositAmount,
    currency,
  })
  return unwrap(response)
}

export async function listContractRevenue() {
  const response = await axiosClient.get('/v1/contracts/revenue')
  return unwrap(response, [])
}

// Tải file Word (.doc) render server-side — trả blob, tự kích hoạt download.
export async function exportContractDoc(contractId) {
  const response = await axiosClient.get(`/v1/contracts/${contractId}/export`, { responseType: 'blob' })
  const url = URL.createObjectURL(response.data)
  const link = document.createElement('a')
  link.href = url
  link.download = `hop-dong-${contractId.slice(0, 8)}.doc`
  link.click()
  URL.revokeObjectURL(url)
}

export async function approveContract(contractId) {
  const response = await axiosClient.patch(`/v1/contracts/${contractId}/approve`)
  return unwrap(response)
}

export async function rejectContract(contractId, reason) {
  const response = await axiosClient.patch(`/v1/contracts/${contractId}/reject`, { reason })
  return unwrap(response)
}

export async function getContract(contractId) {
  const response = await axiosClient.get(`/v1/contracts/${contractId}`)
  return unwrap(response)
}
