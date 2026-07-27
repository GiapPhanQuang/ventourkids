import { useCallback, useEffect, useState } from 'react'
import { Link, useNavigate, useParams } from 'react-router-dom'
import { toast } from 'sonner'
import { FileText, Flag, Play, Radio } from 'lucide-react'

import Button from '../../../shared/components/ui/Button'
import PageHeader from '../../../shared/components/ui/PageHeader'
import StatusPill from '../../../shared/components/ui/StatusPill'
import Tabs from '../../../shared/components/ui/Tabs'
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
import { STATUS_LABELS } from '../constants'
import OverviewTab from '../components/OverviewTab'
import CheckpointsTab from '../components/CheckpointsTab'
import VehiclesTab from '../components/VehiclesTab'
import GuideAssignmentTab from '../components/GuideAssignmentTab'
import StudentsTab from '../components/StudentsTab'
import AccompanyingTab from '../components/AccompanyingTab'
import NotesTab from '../components/NotesTab'
import PrepTasksTab from '../components/PrepTasksTab'
import InsuranceTab from '../components/InsuranceTab'
import ReadyCheckTab from '../components/ReadyCheckTab'
import ContractDrawer from '../components/ContractDrawer'

const BASE_TABS = [
  'Tổng quan',
  'Lịch trình',
  'Xe',
  'Hướng dẫn viên',
  'Học sinh',
  'Lưu ý đặc biệt',
  'Người đi kèm',
  'Chuẩn bị',
  'Sẵn sàng',
]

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
  const [loading, setLoading] = useState(true)
  const [submitting, setSubmitting] = useState(false)
  const [starting, setStarting] = useState(false)
  const [completing, setCompleting] = useState(false)
  const [contractDrawerOpen, setContractDrawerOpen] = useState(false)

  const reload = useCallback(async () => {
    try {
      const detail = await getOperationPlan(id)
      setPlan(detail)
      if (detail.bookingId) {
        getBooking(detail.bookingId).then(setBooking).catch(() => setBooking(null))
        rosterApi
          .listStudents(detail.bookingId, { status: 'ACTIVE', page: 0, size: 1 })
          .then((page) => setStudentTotalActive(page?.totalActive ?? 0))
          .catch(() => setStudentTotalActive(0))
        rosterApi
          .listAccompanying(detail.bookingId, { status: 'ACTIVE' })
          .then(setAccompanying)
          .catch(() => setAccompanying([]))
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
      toast.error(error?.message || 'Không hoàn tất được chuyến.')
    } finally {
      setCompleting(false)
    }
  }

  if (loading || !plan) return null

  const canEdit = plan.status === 'PLANNING'
  const canStart = plan.status === 'READY'
  const canComplete = plan.status === 'IN_PROGRESS'
  const showOpsLinks = ['READY', 'IN_PROGRESS', 'COMPLETED'].includes(plan.status)

  const TABS = plan.rosterLockedAt ? [...BASE_TABS, 'Bảo hiểm'] : BASE_TABS

  const tabProps = {
    plan,
    booking,
    accompanying,
    reload,
    canEdit,
    canVerify: canVerifyInsurance,
    studentTotalActive,
    onStatsChange: ({ totalActive }) => setStudentTotalActive(totalActive ?? 0),
  }

  return (
    <>
      <PageHeader
        crumbs={[{ label: 'Kế hoạch vận hành', to: '/operator/operation-plans' }, { label: plan.id }]}
        title="Kế hoạch vận hành"
        actions={
          <>
            <StatusPill status={plan.status} label={STATUS_LABELS[plan.status]} />
            <Button
              size="sm"
              variant="outline"
              icon={<FileText size={14} />}
              onClick={() => setContractDrawerOpen(true)}
            >
              Xem hợp đồng
            </Button>
            {canEdit ? (
              <Button size="sm" onClick={handleSubmit} disabled={submitting}>
                Gửi duyệt
              </Button>
            ) : null}
            {canStart ? (
              <Button size="sm" icon={<Play size={14} />} onClick={handleStart} disabled={starting}>
                {starting ? 'Đang bắt đầu...' : 'Bắt đầu chuyến'}
              </Button>
            ) : null}
            {canComplete ? (
              <Button size="sm" icon={<Flag size={14} />} onClick={handleComplete} disabled={completing}>
                {completing ? 'Đang hoàn tất...' : 'Hoàn tất chuyến'}
              </Button>
            ) : null}
          </>
        }
      />
      <BookingSummaryHeader booking={booking} />
      {booking && plan.plannedDate && plan.plannedDate !== booking.desiredTourDate ? (
        <p className="-mt-2 mb-4 text-sm text-amber-600">
          Ngày vận hành đã dời sang <span className="font-medium">{plan.plannedDate}</span> (khác ngày mong muốn ban đầu {booking.desiredTourDate}).
        </p>
      ) : null}
      {!canEdit ? (
        <p className="-mt-2 mb-2 text-sm text-amber-600">
          Chỉ xem nội dung kế hoạch — sửa khi trạng thái "Đang lên kế hoạch". Prep-task vẫn tick được; sau READY dùng thao tác vận hành bên dưới.
        </p>
      ) : null}
      {showOpsLinks ? (
        <div className="-mt-1 mb-4 flex flex-wrap items-center gap-2 rounded-lg border border-sky-100 bg-sky-50 px-3 py-2 text-sm text-sky-900">
          <Radio size={14} />
          <span>Vận hành:</span>
          <Link className="font-medium underline" to={`/tracking?operationPlanId=${plan.id}`}>
            Mở Tracking GPS
          </Link>
          <span className="text-sky-400">·</span>
          <Link className="font-medium underline" to={`/tours/${plan.id}/livestream`}>
            Livestream
          </Link>
          {canStart ? (
            <>
              <span className="text-sky-400">·</span>
              <button type="button" className="font-medium underline" onClick={handleStart} disabled={starting}>
                Bắt đầu chuyến (READY → IN_PROGRESS)
              </button>
            </>
          ) : null}
          {canComplete ? (
            <>
              <span className="text-sky-400">·</span>
              <button type="button" className="font-medium underline" onClick={handleComplete} disabled={completing}>
                Hoàn tất chuyến (IN_PROGRESS → COMPLETED)
              </button>
            </>
          ) : null}
        </div>
      ) : null}
      <Tabs tabs={TABS} active={tab} onChange={setTab} />
      <div className="mt-6">
        {tab === 'Tổng quan' && <OverviewTab {...tabProps} />}
        {tab === 'Lịch trình' && <CheckpointsTab {...tabProps} />}
        {tab === 'Xe' && <VehiclesTab {...tabProps} />}
        {tab === 'Hướng dẫn viên' && <GuideAssignmentTab {...tabProps} />}
        {tab === 'Học sinh' && <StudentsTab {...tabProps} />}
        {tab === 'Lưu ý đặc biệt' && <NotesTab {...tabProps} />}
        {tab === 'Người đi kèm' && <AccompanyingTab {...tabProps} />}
        {tab === 'Chuẩn bị' && <PrepTasksTab {...tabProps} />}
        {tab === 'Bảo hiểm' && plan.rosterLockedAt && <InsuranceTab {...tabProps} />}
        {tab === 'Sẵn sàng' && <ReadyCheckTab {...tabProps} />}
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
