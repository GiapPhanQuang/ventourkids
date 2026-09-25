const toneClasses = {
  neutral: 'bg-neutral-100 text-neutral-600',
  info: 'bg-blue-50 text-blue-600',
  success: 'bg-emerald-50 text-emerald-600',
  warning: 'bg-amber-50 text-amber-700',
  danger: 'bg-red-50 text-red-600',
}

// Ported from 03-Design/ui_prototype/src/shared/components/StatusPill.tsx — single tone map
// covers Booking.status, BookingVersion.status, and Contract.status literals used across
// the booking feature (backend enums, see EDS-000 §Domain).
const STATUS_TONE = {
  DRAFT: 'neutral',
  PENDING: 'warning',
  IN_CONSULTATION: 'info',
  PROPOSAL_SENT: 'info',
  SENT: 'info', // BookingVersion.status
  ACCEPTED: 'success',
  REJECTED: 'danger',
  VOID: 'neutral',
  EXPIRED: 'neutral',
  CONTRACT_UPLOADED: 'info',
  CONTRACT_APPROVED: 'success',
  CONFIRMED: 'success',
  ONGOING: 'info',
  SUBMITTED: 'info', // Contract.status (legacy)
  APPROVED: 'success', // Contract.status (legacy)
  PENDING_REVIEW: 'warning', // Contract.status — chờ duyệt nội dung trước ký (ADR-ALT-02)
  APPROVED_FOR_SIGNING: 'info', // Contract.status — được phép in/ký
  SIGNED: 'success', // Contract.status — đã đính bản ký
  TERMINATED: 'danger', // Hủy chuyến sau ký
  CANCELLED: 'danger',
  COMPLETED: 'neutral',
  // OperationPlan.status (KTBMS-OPPLAN) — APPROVED/CANCELLED dùng chung map ở trên.
  PENDING_PLANNING: 'warning',
  PLANNING: 'info',
  IN_REVIEW: 'warning',
  READY: 'success',
  IN_PROGRESS: 'info',
}

const STATUS_LABEL = {
  DRAFT: 'Nháp',
  PENDING: 'Chờ tiếp nhận',
  IN_CONSULTATION: 'Đang tư vấn',
  PROPOSAL_SENT: 'Đã gửi đề xuất',
  SENT: 'Đã gửi',
  ACCEPTED: 'Đã chấp nhận',
  REJECTED: 'Từ chối',
  VOID: 'Đã hủy',
  EXPIRED: 'Hết hạn',
  CONTRACT_UPLOADED: 'Đã gửi hợp đồng (cũ)',
  CONTRACT_APPROVED: 'Hợp đồng đã duyệt (cũ)',
  CONFIRMED: 'Đã xác nhận chuyến tham quan',
  ONGOING: 'Đang diễn ra',
  SUBMITTED: 'Đã gửi',
  APPROVED: 'Đã duyệt',
  PENDING_REVIEW: 'Chờ duyệt',
  APPROVED_FOR_SIGNING: 'Sẵn sàng ký',
  SIGNED: 'Đã ký',
  TERMINATED: 'Đã thanh lý (hủy chuyến)',
  CANCELLED: 'Đã huỷ',
  COMPLETED: 'Hoàn thành',
  PENDING_PLANNING: 'Chờ lên kế hoạch',
  PLANNING: 'Đang lên kế hoạch',
  IN_REVIEW: 'Chờ duyệt',
  READY: 'Sẵn sàng',
  IN_PROGRESS: 'Đang diễn ra',
  ANONYMIZED: 'Ẩn danh',
}

export default function StatusPill({ status, label }) {
  const tone = STATUS_TONE[status] ?? 'neutral'
  const statusKey = String(status || '').trim().toUpperCase()
  const resolvedLabel = label || STATUS_LABEL[status] || STATUS_LABEL[statusKey]
  // Nhãn tiếng Việt: giữ nguyên cách viết, không toLowerCase/capitalize.
  const text = resolvedLabel ?? String(status || '').replaceAll('_', ' ').toLowerCase()
  const casingClass = resolvedLabel ? 'normal-case' : 'capitalize'
  return (
    <span
      className={`inline-flex items-center gap-1.5 rounded-full px-3 py-1 text-xs font-medium ${casingClass} ${toneClasses[tone]}`}
    >
      <span className="size-1.5 rounded-full bg-current" />
      {text}
    </span>
  )
}
