import { z } from 'zod'

// Mirrors Create/UpdateVehicleRequest. Biển số backend chuẩn hóa trim+upper.
// Loại xe không còn là registry riêng (bảng vehicle_types đã bị bỏ) — nhập tự do theo từng xe.
export const vehicleSchema = z.object({
  plateNumber: z.string().trim().min(1, 'Biển số là bắt buộc').max(20, 'Tối đa 20 ký tự'),
  typeName: z.string().trim().min(1, 'Tên loại xe là bắt buộc').max(100, 'Tối đa 100 ký tự'),
  seatCapacity: z.coerce.number({ invalid_type_error: 'Sức chứa là bắt buộc' }).int().positive('Sức chứa phải lớn hơn 0'),
  lastUpdatedPrice: z.union([z.coerce.number().nonnegative(), z.literal('')]).optional(),
  providerId: z.string().min(1, 'Vui lòng chọn nhà xe'),
})

export function toVehiclePayload(values) {
  return {
    plateNumber: values.plateNumber,
    typeName: values.typeName,
    seatCapacity: values.seatCapacity,
    lastUpdatedPrice: values.lastUpdatedPrice === '' ? null : values.lastUpdatedPrice,
    providerId: values.providerId,
  }
}
