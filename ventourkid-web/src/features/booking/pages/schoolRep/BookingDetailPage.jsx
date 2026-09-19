import { useCallback, useEffect, useRef, useState } from 'react'
import { Calendar, CheckCircle2, ExternalLink, FileText, MapPin, PackageOpen, Upload, Users, XCircle, Camera, ClipboardCheck, AlertTriangle } from 'lucide-react'
import { useNavigate, useParams, useLocation } from 'react-router-dom'
import { toast } from 'sonner'

import Button from '../../../../shared/components/ui/Button'
import Card from '../../../../shared/components/ui/Card'
import EmptyState from '../../../../shared/components/ui/EmptyState'
import PageHeader from '../../../../shared/components/ui/PageHeader'
import StatusPill from '../../../../shared/components/ui/StatusPill'
import Tabs from '../../../../shared/components/ui/Tabs'
import { getPublicTourPackage } from '../../../tourpackage/api/publicTourPackageApi'
import {
  confirmOperationPlanRoster,
  getOperationPlanByBooking,
} from '../../../operation-plan/api/operationPlanApi'
import ProposalVersionsCard from '../../components/ProposalVersionsCard'
import {
  attachSignedFile,
  cancelBooking,
  getBooking,
  getContractForVersion,
  listProposalVersions,
} from '../../api/bookingApi'
import { bookingStatusLabel } from '../../constants'
import ConsentStatusPanel from '../../../operation-plan/components/ConsentStatusPanel'
import SchoolInsuranceReadOnlyPanel from '../../../operation-plan/components/SchoolInsuranceReadOnlyPanel'
import PostTourFeedbackPanel from './PostTourFeedbackPanel'
import SchoolRepPrepProgressCard from '../../components/schoolRep/SchoolRepPrepProgressCard'
import BookingProgressStepper from '../../components/BookingProgressStepper'
import TourCancellationPanel from '../../components/TourCancellationPanel'
import {
  formatCheckpointTime,
  previewCheckpoints,
  summarizePrepTasks,
} from '../../utils/schoolRepPrepUtils'
import { CHECKPOINT_KIND_LABELS } from '../../../operation-plan/constants'
import ContractRichTextEditor from '../../components/ContractRichTextEditor'

function buildTabs(hasOperationPlan) {
  const tabs = ['Thông tin', 'Đề xuất', 'Hợp đồng']
  if (hasOperationPlan) {
    // Insert after "Thông tin": kế hoạch + bảo hiểm (dễ thấy, tab riêng).
    tabs.splice(1, 0, 'Kế hoạch vận hành', 'Bảo hiểm')
  }
  tabs.push('Đánh giá sau tour')
  return tabs
}

// Khi vừa mở booking, đưa thẳng người dùng đến tab khớp với tiến độ hiện tại thay vì luôn
// mở "Thông tin" — vd. đã gửi đề xuất thì mở thẳng tab Đề xuất để phản hồi.
function resolveInitialTab(status, hasOperationPlan) {
  switch (status) {
    case 'PROPOSAL_SENT':
      return 'Đề xuất'
    case 'ACCEPTED':
    case 'CONTRACT_UPLOADED':
    case 'CONTRACT_APPROVED':
      return 'Hợp đồng'
    case 'CONFIRMED':
    case 'ONGOING':
      return hasOperationPlan ? 'Kế hoạch vận hành' : 'Thông tin'
    case 'COMPLETED':
      return 'Đánh giá sau tour'
    default:
      return 'Thông tin'
  }
}

