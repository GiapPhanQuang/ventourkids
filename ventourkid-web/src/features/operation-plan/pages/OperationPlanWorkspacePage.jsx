import { useCallback, useEffect, useState } from 'react'
import { useNavigate, useParams } from 'react-router-dom'
import { toast } from 'sonner'

import Button from '../../../shared/components/ui/Button'
import PageHeader from '../../../shared/components/ui/PageHeader'
import StatusPill from '../../../shared/components/ui/StatusPill'
import Tabs from '../../../shared/components/ui/Tabs'
import { getOperationPlan, submitOperationPlanForReview } from '../api/operationPlanApi'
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

function OperationPlanWorkspacePage() {
  const { id } = useParams()
  const navigate = useNavigate()
  const [tab, setTab] = useState('Tổng quan')
  const [plan, setPlan] = useState(null)
  const [booking, setBooking] = useState(null)
  const [students, setStudents] = useState([])
  const [loading, setLoading] = useState(true)
  const [submitting, setSubmitting] = useState(false)

  const reload = useCallback(async () => {
    try {
      const detail = await getOperationPlan(id)
      setPlan(detail)
      if (detail.bookingId) {
        getBooking(detail.bookingId).then(setBooking).catch(() => setBooking(null))
        rosterApi
          .listStudents(detail.bookingId, { status: 'ACTIVE' })
          .then(setStudents)
          .catch(() => setStudents([]))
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

  if (loading || !plan) return null

  const canEdit = plan.status === 'PLANNING'

  const tabProps = { plan, booking, students, reload, canEdit }

  return (
    <>
      <PageHeader
        crumbs={[{ label: 'Kế hoạch vận hành', to: '/operator/operation-plans' }, { label: plan.id }]}
        title="Kế hoạch vận hành"
        actions={
          <>
            <StatusPill status={plan.status} label={STATUS_LABELS[plan.status]} />
            {canEdit ? (
              <Button size="sm" onClick={handleSubmit} disabled={submitting}>
                Gửi duyệt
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
        <p className="-mt-2 mb-4 text-sm text-amber-600">
          Chỉ xem — kế hoạch chỉ sửa được khi ở trạng thái "Đang lên kế hoạch".
        </p>
      ) : null}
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

export default OperationPlanWorkspacePage
