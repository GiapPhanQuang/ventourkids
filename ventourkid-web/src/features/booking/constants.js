// Nhãn tiếng Việt thân thiện cho từng trạng thái — dùng cho tab Lịch sử và hiển thị cho người dùng.
// CONTRACT_* giữ label cho audit/history cũ; không còn là trạng thái booking active.
export const BOOKING_STATUS_LABELS = {
  DRAFT: 'Nháp',
  PENDING: 'Chờ tiếp nhận',
  IN_CONSULTATION: 'Đang tư vấn',
  PROPOSAL_SENT: 'Đã gửi đề xuất',
  ACCEPTED: 'Trường đã chấp nhận',
  CONTRACT_UPLOADED: 'Đã gửi hợp đồng (cũ)',
  CONTRACT_APPROVED: 'Hợp đồng đã duyệt (cũ)',
  CONFIRMED: 'Đã xác nhận chuyến tham quan',
  ONGOING: 'Đang diễn ra',
  CANCELLED: 'Đã huỷ',
  COMPLETED: 'Hoàn thành',
}

export const bookingStatusLabel = (status) => BOOKING_STATUS_LABELS[status] || status

// Dùng cho FilterSelect — dạng { value, label } để hiển thị tiếng Việt trong dropdown lọc.
export const BOOKING_STATUS_OPTIONS = [
  'DRAFT',
  'PENDING',
  'IN_CONSULTATION',
  'PROPOSAL_SENT',
  'ACCEPTED',
  'CONFIRMED',
  'ONGOING',
  'CANCELLED',
  'COMPLETED',
].map((status) => ({ value: status, label: BOOKING_STATUS_LABELS[status] ?? status }))

