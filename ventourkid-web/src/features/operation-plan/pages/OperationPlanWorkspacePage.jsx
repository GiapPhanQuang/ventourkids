import { useCallback, useEffect, useState } from 'react'
import { useNavigate, useParams } from 'react-router-dom'
import { toast } from 'sonner'
import { FileText } from 'lucide-react'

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
  const [tab, setTab] = useState('Tổng quan')
  const [plan, setPlan] = useState(null)
  const [booking, setBooking] = useState(null)
  const [students, setStudents] = useState([])
  const [accompanying, setAccompanying] = useState([])
  const [loading, setLoading] = useState(true)
  const [submitting, setSubmitting] = useState(false)
  const [contractDrawerOpen, setContractDrawerOpen] = useState(false)

  const reload = useCallback(async () => {
    try {
      const detail = await getOperationPlan(id)
      setPlan(detail)
      if (detail.bookingId) {
        getBooking(detail.bookingId).then(setBooking).catch(() => setBooking(null))
        rosterApi
          .listStudents(detail.bookingId, { status: 'ACTIVE', size: 1000 })
          .then((page) => setStudents(page?.content || []))
          .catch(() => setStudents([]))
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

  if (loading || !plan) return null

  const canEdit = plan.status === 'PLANNING'

  // Bảo hiểm (G16) chỉ nhập được sau khi roster đã chốt — lúc đó mới biết chắc sĩ số cuối để mua
  // đúng số người (2026-07-24).
  const TABS = plan.rosterLockedAt ? [...BASE_TABS, 'Bảo hiểm'] : BASE_TABS

  const tabProps = { plan, booking, students, accompanying, reload, canEdit }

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
