// Booking.status — đủ 10 giá trị theo BR-117 (EDS-000 §Domain). KHÔNG bớt so với bản đầy đủ,
// khác với ui_prototype vốn thiếu ACCEPTED/CONTRACT_APPROVED trong một số màn hình (đã ghi nhận gap).
// Tone/màu hiển thị nằm trong shared/components/ui/StatusPill.jsx (STATUS_TONE dùng chung).
export const BOOKING_STATUS_OPTIONS = [
  'DRAFT',
  'PENDING',
  'IN_CONSULTATION',
  'PROPOSAL_SENT',
  'ACCEPTED',
  'CONTRACT_UPLOADED',
  'CONTRACT_APPROVED',
  'CONFIRMED',
  'CANCELLED',
  'COMPLETED',
]
