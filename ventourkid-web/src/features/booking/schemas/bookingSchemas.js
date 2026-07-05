import { z } from 'zod'

// UC-SCH-01 — CreateBookingRequestPage
// tourPackageId là optional — Tour Package Management module chưa tồn tại,
// booking có thể tạo trước khi gắn gói tour.
export const createBookingRequestSchema = z.object({
  tourPackageId: z.string().uuid('Mã gói tour không hợp lệ (phải là UUID)').optional().or(z.literal('')),
  expectedStudentCount: z
    .coerce.number({ invalid_type_error: 'Vui lòng nhập số học sinh dự kiến' })
    .int()
    .min(1, 'Số học sinh phải lớn hơn 0')
    .max(1000, 'Số học sinh tối đa 1000'),
  targetGrade: z.string().min(1, 'Vui lòng chọn khối lớp mục tiêu'),
  desiredTourDate: z
    .string()
    .min(1, 'Vui lòng chọn ngày tour dự kiến')
    .refine((value) => new Date(value) > new Date(), 'Ngày tour phải sau ngày hiện tại'),
  specialRequirements: z.string().max(2000, 'Tối đa 2000 ký tự').optional().or(z.literal('')),
})

// UC-SAL-04 — CreateProposalPage (BR-09)
export const createProposalSchema = z.object({
  numberOfStudents: z.coerce.number().int().min(1, 'Số học sinh phải lớn hơn 0'),
  numberOfTourGuides: z.coerce.number().int().min(0).optional().default(0),
  numberOfTrackers: z.coerce.number().int().min(0).optional().default(0),
  pricePerStudent: z.coerce.number().positive('Giá/học sinh phải lớn hơn 0'),
  depositAmount: z.coerce.number().positive('Đặt cọc phải lớn hơn 0'),
  paymentDueDate: z
    .string()
    .min(1, 'Vui lòng chọn hạn thanh toán')
    .refine((value) => new Date(value) > new Date(), 'Hạn thanh toán phải sau ngày hiện tại'),
  proposalValidUntil: z
    .string()
    .min(1, 'Vui lòng chọn thời hạn hiệu lực đề xuất')
    .refine((value) => new Date(value) > new Date(), 'Thời hạn hiệu lực phải sau ngày hiện tại'),
  paymentTerms: z.string().min(1, 'Điều khoản thanh toán là bắt buộc'), // BR-09
})

// UC-SCH-04 — ProposalDecisionPage (reject branch)
export const rejectProposalSchema = z.object({
  reason: z.string().min(1, 'Lý do từ chối là bắt buộc'), // khắc phục gap so với ui_prototype
})

// UC-TM-07 — ContractReviewPage (reject branch)
export const rejectContractSchema = z.object({
  reason: z.string().min(1, 'Lý do từ chối là bắt buộc'),
})
