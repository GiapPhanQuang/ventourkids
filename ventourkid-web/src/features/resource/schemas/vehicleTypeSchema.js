import { z } from 'zod'

// Mirrors Create/UpdateVehicleTypeRequest (capacity Positive; lastUpdatedPrice optional).
export const vehicleTypeSchema = z.object({
  name: z.string().trim().min(1, 'Tên loại xe là bắt buộc').max(100, 'Tối đa 100 ký tự'),
  capacity: z.coerce
    .number({ invalid_type_error: 'Sức chứa phải là số' })
    .int('Sức chứa phải là số nguyên')
    .positive('Sức chứa phải lớn hơn 0'),
  lastUpdatedPrice: z.coerce
    .number({ invalid_type_error: 'Đơn giá phải là số' })
    .nonnegative('Đơn giá không âm')
    .optional()
    .or(z.literal('')),
})

export function toVehicleTypePayload(values) {
  return {
    name: values.name,
    capacity: values.capacity,
    lastUpdatedPrice: values.lastUpdatedPrice === '' || values.lastUpdatedPrice == null
      ? null
      : values.lastUpdatedPrice,
  }
}
