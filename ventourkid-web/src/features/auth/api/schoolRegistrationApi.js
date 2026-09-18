import { axiosClient } from '../../../core/network/axiosClient'

function toAbortError() {
  const error = new Error('Request aborted')
  error.name = 'AbortError'
  return error
}

export async function searchActiveSchools(keyword) {
  const response = await axiosClient.get('/v1/auth/schools/search', {
    params: {
      keyword: keyword || undefined,
      page: 0,
      size: 10,
    },
    skipAuthRefresh: true,
  })

  return response.data?.content ?? []
}

async function requestPublicMap4d(path, params, signal) {
  let response
  try {
    response = await axiosClient.get(path, { params, signal, skipAuthRefresh: true })
  } catch (error) {
    if (error?.originalError?.code === 'ERR_CANCELED') {
      throw toAbortError()
    }
    throw new Error(error?.message || 'Không thể kết nối Map4D.', { cause: error })
  }

  const data = response.data?.data ?? response.data
  if (data.status && data.status !== 'OK' && data.status !== 'ZERO_RESULTS') {
    throw new Error(data.error_message || 'Map4D trả về lỗi.')
  }
  return data
}

export async function autocompleteSchoolPlaces(input, { signal, size = 8 } = {}) {
  const data = await requestPublicMap4d(
    '/v1/auth/school-representative-requests/place/autocomplete',
    { input, size },
    signal,
  )
  return data.predictions ?? []
}

export async function getSchoolPlaceDetail(placeId, { signal } = {}) {
  const data = await requestPublicMap4d(
    '/v1/auth/school-representative-requests/place/details',
    { place_id: placeId },
    signal,
  )
  return data.result
}

export async function submitSchoolRegistration(payload) {
  const response = await axiosClient.post('/v1/auth/school-representative-requests', payload, {
    skipAuthRefresh: true,
  })
  return response.data
}

export function extractSchoolDuplicate(error) {
  const body = error?.details
  if (!body || body.code !== 'IAM_SCHOOL_DUPLICATE') return null
  return body.details?.existingSchool || null
}

export async function verifySchoolRegistrationEmail(requestId, email, otpCode) {
  const response = await axiosClient.post(
    '/v1/auth/school-representative-requests/email-verification',
    { requestId, email, otpCode },
    { skipAuthRefresh: true },
  )
  return response.data
}

export async function resendSchoolRegistrationOtp(requestId, email) {
  const response = await axiosClient.post(
    '/v1/auth/school-representative-requests/email-verification/resend',
    { requestId, email: email.trim().toLowerCase() },
    { skipAuthRefresh: true },
  )
  return response.data
}

export async function getRegistrationStatus(requestId) {
  const response = await axiosClient.get(`/v1/auth/school-representative-requests/${requestId}/status`, {
    skipAuthRefresh: true,
  })
  return response.data
}
