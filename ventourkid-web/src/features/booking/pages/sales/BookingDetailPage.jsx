import { useEffect, useRef, useState } from 'react'
import {
  Building2,
  Calendar,
  Clock3,
  FileSignature,
  FileText,
  Phone,
  Plus,
  Upload,
  User,
  Users,
  XCircle,
} from 'lucide-react'
import { Link, useNavigate, useParams, useLocation } from 'react-router-dom'
import { toast } from 'sonner'

import Button from '../../../../shared/components/ui/Button'
import Card from '../../../../shared/components/ui/Card'
import EmptyState from '../../../../shared/components/ui/EmptyState'
import PageHeader from '../../../../shared/components/ui/PageHeader'
import StatusPill from '../../../../shared/components/ui/StatusPill'
import BookingSummaryHeader from '../../components/BookingSummaryHeader'
import AssignSalesDialog from '../../components/AssignSalesDialog'
import DeclineBookingDialog from '../../components/DeclineBookingDialog'
import ProposalVersionsCard from '../../components/ProposalVersionsCard'
import SalesBookingTabs from '../../components/SalesBookingTabs'
import BookingProgressStepper from '../../components/BookingProgressStepper'
import { SalesBookingDetailSkeleton } from '../../components/SalesBookingSkeleton'
import { SALES_BOOKING_UI } from '../../components/salesBookingUi'
import TourCancellationPanel from '../../components/TourCancellationPanel'
import {
  claimBooking,
  getActiveProposal,
  getBooking,
  getBookingHistory,
  getContractForVersion,
  listProposalVersions,
  cancelBooking,
  recordRejection,
} from '../../api/bookingApi'
import { getOperationPlanByBooking } from '../../../operation-plan/api/operationPlanApi'
import HeadcountSettlementCard from '../../../operation-plan/components/HeadcountSettlementCard'
import { getUserRole, USER_ROLES } from '../../../auth/accessControl'
import { useAuthStore } from '../../../auth/store/authStore'
import { bookingStatusLabel } from '../../constants'
import { isSalesTransferLocked, isTerminalPlan } from '../../utils/salesAssignment'

function InfoRow({ label, children }) {
  return (
    <div className="flex flex-col gap-0.5 border-b border-slate-100 py-2.5 last:border-0 sm:flex-row sm:items-baseline sm:justify-between sm:gap-4">
      <dt className="shrink-0 text-xs font-medium text-slate-500">{label}</dt>
      <dd className="text-sm font-medium text-slate-900 sm:text-right">{children}</dd>
    </div>
  )
}

function InfoSection({ icon: Icon, title, children }) {
  return (
    <Card>
      <p className={SALES_BOOKING_UI.sectionLabel}>
        <Icon size={13} aria-hidden /> {title}
      </p>
      <dl className="mt-2">{children}</dl>
    </Card>
  )
}

const SALES_DECLINABLE_STATUSES = ['PENDING', 'IN_CONSULTATION', 'PROPOSAL_SENT']

// Khi vừa mở booking, đưa thẳng người dùng đến tab khớp với tiến độ hiện tại thay vì luôn mở
// "Thông tin" — vd. đang chờ tư vấn/đề xuất thì mở tab Đề xuất, đề xuất đã được chấp nhận thì
// mở tab Hợp đồng để tiếp tục thao tác tiếp theo.
function resolveInitialTab(status) {
  switch (status) {
    case 'PENDING':
    case 'IN_CONSULTATION':
    case 'PROPOSAL_SENT':
      return 'Đề xuất'
    case 'ACCEPTED':
    case 'CONTRACT_UPLOADED':
    case 'CONTRACT_APPROVED':
    case 'CONFIRMED':
      return 'Hợp đồng'
    default:
      return 'Thông tin'
  }
}

