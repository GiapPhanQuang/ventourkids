import { axiosClient } from '../../../core/network/axiosClient'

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

export async function submitSchoolRegistration(payload, proofDocument) {
  const formData = new FormData()
  formData.append(
    'payload',
    new Blob([JSON.stringify(payload)], { type: 'application/json' })
  )
  if (proofDocument) {
    formData.append('proofDocument', proofDocument)
  }

  const response = await axiosClient.post('/v1/auth/school-representative-requests', formData, {
    headers: {
      'Content-Type': 'multipart/form-data',
    },
    skipAuthRefresh: true,
  })

  return response.data
}

export async function verifySchoolRegistrationPhone(requestId, phone, otpCode) {
  const response = await axiosClient.post('/v1/auth/school-representative-requests/phone-verification', {
    requestId,
    phone,
    otpCode,
  }, { skipAuthRefresh: true })
  
  return response.data
}

export async function getRegistrationStatus(requestId) {
  const response = await axiosClient.get(`/v1/auth/school-representative-requests/${requestId}/status`, {
    skipAuthRefresh: true,
  })
  
  return response.data
}

export async function requestRevisionOtp(phone) {
  const response = await axiosClient.post('/v1/auth/school-representative-requests/revision/otp/request', {
    phone,
  }, { skipAuthRefresh: true })
  
  return response.data
}

export async function verifyRevisionOtp(phone, otpCode) {
  const response = await axiosClient.post('/v1/auth/school-representative-requests/revision/otp/verify', {
    phone,
    otpCode,
  }, { skipAuthRefresh: true })
  
  return response.data
}

export async function resubmitSchoolRegistration(id, token, payload, proofDocument) {
  const formData = new FormData()
  formData.append(
    'payload',
    new Blob([JSON.stringify(payload)], { type: 'application/json' })
  )
  if (proofDocument) {
    formData.append('proofDocument', proofDocument)
  }

  const response = await axiosClient.patch(`/v1/auth/school-representative-requests/${id}/revision`, formData, {
    headers: {
      'Content-Type': 'multipart/form-data',
      'Authorization': `Bearer ${token}`
    },
    skipAuthRefresh: true,
  })

  return response.data
}
