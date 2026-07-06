import { z } from 'zod'

// Mirrors CreateDestinationRequest/UpdateDestinationRequest (KTBMS-DESTINATION-EDS-001 §8.2).
// No status field — lifecycle changes go through dedicated activate/deactivate actions.
const optionalNumber = z.preprocess(
  (value) => (value === '' || value === null || value === undefined ? undefined : Number(value)),
  z.number().optional(),
)

export const destinationSchema = z.object({
  name: z.string().trim().min(1, 'Tên đối tác là bắt buộc').max(200, 'Tối đa 200 ký tự'),
  contactFullName: z.string().trim().max(200, 'Tối đa 200 ký tự').optional().or(z.literal('')),
  phone: z.string().trim().max(20, 'Tối đa 20 ký tự').optional().or(z.literal('')),
  email: z
    .string()
    .trim()
    .max(254, 'Tối đa 254 ký tự')
    .email('Email không hợp lệ')
    .optional()
    .or(z.literal('')),
  address: z.string().trim().max(500, 'Tối đa 500 ký tự').optional().or(z.literal('')),
  lastUpdatedPrice: optionalNumber.refine((v) => v === undefined || v > 0, 'Giá phải lớn hơn 0'),
  latitude: optionalNumber.refine((v) => v === undefined || (v >= -90 && v <= 90), 'Vĩ độ không hợp lệ'),
  longitude: optionalNumber.refine((v) => v === undefined || (v >= -180 && v <= 180), 'Kinh độ không hợp lệ'),
})

export function toDestinationPayload(values) {
  return {
    name: values.name,
    contactFullName: values.contactFullName || null,
    phone: values.phone || null,
    email: values.email || null,
    address: values.address || null,
    lastUpdatedPrice: values.lastUpdatedPrice ?? null,
    latitude: values.latitude ?? null,
    longitude: values.longitude ?? null,
  }
}