function BookingDetailPage() {
  const { id } = useParams()
  const navigate = useNavigate()
  const location = useLocation()
  const notificationNavAt = location.state?.notificationNavAt
  const user = useAuthStore((state) => state.user)
  const isSalesActor = getUserRole(user) === USER_ROLES.SALES_STAFF
  const canAssignSales = [USER_ROLES.TOUR_MANAGER, USER_ROLES.ADMIN].includes(getUserRole(user))
  const [booking, setBooking] = useState(null)
  const [proposal, setProposal] = useState(null)
  const [versions, setVersions] = useState([])
  const [contract, setContract] = useState(null)
  const [history, setHistory] = useState([])
  const [operationPlan, setOperationPlan] = useState(null)
  const [tab, setTab] = useState('Thông tin')
  const [recordingReject, setRecordingReject] = useState(false)
  const [rejectReason, setRejectReason] = useState('')
  const [cancellationFormOpen, setCancellationFormOpen] = useState(false)
  const [cancelling, setCancelling] = useState(false)
  const [cancellationRequester, setCancellationRequester] = useState('')
  const [cancellationChannel, setCancellationChannel] = useState('PHONE')
  const [cancellationReason, setCancellationReason] = useState('')
  const [loading, setLoading] = useState(true)
  const [refreshing, setRefreshing] = useState(false)
  const [claiming, setClaiming] = useState(false)
  const [assignOpen, setAssignOpen] = useState(false)
  const [declineOpen, setDeclineOpen] = useState(false)
  // Chỉ tự động định tuyến tab một lần cho mỗi booking — tránh giật tab đang xem của người
  // dùng mỗi khi họ bấm làm mới hoặc sau khi thao tác (nhận booking, ghi nhận từ chối, hủy hộ...).
  const initializedTabForRef = useRef(null)

  const reload = async () => {
    try {
      const b = await getBooking(id)
      setBooking(b)
      try {
        const p = await getActiveProposal(id)
        setProposal(p)
        const c = await getContractForVersion(p.id).catch(() => null)
        setContract(c)
      } catch {
        setProposal(null)
        setContract(null)
      }
      const [vers, hist, plan] = await Promise.all([
        listProposalVersions(id).catch(() => []),
        getBookingHistory(id).catch(() => []),
        getOperationPlanByBooking(id).catch(() => null),
      ])
      setVersions(vers)
      setHistory(hist)
      setOperationPlan(plan)
    } catch (error) {
      toast.error(error?.message || 'Không tải được booking.')
    }
  }

  useEffect(() => {
    initializedTabForRef.current = null
  }, [id])

  useEffect(() => {
    setLoading(true)
    reload().finally(() => setLoading(false))
  }, [id, notificationNavAt])

  useEffect(() => {
    const onNotificationsCreated = (event) => {
      const payload = event?.detail?.notification?.payload
      const bookingId = payload?.bookingId
      if (bookingId && String(bookingId) === String(id)) {
        reload()
      }
    }
    window.addEventListener('notifications-created', onNotificationsCreated)
    return () => window.removeEventListener('notifications-created', onNotificationsCreated)
  }, [id])

  useEffect(() => {
    if (loading || !booking) return
    if (initializedTabForRef.current === booking.id) return
    initializedTabForRef.current = booking.id
    setTab(resolveInitialTab(booking.status))
  }, [booking, loading])

  const handleRefresh = async () => {
    setRefreshing(true)
    try {
      await reload()
    } finally {
      setRefreshing(false)
    }
  }

  if (loading && !booking) return <SalesBookingDetailSkeleton />
  if (!booking) return null

  const isOffline = booking.channel === 'OFFLINE'
  const isUnclaimed = !booking.salesStaffProfileId && booking.status === 'PENDING'
  const activeSent = proposal?.status === 'SENT'
  const canCreateProposal =
    isSalesActor &&
    Boolean(booking.salesStaffProfileId) &&
    (booking.status === 'PENDING' || booking.status === 'IN_CONSULTATION') &&
    !activeSent
  const canDecline =
    isSalesActor &&
    Boolean(booking.salesStaffProfileId) &&
    SALES_DECLINABLE_STATUSES.includes(booking.status)
  const canCancelOnBehalf =
    isSalesActor &&
    Boolean(booking.salesStaffProfileId) &&
    ['DRAFT', 'PENDING', 'IN_CONSULTATION'].includes(booking.status)
  const canLateCancelAsManager = canAssignSales && ['ACCEPTED', 'CONFIRMED'].includes(booking.status)
  const canRequestLateCancelAsSales =
    isSalesActor &&
    Boolean(booking.salesStaffProfileId) &&
    ['ACCEPTED', 'CONFIRMED'].includes(booking.status)
  const canStartContract = booking.status === 'ACCEPTED' || (isOffline && booking.status === 'PROPOSAL_SENT')
  const terminalPlan = isTerminalPlan(booking)
  const salesLocked = isSalesTransferLocked(booking)
  const canAssignOperatorFromDetail =
    ['CONFIRMED', 'ONGOING'].includes(booking.status)
    && !booking.operatorStaffProfileId
    && !terminalPlan
  const canReassignSalesFromDetail = canAssignSales && Boolean(booking.salesStaffProfileId) && !salesLocked
  const canReassignOperatorFromDetail =
    canAssignSales
    && Boolean(booking.operationPlanId)
    && Boolean(booking.operatorStaffProfileId)
    && !terminalPlan
  const showAssignDialog =
    canAssignSales && (
      isUnclaimed
      || canAssignOperatorFromDetail
      || canReassignSalesFromDetail
      || canReassignOperatorFromDetail
      || !booking.salesStaffProfileId
    )

  const assignButtonLabel = (() => {
    if (canReassignSalesFromDetail && canReassignOperatorFromDetail) return 'Đổi'
    if (canReassignOperatorFromDetail && !canAssignOperatorFromDetail) return 'Đổi VH'
    if (booking.salesStaffProfileId && canAssignOperatorFromDetail) return 'Gán VH'
    if (canReassignSalesFromDetail) return 'Đổi sale'
    if (!booking.salesStaffProfileId) return 'Gán sale'
    return 'Gán'
  })()

  const tabs = [
    { id: 'Thông tin', icon: Building2 },
    { id: 'Đề xuất', icon: FileText, badge: versions.length || undefined },
    { id: 'Hợp đồng', icon: FileSignature, badge: contract ? 1 : undefined },
    { id: 'Lịch sử', icon: Clock3, badge: history.length || undefined },
  ]

  const handleClaim = async () => {
    setClaiming(true)
    try {
      await claimBooking(id)
      toast.success('Đã nhận booking.')
      await reload()
    } catch (error) {
      if (error?.code === 'BKG_ALREADY_CLAIMED' || error?.details?.code === 'BKG_ALREADY_CLAIMED') {
        toast.error('Booking đã có người nhận.')
        navigate('/sales/bookings')
      } else {
        toast.error(error?.message || 'Không nhận được booking.')
      }
    } finally {
      setClaiming(false)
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
      await reload()
    } catch (error) {
      toast.error(error?.message || 'Không thể ghi nhận từ chối.')
    }
  }

  const handleCancelOnBehalf = async () => {
    if (!cancellationRequester.trim() || !cancellationReason.trim()) {
      toast.error('Nhập người yêu cầu hủy và lý do hủy.')
      return
    }
    setCancelling(true)
    try {
      await cancelBooking(booking.id, {
        reason: cancellationReason.trim(),
        requestedBy: cancellationRequester.trim(),
        requestChannel: cancellationChannel,
      })
      toast.success('Đã hủy booking và lưu thông tin yêu cầu của trường.')
      setCancellationFormOpen(false)
      await reload()
    } catch (error) {
      toast.error(error?.message || 'Không thể hủy booking.')
    } finally {
      setCancelling(false)
    }
  }

  const channelLabel =
    booking.channel === 'OFFLINE'
      ? booking.representativeHasAccount
        ? 'Sales quản lý (OFFLINE) — trường đã có tài khoản'
        : 'Sales quản lý (OFFLINE) — trường chưa dùng hệ thống'
      : 'Trực tuyến (ONLINE)'

  return (
    <>
      <PageHeader
        crumbs={[{ label: 'Danh sách booking', to: '/sales/bookings' }, { label: booking.id.slice(0, 8) }]}
        title={booking.displayName || booking.schoolName || 'Booking chưa có tên'}
        description={`${booking.schoolName || '—'} · ${booking.expectedStudentCount ?? '—'} HS / ${booking.expectedTeacherCount ?? 0} GV / ${booking.expectedParentCount ?? 0} PH · Ngày đi ${booking.desiredTourDate || '—'}`}
        onRefresh={handleRefresh}
        refreshing={refreshing}
        actions={
          <>
            {isOffline ? (
              <span className="inline-flex items-center rounded-full bg-amber-50 px-3 py-1 text-xs font-medium text-amber-700">
                Trường chưa dùng hệ thống
              </span>
            ) : null}
            <StatusPill status={booking.status} label={bookingStatusLabel(booking.status)} />
            {isUnclaimed && isSalesActor ? (
              <Button size="sm" disabled={claiming} onClick={handleClaim}>
                {claiming ? 'Đang nhận…' : 'Nhận booking'}
              </Button>
            ) : null}
            {showAssignDialog ? (
              <Button size="sm" className="min-w-[5.5rem] whitespace-nowrap" onClick={() => setAssignOpen(true)}>
                {assignButtonLabel}
              </Button>
            ) : null}
            {canDecline && !salesLocked ? (
              <Button variant="outline" size="sm" onClick={() => setDeclineOpen(true)}>
                Bận / chuyển sales
              </Button>
            ) : null}
            {canCancelOnBehalf ? (
              <Button
                variant="danger"
                size="sm"
                icon={<XCircle size={15} />}
                onClick={() => setCancellationFormOpen(true)}
              >
                Hủy hộ trường
              </Button>
            ) : null}
          </>
        }
      />

      {cancellationFormOpen ? (
        <Card className="mb-5 border-rose-200 bg-rose-50/50">
          <div className="flex flex-wrap items-start justify-between gap-3">
            <div>
              <p className="text-sm font-semibold text-rose-950">Hủy booking theo yêu cầu của trường</p>
              <p className="mt-1 text-xs leading-relaxed text-rose-800">
                Thông tin này được lưu cùng lịch sử hủy booking. Không áp dụng hoàn tiền tự động.
              </p>
            </div>
            <StatusPill status={booking.status} label={bookingStatusLabel(booking.status)} />
          </div>
          <div className="mt-4 grid gap-3 sm:grid-cols-2">
            <label className={SALES_BOOKING_UI.label}>
              Người yêu cầu hủy <span className="text-rose-600">*</span>
              <input
                autoFocus
                value={cancellationRequester}
                onChange={(event) => setCancellationRequester(event.target.value)}
                placeholder="VD: Nguyễn Văn A - đại diện trường"
                className={`mt-1 ${SALES_BOOKING_UI.input}`}
              />
            </label>
            <label className={SALES_BOOKING_UI.label}>
              Kênh tiếp nhận <span className="text-rose-600">*</span>
              <select
                value={cancellationChannel}
                onChange={(event) => setCancellationChannel(event.target.value)}
                className={`mt-1 ${SALES_BOOKING_UI.input}`}
              >
                <option value="PHONE">Điện thoại</option>
                <option value="ZALO">Zalo</option>
                <option value="EMAIL">Email</option>
                <option value="IN_PERSON">Trực tiếp</option>
                <option value="OTHER">Khác</option>
              </select>
            </label>
          </div>
          <label className={`mt-3 block ${SALES_BOOKING_UI.label}`}>
            Lý do hủy <span className="text-rose-600">*</span>
            <textarea
              rows={3}
              value={cancellationReason}
              onChange={(event) => setCancellationReason(event.target.value)}
              placeholder="VD: trường đổi kế hoạch năm học, không thể tổ chức đúng lịch..."
              className={`mt-1 ${SALES_BOOKING_UI.input}`}
            />
          </label>
          <div className="mt-4 flex flex-wrap gap-2">
            <Button variant="danger" size="sm" disabled={cancelling} onClick={handleCancelOnBehalf}>
              {cancelling ? 'Đang hủy…' : 'Xác nhận hủy booking'}
            </Button>
            <Button variant="ghost" size="sm" disabled={cancelling} onClick={() => setCancellationFormOpen(false)}>
              Quay lại
            </Button>
          </div>
        </Card>
      ) : null}

      {canLateCancelAsManager ? (
        <p className="mt-2 text-xs text-slate-500">
          Duyệt yêu cầu hủy chuyến tại menu{' '}
          <Link className="font-medium text-rose-700 underline" to="/tour-manager/tour-cancellations">
            Yêu cầu hủy chuyến
          </Link>
          . Bên dưới vẫn có thể hủy trực tiếp khi không có yêu cầu từ trường/Sales.
        </p>
      ) : null}
      {canLateCancelAsManager ? (
        <TourCancellationPanel booking={booking} mode="manager" onDone={reload} />
      ) : null}
      {canRequestLateCancelAsSales ? (
        <TourCancellationPanel booking={booking} mode="sales" onDone={reload} />
      ) : null}

      <BookingSummaryHeader booking={booking} />

      <BookingProgressStepper status={booking.status} isSchoolView={false} isOffline={isOffline} />

      <SalesBookingTabs tabs={tabs} active={tab} onChange={setTab} />

      <div className="mt-6" role="tabpanel">
        {tab === 'Thông tin' && (
          <div className="grid gap-4 sm:grid-cols-2">
            <InfoSection icon={Building2} title="Nhà trường">
              <InfoRow label="Tên trường">{booking.schoolName || '—'}</InfoRow>
              <InfoRow label="Địa chỉ">{booking.schoolAddress || '—'}</InfoRow>
              <InfoRow label="SĐT trường">{booking.schoolPhone || '—'}</InfoRow>
              {booking.schoolEmail ? <InfoRow label="Email trường">{booking.schoolEmail}</InfoRow> : null}
            </InfoSection>

            <InfoSection icon={User} title="Người liên hệ / đại diện">
              <InfoRow label="Họ tên">{booking.representativeName || '—'}</InfoRow>
              <InfoRow label="Chức danh">{booking.representativePositionTitle || '—'}</InfoRow>
              <InfoRow label="Liên hệ">
                <span className="inline-flex flex-wrap items-center justify-end gap-1.5">
                  <Phone size={12} className="text-slate-400" aria-hidden />
                  {booking.contactPhone || '—'}
                  {booking.contactEmail ? <span className="font-normal text-slate-500">· {booking.contactEmail}</span> : null}
                </span>
              </InfoRow>
              {!booking.representativeHasAccount ? (
                <p className="mt-2 rounded-lg bg-amber-50 px-3 py-2 text-xs text-amber-800">
                  Người liên hệ do sale quản lý — trường chưa dùng hệ thống.
                </p>
              ) : isOffline ? (
                <p className="mt-2 rounded-lg bg-amber-50 px-3 py-2 text-xs text-amber-800">
                  Booking OFFLINE do Sales quản lý — quyết định vẫn qua Sales / hợp đồng ký (không qua portal trường).
                </p>
              ) : null}
            </InfoSection>

            <InfoSection icon={Calendar} title="Chuyến tham quan">
              <InfoRow label="Khối lớp">{booking.targetGrade || '—'}</InfoRow>
              <InfoRow label="Ngày dự kiến">{booking.desiredTourDate || '—'}</InfoRow>
              {booking.specialRequirements ? (
                <InfoRow label="Yêu cầu đặc biệt">{booking.specialRequirements}</InfoRow>
              ) : null}
            </InfoSection>

            <InfoSection icon={Users} title="Số lượng & phụ trách">
              <InfoRow label="Số học sinh dự kiến">{booking.expectedStudentCount ?? '—'}</InfoRow>
              <InfoRow label="Số giáo viên dự kiến">{booking.expectedTeacherCount ?? '—'}</InfoRow>
              <InfoRow label="Số phụ huynh dự kiến">{booking.expectedParentCount ?? '—'}</InfoRow>
              <InfoRow label="NV kinh doanh">{booking.salesStaffName || 'Chưa phân'}</InfoRow>
              <InfoRow label="Kênh">{channelLabel}</InfoRow>
            </InfoSection>
          </div>
        )}

        {tab === 'Đề xuất' && (
          <div className="space-y-4">
            {isOffline && booking.status === 'PROPOSAL_SENT' && activeSent ? (
              <Card className="border-sky-200 bg-sky-50/40">
                <p className="text-sm font-semibold text-slate-900">Trường phản hồi thế nào?</p>
                <p className="mt-1 text-xs leading-relaxed text-slate-600">
                  Trường đồng ý → tạo hợp đồng (bản ký + đóng dấu = chấp nhận). Trường từ chối → ghi nhận lý do để tạo đề
                  xuất mới.
                </p>
                {!recordingReject ? (
                  <div className="mt-4 flex flex-wrap gap-2">
                    <Button size="sm" onClick={() => setTab('Hợp đồng')}>
                      Trường đồng ý — tạo hợp đồng
                    </Button>
                    <Button variant="outline" size="sm" onClick={() => setRecordingReject(true)}>
                      Ghi nhận trường từ chối
                    </Button>
                  </div>
                ) : (
                  <div className="mt-4">
                    <label htmlFor="reject-reason" className={SALES_BOOKING_UI.label}>
                      Lý do trường từ chối
                    </label>
                    <textarea
                      id="reject-reason"
                      rows={3}
                      value={rejectReason}
                      onChange={(e) => setRejectReason(e.target.value)}
                      placeholder="Vd: giá vượt ngân sách, muốn đổi lịch trình..."
                      className={SALES_BOOKING_UI.input}
                    />
                    <div className="mt-3 flex gap-2">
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
                    <p className="text-sm font-semibold text-slate-900">
                      {versions.length ? 'Đề xuất trước đã bị từ chối' : 'Chưa có đề xuất'}
                    </p>
                    <p className="mt-1 text-xs leading-relaxed text-slate-500">
                      {versions.length
                        ? 'Điều chỉnh theo phản hồi của nhà trường và gửi lại phiên bản mới.'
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
              <EmptyState
                icon={FileText}
                title={
                  isUnclaimed
                    ? isSalesActor
                      ? 'Nhận booking trước khi tạo đề xuất'
                      : 'Chưa có sales phụ trách'
                    : 'Chưa có đề xuất nào'
                }
                description={
                  isUnclaimed
                    ? isSalesActor
                      ? 'Bấm “Nhận booking” ở trên. Sale nào nhận trước sẽ phụ trách yêu cầu này.'
                      : 'Bấm “Gán cho sales” để giao việc, hoặc chờ nhân viên kinh doanh tự nhận từ hàng đợi.'
                    : 'Đề xuất chỉ tạo được khi booking đang chờ xử lý hoặc đang tư vấn.'
                }
              />
            ) : null}
          </div>
        )}

        {tab === 'Hợp đồng' && (
          <div className="space-y-4">
          <Card>
            {contract ? (
              <div className="space-y-4">
                <div className="flex flex-wrap items-center justify-between gap-3">
                  <div>
                    <p className="text-sm font-semibold text-slate-900">Hợp đồng #{contract.id.slice(0, 8)}</p>
                    <p className="mt-1 text-xs text-slate-500">
                      {contract.signedDocumentId ? 'Đã đính kèm bản đã ký' : 'Chưa đính kèm bản đã ký'}
                    </p>
                  </div>
                  <StatusPill status={contract.status} />
                </div>
                {contract.signedFileUrl ? (
                  <a
                    href={contract.signedFileUrl}
                    target="_blank"
                    rel="noreferrer"
                    className="inline-flex cursor-pointer text-sm font-medium text-sky-800 underline underline-offset-2 transition-colors hover:text-sky-950"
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
                    <p className="text-sm font-semibold text-emerald-900">Chuyến đi đã được xác nhận</p>
                    <p className="text-xs leading-relaxed text-emerald-800">
                      Booking ở trạng thái <span className="font-semibold">đã xác nhận chuyến tham quan</span>. Kế hoạch
                      vận hành đã được tạo — operator sẽ tiếp nhận để lập kế hoạch / chuẩn bị chuyến.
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
          {operationPlan?.id ? <HeadcountSettlementCard planId={operationPlan.id} plan={operationPlan} /> : null}
          </div>
        )}

        {tab === 'Lịch sử' && (
          <Card>
            {history.length === 0 ? (
              <p className="text-sm text-slate-500">Chưa có lịch sử thay đổi trạng thái.</p>
            ) : (
              <ol className="relative space-y-0 border-l border-slate-200 pl-5">
                {history.map((h, index) => (
                  <li key={h.id} className="relative pb-5 last:pb-0">
                    <span
                      className={`absolute -left-[1.4rem] top-1.5 size-2.5 rounded-full ring-4 ring-white ${
                        index === 0 ? 'bg-sky-700' : 'bg-slate-300'
                      }`}
                      aria-hidden
                    />
                    <p className="text-sm font-medium text-slate-900">
                      {h.fromStatus
                        ? `${bookingStatusLabel(h.fromStatus)} → ${bookingStatusLabel(h.toStatus)}`
                        : `Tạo mới → ${bookingStatusLabel(h.toStatus)}`}
                    </p>
                    {h.reason ? (
                      <p className="mt-1 whitespace-pre-wrap text-sm text-slate-700">
                        Lý do: {h.reason}
                      </p>
                    ) : null}
                    <p className="mt-0.5 text-xs text-slate-500">
                      {new Date(h.occurredAt).toLocaleString('vi-VN')}
                    </p>
                  </li>
                ))}
              </ol>
            )}
          </Card>
        )}
      </div>

      <div className="mt-8 border-t border-slate-100 pt-4">
        <Button variant="ghost" onClick={() => navigate('/sales/bookings')}>
          Quay lại danh sách
        </Button>
      </div>

      <AssignSalesDialog
        open={assignOpen}
        booking={booking}
        onClose={() => setAssignOpen(false)}
        onAssigned={reload}
        allowReassignSales={canReassignSalesFromDetail}
        allowReassignOperator={canReassignOperatorFromDetail}
      />
      <DeclineBookingDialog
        open={declineOpen}
        booking={booking}
        onClose={() => setDeclineOpen(false)}
        onDeclined={() => navigate('/sales/bookings')}
      />
    </>
  )
}

export default BookingDetailPage