function BookingDetailPage() {
  const { id } = useParams()
  const navigate = useNavigate()
  const location = useLocation()
  const notificationNavAt = location.state?.notificationNavAt
  const [booking, setBooking] = useState(null)
  const [tourPackage, setTourPackage] = useState(null)
  const [versions, setVersions] = useState([])
  const [contract, setContract] = useState(null)
  const [tab, setTab] = useState('Thông tin')
  const [loading, setLoading] = useState(true)
  const [uploadingContract, setUploadingContract] = useState(false)
  const [cancelling, setCancelling] = useState(false)
  const [cancelFormOpen, setCancelFormOpen] = useState(false)
  const [cancelReason, setCancelReason] = useState('')
  const [operationPlan, setOperationPlan] = useState(null)
  const [planChecked, setPlanChecked] = useState(false)
  const [confirmingRoster, setConfirmingRoster] = useState(false)
  const [refreshing, setRefreshing] = useState(false)
  // Chỉ tự động định tuyến tab một lần cho mỗi booking — tránh giật tab đang xem của người
  // dùng mỗi khi họ bấm làm mới hoặc sau khi thao tác (hủy, xác nhận sĩ số...).
  const initializedTabForRef = useRef(null)

  const reload = useCallback((mountedRef) => {
    const isMounted = () => !mountedRef || mountedRef.current
    const bookingReq = getBooking(id)
      .then(async (data) => {
        if (!isMounted()) return
        setBooking(data)
        if (data?.tourPackageId) {
          try {
            const pkg = await getPublicTourPackage(data.tourPackageId)
            if (isMounted()) setTourPackage(pkg)
          } catch {
            if (isMounted()) setTourPackage(null)
          }
        }
        // OFFLINE: still load plan for view + post-tour feedback; proposal/cancel stay blocked separately.
        if (['CONFIRMED', 'ONGOING', 'COMPLETED'].includes(data?.status)) {
          try {
            const plan = await getOperationPlanByBooking(data.id)
            if (isMounted()) setOperationPlan(plan)
          } catch {
            if (isMounted()) setOperationPlan(null)
          } finally {
            if (isMounted()) setPlanChecked(true)
          }
        } else if (isMounted()) {
          setOperationPlan(null)
          setPlanChecked(true)
        }
      })
      .catch((error) => {
        if (isMounted()) toast.error(error?.message || 'Không tải được booking.')
      })
      .finally(() => {
        if (isMounted()) setLoading(false)
      })

    const versionsReq = listProposalVersions(id)
      .then(async (vs) => {
        if (!isMounted()) return
        setVersions(vs)
        // Hợp đồng gắn với bản đề xuất đã được chấp nhận (hoặc bản mới nhất) — nhà trường xem lại bản đã ký.
        const contractVersion = vs.find((v) => v.status === 'ACCEPTED') || vs[0]
        if (contractVersion) {
          try {
            const data = await getContractForVersion(contractVersion.id)
            if (isMounted()) setContract(data)
          } catch {
            if (isMounted()) setContract(null)
          }
        }
      })
      .catch(() => {
        if (isMounted()) setVersions([])
      })

    // Không còn tải lịch sử chuyển trạng thái ở đây — tab "Lịch sử" đã bỏ, giờ chuyển trạng thái
    // xem qua BookingProgressStepper (trực quan hơn cho School Rep).
    return Promise.all([bookingReq, versionsReq])
  }, [id])

  useEffect(() => {
    initializedTabForRef.current = null
    setPlanChecked(false)
    const mountedRef = { current: true }
    reload(mountedRef)
    return () => {
      mountedRef.current = false
    }
  }, [id, reload, notificationNavAt])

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
  }, [id, reload])

  const handleRefresh = async () => {
    setRefreshing(true)
    try {
      await reload()
    } finally {
      setRefreshing(false)
    }
  }

  useEffect(() => {
    if (!booking || loading || !planChecked) return
    if (initializedTabForRef.current === booking.id) return
    initializedTabForRef.current = booking.id
    const hasOpPlan = Boolean(
      operationPlan && ['CONFIRMED', 'ONGOING', 'COMPLETED'].includes(booking.status),
    )
    setTab(resolveInitialTab(booking.status, hasOpPlan))
  }, [booking, operationPlan, loading, planChecked])

  if (loading) {
    return (
      <Card>
        <p className="text-sm text-neutral-500">Đang tải thông tin booking...</p>
      </Card>
    )
  }

  if (!booking) {
    return (
      <EmptyState
        icon={FileText}
        title="Không tải được booking"
        description="Vui lòng thử lại hoặc quay về danh sách booking của trường."
        action={<Button to="/school-rep/bookings">Quay lại danh sách</Button>}
      />
    )
  }

  const isOffline = booking.channel === 'OFFLINE'
  // ADR-ALT-02: OFFLINE — accept via signed contract / reject via Sales proxy, not school web.
  const canReviewProposal = !isOffline && booking.status === 'PROPOSAL_SENT'
  // ADR-ALT-01: OFFLINE bookings are sales-owned — school cannot cancel on portal.
  const canCancel = !isOffline && ['DRAFT', 'PENDING', 'IN_CONSULTATION'].includes(booking.status)
  const acceptedVersion = versions.find((v) => v.status === 'ACCEPTED') || versions[0]
  const canUploadSignedContract = ['DRAFT', 'PENDING_REVIEW', 'APPROVED_FOR_SIGNING'].includes(contract?.status)

  const handleSignedContractUpload = async (event) => {
    const file = event.target.files?.[0]
    event.target.value = ''
    if (!file || !contract) return
    setUploadingContract(true)
    try {
      const updated = await attachSignedFile(contract.id, file)
      setContract(updated)
      toast.success('Đã upload hợp đồng đã ký.')
    } catch (error) {
      toast.error(error?.message || 'Không thể upload hợp đồng đã ký.')
    } finally {
      setUploadingContract(false)
    }
  }

  const handleCancel = async () => {
    const reason = cancelReason.trim()
    if (!reason) {
      toast.error('Nhập lý do hủy booking.')
      return
    }
    setCancelling(true)
    try {
      const updated = await cancelBooking(booking.id, reason)
      setBooking(updated)
      setCancelFormOpen(false)
      setCancelReason('')
      toast.success('Đã hủy booking.')
    } catch (error) {
      toast.error(error?.message || 'Không thể hủy booking.')
    } finally {
      setCancelling(false)
    }
  }

  const handleConfirmRoster = async () => {
    if (!operationPlan?.id) return
    setConfirmingRoster(true)
    try {
      const updated = await confirmOperationPlanRoster(operationPlan.id)
      setOperationPlan(updated)
      toast.success('Đã xác nhận sĩ số cuối cho chuyến đi.')
    } catch (error) {
      toast.error(error?.message || 'Không thể xác nhận sĩ số.')
    } finally {
      setConfirmingRoster(false)
    }
  }

  const canConfirmRoster =
    booking.channel !== 'OFFLINE' &&
    booking.status === 'CONFIRMED' &&
    operationPlan &&
    !operationPlan.schoolRosterConfirmedAt &&
    (operationPlan.activeStudentCount ?? 0) > 0

  const rosterConfirmBlockedEmpty =
    booking.channel !== 'OFFLINE' &&
    booking.status === 'CONFIRMED' &&
    operationPlan &&
    !operationPlan.schoolRosterConfirmedAt &&
    (operationPlan.activeStudentCount ?? 0) <= 0

  const hasOperationPlan = Boolean(
    operationPlan && ['CONFIRMED', 'ONGOING', 'COMPLETED'].includes(booking.status),
  )
  const tabs = buildTabs(hasOperationPlan)
  const planPrepPreview = summarizePrepTasks(operationPlan?.prepTasks)
  const planCheckpointPreview = previewCheckpoints(operationPlan?.checkpoints, 3)

  return (
    <>
      <PageHeader
        crumbs={[{ label: 'Danh sách booking', to: '/school-rep/bookings' }, { label: booking.id }]}
        title={tourPackage?.name || booking.displayName || 'Booking chưa gắn gói chuyến tham quan'}
        description={`${booking.schoolName || 'Nhà trường'} · ${booking.expectedStudentCount} HS / ${booking.expectedTeacherCount ?? 0} GV / ${booking.expectedParentCount ?? 0} PH · Ngày chuyến tham quan dự kiến ${booking.desiredTourDate}`}
        onRefresh={handleRefresh}
        refreshing={refreshing}
        actions={
          <>
            <StatusPill status={booking.status} label={bookingStatusLabel(booking.status)} />
            {canConfirmRoster ? (
              <Button
                size="sm"
                icon={<CheckCircle2 size={14} />}
                disabled={confirmingRoster}
                onClick={handleConfirmRoster}
              >
                {confirmingRoster ? 'Đang xác nhận…' : 'Xác nhận sĩ số'}
              </Button>
            ) : null}
            {rosterConfirmBlockedEmpty ? (
              <Button
                size="sm"
                icon={<CheckCircle2 size={14} />}
                disabled
                title="Cần Ops/Sales import danh sách học sinh trước khi xác nhận sĩ số"
              >
                Xác nhận sĩ số
              </Button>
            ) : null}
            {canCancel ? (
              <Button
                variant="outline"
                size="sm"
                icon={<XCircle size={14} />}
                disabled={cancelling}
                onClick={() => setCancelFormOpen(true)}
              >
                Hủy booking
              </Button>
            ) : null}
          </>
        }
      />

      {cancelFormOpen && canCancel ? (
        <Card className="mb-5 border-rose-200 bg-rose-50/50">
          <p className="text-sm font-semibold text-rose-950">Hủy yêu cầu booking</p>
          <p className="mt-1 text-xs leading-relaxed text-rose-800">
            Booking sẽ chuyển sang trạng thái đã hủy. Lý do được lưu trong lịch sử booking.
          </p>
          <label className="mt-3 block text-xs font-medium text-slate-600">
            Lý do hủy <span className="text-rose-600">*</span>
            <textarea
              rows={3}
              autoFocus
              value={cancelReason}
              onChange={(event) => setCancelReason(event.target.value)}
              placeholder="VD: trường đổi kế hoạch năm học, không thể tổ chức đúng lịch…"
              className="mt-1 w-full rounded-lg border border-slate-200 bg-white px-3 py-2 text-sm text-slate-800 outline-none focus:border-rose-300 focus:ring-2 focus:ring-rose-100"
            />
          </label>
          <div className="mt-4 flex flex-wrap gap-2">
            <Button variant="danger" size="sm" disabled={cancelling} onClick={handleCancel}>
              {cancelling ? 'Đang hủy…' : 'Xác nhận hủy booking'}
            </Button>
            <Button
              variant="ghost"
              size="sm"
              disabled={cancelling}
              onClick={() => {
                setCancelFormOpen(false)
                setCancelReason('')
              }}
            >
              Quay lại
            </Button>
          </div>
        </Card>
      ) : null}

      <BookingProgressStepper status={booking.status} isSchoolView isOffline={isOffline} />

      {!isOffline && ['ACCEPTED', 'CONFIRMED'].includes(booking.status) ? (
        <TourCancellationPanel
          booking={booking}
          mode="school"
          onDone={async () => {
            try {
              const updated = await getBooking(booking.id)
              setBooking(updated)
            } catch {
              /* ignore */
            }
          }}
        />
      ) : null}

      {operationPlan?.rosterLockedAt ? (
        <ConsentStatusPanel plan={operationPlan} schoolView />
      ) : null}

      {operationPlan?.id && ['CONFIRMED', 'ONGOING', 'COMPLETED'].includes(booking.status) ? (
        <Card className="mt-4">
          <p className="text-xs font-medium uppercase tracking-wide text-neutral-400">Giám sát chuyến đi</p>
          <p className="mt-1 text-sm text-neutral-600">
            Xem vị trí điện thoại HDV (kèm checkpoint), ảnh đã duyệt, lịch sử điểm danh và sự cố.
          </p>
          <div className="mt-3 flex flex-wrap gap-2">
            <Button
              size="sm"
              variant="outline"
              icon={<MapPin size={14} />}
              onClick={() => navigate(`/tracking?operationPlanId=${operationPlan.id}`)}
            >
              Theo dõi HDV
            </Button>
            <Button
              size="sm"
              variant="outline"
              icon={<Camera size={14} />}
              onClick={() => navigate(`/school-rep/tours/${operationPlan.id}/media`)}
            >
              Ảnh tour
            </Button>
            <Button
              size="sm"
              variant="outline"
              icon={<ClipboardCheck size={14} />}
              onClick={() => navigate(`/attendance/history/${operationPlan.id}`)}
            >
              Điểm danh
            </Button>
            <Button
              size="sm"
              variant="outline"
              icon={<AlertTriangle size={14} />}
              onClick={() => navigate(`/school-rep/incidents?tourId=${operationPlan.id}`)}
            >
              Sự cố
            </Button>
          </div>
        </Card>
      ) : null}

      <Tabs tabs={tabs} active={tab} onChange={setTab} />

      <div className="mt-6">
        {tab === 'Thông tin' && (
          <div className="grid gap-4 sm:grid-cols-2">
            {hasOperationPlan ? (
              <SchoolRepPrepProgressCard plan={operationPlan} bookingId={booking.id} />
            ) : null}
            <Card>
              <p className="flex items-center gap-2 text-xs font-medium uppercase tracking-wide text-neutral-400">
                <PackageOpen size={13} /> Gói chuyến tham quan
              </p>
              <div className="mt-3 space-y-2 text-sm text-neutral-700">
                <p>
                  Tên gói: <span className="font-medium">{tourPackage?.name || 'Chưa chọn gói cụ thể'}</span>
                </p>
                {booking.salesStaffName ? (
                  <p>
                    Sales phụ trách: <span className="font-medium">{booking.salesStaffName}</span>
                  </p>
                ) : null}
                {isOffline ? (
                  <p className="rounded-lg bg-amber-50 px-3 py-2 text-xs text-amber-800">
                    Booking do Sales quản lý (OFFLINE). Quyết định đề xuất và hủy yêu cầu thực hiện qua
                    Sales / hợp đồng ký — không thao tác trên portal trường.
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
                  Ngày chuyến tham quan dự kiến: <span className="font-medium">{booking.desiredTourDate}</span>
                </p>
                <p>
                  Khối lớp: <span className="font-medium">{booking.targetGrade}</span>
                </p>
              </div>
            </Card>
            <Card className="sm:col-span-2">
              <p className="flex items-center gap-2 text-xs font-medium uppercase tracking-wide text-neutral-400">
                <Users size={13} /> Số lượng
              </p>
              <div className="mt-4 grid grid-cols-2 gap-3 sm:grid-cols-3">
                <div className="rounded-xl border border-neutral-200 bg-neutral-50 p-3 transition-colors hover:border-neutral-300">
                  <p className="text-xs font-medium text-neutral-500">Học sinh</p>
                  <p className="mt-1 text-lg font-semibold text-neutral-900">{booking.expectedStudentCount}</p>
                </div>
                <div className="rounded-xl border border-neutral-200 bg-neutral-50 p-3 transition-colors hover:border-neutral-300">
                  <p className="text-xs font-medium text-neutral-500">Giáo viên</p>
                  <p className="mt-1 text-lg font-semibold text-neutral-900">{booking.expectedTeacherCount}</p>
                </div>
                <div className="rounded-xl border border-neutral-200 bg-neutral-50 p-3 transition-colors hover:border-neutral-300">
                  <p className="text-xs font-medium text-neutral-500">Phụ huynh</p>
                  <p className="mt-1 text-lg font-semibold text-neutral-900">{booking.expectedParentCount}</p>
                </div>
              </div>
              <div className="mt-4 space-y-2 text-sm text-neutral-700">
                {operationPlan?.schoolRosterConfirmedAt ? (
                  <p className="text-emerald-700">
                    Đã xác nhận sĩ số lúc{' '}
                    {new Date(operationPlan.schoolRosterConfirmedAt).toLocaleString('vi-VN')}
                    {operationPlan.rosterLockedAt ? ' · Ops đã chốt danh sách' : ' · chờ Ops chốt danh sách'}
                  </p>
                ) : canConfirmRoster ? (
                  <p className="text-amber-700">
                    Danh sách đã có {operationPlan.activeStudentCount} học sinh — hãy bấm &quot;Xác nhận sĩ số&quot; khi đã kiểm tra.
                  </p>
                ) : rosterConfirmBlockedEmpty ? (
                  <p className="text-amber-700">
                    Chưa import danh sách học sinh — chỉ xác nhận sĩ số sau khi Ops/Sales đã import roster.
                  </p>
                ) : null}
                {operationPlan && booking.channel !== 'OFFLINE' ? (
                  <p className="text-neutral-500">
                    Đồng thuận khuôn mặt: Ops gửi link cho phụ huynh trên tab Đồng thuận; hết hạn chưa phản hồi thì hệ thống tự từ chối khuôn mặt.
                  </p>
                ) : null}
              </div>
            </Card>
          </div>
        )}

        {tab === 'Kế hoạch vận hành' && hasOperationPlan ? (
          <div className="space-y-4">
            <SchoolRepPrepProgressCard plan={operationPlan} bookingId={booking.id} compact />
            <Card>
              <p className="text-sm font-semibold text-neutral-900">Xem trước kế hoạch</p>
              <p className="mt-1 text-xs text-neutral-400">
                Tóm tắt nhanh — mở trang chi tiết để xem phân xe, hạng mục hiện trường và toàn bộ lịch trình.
              </p>

              <div className="mt-4 grid gap-3 sm:grid-cols-3">
                <div className="rounded-lg bg-neutral-50 px-3 py-2.5">
                  <p className="text-[11px] font-medium uppercase tracking-wide text-neutral-400">Điểm dừng</p>
                  <p className="mt-1 text-lg font-semibold text-neutral-900">
                    {operationPlan.checkpoints?.length || 0}
                  </p>
                </div>
                <div className="rounded-lg bg-neutral-50 px-3 py-2.5">
                  <p className="text-[11px] font-medium uppercase tracking-wide text-neutral-400">Xe</p>
                  <p className="mt-1 text-lg font-semibold text-neutral-900">
                    {operationPlan.vehicles?.length || 0}
                  </p>
                </div>
                <div className="rounded-lg bg-neutral-50 px-3 py-2.5">
                  <p className="text-[11px] font-medium uppercase tracking-wide text-neutral-400">Chuẩn bị</p>
                  <p className="mt-1 text-lg font-semibold text-neutral-900">
                    {planPrepPreview.percent}%
                  </p>
                </div>
              </div>

              {planCheckpointPreview.length > 0 ? (
                <div className="mt-4 space-y-2.5 border-t border-neutral-100 pt-4">
                  <p className="text-xs font-medium uppercase tracking-wide text-neutral-400">
                    Checkpoints đầu
                  </p>
                  {planCheckpointPreview.map((cp) => (
                    <div key={cp.id} className="flex gap-3 text-sm">
                      <span className="flex h-6 min-w-14 shrink-0 items-center justify-center rounded-full bg-neutral-100 px-2 text-xs font-semibold text-neutral-600">
                        {formatCheckpointTime(cp)}
                      </span>
                      <div>
                        <p className="font-medium text-neutral-800">
                          {cp.activityName || cp.name || CHECKPOINT_KIND_LABELS[cp.kind] || cp.kind}
                        </p>
                        {cp.destinationName ? (
                          <p className="text-xs text-neutral-400">{cp.destinationName}</p>
                        ) : null}
                      </div>
                    </div>
                  ))}
                  {(operationPlan.checkpoints?.length || 0) > 3 ? (
                    <p className="text-xs text-neutral-400">
                      +{(operationPlan.checkpoints.length || 0) - 3} điểm dừng khác trên trang chi tiết
                    </p>
                  ) : null}
                </div>
              ) : (
                <p className="mt-4 text-sm text-neutral-500">Chưa có checkpoint trên kế hoạch.</p>
              )}

              <div className="mt-4">
                <Button to={`/school-rep/bookings/${booking.id}/plan`}>Xem chi tiết đầy đủ</Button>
              </div>
            </Card>
          </div>
        ) : null}

        {tab === 'Bảo hiểm' ? (
          hasOperationPlan && operationPlan?.id ? (
            <SchoolInsuranceReadOnlyPanel planId={operationPlan.id} />
          ) : (
            <Card>
              <EmptyState
                icon={FileText}
                title="Chưa có kế hoạch vận hành"
                description="Hồ sơ bảo hiểm sẽ hiện ở đây sau khi đội vận hành tạo kế hoạch và tải file lên."
              />
            </Card>
          )
        ) : null}

        {tab === 'Đề xuất' && (
          <div className="space-y-4">
            {canReviewProposal ? (
              <Card>
                <div className="flex flex-wrap items-center justify-between gap-3">
                  <div>
                    <p className="text-sm font-semibold text-neutral-900">Có đề xuất mới cần phản hồi</p>
                    <p className="mt-1 text-xs text-neutral-400">
                      Xem chi tiết đề xuất và chấp nhận hoặc từ chối để Sales tiếp tục.
                    </p>
                  </div>
                  <Button to={`/school-rep/bookings/${booking.id}/proposal`}>Xem & phản hồi</Button>
                </div>
              </Card>
            ) : null}

            {versions.length ? (
              <ProposalVersionsCard versions={versions} />
            ) : (
              <Card>
                <EmptyState
                  icon={FileText}
                  title="Chưa có đề xuất nào"
                  description="Nhân viên kinh doanh sẽ gửi đề xuất/báo giá sau khi hoàn tất tư vấn với trường."
                />
              </Card>
            )}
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
                  <div className="overflow-hidden rounded-xl border border-neutral-200 bg-neutral-50/60">
                    <ContractRichTextEditor value={contract.content} readOnly height={640} />
                  </div>
                ) : null}
                {contract.signedFileUrl ? (
                  <div>
                    <a
                      href={contract.signedFileUrl}
                      target="_blank"
                      rel="noreferrer"
                      className="inline-flex items-center gap-1.5 text-sm font-medium text-neutral-900 underline underline-offset-2 hover:text-neutral-700"
                    >
                      Xem bản hợp đồng đã ký (PDF) <ExternalLink size={13} />
                    </a>
                    <p className="mt-1 text-xs text-neutral-400">Đường dẫn có hiệu lực 15 phút kể từ khi tải trang này.</p>
                  </div>
                ) : null}
                {canUploadSignedContract ? (
                  <div className="rounded-xl border border-neutral-200 bg-neutral-50 p-4">
                    <p className="text-sm font-semibold text-neutral-900">Upload hợp đồng đã ký</p>
                    <p className="mt-1 text-xs text-neutral-500">Chỉ nhận file PDF tối đa 10MB.</p>
                    <label className="mt-3 inline-flex cursor-pointer items-center justify-center gap-2 rounded-full bg-neutral-950 px-5 py-2.5 text-sm font-medium text-white transition-all hover:bg-neutral-800">
                      <Upload size={14} />
                      {uploadingContract ? 'Đang upload...' : 'Chọn file PDF'}
                      <input
                        type="file"
                        accept="application/pdf"
                        className="hidden"
                        disabled={uploadingContract}
                        onChange={handleSignedContractUpload}
                      />
                    </label>
                  </div>
                ) : acceptedVersion && !contract ? (
                  <p className="text-sm text-neutral-500">Hợp đồng sẽ xuất hiện sau khi Sales tạo bản hợp đồng cho đề xuất đã chấp nhận.</p>
                ) : null}
              </div>
            ) : (
              <EmptyState
                icon={FileText}
                title="Chưa có hợp đồng"
                description="Hợp đồng sẽ xuất hiện ở đây sau khi nhân viên kinh doanh soạn và đính kèm bản đã ký."
              />
            )}
          </Card>
        )}


        {tab === 'Đánh giá sau tour' && (
          <PostTourFeedbackPanel planId={operationPlan?.id} bookingStatus={booking.status} />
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
