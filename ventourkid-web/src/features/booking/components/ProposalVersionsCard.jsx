import { useState } from 'react'
import { ChevronDown } from 'lucide-react'

import Card from '../../../shared/components/ui/Card'
import StatusPill from '../../../shared/components/ui/StatusPill'

// Nhãn tiếng Việt cho trạng thái từng phiên bản đề xuất (BookingVersion.status).
const VERSION_STATUS_LABELS = {
  SENT: 'Đã gửi',
  ACCEPTED: 'Đã chấp nhận',
  VOID: 'Đã từ chối',
}

function formatMoney(value) {
  return value != null ? `${Number(value).toLocaleString('vi-VN')} đ` : '—'
}

/** Prefer per-stop description; Activity.detail is shared across sibling stops under one activity. */
function itineraryBodyText(item) {
  const description = String(item?.description || '').trim()
  if (description) return description
  return String(item?.activityDetail || '').trim() || null
}

// Dữ liệu xe (nếu có) là chi tiết lịch sử; không dùng số lượng xe ở cấp booking.
function formatVehicles(version) {
  if (Array.isArray(version.vehicles) && version.vehicles.length) {
    return version.vehicles
      .map((v) => `${v.quantity} ${v.vehicleType}${v.note ? ` (${v.note})` : ''}`)
      .join(', ')
  }
  return '—'
}

