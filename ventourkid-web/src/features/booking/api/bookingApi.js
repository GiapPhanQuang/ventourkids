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
      code: body?.code,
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

export async function listBookingTransferHistory() {
  const response = await axiosClient.get('/v1/bookings/transfer-history')
  return unwrap(response, [])
}

export async function claimBooking(bookingId) {
  const response = await axiosClient.patch(`/v1/bookings/${bookingId}/claim`)
  return unwrap(response)
}

export async function listAssignableSalesStaff() {
  const response = await axiosClient.get('/v1/bookings/assignable-sales')
  return unwrap(response, [])
}

export async function listAssignableOperators() {
  const response = await axiosClient.get('/v1/bookings/assignable-operators')
  return unwrap(response, [])
}

export async function assignBooking(bookingId, salesStaffProfileId) {
  const response = await axiosClient.patch(`/v1/bookings/${bookingId}/assign`, { salesStaffProfileId })
  return unwrap(response)
}

export async function reassignBooking(bookingId, toSalesProfileId, reason) {
  const response = await axiosClient.patch(`/v1/bookings/${bookingId}/reassign`, { toSalesProfileId, reason })
  return unwrap(response)
}

// Sale báo bận/từ chối phụ trách booking; backend tự gán sang sale phù hợp tiếp theo.
export async function declineBooking(bookingId, reason) {
  const response = await axiosClient.patch(`/v1/bookings/${bookingId}/decline`, { reason })
  return unwrap(response)
}

// Kênh OFFLINE — sale ghi nhận hộ việc trường TỪ CHỐI đề xuất (lý do bắt buộc).
// Chiều chấp nhận KHÔNG có API riêng: bản hợp đồng ký chính là sự chấp nhận (finalize).
export async function recordRejection(bookingId, reason) {
  const response = await axiosClient.patch(`/v1/bookings/${bookingId}/record-rejection`, { reason })
  return unwrap(response)
}

export async function cancelBooking(bookingId, cancellation) {
  const payload = typeof cancellation === 'string' ? { reason: cancellation } : cancellation
  const response = await axiosClient.patch(`/v1/bookings/${bookingId}/cancel`, payload)
  return unwrap(response)
}

export async function getTourCancellationQuote(bookingId, params = {}) {
  const response = await axiosClient.get(`/v1/bookings/${bookingId}/tour-cancellation/quote`, { params })
  return unwrap(response)
}

export async function listTourCancellations(bookingId) {
  const response = await axiosClient.get(`/v1/bookings/${bookingId}/tour-cancellations`)
  return unwrap(response, [])
}

export async function listOpenTourCancellationRequests() {
  const response = await axiosClient.get(`/v1/tour-cancellations/requests`)
  return unwrap(response, [])
}

export async function requestTourCancellation(bookingId, payload) {
  const response = await axiosClient.post(`/v1/bookings/${bookingId}/tour-cancellation/request`, payload)
  return unwrap(response)
}

export async function rejectTourCancellation(bookingId, rejectionReason) {
  const response = await axiosClient.post(`/v1/bookings/${bookingId}/tour-cancellation/reject`, {
    rejectionReason,
  })
  return unwrap(response)
}

export async function executeTourCancellation(bookingId, payload) {
  const response = await axiosClient.post(`/v1/bookings/${bookingId}/tour-cancellation`, payload)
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

export async function getActiveContractTemplate() {
  const response = await axiosClient.get('/v1/contract-templates/active')
  return unwrap(response)
}

export async function regenerateContractFromActiveTemplate(contractId) {
  const response = await axiosClient.post(`/v1/contracts/${contractId}/regenerate-from-active-template`)
  return unwrap(response)
}

export async function listContractTemplates() {
  const response = await axiosClient.get('/v1/contract-templates')
  return unwrap(response, [])
}

/** Bản HTML chuẩn từ seeder (Điều 12 khớp policy). Không ghi DB — chỉ để nạp editor rồi phát hành. */
export async function getCanonicalContractTemplate() {
  const response = await axiosClient.get('/v1/contract-templates/canonical')
  return unwrap(response)
}

export async function publishContractTemplate(payload) {
  const response = await axiosClient.post('/v1/contract-templates', payload)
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

// Hoàn tất hợp đồng ĐÃ KÝ (SIGNED). Kênh OFFLINE: bản ký = trường chấp nhận đề xuất
// (contract-as-acceptance) → booking ACCEPTED rồi CONFIRMED + tạo operation plan.
// Yêu cầu Sales đã xác nhận số tiền trên đề xuất/HĐ.
export async function finalizeContract(contractId) {
  const response = await axiosClient.patch(`/v1/contracts/${contractId}/finalize`)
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

// Tải file Word (.docx) render server-side từ chính snapshot TinyMCE — trả blob, tự kích hoạt download.
export async function exportContractDoc(contractId) {
  const response = await axiosClient.get(`/v1/contracts/${contractId}/export`, { responseType: 'blob' })
  const url = URL.createObjectURL(response.data)
  const link = document.createElement('a')
  link.href = url
  link.download = `hop-dong-${contractId.slice(0, 8)}.docx`
  link.click()
  URL.revokeObjectURL(url)
}

export async function getContract(contractId) {
  const response = await axiosClient.get(`/v1/contracts/${contractId}`)
  return unwrap(response)
}
