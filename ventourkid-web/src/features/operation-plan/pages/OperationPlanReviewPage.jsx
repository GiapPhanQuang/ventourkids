import { useCallback, useEffect, useState } from 'react'
import { useNavigate, useParams } from 'react-router-dom'
import { toast } from 'sonner'

import Button from '../../../shared/components/ui/Button'
import PageHeader from '../../../shared/components/ui/PageHeader'
import StatusPill from '../../../shared/components/ui/StatusPill'
import Tabs from '../../../shared/components/ui/Tabs'
import { getOperationPlan, reviewOperationPlan } from '../api/operationPlanApi'
import { rosterApi } from '../../roster/api/rosterApi'
import { getBooking } from '../../booking/api/bookingApi'
import BookingSummaryHeader from '../../booking/components/BookingSummaryHeader'
import { STATUS_LABELS } from '../constants'
import OverviewTab from '../components/OverviewTab'
import CheckpointsTab from '../components/CheckpointsTab'
import VehiclesTab from '../components/VehiclesTab'
import GroupsTab from '../components/GroupsTab'
import StudentsTab from '../components/StudentsTab'
import PrepTasksTab from '../components/PrepTasksTab'
import ReadyCheckTab from '../components/ReadyCheckTab'

const TABS = ['Tổng quan', 'Lịch trình', 'Xe', 'Nhóm', 'Học sinh', 'Chuẩn bị', 'Sẵn sàng']

function OperationPlanReviewPage() {
  const { id } = useParams()
  const navigate = useNavigate()
  const [tab, setTab] = useState('Tổng quan')
  const [plan, setPlan] = useState(null)
  const [booking, setBooking] = useState(null)
  const [students, setStudents] = useState([])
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
        rosterApi.listStudents(detail.bookingId, { status: 'ACTIVE' }).then(setStudents).catch(() => setStudents([]))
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

  if (loading || !plan) return null

  const tabProps = { plan, booking, students, reload, canEdit: false }
  const isInReview = plan.status === 'IN_REVIEW'

  return (
    <>
      <PageHeader
        crumbs={[{ label: 'Duyệt kế hoạch vận hành', to: '/tour-manager/operation-plans' }, { label: plan.id }]}
        title="Duyệt kế hoạch vận hành"
        actions={<StatusPill status={plan.status} label={STATUS_LABELS[plan.status]} />}
      />
      <BookingSummaryHeader booking={booking} />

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
        {tab === 'Lịch trình' && <CheckpointsTab {...tabProps} />}
        {tab === 'Xe' && <VehiclesTab {...tabProps} />}
        {tab === 'Nhóm' && <GroupsTab {...tabProps} />}
        {tab === 'Học sinh' && <StudentsTab {...tabProps} />}
        {tab === 'Chuẩn bị' && <PrepTasksTab {...tabProps} />}
        {tab === 'Sẵn sàng' && <ReadyCheckTab {...tabProps} />}
      </div>
    </>
  )
}

export default OperationPlanReviewPage
