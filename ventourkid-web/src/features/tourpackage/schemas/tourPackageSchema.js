import { z } from 'zod'

// Mirrors CreateTourPackageRequest/UpdateTourPackageRequest
// (KTBMS-TOURPACKAGE-EDS-001 §8.2). durationDays/min-maxCapacity/basePrice are
// gap fields (Confidence: Trung bình, ADR-09) — optional, never hard-required.
const optionalPositiveInt = z.preprocess(
  (value) => (value === '' || value === null || value === undefined ? undefined : Number(value)),
  z.number().int('Phải là số nguyên').positive('Phải lớn hơn 0').optional(),
)

const optionalNonNegativeInt = z.preprocess(
  (value) => (value === '' || value === null || value === undefined ? undefined : Number(value)),
  z.number().int('Phải là số nguyên').nonnegative('Không được âm').optional(),
)

const optionalPositiveNumber = z.preprocess(
  (value) => (value === '' || value === null || value === undefined ? undefined : Number(value)),
  z.number().positive('Phải lớn hơn 0').optional(),
)

export const tourPackageSchema = z
  .object({
    name: z.string().trim().min(1, 'Tên gói tour là bắt buộc').max(200, 'Tối đa 200 ký tự'),
    targetGrade: z.string().trim().min(1, 'Khối lớp là bắt buộc').max(100, 'Tối đa 100 ký tự'),
    description: z.string().trim().optional().or(z.literal('')),
    durationDays: optionalPositiveInt,
    minCapacity: optionalNonNegativeInt,
    maxCapacity: optionalPositiveInt,
    basePrice: optionalPositiveNumber,
  })
  .refine(
    (values) =>
      values.minCapacity === undefined ||
      values.maxCapacity === undefined ||
      values.maxCapacity >= values.minCapacity,
    { message: 'Sức chứa tối đa phải ≥ tối thiểu', path: ['maxCapacity'] },
  )

export function toTourPackagePayload(values) {
  return {
    name: values.name,
    targetGrade: values.targetGrade,
    description: values.description || null,
    durationDays: values.durationDays ?? null,
    minCapacity: values.minCapacity ?? null,
    maxCapacity: values.maxCapacity ?? null,
    basePrice: values.basePrice ?? null,
  }
}
