export const BOOKING_STATUS_OPTIONS = [
  'DRAFT',
  'PENDING',
  'IN_CONSULTATION',
  'PROPOSAL_SENT',
  'ACCEPTED',
  'CONTRACT_UPLOADED',
  'CONTRACT_APPROVED',
  'CONFIRMED',
  'ONGOING',
  'CANCELLED',
  'COMPLETED',
]

// Nhãn tiếng Việt thân thiện cho từng trạng thái — dùng cho tab Lịch sử và hiển thị cho người dùng.
export const BOOKING_STATUS_LABELS = {
  DRAFT: 'Nháp',
  PENDING: 'Chờ tiếp nhận',
  IN_CONSULTATION: 'Đang tư vấn',
  PROPOSAL_SENT: 'Đã gửi đề xuất',
  ACCEPTED: 'Trường đã chấp nhận',
  CONTRACT_UPLOADED: 'Đã gửi hợp đồng',
  CONTRACT_APPROVED: 'Hợp đồng đã duyệt',
  CONFIRMED: 'Đã xác nhận chuyến tham quan',
  ONGOING: 'Đang diễn ra',
  CANCELLED: 'Đã huỷ',
  COMPLETED: 'Hoàn thành',
}

export const bookingStatusLabel = (status) => BOOKING_STATUS_LABELS[status] || status
