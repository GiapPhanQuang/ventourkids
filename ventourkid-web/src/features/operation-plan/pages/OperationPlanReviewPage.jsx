import { lazy, Suspense, useCallback, useEffect, useState } from 'react'
import { useNavigate, useParams } from 'react-router-dom'
import { toast } from 'sonner'

import Button from '../../../shared/components/ui/Button'
import PageHeader from '../../../shared/components/ui/PageHeader'
import StatusPill from '../../../shared/components/ui/StatusPill'
import Tabs from '../../../shared/components/ui/Tabs'
import { useAuthStore } from '../../auth/store/authStore'
import { hasAnyPermission, PERMISSIONS } from '../../auth/accessControl'
import { getOperationPlan, reviewOperationPlan } from '../api/operationPlanApi'
import { rosterApi } from '../../roster/api/rosterApi'
import { getBooking, getActiveProposal } from '../../booking/api/bookingApi'
import BookingSummaryHeader from '../../booking/components/BookingSummaryHeader'
import { STATUS_LABELS } from '../constants'
import {
  formatImportedVsContracted,
  resolveContractedStudentCount,
} from '../utils/rosterContractCount'
import OverviewTab from '../components/OverviewTab'
import { OpPlanPageSkeleton, OpPlanTabSkeleton } from '../components/OpPlanLoadingSkeleton'
import ConsentStatusPanel from '../components/ConsentStatusPanel'

const CheckpointsTab = lazy(() => import('../components/CheckpointsTab'))
const VehiclesTab = lazy(() => import('../components/VehiclesTab'))
const GuideAssignmentTab = lazy(() => import('../components/GuideAssignmentTab'))
const AccompanyingTab = lazy(() => import('../components/AccompanyingTab'))
const NotesTab = lazy(() => import('../components/NotesTab'))
const PrepTasksTab = lazy(() => import('../components/PrepTasksTab'))
const InsuranceTab = lazy(() => import('../components/InsuranceTab'))
const ReadyCheckTab = lazy(() => import('../components/ReadyCheckTab'))

const BASE_TABS = [
  'Tổng quan',
  'Lịch trình',
  'Danh sách phân xe',
  'Hướng dẫn viên',
  'Lưu ý đặc biệt',
  'Người đi kèm',
  'Chuẩn bị',
  'Sẵn sàng',
]

function OperationPlanReviewPage() {
  const { id } = useParams()
  const navigate = useNavigate()
  const user = useAuthStore((state) => state.user)
  const canVerifyInsurance = hasAnyPermission(user, [PERMISSIONS.OPERATIONPLAN_APPROVE])
  const [tab, setTab] = useState('Tổng quan')
  const [plan, setPlan] = useState(null)
  const [booking, setBooking] = useState(null)
  const [proposal, setProposal] = useState(null)
  const [accompanying, setAccompanying] = useState([])
  const [studentTotalActive, setStudentTotalActive] = useState(0)
  const [faceEnrolledCount, setFaceEnrolledCount] = useState(0)
  const [loading, setLoading] = useState(true)
  const [returnNote, setReturnNote] = useState('')
  const [showReturnForm, setShowReturnForm] = useState(false)
  const [deciding, setDeciding] = useState(false)

  const reload = useCallback(async () => {
    try {
      const detail = await getOperationPlan(id)
      setPlan(detail)
      if (detail.bookingId) {
        getBooking(detail.bookingId).then(setBooking).catch(() => setBooking(null))
        getActiveProposal(detail.bookingId).then(setProposal).catch(() => setProposal(null))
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
        rosterApi
          .listAccompanying(detail.bookingId, { status: 'ACTIVE' })
          .then(setAccompanying)
          .catch(() => setAccompanying([]))
      } else {
        setProposal(null)
      }
    } catch (error) {
      toast.error(error?.message || 'Không tải được kế hoạch vận hành.')
      navigate('/tour-manager/operation-plans')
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

  const decide = async (approve) => {
    if (approve === false && !returnNote.trim()) {
      setShowReturnForm(true)
      return
    }
    setDeciding(true)
    try {
      await reviewOperationPlan(id, { approve, note: approve ? undefined : returnNote.trim() })
      toast.success(approve ? 'Đã duyệt kế hoạch vận hành.' : 'Đã trả lại kế hoạch cho operator.')
      setReturnNote('')
      setShowReturnForm(false)
      navigate('/tour-manager/operation-plans')
    } catch (error) {
      toast.error(error?.message || 'Thao tác không thành công.')
    } finally {
      setDeciding(false)
    }
  }

  if (loading || !plan) return <OpPlanPageSkeleton />

  const TABS = plan.rosterLockedAt ? [...BASE_TABS, 'Bảo hiểm'] : BASE_TABS
  const tabProps = {
    plan,
    booking,
    proposal,
    accompanying,
    reload,
    canEdit: false,
    canVerify: canVerifyInsurance,
    studentTotalActive,
    faceEnrolledCount,
    onStatsChange: ({ totalActive, faceEnrolledCount: enrolled }) => {
      if (totalActive != null) setStudentTotalActive(totalActive)
      if (enrolled != null) setFaceEnrolledCount(enrolled)
    },
  }
  const isInReview = plan.status === 'IN_REVIEW'
  const contractedStudentCount = resolveContractedStudentCount({ booking, proposal })
  const rosterHeaderCount =
    contractedStudentCount != null
      ? `${formatImportedVsContracted(studentTotalActive, contractedStudentCount)} học sinh (đã import / theo hợp đồng)`
      : null

  return (
    <>
      <PageHeader
        crumbs={[{ label: 'Duyệt kế hoạch vận hành', to: '/tour-manager/operation-plans' }, { label: plan.id }]}
        title="Duyệt kế hoạch vận hành"
        description={rosterHeaderCount || undefined}
        actions={<StatusPill status={plan.status} label={STATUS_LABELS[plan.status]} />}
      />
      <BookingSummaryHeader booking={booking} />
      {plan.rosterLockedAt ? <ConsentStatusPanel plan={plan} canDispatch /> : null}

      {isInReview && (
        <div className="mb-6 space-y-2">
          {showReturnForm && (
            <textarea
              value={returnNote}
              onChange={(e) => setReturnNote(e.target.value)}
              placeholder="Lý do trả lại cho operator..."
              rows={2}
              className="w-full rounded-lg border border-neutral-300 px-3 py-2 text-sm"
            />
          )}
          <div className="flex gap-2">
            <Button size="sm" onClick={() => decide(true)} disabled={deciding}>
              Duyệt
            </Button>
            <Button size="sm" variant="outline" onClick={() => decide(false)} disabled={deciding}>
              Trả lại
            </Button>
          </div>
        </div>
      )}

      <Tabs tabs={TABS} active={tab} onChange={setTab} />
      <div className="mt-6">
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
    </>
  )
}

export default OperationPlanReviewPage
