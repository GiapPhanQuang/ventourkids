import { z } from 'zod'

// Register: chọn account có role TOUR_GUIDE chưa có hồ sơ. Mirrors RegisterTourGuideRequest.
export const registerTourGuideSchema = z.object({
  accountId: z.string().min(1, 'Vui lòng chọn tài khoản hướng dẫn viên'),
  licenseUrl: z.string().trim().max(500, 'Tối đa 500 ký tự').optional().or(z.literal('')),
})

// Edit: chỉ licenseUrl (guideCode/account bất biến — EDS-001 §8.2).
export const updateTourGuideSchema = z.object({
  licenseUrl: z.string().trim().max(500, 'Tối đa 500 ký tự').optional().or(z.literal('')),
})

export function toRegisterTourGuidePayload(values) {
  return { accountId: values.accountId, licenseUrl: values.licenseUrl || null }
}

export function toUpdateTourGuidePayload(values) {
  return { licenseUrl: values.licenseUrl || null }
}
