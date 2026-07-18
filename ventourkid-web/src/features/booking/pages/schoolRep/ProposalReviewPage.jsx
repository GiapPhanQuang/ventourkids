import { useEffect, useState } from 'react'
import { CalendarClock, CheckCircle2 } from 'lucide-react'
import { useNavigate, useParams } from 'react-router-dom'
import { toast } from 'sonner'

import Button from '../../../../shared/components/ui/Button'
import Card from '../../../../shared/components/ui/Card'
import PageHeader from '../../../../shared/components/ui/PageHeader'
import StatusPill from '../../../../shared/components/ui/StatusPill'
import { getActiveProposal } from '../../api/bookingApi'

const itineraryKindLabel = (kind) => {
  if (kind === 'PICKUP') return 'Đón'
  if (kind === 'DROPOFF') return 'Trả'
  return 'Hoạt động'
}

function ProposalReviewPage() {
  const { id: bookingId } = useParams()
  const navigate = useNavigate()
  const [proposal, setProposal] = useState(null)
  const [loading, setLoading] = useState(true)

  useEffect(() => {
    getActiveProposal(bookingId)
      .then(setProposal)
      .catch((error) => toast.error(error?.message || 'Không tải được đề xuất.'))
      .finally(() => setLoading(false))
  }, [bookingId])

  if (loading) {
    return (
      <Card>
        <p className="text-sm text-neutral-500">Đang tải đề xuất...</p>
      </Card>
    )
  }

  if (!proposal) {
    return (
      <Card>
        <p className="text-sm text-neutral-500">Không tìm thấy đề xuất cho booking này.</p>
      </Card>
    )
  }

  const canDecide = proposal.status === 'SENT'
  const totalAmount = Number(proposal.pricePerStudent || 0) * Number(proposal.numberOfStudents || 0)

  return (
    <>
      <PageHeader
        crumbs={[
          { label: 'Danh sách booking', to: '/school-rep/bookings' },
          { label: bookingId, to: `/school-rep/bookings/${bookingId}` },
          { label: 'Đề xuất' },
        ]}
        title={`Đề xuất phiên bản #${proposal.versionNo}`}
        actions={<StatusPill status={proposal.status} />}
      />
      <Card className="max-w-3xl">
        <dl className="grid gap-4 text-sm sm:grid-cols-2">
          <div>
            <dt className="text-neutral-400">Số học sinh</dt>
            <dd className="mt-1 font-medium text-neutral-900">{proposal.numberOfStudents}</dd>
          </div>
          <div>
            <dt className="text-neutral-400">Hướng dẫn viên</dt>
            <dd className="mt-1 font-medium text-neutral-900">{proposal.numberOfTourGuides} HDV</dd>
          </div>
          <div className="sm:col-span-2">
            <dt className="text-neutral-400">Phương tiện</dt>
            <dd className="mt-1 font-medium text-neutral-900">
              {Array.isArray(proposal.vehicles) && proposal.vehicles.length
                ? proposal.vehicles.map((v) => `${v.quantity} ${v.vehicleType}${v.note ? ` (${v.note})` : ''}`).join(', ')
                : proposal.numberOfVehicles || proposal.vehicleType
                  ? `${proposal.numberOfVehicles || ''} ${proposal.vehicleType || 'xe'}`.trim()
                  : '—'}
            </dd>
          </div>
          <div>
            <dt className="text-neutral-400">Giá / học sinh</dt>
            <dd className="mt-1 font-medium text-neutral-900">{proposal.pricePerStudent?.toLocaleString('vi-VN')} đ</dd>
          </div>
          <div>
            <dt className="text-neutral-400">Tổng dự kiến</dt>
            <dd className="mt-1 font-medium text-neutral-900">{totalAmount.toLocaleString('vi-VN')} đ</dd>
          </div>
          <div>
            <dt className="text-neutral-400">Đặt cọc</dt>
            <dd className="mt-1 font-medium text-neutral-900">
              {proposal.depositAmount?.toLocaleString('vi-VN')} đ
              {proposal.depositPercent ? ` (${proposal.depositPercent}%)` : ''}
            </dd>
          </div>
        </dl>
        {proposal.itineraryItems?.length > 0 ? (
          <div className="mt-4 border-t border-neutral-100 pt-4">
            <p className="flex items-center gap-2 text-xs font-medium uppercase tracking-wide text-neutral-400">
              <CalendarClock size={13} /> Lịch trình
            </p>
            <ol className="mt-3 space-y-3">
              {proposal.itineraryItems.map((it, index) => (
                <li key={it.activityId || `${it.kind || 'SLOT'}-${index}`} className="flex gap-3">
                  <span className="flex h-7 w-7 shrink-0 items-center justify-center rounded-full bg-neutral-100 text-xs font-semibold text-neutral-600">
                    {index + 1}
                  </span>
                  <div className="min-w-0">
                    <div className="flex flex-wrap items-center gap-2">
                      <span className="rounded-full bg-neutral-100 px-2 py-0.5 text-[11px] font-semibold text-neutral-600">
                        {itineraryKindLabel(it.kind)}
                      </span>
                      <p className="text-sm font-semibold text-neutral-900">{it.activityName}</p>
                    </div>
                    <p className="mt-0.5 text-xs text-neutral-400">
                      {it.startDatetime ? new Date(it.startDatetime).toLocaleString('vi-VN') : 'Chưa có thời gian'}
                      {it.destinationName ? ` · ${it.destinationName}` : ''}
                    </p>
                  </div>
                </li>
              ))}
            </ol>
          </div>
        ) : null}
        {proposal.otherInfo ? (
          <div className="mt-4 border-t border-neutral-100 pt-4">
            <p className="text-xs font-medium uppercase tracking-wide text-neutral-400">Thông tin khác</p>
            <p className="mt-1.5 whitespace-pre-wrap text-sm text-neutral-700">{proposal.otherInfo}</p>
          </div>
        ) : null}

        {canDecide ? (
          <div className="mt-5 border-t border-neutral-100 pt-5">
            <Button icon={<CheckCircle2 size={15} />} onClick={() => navigate(`/school-rep/bookings/${bookingId}/proposal/decide`)}>
              Phản hồi đề xuất
            </Button>
            <p className="mt-3 text-xs text-neutral-400">Sau khi Chấp nhận, đề xuất sẽ bị khóa và không thể chỉnh sửa.</p>
          </div>
        ) : null}
      </Card>
      <div className="mt-6">
        <Button variant="ghost" onClick={() => navigate(`/school-rep/bookings/${bookingId}`)}>
          Quay lại
        </Button>
      </div>
    </>
  )
}

export default ProposalReviewPage
