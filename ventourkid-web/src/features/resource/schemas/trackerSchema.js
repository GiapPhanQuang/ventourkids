import { z } from 'zod'

// Register: chỉ deviceCode (QR ≡ device_code). Backend chuẩn hóa trim+upper.
export const registerTrackerSchema = z.object({
  deviceCode: z.string().trim().min(1, 'Mã thiết bị là bắt buộc').max(50, 'Tối đa 50 ký tự'),
})

export const TRACKER_STATUS_LABELS = {
  AVAILABLE: 'Sẵn sàng',
  IN_USE: 'Đang sử dụng',
  MAINTENANCE: 'Đang bảo trì',
  LOST: 'Bị mất',
  RETIRED: 'Đã thanh lý',
}

// Mirrors TrackerServiceImpl.TRANSITIONS (EDS-004 §6.1) — oracle duy nhất, dùng để
// chỉ hiện các đích hợp lệ trên UI (backend vẫn là nguồn chặn thật sự).
export const TRACKER_TRANSITIONS = {
  AVAILABLE: ['MAINTENANCE', 'LOST', 'RETIRED'],
  MAINTENANCE: ['AVAILABLE', 'LOST', 'RETIRED'],
  LOST: ['AVAILABLE', 'RETIRED'],
  RETIRED: [],
}

// Reason bắt buộc khi chuyển sang LOST/RETIRED (khớp TRK_REASON_REQUIRED backend).
export const REASON_REQUIRED_STATUSES = ['LOST', 'RETIRED']

export const changeTrackerStatusSchema = z
  .object({
    status: z.enum(['AVAILABLE', 'MAINTENANCE', 'LOST', 'RETIRED'], {
      errorMap: () => ({ message: 'Trạng thái không hợp lệ' }),
    }),
    reason: z.string().trim().max(500, 'Tối đa 500 ký tự').optional().or(z.literal('')),
  })
  .superRefine((values, ctx) => {
    if (REASON_REQUIRED_STATUSES.includes(values.status) && !values.reason?.trim()) {
      ctx.addIssue({
        path: ['reason'],
        code: z.ZodIssueCode.custom,
        message: 'Bắt buộc nhập lý do khi báo mất hoặc thanh lý thiết bị',
      })
    }
  })

export function toChangeStatusPayload(values) {
  return { status: values.status, reason: values.reason || null }
}
