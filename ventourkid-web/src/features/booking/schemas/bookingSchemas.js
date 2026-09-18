import { z } from 'zod'

// UC-SCH-01 — CreateBookingRequestPage
// tourPackageId là optional — Tour Package Management module chưa tồn tại,
// booking có thể tạo trước khi gắn gói tour.
export const createBookingRequestSchema = z.object({
  tourPackageId: z.string().uuid('Mã gói tour không hợp lệ (phải là UUID)').optional().or(z.literal('')),
  expectedStudentCount: z
    .coerce.number({ invalid_type_error: 'Vui lòng nhập số học sinh dự kiến' })
    .int()
    .min(0, 'Số học sinh không được âm'),
  expectedTeacherCount: z.coerce.number().int().min(0).optional().default(0),
  expectedParentCount: z.coerce.number().int().min(0).optional().default(0),
  targetGrade: z.string().min(1, 'Vui lòng chọn khối lớp mục tiêu'),
  desiredTourDate: z
    .string()
    .min(1, 'Vui lòng chọn ngày tour dự kiến')
    .refine((value) => new Date(value) > new Date(), 'Ngày tour phải sau ngày hiện tại'),
  specialRequirements: z.string().max(2000, 'Tối đa 2000 ký tự').optional().or(z.literal('')),
})

// UC-SAL-04 — CreateProposalPage. Chỉ giữ các trường cốt lõi cho báo giá: số HS, giá, đặt cọc,
// thông tin khác. Xe/HDV/tracker được xử lý về sau ở operation plan / roster import.
export const createProposalSchema = z.object({
  numberOfStudents: z.coerce.number().int().min(0, 'Số học sinh không được âm'),
  numberOfTeachers: z.coerce.number().int().min(0).optional().default(0),
  numberOfParents: z.coerce.number().int().min(0).optional().default(0),
  pricePerStudent: z.coerce.number().positive('Giá/học sinh phải lớn hơn 0'),
  pricePerTeacher: z.coerce.number().min(0, 'Giá/giáo viên không được âm').optional().default(0),
  pricePerParent: z.coerce.number().min(0, 'Giá/phụ huynh không được âm').optional().default(0),
  depositPercent: z.coerce
    .number({ invalid_type_error: 'Vui lòng nhập % đặt cọc' })
    .positive('% đặt cọc phải lớn hơn 0')
    .max(100, '% đặt cọc tối đa 100'),
  otherInfo: z.string().max(2000, 'Tối đa 2000 ký tự').optional().or(z.literal('')),
})

// UC-SCH-04 — ProposalReviewPage (reject branch, inline)
export const rejectProposalSchema = z.object({
  reason: z.string().min(1, 'Vui lòng ghi lý do từ chối hoặc yêu cầu chỉnh sửa'), // khắc phục gap so với ui_prototype
})

// UC-TM-07 — ContractReviewPage (reject branch)
export const rejectContractSchema = z.object({
  reason: z.string().min(1, 'Lý do từ chối là bắt buộc'),
})
