import { axiosClient } from '../../../core/network/axiosClient'

function unwrap(response, fallback) {
  const body = response.data
  if (!body?.success) {
    throw {
      status: body?.status,
      message: body?.message || 'Request failed.',
      details: body?.data ?? body,
    }
  }
  return body.data ?? fallback
}

export const rosterApi = {
  uploadRoster: async (bookingId, file) => {
    if (!bookingId) {
      throw new Error('Please select a booking before importing.')
    }

    const formData = new FormData()
    formData.append('file', file)

    const response = await axiosClient.post(`/v1/bookings/${bookingId}/rosters/import`, formData, {
      headers: {
        'Content-Type': 'multipart/form-data',
      },
      timeout: 60000,
    })

    return unwrap(response)
  },
}
