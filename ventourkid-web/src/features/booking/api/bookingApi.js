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

export async function confirmBooking(bookingId) {
  const response = await axiosClient.patch(`/v1/bookings/${bookingId}/confirm`)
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

export async function uploadContract(bookingVersionId, file, contractTemplateId) {
  const formData = new FormData()
  formData.append('file', file)
  if (contractTemplateId) formData.append('contractTemplateId', contractTemplateId)
  const response = await axiosClient.post(`/v1/booking-versions/${bookingVersionId}/contracts`, formData, {
    headers: { 'Content-Type': 'multipart/form-data' },
  })
  return unwrap(response)
}

export async function listContracts(status = 'SUBMITTED') {
  const response = await axiosClient.get('/v1/contracts', { params: { status } })
  return unwrap(response, [])
}

export async function submitContract(contractId) {
  const response = await axiosClient.patch(`/v1/contracts/${contractId}/submit`)
  return unwrap(response)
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
