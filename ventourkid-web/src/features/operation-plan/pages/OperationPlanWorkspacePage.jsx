import { lazy, Suspense, useCallback, useEffect, useMemo, useState } from 'react'
import { Link, useNavigate, useParams } from 'react-router-dom'
import { toast } from 'sonner'
import { FileText, Flag, Play } from 'lucide-react'

import Button from '../../../shared/components/ui/Button'
import InlineSpinner from '../../../shared/components/ui/InlineSpinner'
import PageHeader from '../../../shared/components/ui/PageHeader'
import StatusPill from '../../../shared/components/ui/StatusPill'
import { useAuthStore } from '../../auth/store/authStore'
import { hasAnyPermission, PERMISSIONS } from '../../auth/accessControl'
import {
  completeOperationPlan,
  getOperationPlan,
  startOperationPlan,
  submitOperationPlanForReview,
} from '../api/operationPlanApi'
import { rosterApi } from '../../roster/api/rosterApi'
import { getBooking } from '../../booking/api/bookingApi'
import BookingSummaryHeader from '../../booking/components/BookingSummaryHeader'
import {
  bookingRequiresPhoneProxy,
  isOfflineBooking,
  phoneProxyAttestationCopy,
} from '../../booking/utils/bookingChannel'
import { STATUS_LABELS } from '../constants'
import OverviewTab from '../components/OverviewTab'
import ContractDrawer from '../components/ContractDrawer'
import OpPlanAlertBanner from '../components/OpPlanAlertBanner'
import OpPlanTabs from '../components/OpPlanTabs'
import OpPlanWorkflowStepper from '../components/OpPlanWorkflowStepper'
import { OpPlanPageSkeleton, OpPlanTabSkeleton } from '../components/OpPlanLoadingSkeleton'
import { buildWorkspaceTabs } from '../components/opPlanUi'
import ConsentStatusPanel from '../components/ConsentStatusPanel'

// Keep the first navigation focused on the overview. Each operational tool is
// downloaded only when its tab is opened, rather than blocking the workspace.
const CheckpointsTab = lazy(() => import('../components/CheckpointsTab'))
const VehiclesTab = lazy(() => import('../components/VehiclesTab'))
const GuideAssignmentTab = lazy(() => import('../components/GuideAssignmentTab'))
const AccompanyingTab = lazy(() => import('../components/AccompanyingTab'))
const NotesTab = lazy(() => import('../components/NotesTab'))
const PrepTasksTab = lazy(() => import('../components/PrepTasksTab'))
const InsuranceTab = lazy(() => import('../components/InsuranceTab'))
const ReadyCheckTab = lazy(() => import('../components/ReadyCheckTab'))

