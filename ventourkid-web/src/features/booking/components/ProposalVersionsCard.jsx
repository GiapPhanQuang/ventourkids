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

// Nhiều loại xe: "2 Xe 45 chỗ (HS), 1 Xe 16 chỗ (GV)"; fallback dữ liệu cũ chỉ có vehicleType/numberOfVehicles.
function formatVehicles(version) {
  if (Array.isArray(version.vehicles) && version.vehicles.length) {
    return version.vehicles
      .map((v) => `${v.quantity} ${v.vehicleType}${v.note ? ` (${v.note})` : ''}`)
      .join(', ')
  }
  if (version.numberOfVehicles || version.vehicleType) {
    return `${version.numberOfVehicles || ''} ${version.vehicleType || 'xe'}`.trim()
  }
  return '—'
}

function VersionRow({ version, defaultOpen }) {
  const [open, setOpen] = useState(defaultOpen)
  return (
    <div className="overflow-hidden rounded-xl border border-neutral-200">
      <button
        type="button"
        onClick={() => setOpen((v) => !v)}
        className="flex w-full items-center justify-between gap-3 px-4 py-3 text-left hover:bg-neutral-50"
      >
        <div className="min-w-0">
          <p className="text-sm font-semibold text-neutral-900">Phiên bản #{version.versionNo}</p>
          <p className="mt-0.5 text-xs text-neutral-400">
            {formatMoney(version.pricePerStudent)}/HS · Đặt cọc {formatMoney(version.depositAmount)}
            {version.depositPercent ? ` (${version.depositPercent}%)` : ''}
            {version.createdAt ? ` · ${new Date(version.createdAt).toLocaleDateString('vi-VN')}` : ''}
          </p>
        </div>
        <div className="flex shrink-0 items-center gap-2">
          <StatusPill status={version.status} label={VERSION_STATUS_LABELS[version.status]} />
          <ChevronDown size={16} className={`text-neutral-400 transition-transform ${open ? 'rotate-180' : ''}`} />
        </div>
      </button>

      {open ? (
        <div className="border-t border-neutral-100 px-4 py-4">
          <dl className="grid gap-4 text-sm sm:grid-cols-2">
            <div>
              <dt className="text-neutral-400">Số học sinh</dt>
              <dd className="mt-1 font-medium text-neutral-900">{version.numberOfStudents ?? '—'}</dd>
            </div>
            <div>
              <dt className="text-neutral-400">Hướng dẫn viên / tracker</dt>
              <dd className="mt-1 font-medium text-neutral-900">
                {version.numberOfTourGuides ?? 0} HDV · {version.numberOfTrackers ?? 0} tracker
              </dd>
            </div>
            <div className="sm:col-span-2">
              <dt className="text-neutral-400">Phương tiện</dt>
              <dd className="mt-1 font-medium text-neutral-900">{formatVehicles(version)}</dd>
            </div>
            <div>
              <dt className="text-neutral-400">Giá / học sinh</dt>
              <dd className="mt-1 font-medium text-neutral-900">{formatMoney(version.pricePerStudent)}</dd>
            </div>
            <div>
              <dt className="text-neutral-400">Đặt cọc</dt>
              <dd className="mt-1 font-medium text-neutral-900">
                {formatMoney(version.depositAmount)}
                {version.depositPercent ? ` (${version.depositPercent}%)` : ''}
              </dd>
            </div>
          </dl>

          {version.itineraryItems?.length > 0 ? (
            <div className="mt-4 border-t border-neutral-100 pt-4">
              <p className="text-xs font-medium uppercase tracking-wide text-neutral-400">Hoạt động</p>
              <ul className="mt-1.5 space-y-2 text-sm text-neutral-700">
                {version.itineraryItems.map((it, index) => (
                  <li key={it.activityId || `${it.kind || 'SLOT'}-${index}`}>
                    • {it.title || it.activityName || 'Hoạt động'}
                    {it.destinationName ? <span className="text-neutral-400"> · {it.destinationName}</span> : null}
                    {it.startDatetime ? (
                      <span className="text-neutral-400"> · {new Date(it.startDatetime).toLocaleString('vi-VN')}</span>
                    ) : null}
                    {it.activityDetail ? <p className="mt-0.5 pl-3 text-xs text-neutral-500">{it.activityDetail}</p> : null}
                    {it.description ? <p className="mt-0.5 pl-3 text-xs text-neutral-500">{it.description}</p> : null}
                  </li>
                ))}
              </ul>
            </div>
          ) : null}

          {version.otherInfo ? (
            <div className="mt-4 border-t border-neutral-100 pt-4">
              <p className="text-xs font-medium uppercase tracking-wide text-neutral-400">Thông tin khác</p>
              <p className="mt-1.5 whitespace-pre-wrap text-sm text-neutral-700">{version.otherInfo}</p>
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
      <p className="text-sm font-semibold text-neutral-900">
        {title} <span className="font-normal text-neutral-400">({versions.length})</span>
      </p>
      <div className="mt-3 space-y-2">
        {versions.map((v, index) => (
          <VersionRow key={v.id} version={v} defaultOpen={index === 0} />
        ))}
      </div>
    </Card>
  )
}
