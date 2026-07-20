import { z } from 'zod'

// Mirrors Create/UpdateTransportProviderRequest (KTBMS-RESOURCE-EDS-002).
export const transportProviderSchema = z.object({
  name: z.string().trim().min(1, 'Tên nhà xe là bắt buộc').max(200, 'Tối đa 200 ký tự'),
  contactPersonFullName: z.string().trim().max(200, 'Tối đa 200 ký tự').optional().or(z.literal('')),
  contactPersonGender: z.string().trim().max(10, 'Tối đa 10 ký tự').optional().or(z.literal('')),
  contact: z.string().trim().max(200, 'Tối đa 200 ký tự').optional().or(z.literal('')),
  address: z.string().trim().max(500, 'Tối đa 500 ký tự').optional().or(z.literal('')),
})

export function toTransportProviderPayload(values) {
  return {
    name: values.name,
    contactPersonFullName: values.contactPersonFullName || null,
    contactPersonGender: values.contactPersonGender || null,
    contact: values.contact || null,
    address: values.address || null,
  }
}
