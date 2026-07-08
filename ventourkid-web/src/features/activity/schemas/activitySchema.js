import { z } from 'zod'

// Mirrors CreateActivityRequest/UpdateActivityRequest (KTBMS-ACTIVITY-EDS-001 §8.2).
export const activitySchema = z.object({
  name: z.string().trim().min(1, 'Tên hoạt động là bắt buộc').max(200, 'Tối đa 200 ký tự'),
  detail: z.string().trim().optional().or(z.literal('')),
  destinationId: z.string().min(1, 'Vui lòng chọn điểm đến'),
})

export function toActivityPayload(values) {
  return {
    name: values.name,
    detail: values.detail || null,
    destinationId: values.destinationId,
  }
}
