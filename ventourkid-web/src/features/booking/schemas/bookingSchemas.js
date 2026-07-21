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

// UC-SAL-04 — CreateProposalPage. Redesign 2026-07-06: đặt cọc theo %, thêm xe, bỏ hạn
// thanh toán/hiệu lực (không có trong erd_v1), đổi "điều khoản thanh toán" → "thông tin khác".
// 2026-07-13: nhiều loại xe/chuyến — danh sách `vehicles` quản lý bằng state riêng (không qua RHF),
// nên schema không còn numberOfVehicles/vehicleType.
export const createProposalSchema = z.object({
  numberOfStudents: z.coerce.number().int().min(1, 'Số học sinh phải lớn hơn 0'),
  numberOfTourGuides: z.coerce.number().int().min(0).optional().default(0),
  numberOfTrackers: z.coerce.number().int().min(0).optional().default(0),
  pricePerStudent: z.coerce.number().positive('Giá/học sinh phải lớn hơn 0'),
  depositPercent: z.coerce
    .number({ invalid_type_error: 'Vui lòng nhập % đặt cọc' })
    .positive('% đặt cọc phải lớn hơn 0')
    .max(100, '% đặt cọc tối đa 100'),
  otherInfo: z.string().max(2000, 'Tối đa 2000 ký tự').optional().or(z.literal('')),
})

// UC-SCH-04 — ProposalReviewPage (reject branch, inline)
export const rejectProposalSchema = z.object({
  reason: z.string().min(1, 'Lý do từ chối là bắt buộc'), // khắc phục gap so với ui_prototype
})

// UC-TM-07 — ContractReviewPage (reject branch)
export const rejectContractSchema = z.object({
  reason: z.string().min(1, 'Lý do từ chối là bắt buộc'),
})
