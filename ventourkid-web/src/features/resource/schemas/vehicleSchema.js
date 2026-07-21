import { z } from 'zod'

// Mirrors Create/UpdateVehicleRequest. Biển số backend chuẩn hóa trim+upper.
export const vehicleSchema = z.object({
  plateNumber: z.string().trim().min(1, 'Biển số là bắt buộc').max(20, 'Tối đa 20 ký tự'),
  vehicleTypeId: z.string().min(1, 'Vui lòng chọn loại xe'),
  providerId: z.string().min(1, 'Vui lòng chọn nhà xe'),
})

export function toVehiclePayload(values) {
  return {
    plateNumber: values.plateNumber,
    vehicleTypeId: values.vehicleTypeId,
    providerId: values.providerId,
  }
}
