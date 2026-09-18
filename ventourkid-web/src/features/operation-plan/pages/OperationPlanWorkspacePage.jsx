import { lazy, Suspense, useCallback, useEffect, useMemo, useState } from 'react'
import { Link, useNavigate, useParams, useSearchParams } from 'react-router-dom'
import { toast } from 'sonner'
import { FileText, Flag, Image as ImageIcon, Play } from 'lucide-react'

import Button from '../../../shared/components/ui/Button'
import InlineSpinner from '../../../shared/components/ui/InlineSpinner'
import PageHeader from '../../../shared/components/ui/PageHeader'
import StatusPill from '../../../shared/components/ui/StatusPill'
import { useAuthStore } from '../../auth/store/authStore'
import { hasAnyPermission, PERMISSIONS } from '../../auth/accessControl'
import {
  getOperationPlan,
  getOperationPlanReadyCheck,
  startOperationPlan,
  submitOperationPlanForReview,
} from '../api/operationPlanApi'
import { rosterApi } from '../../roster/api/rosterApi'
import { getBooking, getActiveProposal } from '../../booking/api/bookingApi'
import BookingSummaryHeader from '../../booking/components/BookingSummaryHeader'
import {
  bookingRequiresPhoneProxy,
  isOfflineBooking,
  phoneProxyAttestationCopy,
} from '../../booking/utils/bookingChannel'
import { STATUS_LABELS } from '../constants'
import {
  formatImportedVsContracted,
  resolveContractedStudentCount,
  rosterCountDiffers,
} from '../utils/rosterContractCount'
import ProgressHubTab from '../components/ProgressHubTab'
import ContractDrawer from '../components/ContractDrawer'
import OpPlanAlertBanner from '../components/OpPlanAlertBanner'
import OpPlanPhaseNav from '../components/OpPlanPhaseNav'
import OpPlanWorkflowStepper from '../components/OpPlanWorkflowStepper'
import { OpPlanPageSkeleton, OpPlanTabSkeleton } from '../components/OpPlanLoadingSkeleton'
import { buildWorkspacePhases } from '../components/opPlanUi'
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
const ClosingTab = lazy(() => import('../components/ClosingTab'))

