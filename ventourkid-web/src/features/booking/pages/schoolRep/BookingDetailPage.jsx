import { useEffect, useState } from 'react'
import { Calendar, FileText, Users } from 'lucide-react'
import { useNavigate, useParams } from 'react-router-dom'
import { toast } from 'sonner'

import Button from '../../../../shared/components/ui/Button'
import Card from '../../../../shared/components/ui/Card'
import EmptyState from '../../../../shared/components/ui/EmptyState'
import PageHeader from '../../../../shared/components/ui/PageHeader'
import StatusPill from '../../../../shared/components/ui/StatusPill'
import Tabs from '../../../../shared/components/ui/Tabs'
import { getActiveProposal, getBooking, getBookingHistory } from '../../api/bookingApi'
import { bookingStatusLabel } from '../../constants'

const TABS = ['Thông tin', 'Đề xuất', 'Lịch sử']

const HAS_PROPOSAL_STATUSES = new Set([
  'PROPOSAL_SENT',
  'ACCEPTED',
  'CONTRACT_UPLOADED',
  'CONTRACT_APPROVED',
  'CONFIRMED',
  'COMPLETED',
])

function BookingDetailPage() {
  const { id } = useParams()
  const navigate = useNavigate()
  const [booking, setBooking] = useState(null)
  const [proposal, setProposal] = useState(null)
  const [history, setHistory] = useState([])
  const [tab, setTab] = useState(TABS[0])

  useEffect(() => {
    getBooking(id).then(setBooking).catch((error) => toast.error(error?.message))
    getActiveProposal(id).then(setProposal).catch(() => setProposal(null))
    getBookingHistory(id).then(setHistory).catch(() => setHistory([]))
  }, [id])

  if (!booking) return null

  const hasProposal = HAS_PROPOSAL_STATUSES.has(booking.status) && !!proposal
  const canReviewProposal = booking.status === 'PROPOSAL_SENT'

  return (
    <>
      <PageHeader
        crumbs={[{ label: 'Booking List', to: '/school-rep/bookings' }, { label: booking.id }]}
        title={booking.tourPackageId ?? 'Booking chưa gắn gói tour'}
        description={`${booking.id} · ${booking.expectedStudentCount} học sinh · Ngày tour dự kiến ${booking.desiredTourDate}`}
        actions={<StatusPill status={booking.status} />}
      />

      <Tabs tabs={TABS} active={tab} onChange={setTab} />

      <div className="mt-6">
        {tab === 'Thông tin' && (
          <div className="grid gap-4 sm:grid-cols-2">
            <Card>
              <p className="flex items-center gap-2 text-xs font-medium uppercase tracking-wide text-neutral-400">
                <Calendar size={13} /> Thông tin tour
              </p>
              <div className="mt-3 space-y-2 text-sm text-neutral-700">
                <p>
                  Ngày tour dự kiến: <span className="font-medium">{booking.desiredTourDate}</span>
                </p>
                <p>
                  Khối lớp: <span className="font-medium">{booking.targetGrade}</span>
                </p>
              </div>
            </Card>
            <Card>
              <p className="flex items-center gap-2 text-xs font-medium uppercase tracking-wide text-neutral-400">
                <Users size={13} /> Số lượng
              </p>
              <div className="mt-3 space-y-2 text-sm text-neutral-700">
                <p>
                  Số học sinh dự kiến: <span className="font-medium">{booking.expectedStudentCount}</span>
                </p>
              </div>
            </Card>
          </div>
        )}

        {tab === 'Đề xuất' && (
          <Card>
            {hasProposal ? (
              <div className="flex items-center justify-between">
                <div>
                  <p className="text-sm font-semibold text-neutral-900">Đề xuất phiên bản #{proposal.versionNo}</p>
                  <p className="mt-1 text-xs text-neutral-400">
                    {proposal.pricePerStudent
                      ? `${Number(proposal.pricePerStudent).toLocaleString('vi-VN')}đ / học sinh`
                      : ''}
                  </p>
                </div>
                {canReviewProposal ? (
                  <Button to={`/school-rep/bookings/${booking.id}/proposal`} variant="outline" size="sm">
                    Xem chi tiết
                  </Button>
                ) : (
                  <StatusPill status={proposal.status} />
                )}
              </div>
            ) : (
              <EmptyState
                icon={FileText}
                title="Chưa có đề xuất nào"
                description="Sales Staff sẽ gửi đề xuất/báo giá sau khi hoàn tất tư vấn với trường."
              />
            )}
          </Card>
        )}

        {tab === 'Lịch sử' && (
          <Card padded={false}>
            {history.length === 0 ? (
              <div className="p-5 text-sm text-neutral-500">Chưa có lịch sử thay đổi trạng thái.</div>
            ) : (
              <div className="divide-y divide-neutral-100 text-sm">
                {history.map((h) => (
                  <div key={h.id} className="flex items-center justify-between px-5 py-3.5">
                    <span className="text-neutral-700">
                      {h.fromStatus
                        ? `${bookingStatusLabel(h.fromStatus)} → ${bookingStatusLabel(h.toStatus)}`
                        : `Tạo mới → ${bookingStatusLabel(h.toStatus)}`}
                    </span>
                    <span className="text-xs text-neutral-400">{new Date(h.occurredAt).toLocaleString('vi-VN')}</span>
                  </div>
                ))}
              </div>
            )}
          </Card>
        )}
      </div>

      <div className="mt-6">
        <Button variant="ghost" onClick={() => navigate('/school-rep/bookings')}>
          Quay lại danh sách
        </Button>
      </div>
    </>
  )
}

export default BookingDetailPage
