import { useEffect, useState } from 'react'
import { Calendar, FileText, Plus, Upload, Users } from 'lucide-react'
import { useNavigate, useParams } from 'react-router-dom'
import { toast } from 'sonner'

import Button from '../../../../shared/components/ui/Button'
import Card from '../../../../shared/components/ui/Card'
import EmptyState from '../../../../shared/components/ui/EmptyState'
import PageHeader from '../../../../shared/components/ui/PageHeader'
import StatusPill from '../../../../shared/components/ui/StatusPill'
import Tabs from '../../../../shared/components/ui/Tabs'
import ProposalVersionsCard from '../../components/ProposalVersionsCard'
import {
  declineBooking,
  getActiveProposal,
  getBooking,
  getBookingHistory,
  getContractForVersion,
  listProposalVersions,
} from '../../api/bookingApi'
import { bookingStatusLabel } from '../../constants'

const TABS = ['Thông tin', 'Đề xuất', 'Hợp đồng', 'Lịch sử']

function BookingDetailPage() {
  const { id } = useParams()
  const navigate = useNavigate()
  const [booking, setBooking] = useState(null)
  const [proposal, setProposal] = useState(null)
  const [versions, setVersions] = useState([])
  const [contract, setContract] = useState(null)
  const [history, setHistory] = useState([])
  const [tab, setTab] = useState(TABS[0])

  const reload = () => {
    getBooking(id).then(setBooking).catch((error) => toast.error(error?.message))
    getActiveProposal(id)
      .then((p) => {
        setProposal(p)
        // Contract gắn với BookingVersion — lấy hợp đồng đang có (nếu đã tạo) để hiển thị đúng.
        getContractForVersion(p.id).then(setContract).catch(() => setContract(null))
      })
      .catch(() => {
        setProposal(null)
        setContract(null)
      })
    listProposalVersions(id).then(setVersions).catch(() => setVersions([]))
    getBookingHistory(id).then(setHistory).catch(() => setHistory([]))
  }

  useEffect(reload, [id])

  if (!booking) return null

  // Tạo đề xuất từ PENDING = tự nhận booking (bỏ nút "Nhận xử lý"); từ IN_CONSULTATION = tạo bản thay thế
  // sau khi nhà trường từ chối. Không cho tạo khi đang có đề xuất SENT chờ nhà trường phản hồi.
  const activeSent = proposal?.status === 'SENT'
  const canCreateProposal = (booking.status === 'PENDING' || booking.status === 'IN_CONSULTATION') && !activeSent
  // Chỉ từ chối được khi booking mới được phân, chưa bắt đầu xử lý (còn PENDING).
  const canDecline = booking.status === 'PENDING'

  const handleDecline = async () => {
    if (!window.confirm('Từ chối booking này? Booking sẽ được chuyển cho nhân viên kinh doanh kế tiếp.')) return
    try {
      await declineBooking(id)
      toast.success('Đã từ chối. Booking được chuyển cho nhân viên kinh doanh khác.')
      navigate('/sales/bookings')
    } catch (error) {
      toast.error(error?.message || 'Không thể từ chối booking.')
    }
  }

  return (
    <>
      <PageHeader
        crumbs={[{ label: 'Danh sách booking', to: '/sales/bookings' }, { label: booking.id }]}
        title={booking.tourPackageId ?? 'Booking chưa gắn gói chuyến tham quan'}
        description={`${booking.expectedStudentCount} học sinh · Ngày chuyến tham quan dự kiến ${booking.desiredTourDate}`}
        actions={
          <>
            <StatusPill status={booking.status} />
            {canDecline ? (
              <Button variant="outline" size="sm" onClick={handleDecline}>
                Từ chối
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
                <Calendar size={13} /> Thông tin chuyến tham quan
              </p>
              <div className="mt-3 space-y-2 text-sm text-neutral-700">
                <p>
                  Khối lớp: <span className="font-medium">{booking.targetGrade}</span>
                </p>
                <p>
                  Ngày chuyến tham quan dự kiến: <span className="font-medium">{booking.desiredTourDate}</span>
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
          <div className="space-y-4">
            {canCreateProposal ? (
              <Card>
                <div className="flex flex-wrap items-center justify-between gap-3">
                  <div>
                    <p className="text-sm font-semibold text-neutral-900">
                      {versions.length ? 'Đề xuất trước đã bị từ chối' : 'Chưa có đề xuất'}
                    </p>
                    <p className="mt-1 text-xs text-neutral-400">
                      {versions.length
                        ? 'Điều chỉnh theo phản hồi của nhà trường và gửi lại phiên bản mới.'
                        : booking.status === 'PENDING'
                          ? 'Tạo đề xuất đồng nghĩa với việc bạn nhận xử lý booking này.'
                          : 'Tạo đề xuất/báo giá để gửi cho nhà trường sau khi tư vấn xong.'}
                    </p>
                  </div>
                  <Button icon={<Plus size={15} />} to={`/sales/bookings/${booking.id}/proposal/new`}>
                    {versions.length ? 'Tạo đề xuất mới' : 'Tạo đề xuất'}
                  </Button>
                </div>
              </Card>
            ) : null}

            {versions.length ? (
              <ProposalVersionsCard versions={versions} />
            ) : !canCreateProposal ? (
              <Card>
                <EmptyState
                  icon={FileText}
                  title="Chưa có đề xuất nào"
                  description="Đề xuất chỉ tạo được khi booking đang chờ xử lý hoặc đang tư vấn."
                />
              </Card>
            ) : null}
          </div>
        )}

        {tab === 'Hợp đồng' && (
          <Card>
            {contract ? (
              <div className="space-y-4">
                <div className="flex items-center justify-between">
                  <div>
                    <p className="text-sm font-semibold text-neutral-900">Hợp đồng #{contract.id.slice(0, 8)}</p>
                    <p className="mt-1 text-xs text-neutral-400">
                      {contract.signedDocumentId ? 'Đã đính kèm bản đã ký' : 'Chưa đính kèm bản đã ký'}
                    </p>
                  </div>
                  <StatusPill status={contract.status} />
                </div>
                {contract.content ? (
                  <pre className="max-h-64 overflow-y-auto whitespace-pre-wrap rounded-xl border border-neutral-200 bg-neutral-50/60 p-4 text-sm text-neutral-700">
                    {contract.content}
                  </pre>
                ) : null}
                {contract.signedFileUrl ? (
                  <a
                    href={contract.signedFileUrl}
                    target="_blank"
                    rel="noreferrer"
                    className="inline-flex text-sm font-medium text-neutral-900 underline underline-offset-2"
                  >
                    Xem file đã ký (PDF)
                  </a>
                ) : null}
                {contract.status === 'DRAFT' ? (
                  <div className="flex gap-2">
                    <Button to={`/sales/bookings/${booking.id}/contract/upload`} size="sm">
                      Tiếp tục hoàn tất hợp đồng
                    </Button>
                    {contract.signedDocumentId ? (
                      <Button to={`/sales/contracts/${contract.id}/submit`} variant="outline" size="sm">
                        Hoàn tất & xác nhận
                      </Button>
                    ) : null}
                  </div>
                ) : null}
              </div>
            ) : booking.status === 'ACCEPTED' ? (
              <EmptyState
                icon={Upload}
                title="Chưa có hợp đồng"
                description="Đề xuất đã được nhà trường chấp nhận — tạo hợp đồng và đính kèm bản đã ký."
                action={<Button to={`/sales/bookings/${booking.id}/contract/upload`}>Tạo hợp đồng</Button>}
              />
            ) : (
              <EmptyState
                icon={Upload}
                title="Chưa thể tạo hợp đồng"
                description="Chỉ tạo hợp đồng sau khi đề xuất đã được nhà trường chấp nhận."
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
        <Button variant="ghost" onClick={() => navigate('/sales/bookings')}>
          Quay lại danh sách
        </Button>
      </div>
    </>
  )
}

export default BookingDetailPage
