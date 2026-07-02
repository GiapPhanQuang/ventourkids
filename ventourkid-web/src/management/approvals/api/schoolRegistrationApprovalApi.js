import { axiosClient } from '../../../core/network/axiosClient'

export async function getRegistrations(params) {
  const response = await axiosClient.get('/v1/admin/school-registrations', { params })
  return response.data
}

export async function getProofDocument(id) {
  const response = await axiosClient.get(`/v1/admin/school-registrations/${id}/proof-document`)
  return response.data
}

export async function approveRegistration(id) {
  const response = await axiosClient.post(`/v1/admin/school-registrations/${id}/approve`)
  return response.data
}

export async function requestRevision(id, reviewerNotes) {
  const response = await axiosClient.post(`/v1/admin/school-registrations/${id}/request-revision`, {
    reviewerNotes,
  })
  return response.data
}

export async function rejectRegistration(id, rejectReason) {
  const response = await axiosClient.post(`/v1/admin/school-registrations/${id}/reject`, {
    rejectReason,
  })
  return response.data
}
