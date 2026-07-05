import { useEffect, useState } from 'react'
import { Calendar, FileText, Upload, Users } from 'lucide-react'
import { useNavigate, useParams } from 'react-router-dom'
import { toast } from 'sonner'

import Button from '../../../../shared/components/ui/Button'
import Card from '../../../../shared/components/ui/Card'
import EmptyState from '../../../../shared/components/ui/EmptyState'
import PageHeader from '../../../../shared/components/ui/PageHeader'
import StatusPill from '../../../../shared/components/ui/StatusPill'
import Tabs from '../../../../shared/components/ui/Tabs'
import { claimBooking, getActiveProposal, getBooking, getBookingHistory } from '../../api/bookingApi'

const TABS = ['Thông tin', 'Đề xuất', 'Hợp đồng', 'Lịch sử']

function BookingDetailPage() {
  const { id } = useParams()
  const navigate = useNavigate()
  const [booking, setBooking] = useState(null)
  const [proposal, setProposal] = useState(null)
  const [history, setHistory] = useState([])
  const [tab, setTab] = useState(TABS[0])

  const reload = () => {
    getBooking(id).then(setBooking).catch((error) => toast.error(error?.message))
    getActiveProposal(id).then(setProposal).catch(() => setProposal(null))
    getBookingHistory(id).then(setHistory).catch(() => setHistory([]))
  }

  useEffect(reload, [id]) // eslint-disable-line react-hooks/exhaustive-deps

  if (!booking) return null

  const handleClaim = async () => {
    try {
      await claimBooking(id)
      toast.success('Đã nhận xử lý booking.')
      reload()
    } catch (error) {
      toast.error(error?.message || 'Không thể nhận xử lý booking.')
    }
  }

  return (
    <>
      <PageHeader
        crumbs={[{ label: 'Booking Queue', to: '/sales/bookings' }, { label: booking.id }]}
        title={booking.tourPackageId ?? 'Booking chưa gắn gói tour'}
        description={`${booking.expectedStudentCount} học sinh · Ngày tour dự kiến ${booking.desiredTourDate}`}
        actions={
          <>
            <StatusPill status={booking.status} />
            {booking.status === 'PENDING' ? (
              <Button variant="outline" size="sm" onClick={handleClaim}>
                Nhận xử lý
              </Button>
            ) : null}
          </>
        }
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
                  Khối lớp: <span className="font-medium">{booking.targetGrade}</span>
                </p>
                <p>
                  Ngày tour dự kiến: <span className="font-medium">{booking.desiredTourDate}</span>
                </p>
                {booking.specialRequirements ? (
                  <p>
                    Yêu cầu đặc biệt: <span className="font-medium">{booking.specialRequirements}</span>
                  </p>
                ) : null}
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
            {!proposal ? (
              <EmptyState
                icon={FileText}
                title="Chưa có đề xuất nào"
                description="Tạo đề xuất/báo giá để gửi cho nhà trường sau khi tư vấn xong."
                action={
                  (booking.status === 'PENDING' || booking.status === 'IN_CONSULTATION') && (
                    <Button to={`/sales/bookings/${booking.id}/proposal/new`}>Tạo đề xuất</Button>
                  )
                }
              />
            ) : (
              <div className="flex items-center justify-between">
                <div>
                  <p className="text-sm font-semibold text-neutral-900">Đề xuất phiên bản #{proposal.versionNo}</p>
                  <p className="mt-1 text-xs text-neutral-400">
                    Hiệu lực đến {proposal.proposalValidUntil} · <StatusPill status={proposal.status} />
                  </p>
                </div>
              </div>
            )}
          </Card>
        )}

        {tab === 'Hợp đồng' && (
          <Card>
            {booking.status === 'ACCEPTED' ? (
              <EmptyState
                icon={Upload}
                title="Chưa upload hợp đồng"
                description="Đề xuất đã được nhà trường chấp nhận — upload hợp đồng để gửi Tour Manager duyệt."
                action={<Button to={`/sales/bookings/${booking.id}/contract/upload`}>Upload hợp đồng</Button>}
              />
            ) : (
              <EmptyState
                icon={Upload}
                title="Chưa thể upload hợp đồng"
                description="Chỉ upload hợp đồng sau khi đề xuất đã được nhà trường chấp nhận."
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
                    <span className="flex items-center gap-2 text-neutral-700">
                      {h.fromStatus ? `${h.fromStatus} → ` : 'Tạo mới → '}
                      <StatusPill status={h.toStatus} />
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
        <Button variant="ghost" onClick={() => navigate('/sales/bookings')}>
          Quay lại danh sách
        </Button>
      </div>
    </>
  )
}

export default BookingDetailPage