function VersionRow({ version, defaultOpen }) {
  const [open, setOpen] = useState(defaultOpen)
  return (
    <div className="overflow-hidden rounded-xl border border-slate-200 bg-white">
      <button
        type="button"
        onClick={() => setOpen((v) => !v)}
        aria-expanded={open}
        className="flex w-full cursor-pointer items-center justify-between gap-3 px-4 py-3 text-left transition-colors duration-200 hover:bg-slate-50"
      >
        <div className="min-w-0">
          <p className="text-sm font-semibold text-slate-900">Phiên bản #{version.versionNo}</p>
          <p className="mt-0.5 text-xs text-slate-500">
            {formatMoney(version.pricePerStudent)}/HS
            {Number(version.pricePerTeacher) > 0 ? ` · ${formatMoney(version.pricePerTeacher)}/GV` : ''}
            {Number(version.pricePerParent) > 0 ? ` · ${formatMoney(version.pricePerParent)}/PH` : ''}
            {' · Đặt cọc '}{formatMoney(version.depositAmount)}
            {version.depositPercent ? ` (${version.depositPercent}%)` : ''}
            {version.createdAt ? ` · ${new Date(version.createdAt).toLocaleDateString('vi-VN')}` : ''}
          </p>
        </div>
        <div className="flex shrink-0 items-center gap-2">
          {version.modifiedFromPackage ? (
            <span className="rounded-full bg-amber-100 px-2 py-0.5 text-[11px] font-semibold text-amber-800">
              Đã chỉnh so với gói
            </span>
          ) : null}
          <StatusPill status={version.status} label={VERSION_STATUS_LABELS[version.status]} />
          <ChevronDown
            size={16}
            className={`text-slate-400 transition-transform duration-200 ${open ? 'rotate-180' : ''}`}
            aria-hidden
          />
        </div>
      </button>

      {open ? (
        <div className="border-t border-slate-100 px-4 py-4">
          <dl className="grid gap-4 text-sm sm:grid-cols-2">
            <div>
              <dt className="text-xs font-medium text-slate-500">Số học sinh</dt>
              <dd className="mt-1 font-medium tabular-nums text-slate-900">{version.numberOfStudents ?? '—'}</dd>
            </div>
            <div>
              <dt className="text-xs font-medium text-slate-500">Số giáo viên</dt>
              <dd className="mt-1 font-medium tabular-nums text-slate-900">{version.numberOfTeachers ?? 0}</dd>
            </div>
            <div>
              <dt className="text-xs font-medium text-slate-500">Số phụ huynh</dt>
              <dd className="mt-1 font-medium tabular-nums text-slate-900">{version.numberOfParents ?? 0}</dd>
            </div>
            <div className="sm:col-span-2">
              <dt className="text-xs font-medium text-slate-500">Phương tiện</dt>
              <dd className="mt-1 font-medium text-slate-900">{formatVehicles(version)}</dd>
            </div>
            <div>
              <dt className="text-xs font-medium text-slate-500">Giá / học sinh</dt>
              <dd className="mt-1 font-medium tabular-nums text-slate-900">{formatMoney(version.pricePerStudent)}</dd>
            </div>
            <div>
              <dt className="text-xs font-medium text-slate-500">Giá / giáo viên</dt>
              <dd className="mt-1 font-medium tabular-nums text-slate-900">{formatMoney(version.pricePerTeacher ?? 0)}</dd>
            </div>
            <div>
              <dt className="text-xs font-medium text-slate-500">Giá / phụ huynh</dt>
              <dd className="mt-1 font-medium tabular-nums text-slate-900">{formatMoney(version.pricePerParent ?? 0)}</dd>
            </div>
            <div>
              <dt className="text-xs font-medium text-slate-500">Tổng dự kiến</dt>
              <dd className="mt-1 font-medium tabular-nums text-slate-900">{formatMoney(version.expectedTotalAmount)}</dd>
            </div>
            <div>
              <dt className="text-xs font-medium text-slate-500">Đặt cọc</dt>
              <dd className="mt-1 font-medium tabular-nums text-slate-900">
                {formatMoney(version.depositAmount)}
                {version.depositPercent ? ` (${version.depositPercent}%)` : ''}
              </dd>
            </div>
          </dl>

          {version.itineraryItems?.length > 0 ? (
            <div className="mt-4 border-t border-slate-100 pt-4">
              <p className="text-[11px] font-semibold uppercase tracking-wide text-slate-500">Hoạt động</p>
              <ul className="mt-2 space-y-2 text-sm text-slate-700">
                {version.itineraryItems.map((it, index) => {
                  const body = itineraryBodyText(it)
                  return (
                  <li key={it.activityId || `${it.kind || 'SLOT'}-${index}`} className="rounded-lg bg-slate-50 px-3 py-2">
                    <span className="font-medium text-slate-900">{it.title || it.activityName || 'Hoạt động'}</span>
                    {it.destinationName ? <span className="text-slate-500"> · {it.destinationName}</span> : null}
                    {it.startDatetime ? (
                      <span className="text-slate-500"> · {new Date(it.startDatetime).toLocaleString('vi-VN')}</span>
                    ) : null}
                    {body ? <p className="mt-0.5 text-xs text-slate-500">{body}</p> : null}
                  </li>
                  )
                })}
              </ul>
            </div>
          ) : null}

          {version.otherInfo ? (
            <div className="mt-4 border-t border-slate-100 pt-4">
              <p className="text-[11px] font-semibold uppercase tracking-wide text-slate-500">Thông tin khác</p>
              <p className="mt-1.5 whitespace-pre-wrap text-sm text-slate-700">{version.otherInfo}</p>
            </div>
          ) : null}

          {version.status === 'VOID' && version.decisionNote ? (
            <div className="mt-4 rounded-lg border border-rose-200 bg-rose-50 px-3 py-2.5">
              <p className="text-[11px] font-semibold uppercase tracking-wide text-rose-700">Lý do từ chối / yêu cầu chỉnh</p>
              <p className="mt-1 whitespace-pre-wrap text-sm text-rose-950">{version.decisionNote}</p>
              {version.decidedAt ? (
                <p className="mt-1 text-xs text-rose-600">
                  {new Date(version.decidedAt).toLocaleString('vi-VN')}
                </p>
              ) : null}
            </div>
          ) : null}
        </div>
      ) : null}
    </div>
  )
}

/**
 * Read-only history of every proposal version sent for a booking (newest first) — cả sale lẫn nhà
 * trường đều mở xem lại được các đề xuất cũ, kể cả bản đã bị từ chối (không còn "biến mất" sau khi từ chối).
 * `versions` là danh sách BookingVersionResponse đầy đủ từ GET /bookings/{id}/versions.
 */
export default function ProposalVersionsCard({ versions = [], title = 'Các phiên bản đề xuất' }) {
  if (!versions.length) return null
  return (
    <Card>
      <p className="text-sm font-semibold text-slate-900">
        {title} <span className="font-normal text-slate-400">({versions.length})</span>
      </p>
      <div className="mt-3 space-y-2">
        {versions.map((v, index) => (
          <VersionRow key={v.id} version={v} defaultOpen={index === 0} />
        ))}
      </div>
    </Card>
  )
}
