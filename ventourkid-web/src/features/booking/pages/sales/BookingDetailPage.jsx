import { useEffect, useState } from 'react'
import { Building2, Calendar, FileText, Phone, Plus, Upload, User, Users } from 'lucide-react'
import { useNavigate, useParams } from 'react-router-dom'
import { toast } from 'sonner'

import Button from '../../../../shared/components/ui/Button'
import Card from '../../../../shared/components/ui/Card'
import EmptyState from '../../../../shared/components/ui/EmptyState'
import PageHeader from '../../../../shared/components/ui/PageHeader'
import StatusPill from '../../../../shared/components/ui/StatusPill'
import Tabs from '../../../../shared/components/ui/Tabs'
import BookingSummaryHeader from '../../components/BookingSummaryHeader'
import ProposalVersionsCard from '../../components/ProposalVersionsCard'
import {
  declineBooking,
  getActiveProposal,
  getBooking,
  getBookingHistory,
  getContractForVersion,
  listProposalVersions,
  recordRejection,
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
  const [recordingReject, setRecordingReject] = useState(false)
  const [rejectReason, setRejectReason] = useState('')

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

  const isOffline = booking.channel === 'OFFLINE'
  // Tạo đề xuất từ PENDING = tự nhận booking (bỏ nút "Nhận xử lý"); từ IN_CONSULTATION = tạo bản thay thế
  // sau khi nhà trường từ chối. Không cho tạo khi đang có đề xuất SENT chờ nhà trường phản hồi.
  const activeSent = proposal?.status === 'SENT'
  const canCreateProposal = (booking.status === 'PENDING' || booking.status === 'IN_CONSULTATION') && !activeSent
  // Chỉ từ chối (chuyển round-robin) với booking ONLINE được phân — booking OFFLINE do chính sale tạo.
  const canDecline = booking.status === 'PENDING' && !isOffline
  // Kênh OFFLINE: hợp đồng tạo được ngay khi đề xuất đang chờ trường (bản ký = chấp nhận);
  // kênh ONLINE: chỉ sau khi trường bấm chấp nhận (ACCEPTED).
  const canStartContract = booking.status === 'ACCEPTED' || (isOffline && booking.status === 'PROPOSAL_SENT')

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

  const handleRecordRejection = async () => {
    if (!rejectReason.trim()) {
      toast.error('Nhập lý do trường từ chối.')
      return
    }
    try {
      await recordRejection(id, rejectReason.trim())
      toast.success('Đã ghi nhận trường từ chối đề xuất.')
      setRecordingReject(false)
      setRejectReason('')
      reload()
    } catch (error) {
      toast.error(error?.message || 'Không thể ghi nhận từ chối.')
    }
  }

  return (
    <>
      <PageHeader
        crumbs={[{ label: 'Danh sách booking', to: '/sales/bookings' }, { label: booking.id }]}
        title={booking.displayName || booking.schoolName || 'Booking chưa có tên'}
        onRefresh={reload}
        actions={
          <>
            {isOffline ? (
              <span className="inline-flex items-center rounded-full bg-amber-50 px-3 py-1 text-xs font-medium text-amber-700">
                Trường chưa dùng hệ thống
              </span>
            ) : null}
            <StatusPill status={booking.status} />
            {canDecline ? (
              <Button variant="outline" size="sm" onClick={handleDecline}>
                Từ chối
              </Button>
            ) : null}
          </>
        }
      />

      <BookingSummaryHeader booking={booking} />

      <Tabs tabs={TABS} active={tab} onChange={setTab} />

      <div className="mt-6">
        {tab === 'Thông tin' && (
          <div className="grid gap-4 sm:grid-cols-2">
            <Card>
              <p className="flex items-center gap-2 text-xs font-medium uppercase tracking-wide text-neutral-400">
                <Building2 size={13} /> Nhà trường
              </p>
              <div className="mt-3 space-y-2 text-sm text-neutral-700">
                <p>
                  Tên trường: <span className="font-medium">{booking.schoolName || '—'}</span>
                </p>
                <p>
                  Địa chỉ: <span className="font-medium">{booking.schoolAddress || '—'}</span>
                </p>
                <p>
                  SĐT trường: <span className="font-medium">{booking.schoolPhone || '—'}</span>
                </p>
                {booking.schoolEmail ? (
                  <p>
                    Email trường: <span className="font-medium">{booking.schoolEmail}</span>
                  </p>
                ) : null}
              </div>
            </Card>
            <Card>
              <p className="flex items-center gap-2 text-xs font-medium uppercase tracking-wide text-neutral-400">
                <User size={13} /> Người liên hệ / đại diện
              </p>
              <div className="mt-3 space-y-2 text-sm text-neutral-700">
                <p>
                  Họ tên: <span className="font-medium">{booking.representativeName || '—'}</span>
                </p>
                <p>
                  Chức danh: <span className="font-medium">{booking.representativePositionTitle || '—'}</span>
                </p>
                <p className="flex items-center gap-1.5">
                  <Phone size={12} className="text-neutral-400" />
                  <span className="font-medium">{booking.contactPhone || '—'}</span>
                  {booking.contactEmail ? <span className="text-neutral-400">· {booking.contactEmail}</span> : null}
                </p>
                {!booking.representativeHasAccount ? (
                  <p className="text-xs text-amber-600">Người liên hệ do sale quản lý — trường chưa dùng hệ thống.</p>
                ) : isOffline ? (
                  <p className="text-xs text-amber-600">
                    Booking OFFLINE do Sales quản lý — trường đã có tài khoản nhưng quyết định trên luồng này
                    vẫn qua Sales / hợp đồng ký (không qua portal trường).
                  </p>
                ) : null}
              </div>
            </Card>
            <Card>
              <p className="flex items-center gap-2 text-xs font-medium uppercase tracking-wide text-neutral-400">
                <Calendar size={13} /> Thông tin chuyến tham quan
              </p>
              <div className="mt-3 space-y-2 text-sm text-neutral-700">
                <p>
                  Khối lớp: <span className="font-medium">{booking.targetGrade || '—'}</span>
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
                <Users size={13} /> Số lượng & phụ trách
              </p>
              <div className="mt-3 space-y-2 text-sm text-neutral-700">
                <p>
                  Số học sinh dự kiến: <span className="font-medium">{booking.expectedStudentCount}</span>
                </p>
                <p>
                  NV kinh doanh phụ trách: <span className="font-medium">{booking.salesStaffName || 'Chưa phân'}</span>
                </p>
                <p>
                  Kênh:{' '}
                  <span className="font-medium">
                    {booking.channel === 'OFFLINE'
                      ? booking.representativeHasAccount
                        ? 'Sales quản lý (OFFLINE) — trường đã có tài khoản'
                        : 'Sales quản lý (OFFLINE) — trường chưa dùng hệ thống'
                      : 'Trực tuyến (ONLINE)'}
                  </span>
                </p>
              </div>
            </Card>
          </div>
        )}

        {tab === 'Đề xuất' && (
          <div className="space-y-4">
            {isOffline && booking.status === 'PROPOSAL_SENT' && activeSent ? (
              <Card>
                <p className="text-sm font-semibold text-neutral-900">Trường phản hồi thế nào?</p>
                <p className="mt-1 text-xs text-neutral-400">
                  Trường đồng ý → chuyển sang tạo hợp đồng: bản ký + đóng dấu chính là xác nhận chấp nhận.
                  Trường từ chối → ghi nhận kèm lý do để tạo đề xuất mới.
                </p>
                {!recordingReject ? (
                  <div className="mt-3 flex flex-wrap gap-2">
                    <Button size="sm" onClick={() => setTab('Hợp đồng')}>
                      Trường đồng ý — tạo hợp đồng
                    </Button>
                    <Button variant="outline" size="sm" onClick={() => setRecordingReject(true)}>
                      Ghi nhận trường từ chối
                    </Button>
                  </div>
                ) : (
                  <div className="mt-3">
                    <textarea
                      rows={3}
                      value={rejectReason}
                      onChange={(e) => setRejectReason(e.target.value)}
                      placeholder="Lý do trường từ chối (bắt buộc) — vd: giá vượt ngân sách, muốn đổi lịch trình..."
                      className="w-full rounded-xl border border-neutral-200 px-4 py-2.5 text-sm outline-none"
                    />
                    <div className="mt-2 flex gap-2">
                      <Button variant="danger" size="sm" onClick={handleRecordRejection}>
                        Xác nhận ghi nhận từ chối
                      </Button>
                      <Button variant="ghost" size="sm" onClick={() => setRecordingReject(false)}>
                        Huỷ
                      </Button>
                    </div>
                  </div>
                )}
              </Card>
            ) : null}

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
                {contract.status !== 'SIGNED' ? (
                  <div className="flex gap-2">
                    <Button to={`/sales/bookings/${booking.id}/contract/upload`} size="sm">
                      Tiếp tục hoàn tất hợp đồng
                    </Button>
                  </div>
                ) : booking.status === 'CONFIRMED' ? (
                  <div className="space-y-3 rounded-xl border border-emerald-200 bg-emerald-50 px-4 py-3">
                    <p className="text-sm font-semibold text-emerald-900">
                      Chuyến đi đã được xác nhận
                    </p>
                    <p className="text-xs leading-relaxed text-emerald-800">
                      Booking ở trạng thái{' '}
                      <span className="font-semibold">đã xác nhận chuyến tham quan</span>. Kế hoạch vận hành đã được
                      tạo — operator sẽ tiếp nhận để lập kế hoạch / chuẩn bị chuyến.
                    </p>
                    <Button to={`/sales/contracts/${contract.id}/submit`} size="sm" variant="outline">
                      Xem trạng thái xác nhận
                    </Button>
                  </div>
                ) : (
                  <div className="flex gap-2">
                    <Button to={`/sales/contracts/${contract.id}/submit`} size="sm">
                      Hoàn tất & xác nhận chuyến tham quan
                    </Button>
                  </div>
                )}
              </div>
            ) : canStartContract ? (
              <EmptyState
                icon={Upload}
                title="Chưa có hợp đồng"
                description={
                  isOffline && booking.status === 'PROPOSAL_SENT'
                    ? 'Trường đồng ý qua điện thoại/email? Upload bản hợp đồng đã ký — đó chính là xác nhận chấp nhận đề xuất.'
                    : 'Đề xuất đã được nhà trường chấp nhận — upload bản hợp đồng đã ký để xác nhận chuyến.'
                }
                action={<Button to={`/sales/bookings/${booking.id}/contract/upload`}>Upload hợp đồng đã ký</Button>}
              />
            ) : (
              <EmptyState
                icon={Upload}
                title="Chưa thể upload hợp đồng"
                description="Chỉ upload hợp đồng sau khi đề xuất đã được nhà trường chấp nhận (hoặc đã gửi đề xuất, với trường chưa dùng hệ thống)."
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
