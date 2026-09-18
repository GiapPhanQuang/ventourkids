import { Building2, CalendarDays, User, UserCheck, Users } from 'lucide-react'

import { contactPersonLabel, isOfflineBooking } from '../utils/bookingChannel'

/**
 * Thanh tóm tắt thông tin booking dùng CHUNG cho mọi màn làm việc với một booking
 * (chi tiết booking, tạo đề xuất, tạo/hoàn tất hợp đồng, operation plan workspace).
 */
export default function BookingSummaryHeader({ booking }) {
  if (!booking) return null

  const repLine = [booking.representativePositionTitle, booking.representativeName].filter(Boolean).join(' · ')
  const studentsLine = [
    booking.expectedStudentCount != null ? `${booking.expectedStudentCount} học sinh` : null,
    booking.targetGrade ? `Khối ${booking.targetGrade}`.replace(/^Khối Khối/i, 'Khối') : null,
  ]
    .filter(Boolean)
    .join(' · ')

  const contactLabel = contactPersonLabel(booking)
  const items = [
    { icon: Building2, label: 'Nhà trường', value: booking.schoolName || '—' },
    { icon: Users, label: 'Số lượng', value: studentsLine || '—' },
    { icon: CalendarDays, label: 'Ngày đi', value: booking.desiredTourDate || '—' },
    {
      icon: User,
      label: contactLabel,
      value:
        isOfflineBooking(booking) && booking.representativeHasAccount
          ? `${repLine || '—'} · Sales quản lý`
          : repLine || '—',
    },
    {
      icon: UserCheck,
      label: 'NV phụ trách',
      value: booking.salesStaffName || 'Chưa nhận',
    },
  ]

  return (
    <div className="mb-6 grid grid-cols-2 gap-x-5 gap-y-4 rounded-2xl border border-slate-200 bg-gradient-to-br from-white to-slate-50/80 px-5 py-4 lg:grid-cols-5">
      {items.map(({ icon: Icon, label, value }) => (
        <div key={label} className="flex items-start gap-2.5">
          <span className="mt-0.5 flex size-8 shrink-0 items-center justify-center rounded-lg bg-sky-50 text-sky-700">
            <Icon size={15} aria-hidden />
          </span>
          <div className="min-w-0">
            <p className="text-[11px] font-medium uppercase tracking-wide text-slate-400">{label}</p>
            <p className="truncate text-sm font-semibold text-slate-900" title={value}>
              {value}
            </p>
          </div>
        </div>
      ))}
    </div>
  )
}
