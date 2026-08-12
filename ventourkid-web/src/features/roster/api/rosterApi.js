import { axiosClient } from '../../../core/network/axiosClient'

const ROSTER_UPLOAD_TIMEOUT_MS = 10 * 60 * 1000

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
  getImportStatus: async (bookingId, batchId) => {
    if (!bookingId || !batchId) return null
    const response = await axiosClient.get(`/v1/bookings/${bookingId}/rosters/imports/${batchId}`)
    return unwrap(response)
  },

  listStudents: async (bookingId, filters = {}) => {
    if (!bookingId) {
      return {
        content: [],
        page: 0,
        size: filters.size ?? 50,
        totalElements: 0,
        totalPages: 0,
        classNames: [],
        totalActive: 0,
        faceEnrolledCount: 0,
      }
    }
    const response = await axiosClient.get(`/v1/bookings/${bookingId}/rosters/students`, {
      params: {
        status: filters.status || 'ACTIVE',
        className: filters.className || undefined,
        query: filters.query || undefined,
        page: filters.page ?? 0,
        size: filters.size ?? 50,
      },
    })
    return unwrap(response, {
      content: [],
      page: 0,
      size: 50,
      totalElements: 0,
      totalPages: 0,
      classNames: [],
      totalActive: 0,
      faceEnrolledCount: 0,
    })
  },

  getStudentDetail: async (bookingId, studentId) => {
    if (!bookingId || !studentId) return null
    const response = await axiosClient.get(`/v1/bookings/${bookingId}/rosters/students/${studentId}`)
    return unwrap(response)
  },

  createStudent: async (bookingId, payload) => {
    const response = await axiosClient.post(`/v1/bookings/${bookingId}/rosters/students`, payload)
    return unwrap(response)
  },

  updateStudent: async (bookingId, studentId, payload) => {
    const response = await axiosClient.put(`/v1/bookings/${bookingId}/rosters/students/${studentId}`, payload)
    return unwrap(response)
  },

  deleteStudent: async (bookingId, studentId) => {
    const response = await axiosClient.delete(`/v1/bookings/${bookingId}/rosters/students/${studentId}`)
    return unwrap(response)
  },

  downloadTemplate: async (bookingId) => {
    if (!bookingId) throw new Error('Chọn booking trước khi tải template.')
    const response = await axiosClient.get(`/v1/bookings/${bookingId}/rosters/template`, {
      responseType: 'blob',
    })
    const blob = new Blob([response.data], {
      type: 'application/vnd.openxmlformats-officedocument.spreadsheetml.sheet',
    })
    const url = window.URL.createObjectURL(blob)
    const anchor = document.createElement('a')
    anchor.href = url
    anchor.download = 'ventourkids-roster-template-v3.xlsx'
    document.body.appendChild(anchor)
    anchor.click()
    anchor.remove()
    window.URL.revokeObjectURL(url)
  },

  listStudentNotes: async (bookingId) => {
    if (!bookingId) return []
    const response = await axiosClient.get(`/v1/bookings/${bookingId}/rosters/students/notes`)
    return unwrap(response, [])
  },

  listStudentMedical: async (bookingId) => {
    if (!bookingId) return []
    const response = await axiosClient.get(`/v1/bookings/${bookingId}/rosters/students/medical`)
    return unwrap(response, [])
  },

  upsertStudentMedical: async (bookingId, studentId, payload) => {
    const response = await axiosClient.put(
      `/v1/bookings/${bookingId}/rosters/students/${studentId}/medical`,
      payload,
    )
    return unwrap(response)
  },

  listAccompanying: async (bookingId, filters = {}) => {
    if (!bookingId) return []
    const response = await axiosClient.get(`/v1/bookings/${bookingId}/rosters/accompanying`, {
      params: {
        status: filters.status || 'ACTIVE',
        query: filters.query || undefined,
      },
    })
    return unwrap(response, [])
  },

  // Thêm/xoá tay 1 người lớn đi kèm (không qua Excel) — vd HDV không thuộc biên chế công ty
  // (2026-07-24).
  createAccompanying: async (bookingId, payload) => {
    const response = await axiosClient.post(`/v1/bookings/${bookingId}/rosters/accompanying`, payload)
    return unwrap(response)
  },

  updateAccompanying: async (bookingId, accompanyingId, payload) => {
    const response = await axiosClient.put(
      `/v1/bookings/${bookingId}/rosters/accompanying/${accompanyingId}`,
      payload,
    )
    return unwrap(response)
  },

  deleteAccompanying: async (bookingId, accompanyingId) => {
    const response = await axiosClient.delete(`/v1/bookings/${bookingId}/rosters/accompanying/${accompanyingId}`)
    return unwrap(response)
  },

  // Thêm 1 HDV vào plan — { registryGuideId } chọn từ danh mục có sẵn, hoặc { fullName, phone } cho
  // HDV mới (backend tự liên kết theo SĐT hoặc tạo Account mới) (2026-07-24).
  addPlanGuide: async (bookingId, payload) => {
    const response = await axiosClient.post(`/v1/bookings/${bookingId}/rosters/accompanying/guide`, payload)
    return unwrap(response)
  },

  /**
   * Resolve operation plan id for a booking using roster auth (ROSTER_VIEW),
   * so School Rep can invite without needing OPERATIONPLAN_VIEW.
   */
  getOperationPlanId: async (bookingId) => {
    if (!bookingId) return null
    const response = await axiosClient.get(`/v1/bookings/${bookingId}/rosters/operation-plan`)
    const data = unwrap(response, null)
    return data?.operationPlanId || data?.id || null
  },

  getOperationPlanRef: async (bookingId) => {
    if (!bookingId) return null
    const response = await axiosClient.get(`/v1/bookings/${bookingId}/rosters/operation-plan`)
    return unwrap(response, null)
  },

  uploadRoster: async (bookingId, file, replaceAll = false, importScope = 'STUDENTS') => {
    if (!bookingId) {
      throw new Error('Please select a booking before importing.')
    }

    const formData = new FormData()
    formData.append('file', file)
    formData.append('replaceAll', String(replaceAll))
    formData.append('importScope', importScope)

    const response = await axiosClient.post(`/v1/bookings/${bookingId}/rosters/import`, formData, {
      headers: {
        'Content-Type': 'multipart/form-data',
      },
      timeout: ROSTER_UPLOAD_TIMEOUT_MS,
    })

    return unwrap(response)
  },
}