function OperationPlanWorkspacePage() {
  const { id } = useParams()
  const navigate = useNavigate()
  const user = useAuthStore((state) => state.user)
  const canVerifyInsurance = hasAnyPermission(user, [PERMISSIONS.OPERATIONPLAN_APPROVE])
  const [tab, setTab] = useState('Tổng quan')
  const [plan, setPlan] = useState(null)
  const [booking, setBooking] = useState(null)
  const [accompanying, setAccompanying] = useState([])
  const [studentTotalActive, setStudentTotalActive] = useState(0)
  const [faceEnrolledCount, setFaceEnrolledCount] = useState(0)
  const [loadingBooking, setLoadingBooking] = useState(false)
  const [loadingRosterStats, setLoadingRosterStats] = useState(false)
  const [loadingAccompanying, setLoadingAccompanying] = useState(false)
  const [loading, setLoading] = useState(true)
  const [refreshing, setRefreshing] = useState(false)
  const [submitting, setSubmitting] = useState(false)
  const [starting, setStarting] = useState(false)
  const [completing, setCompleting] = useState(false)
  const [contractDrawerOpen, setContractDrawerOpen] = useState(false)

  const reload = useCallback(async () => {
    try {
      const detail = await getOperationPlan(id)
      setPlan(detail)
      if (detail.bookingId) {
        setLoadingBooking(true)
        setLoadingRosterStats(true)
        setLoadingAccompanying(true)
        getBooking(detail.bookingId)
          .then(setBooking)
          .catch(() => setBooking(null))
          .finally(() => setLoadingBooking(false))
        rosterApi
          .listStudents(detail.bookingId, { status: 'ACTIVE', page: 0, size: 1 })
          .then((page) => {
            setStudentTotalActive(page?.totalActive ?? 0)
            setFaceEnrolledCount(page?.faceEnrolledCount ?? 0)
          })
          .catch(() => {
            setStudentTotalActive(0)
            setFaceEnrolledCount(0)
          })
          .finally(() => setLoadingRosterStats(false))
        rosterApi
          .listAccompanying(detail.bookingId, { status: 'ACTIVE' })
          .then(setAccompanying)
          .catch(() => setAccompanying([]))
          .finally(() => setLoadingAccompanying(false))
      }
      return detail
    } catch (error) {
      toast.error(error?.message || 'Không tải được kế hoạch vận hành.')
      navigate('/operator/operation-plans')
      return null
    }
  }, [id, navigate])

  useEffect(() => {
    let active = true
    async function run() {
      await reload()
      if (active) setLoading(false)
    }
    run()
    return () => {
      active = false
    }
  }, [reload])

  const handleRefresh = async () => {
    setRefreshing(true)
    await reload()
    setRefreshing(false)
  }

  const handleSubmit = async () => {
    setSubmitting(true)
    try {
      await submitOperationPlanForReview(id)
      toast.success('Đã gửi duyệt kế hoạch vận hành.')
      reload()
    } catch (error) {
      toast.error(error?.message || 'Gửi duyệt không thành công.')
    } finally {
      setSubmitting(false)
    }
  }

  const handleStart = async () => {
    setStarting(true)
    try {
      await startOperationPlan(id, { reason: 'Bắt đầu thủ công từ workspace' })
      toast.success('Đã bắt đầu chuyến đi (IN_PROGRESS).')
      reload()
    } catch (error) {
      toast.error(error?.message || 'Không bắt đầu được chuyến.')
    } finally {
      setStarting(false)
    }
  }

  const handleComplete = async () => {
    if (!window.confirm('Xác nhận hoàn tất chuyến? Trạng thái sẽ chuyển sang COMPLETED.')) return
    setCompleting(true)
    try {
      await completeOperationPlan(id, { reason: 'Hoàn tất thủ công từ workspace' })
      toast.success('Đã hoàn tất chuyến (COMPLETED).')
      reload()
    } catch (error) {
      if (
        canVerifyInsurance &&
        error?.details?.code === 'OPPLAN_REQUIRED_ATTENDANCE_INCOMPLETE'
      ) {
        const reason = window.prompt(
          'Còn điểm danh bắt buộc chưa hoàn thành. Nhập lý do manager override:',
        )
        if (reason?.trim()) {
          try {
            await completeOperationPlan(id, {
              reason: reason.trim(),
              overrideRequiredItems: true,
            })
            toast.success('Đã hoàn tất chuyến bằng manager override.')
            reload()
            return
          } catch (overrideError) {
            toast.error(overrideError?.message || 'Manager override không thành công.')
            return
          }
        }
      }
      toast.error(error?.message || 'Không hoàn tất được chuyến.')
    } finally {
      setCompleting(false)
    }
  }

  const workspaceTabs = useMemo(() => {
    if (!plan) return []
    const importantPending = plan.prepTasks.filter((t) => t.important && t.status !== 'DONE' && t.status !== 'NOT_APPLICABLE').length
    return buildWorkspaceTabs({ includeInsurance: Boolean(plan.rosterLockedAt) }).map((t) =>
      t.id === 'Chuẩn bị' && importantPending > 0 ? { ...t, badge: importantPending } : t,
    )
  }, [plan])

  if (loading || !plan) {
    return <OpPlanPageSkeleton />
  }

  const canEdit = plan.status === 'PLANNING'
  const canStart = plan.status === 'READY'
  const canComplete = plan.status === 'IN_PROGRESS'
  const showOpsLinks = ['READY', 'IN_PROGRESS', 'COMPLETED'].includes(plan.status)

  const tabProps = {
    plan,
    booking,
    accompanying,
    reload,
    canEdit,
    canVerify: canVerifyInsurance,
    canOverrideCompletion: canVerifyInsurance,
    studentTotalActive,
    faceEnrolledCount,
    loadingRosterStats,
    loadingAccompanying,
    onStatsChange: ({ totalActive, faceEnrolledCount: enrolled }) => {
      if (totalActive != null) setStudentTotalActive(totalActive)
      if (enrolled != null) setFaceEnrolledCount(enrolled)
    },
    onNavigateTab: setTab,
  }

  const schoolTitle = booking?.schoolName || plan.schoolName || 'Kế hoạch vận hành'

  return (
    <>
      <PageHeader
        crumbs={[{ label: 'Kế hoạch vận hành', to: '/operator/operation-plans' }, { label: schoolTitle }]}
        title={schoolTitle}
        description={`Ngày vận hành: ${plan.plannedDate || '—'} · ${studentTotalActive || plan.expectedStudentCount || 0} học sinh`}
        onRefresh={handleRefresh}
        refreshing={refreshing}
        actions={
          <>
            <StatusPill status={plan.status} label={STATUS_LABELS[plan.status]} />
            <Button
              size="sm"
              variant="outline"
              icon={<FileText size={14} />}
              onClick={() => setContractDrawerOpen(true)}
            >
              Hợp đồng
            </Button>
            {canEdit ? (
              <Button size="sm" onClick={handleSubmit} disabled={submitting}>
                {submitting ? (
                  <>
                    <InlineSpinner size={12} className="border-t-white" />
                    Đang gửi…
                  </>
                ) : (
                  'Gửi duyệt'
                )}
              </Button>
            ) : null}
            {canStart ? (
              <Button
                size="sm"
                icon={starting ? <InlineSpinner size={14} className="border-t-white" /> : <Play size={14} />}
                onClick={handleStart}
                disabled={starting}
              >
                {starting ? 'Đang bắt đầu…' : 'Bắt đầu chuyến'}
              </Button>
            ) : null}
            {canComplete ? (
              <Button
                size="sm"
                icon={completing ? <InlineSpinner size={14} className="border-t-white" /> : <Flag size={14} />}
                onClick={handleComplete}
                disabled={completing}
              >
                {completing ? 'Đang hoàn tất…' : 'Hoàn tất chuyến'}
              </Button>
            ) : null}
          </>
        }
      />

      <OpPlanWorkflowStepper status={plan.status} />
      {loadingBooking ? <OpPlanTabSkeleton label="Đang tải thông tin booking…" /> : <BookingSummaryHeader booking={booking} />}

      {booking && bookingRequiresPhoneProxy(booking) ? (
        <OpPlanAlertBanner
          variant="warning"
          title={
            isOfflineBooking(booking)
              ? 'Booking do Sales quản lý (OFFLINE)'
              : 'Cần xác nhận hộ qua điện thoại'
          }
        >
          {phoneProxyAttestationCopy(booking)} Chốt sĩ số và ghi ủy quyền trên workspace này dùng đường
          phone-proxy (checkbox xác nhận ĐT), không chờ trường bấm trên portal.
        </OpPlanAlertBanner>
      ) : null}

      {booking && plan.plannedDate && plan.plannedDate !== booking.desiredTourDate ? (
        <OpPlanAlertBanner variant="warning" title="Ngày vận hành đã thay đổi">
          Đã dời sang <strong>{plan.plannedDate}</strong> (khác ngày mong muốn ban đầu {booking.desiredTourDate}).
        </OpPlanAlertBanner>
      ) : null}

      {!canEdit ? (
        <OpPlanAlertBanner variant="info" title="Chế độ xem">
          Chỉ sửa khi trạng thái &quot;Đang lên kế hoạch&quot;. Việc chuẩn bị vẫn tick được; sau READY dùng thao tác vận hành bên dưới.
        </OpPlanAlertBanner>
      ) : null}

      {plan.rosterLockedAt ? <ConsentStatusPanel plan={plan} canDispatch={canEdit || canVerifyInsurance} /> : null}

      {showOpsLinks ? (
        <OpPlanAlertBanner variant="ops" title="Vận hành thời gian thực">
          <span className="inline-flex flex-wrap items-center gap-x-3 gap-y-1">
            <Link className="font-medium text-blue-700 underline-offset-2 hover:underline" to={`/tracking?operationPlanId=${plan.id}`}>
              Tracking GPS
            </Link>
            <Link className="font-medium text-blue-700 underline-offset-2 hover:underline" to={`/tours/${plan.id}/livestream`}>
              Livestream
            </Link>
            {canStart ? (
              <button
                type="button"
                className="inline-flex items-center gap-1.5 font-medium text-blue-700 underline-offset-2 hover:underline disabled:opacity-50"
                onClick={handleStart}
                disabled={starting}
              >
                {starting ? <InlineSpinner size={12} /> : null}
                {starting ? 'Đang bắt đầu…' : 'Bắt đầu chuyến'}
              </button>
            ) : null}
            {canComplete ? (
              <button
                type="button"
                className="inline-flex items-center gap-1.5 font-medium text-blue-700 underline-offset-2 hover:underline disabled:opacity-50"
                onClick={handleComplete}
                disabled={completing}
              >
                {completing ? <InlineSpinner size={12} /> : null}
                {completing ? 'Đang hoàn tất…' : 'Hoàn tất chuyến'}
              </button>
            ) : null}
          </span>
        </OpPlanAlertBanner>
      ) : null}

      <OpPlanTabs tabs={workspaceTabs} active={tab} onChange={setTab} />

      <div className="mt-6" role="tabpanel">
        {tab === 'Tổng quan' && <OverviewTab {...tabProps} />}
        <Suspense fallback={<OpPlanTabSkeleton />}>
          {tab === 'Lịch trình' && <CheckpointsTab {...tabProps} />}
          {tab === 'Danh sách phân xe' && <VehiclesTab {...tabProps} />}
          {tab === 'Hướng dẫn viên' && <GuideAssignmentTab {...tabProps} />}
          {tab === 'Lưu ý đặc biệt' && <NotesTab {...tabProps} />}
          {tab === 'Người đi kèm' && <AccompanyingTab {...tabProps} />}
          {tab === 'Chuẩn bị' && <PrepTasksTab {...tabProps} />}
          {tab === 'Bảo hiểm' && plan.rosterLockedAt && <InsuranceTab {...tabProps} />}
          {tab === 'Sẵn sàng' && <ReadyCheckTab {...tabProps} />}
        </Suspense>
      </div>

      <ContractDrawer
        open={contractDrawerOpen}
        onClose={() => setContractDrawerOpen(false)}
        bookingVersionId={plan.bookingVersionId}
      />
    </>
  )
}

export default OperationPlanWorkspacePage