function OperationPlanWorkspacePage() {
  const { id } = useParams()
  const navigate = useNavigate()
  const [searchParams] = useSearchParams()
  const user = useAuthStore((state) => state.user)
  const canVerifyInsurance = hasAnyPermission(user, [PERMISSIONS.OPERATIONPLAN_APPROVE])
  const canViewTourMedia = hasAnyPermission(user, [PERMISSIONS.MEDIA_VIEW])
  const [tab, setTab] = useState('Tiến độ')
  const [resourceTab, setResourceTab] = useState('vehicles')
  const [plan, setPlan] = useState(null)
  const [booking, setBooking] = useState(null)
  const [proposal, setProposal] = useState(null)
  const [accompanying, setAccompanying] = useState([])
  const [studentTotalActive, setStudentTotalActive] = useState(0)
  const [faceEnrolledCount, setFaceEnrolledCount] = useState(0)
  const [loadingBooking, setLoadingBooking] = useState(false)
  const [loadingRosterStats, setLoadingRosterStats] = useState(false)
  const [loadingAccompanying, setLoadingAccompanying] = useState(false)
  const [loading, setLoading] = useState(true)
  const [refreshing, setRefreshing] = useState(false)
  const [submitting, setSubmitting] = useState(false)
  const [submissionCheck, setSubmissionCheck] = useState(null)
  const [starting, setStarting] = useState(false)
  const [contractDrawerOpen, setContractDrawerOpen] = useState(false)

  const reload = useCallback(async () => {
    try {
      const detail = await getOperationPlan(id)
      setPlan(detail)
      if (detail.status === 'PLANNING') {
        getOperationPlanReadyCheck(id)
          .then(setSubmissionCheck)
          .catch(() => setSubmissionCheck(null))
      } else {
        setSubmissionCheck(null)
      }
      if (detail.bookingId) {
        setLoadingBooking(true)
        setLoadingRosterStats(true)
        setLoadingAccompanying(true)
        getBooking(detail.bookingId)
          .then(setBooking)
          .catch(() => setBooking(null))
          .finally(() => setLoadingBooking(false))
        getActiveProposal(detail.bookingId)
          .then(setProposal)
          .catch(() => setProposal(null))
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
      } else {
        setProposal(null)
      }
      return detail
    } catch (error) {
      toast.error(error?.message || 'Không tải được kế hoạch vận hành.')
      navigate('/operator/operation-plans')
      return null
    }
  }, [id, navigate])

  useEffect(() => {
    const tabParam = (searchParams.get('tab') || '').trim().toLowerCase()
    const resourceParam = (searchParams.get('resource') || '').trim().toLowerCase()
    if (tabParam === 'resources' || tabParam === 'tài nguyên' || tabParam === 'tai-nguyen') {
      setTab('Tài nguyên')
    } else if (tabParam === 'checkpoints' || tabParam === 'lịch trình' || tabParam === 'lich-trinh') {
      setTab('Lịch trình')
    }
    if (resourceParam === 'vehicles' || resourceParam === 'xe') {
      setResourceTab('vehicles')
    } else if (resourceParam === 'guides' || resourceParam === 'hdv') {
      setResourceTab('guides')
    }
  }, [searchParams])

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

  const handleComplete = () => {
    const closingTab = plan?.status === 'COMPLETED' ? 'Báo cáo sau tour' : 'Đóng tour'
    setTab(closingTab)
    toast.message(
      closingTab === 'Đóng tour'
        ? 'Mở tab Đóng tour — hoàn tất checklist trước khi kết thúc chuyến.'
        : 'Mở Báo cáo sau tour.',
    )
  }

  const workspacePhases = useMemo(() => {
    if (!plan) return { phases: [], all: [] }
    const importantPending = plan.prepTasks.filter((t) => t.important && t.status !== 'DONE' && t.status !== 'NOT_APPLICABLE').length
    const includeClosing = ['IN_PROGRESS', 'COMPLETED'].includes(plan.status)
    const closingLabel = plan.status === 'COMPLETED' ? 'Báo cáo sau tour' : 'Đóng tour'
    const model = buildWorkspacePhases({
      includeInsurance: Boolean(plan.rosterLockedAt),
      includeClosing,
      includeConsent: Boolean(plan.rosterLockedAt),
      closingLabel,
    })
    if (importantPending > 0) {
      model.phases = model.phases.map((phase) => ({
        ...phase,
        sections: phase.sections.map((s) =>
          s.id === 'Chuẩn bị' ? { ...s, badge: importantPending } : s,
        ),
      }))
      model.all = model.phases.flatMap((p) => p.sections)
    }
    return model
  }, [plan])

  useEffect(() => {
    if (plan?.status === 'COMPLETED' && tab === 'Đóng tour') {
      setTab('Báo cáo sau tour')
    }
  }, [plan?.status, tab])

  useEffect(() => {
    if (tab === 'Danh sách' || tab === 'Danh sách phân xe') {
      setTab('Phân xe')
    }
  }, [tab])

  if (loading || !plan) {
    return <OpPlanPageSkeleton />
  }

  const canEdit = plan.status === 'PLANNING'
  const canEditVehicles =
    canEdit || ['READY', 'IN_PROGRESS'].includes(plan.status)
  const canStart = plan.status === 'READY'
  const showClosing = ['IN_PROGRESS', 'COMPLETED'].includes(plan.status)
  const closingTab = plan.status === 'COMPLETED' ? 'Báo cáo sau tour' : 'Đóng tour'
  const showOpsLinks = ['READY', 'IN_PROGRESS', 'COMPLETED'].includes(plan.status)

  const tabProps = {
    plan,
    booking,
    proposal,
    accompanying,
    reload,
    canEdit,
    canOperate: true,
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
  const contractedStudentCount = resolveContractedStudentCount({ booking, proposal })
  const rosterHeaderCount = contractedStudentCount != null
    ? `${formatImportedVsContracted(studentTotalActive, contractedStudentCount)} học sinh (đã import / theo hợp đồng)`
    : `${studentTotalActive || 0} học sinh`
  const rosterMismatch = rosterCountDiffers(studentTotalActive, contractedStudentCount)

  return (
    <>
      <PageHeader
        crumbs={[{ label: 'Kế hoạch vận hành', to: '/operator/operation-plans' }, { label: schoolTitle }]}
        title={schoolTitle}
        description={`Ngày vận hành: ${plan.plannedDate || '—'} · ${rosterHeaderCount}${rosterMismatch ? ' ⚠ lệch sĩ số' : ''}`}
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
              <Button
                size="sm"
                onClick={handleSubmit}
                disabled={submitting || submissionCheck?.ready !== true}
                title={submissionCheck?.ready === false
                  ? 'Hoàn tất tất cả checklist bắt buộc trước khi gửi duyệt.'
                  : undefined}
              >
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
            {showClosing ? (
              <Button size="sm" icon={<Flag size={14} />} onClick={handleComplete}>
                {closingTab}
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
          {phoneProxyAttestationCopy(booking)} Chốt sĩ số trên workspace này dùng đường
          phone-proxy (checkbox xác nhận ĐT), không chờ trường bấm trên portal. Đồng thuận khuôn mặt chỉ qua link phụ huynh.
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

      {showOpsLinks ? (
        <OpPlanAlertBanner variant="ops" title="Vận hành thời gian thực">
          <span className="inline-flex flex-wrap items-center gap-x-3 gap-y-1">
            <Link className="font-medium text-blue-700 underline-offset-2 hover:underline" to={`/tracking?operationPlanId=${plan.id}`}>
              Theo dõi HDV
            </Link>
            {canViewTourMedia ? (
              <Link
                className="inline-flex items-center gap-1 font-medium text-blue-700 underline-offset-2 hover:underline"
                to={`/staff/tours/${plan.id}/media`}
              >
                <ImageIcon size={14} />
                Xem ảnh tour
              </Link>
            ) : null}
            {showClosing ? (
              <button
                type="button"
                className="inline-flex cursor-pointer items-center gap-1.5 font-medium text-blue-700 underline-offset-2 hover:underline disabled:opacity-50"
                onClick={handleComplete}
              >
                {closingTab}
              </button>
            ) : null}
          </span>
        </OpPlanAlertBanner>
      ) : null}

      <a
        href="#op-plan-main"
        className="sr-only focus:not-sr-only focus:absolute focus:left-4 focus:top-4 focus:z-50 focus:rounded-lg focus:bg-white focus:px-3 focus:py-2 focus:text-sm focus:font-semibold focus:text-blue-700 focus:shadow"
      >
        Bỏ qua điều hướng, tới nội dung
      </a>

      <div className="mt-4 space-y-4">
        <OpPlanPhaseNav model={workspacePhases} active={tab} onChange={setTab} />

        <div id="op-plan-main" className="min-w-0" role="region" aria-label={tab}>
          {tab === 'Tiến độ' && <ProgressHubTab {...tabProps} />}
          <Suspense fallback={<OpPlanTabSkeleton />}>
            {tab === 'Lịch trình' && <CheckpointsTab {...tabProps} />}
            {tab === 'Phân xe' && <VehiclesTab {...tabProps} stage="seating" />}
            {tab === 'Danh sách' && <VehiclesTab {...tabProps} stage="seating" />}
            {tab === 'Tài nguyên' && (
              <div className="space-y-6">
                <div className="flex w-full gap-1 overflow-x-auto rounded-xl border border-slate-200 bg-slate-50 p-1" role="tablist" aria-label="Tài nguyên tour">
                  {[
                    ['vehicles', 'Xe di chuyển'],
                    ['guides', 'Hướng dẫn viên'],
                  ].map(([value, label]) => (
                    <button key={value} type="button" role="tab" aria-selected={resourceTab === value}
                      onClick={() => setResourceTab(value)}
                      className={`whitespace-nowrap rounded-lg px-3 py-2 text-sm font-medium transition ${resourceTab === value ? 'bg-white text-sky-700 shadow-sm ring-1 ring-slate-200' : 'text-slate-600 hover:bg-white/70 hover:text-slate-900'}`}>
                      {label}
                    </button>
                  ))}
                </div>
                {resourceTab === 'vehicles' && (
                  <VehiclesTab
                    {...tabProps}
                    stage="resources"
                    canEdit={canEditVehicles}
                  />
                )}
                {resourceTab === 'guides' && <GuideAssignmentTab {...tabProps} />}
              </div>
            )}
            {tab === 'Lưu ý đặc biệt' && <NotesTab {...tabProps} />}
            {tab === 'Người đi kèm' && <AccompanyingTab {...tabProps} />}
            {tab === 'Chuẩn bị' && <PrepTasksTab {...tabProps} />}
            {tab === 'Bảo hiểm' && plan.rosterLockedAt && <InsuranceTab {...tabProps} />}
            {tab === 'Đồng thuận' && plan.rosterLockedAt && (
              <ConsentStatusPanel
                plan={plan}
                canDispatch={canEdit || canVerifyInsurance}
                onDispatched={reload}
              />
            )}
            {tab === 'Sẵn sàng' && <ReadyCheckTab {...tabProps} />}
            {(tab === 'Đóng tour' || tab === 'Báo cáo sau tour') && <ClosingTab {...tabProps} />}
          </Suspense>
        </div>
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
