import { useCallback, useEffect, useMemo, useState } from 'react'
import { Bus, CheckCircle2, ClipboardList, MapPin, UserCheck } from 'lucide-react'
import { useNavigate, useParams } from 'react-router-dom'
import { toast } from 'sonner'

import Button from '../../../../shared/components/ui/Button'
import Card from '../../../../shared/components/ui/Card'
import EmptyState from '../../../../shared/components/ui/EmptyState'
import PageHeader from '../../../../shared/components/ui/PageHeader'
import StatusPill from '../../../../shared/components/ui/StatusPill'
import {
  CHECKPOINT_KIND_LABELS,
  PREP_TASK_CATEGORY_LABELS,
  PREP_TASK_STATUS_LABELS,
  STATUS_LABELS,
} from '../../../operation-plan/constants'
import {
  confirmOperationPlanRoster,
  getOperationPlanByBooking,
} from '../../../operation-plan/api/operationPlanApi'
import { getBooking } from '../../api/bookingApi'
import { formatCheckpointTime, summarizePrepTasks } from '../../utils/schoolRepPrepUtils'

function PrepTaskReadOnlyRow({ task }) {
  const done = task.status === 'DONE' || task.status === 'NOT_APPLICABLE'
  return (
    <div className="flex items-start gap-3 border-b border-neutral-100 py-3 last:border-0">
      <span
        className={`mt-0.5 flex size-5 shrink-0 items-center justify-center rounded-full text-[10px] font-bold ${
          done ? 'bg-emerald-100 text-emerald-700' : 'bg-neutral-100 text-neutral-500'
        }`}
      >
        {done ? '✓' : '·'}
      </span>
      <div className="min-w-0 flex-1">
        <p className={`text-sm font-medium ${done ? 'text-neutral-400 line-through' : 'text-neutral-900'}`}>
          {task.title}
        </p>
        <div className="mt-1 flex flex-wrap items-center gap-1.5">
          <span className="rounded-full bg-neutral-100 px-2 py-0.5 text-[11px] text-neutral-600">
            {PREP_TASK_STATUS_LABELS[task.status] || task.status}
          </span>
          {task.category ? (
            <span className="rounded-full bg-neutral-100 px-2 py-0.5 text-[11px] text-neutral-600">
              {PREP_TASK_CATEGORY_LABELS[task.category] || task.category}
            </span>
          ) : null}
          {task.important ? (
            <span className="rounded-full bg-red-50 px-2 py-0.5 text-[11px] font-medium text-red-600">Quan trọng</span>
          ) : null}
        </div>
      </div>
    </div>
  )
}

function ReviewOperationPlanPage() {
  const { id: bookingId } = useParams()
  const navigate = useNavigate()
  const [booking, setBooking] = useState(null)
  const [plan, setPlan] = useState(null)
  const [loading, setLoading] = useState(true)
  const [confirmingRoster, setConfirmingRoster] = useState(false)

  const reload = useCallback(() => {
    setLoading(true)
    Promise.all([
      getBooking(bookingId),
      getOperationPlanByBooking(bookingId).catch(() => null),
    ])
      .then(([bookingData, planData]) => {
        setBooking(bookingData)
        setPlan(planData)
      })
      .catch((error) => toast.error(error?.message || 'Không tải được kế hoạch vận hành.'))
      .finally(() => setLoading(false))
  }, [bookingId])

  useEffect(() => {
    reload()
  }, [reload])

  const checkpoints = useMemo(
    () => (plan?.checkpoints || []).slice().sort((a, b) => a.sortOrder - b.sortOrder),
    [plan?.checkpoints],
  )

  const prep = useMemo(() => summarizePrepTasks(plan?.prepTasks), [plan?.prepTasks])

  const canConfirmRoster =
    booking?.channel !== 'OFFLINE' &&
    booking?.status === 'CONFIRMED' &&
    plan &&
    !plan.schoolRosterConfirmedAt

  const handleConfirmRoster = async () => {
    if (!plan?.id) return
    setConfirmingRoster(true)
    try {
      const updated = await confirmOperationPlanRoster(plan.id)
      setPlan(updated)
      toast.success('Đã xác nhận sĩ số cuối cho chuyến đi.')
    } catch (error) {
      toast.error(error?.message || 'Không thể xác nhận sĩ số.')
    } finally {
      setConfirmingRoster(false)
    }
  }

  if (loading) {
    return (
      <Card>
        <p className="text-sm text-neutral-500">Đang tải kế hoạch vận hành…</p>
      </Card>
    )
  }

  if (!plan) {
    return (
      <>
        <PageHeader
          crumbs={[
            { label: 'Danh sách booking', to: '/school-rep/bookings' },
            { label: bookingId, to: `/school-rep/bookings/${bookingId}` },
            { label: 'Kế hoạch vận hành' },
          ]}
          title="Kế hoạch vận hành"
          description="Chưa có kế hoạch vận hành cho booking này."
        />
        <EmptyState
          icon={MapPin}
          title="Chưa có kế hoạch vận hành"
          description="Kế hoạch sẽ xuất hiện sau khi booking được xác nhận và đội vận hành lên kế hoạch."
          action={<Button to={`/school-rep/bookings/${bookingId}`}>Quay lại booking</Button>}
        />
      </>
    )
  }

  return (
    <>
      <PageHeader
        crumbs={[
          { label: 'Danh sách booking', to: '/school-rep/bookings' },
          { label: bookingId, to: `/school-rep/bookings/${bookingId}` },
          { label: 'Kế hoạch vận hành' },
        ]}
        title={`Kế hoạch vận hành #${plan.id.slice(0, 8)}`}
        description={`${booking?.displayName || booking?.schoolName || 'Booking'} · Ngày tour ${plan.plannedDate || booking?.desiredTourDate || '—'}`}
        onRefresh={reload}
        refreshing={loading}
        actions={
          <>
            <StatusPill status={plan.status} label={STATUS_LABELS[plan.status] || plan.status} />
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
          </>
        }
      />

      <div className="mb-6 grid gap-4 sm:grid-cols-3">
        <Card>
          <p className="text-xs font-medium uppercase tracking-wide text-neutral-400">Việc chuẩn bị</p>
          <p className="mt-2 text-2xl font-semibold text-neutral-900">
            {prep.done}/{prep.total}
          </p>
          <p className="mt-1 text-xs text-neutral-500">{prep.percent}% hoàn thành</p>
        </Card>
        <Card>
          <p className="text-xs font-medium uppercase tracking-wide text-neutral-400">Việc quan trọng</p>
          <p className="mt-2 text-2xl font-semibold text-neutral-900">
            {prep.importantDone}/{prep.importantTotal}
          </p>
          <p className="mt-1 text-xs text-neutral-500">
            {prep.importantPending > 0 ? `${prep.importantPending} việc còn lại` : 'Đã xong việc quan trọng'}
          </p>
        </Card>
        <Card>
          <p className="text-xs font-medium uppercase tracking-wide text-neutral-400">Xác nhận sĩ số</p>
          <p className="mt-2 text-sm font-semibold text-neutral-900">
            {plan.schoolRosterConfirmedAt
              ? new Date(plan.schoolRosterConfirmedAt).toLocaleString('vi-VN')
              : 'Chưa xác nhận'}
          </p>
          <p className="mt-1 text-xs text-neutral-500">
            {plan.rosterLockedAt ? 'Ops đã chốt danh sách' : 'Chờ Ops chốt danh sách'}
          </p>
        </Card>
      </div>

      <div className="grid gap-6 lg:grid-cols-[1.6fr_1fr]">
        <Card>
          <p className="flex items-center gap-2 text-sm font-semibold text-neutral-900">
            <MapPin size={15} /> Lịch trình chi tiết
          </p>
          {checkpoints.length === 0 ? (
            <p className="mt-4 text-sm text-neutral-500">Chưa có lịch trình chi tiết.</p>
          ) : (
            <div className="mt-4 space-y-4">
              {checkpoints.map((cp) => (
                <div key={cp.id} className="flex gap-3 text-sm">
                  <span className="flex h-6 min-w-14 shrink-0 items-center justify-center rounded-full bg-neutral-100 px-2 text-xs font-semibold text-neutral-600">
                    {formatCheckpointTime(cp)}
                  </span>
                  <div>
                    <p className="font-medium text-neutral-900">
                      {cp.activityName || cp.name || CHECKPOINT_KIND_LABELS[cp.kind] || cp.kind}
                    </p>
                    {cp.destinationName ? (
                      <p className="text-xs text-neutral-400">{cp.destinationName}</p>
                    ) : null}
                    {cp.description ? <p className="mt-0.5 text-neutral-600">{cp.description}</p> : null}
                  </div>
                </div>
              ))}
            </div>
          )}
        </Card>

        <div className="space-y-4">
          {(plan.vehicles || []).length === 0 ? (
            <Card>
              <p className="flex items-center gap-2 text-xs font-medium uppercase tracking-wide text-neutral-400">
                <Bus size={13} /> Phương tiện
              </p>
              <p className="mt-3 text-sm text-neutral-500">Chưa phân xe.</p>
            </Card>
          ) : (
            plan.vehicles.map((vehicle) => (
              <Card key={vehicle.id}>
                <p className="flex items-center gap-2 text-xs font-medium uppercase tracking-wide text-neutral-400">
                  <Bus size={13} /> Phương tiện
                </p>
                <div className="mt-3 space-y-1.5 text-sm text-neutral-700">
                  <p>
                    Biển số: <span className="font-medium">{vehicle.plateNumber || vehicle.externalLabel || '—'}</span>
                  </p>
                  <p>
                    Loại xe: <span className="font-medium">{vehicle.vehicleType || '—'}</span>
                  </p>
                  {vehicle.driverName ? (
                    <p>
                      Tài xế: <span className="font-medium">{vehicle.driverName}</span>
                      {vehicle.driverPhone ? ` · ${vehicle.driverPhone}` : ''}
                    </p>
                  ) : null}
                  {vehicle.tourGuideFullName ? (
                    <p className="flex items-start gap-1.5 pt-1">
                      <UserCheck size={14} className="mt-0.5 shrink-0 text-neutral-400" />
                      <span>
                        HDV: <span className="font-medium">{vehicle.tourGuideFullName}</span>
                      </span>
                    </p>
                  ) : null}
                  <p className="text-xs text-neutral-400">{vehicle.studentCount || 0} học sinh trên xe</p>
                </div>
              </Card>
            ))
          )}

          <Card>
            <p className="flex items-center gap-2 text-xs font-medium uppercase tracking-wide text-neutral-400">
              <ClipboardList size={13} /> Việc chuẩn bị
            </p>
            {(plan.prepTasks || []).length === 0 ? (
              <p className="mt-3 text-sm text-neutral-500">Chưa có hạng mục chuẩn bị.</p>
            ) : (
              <div className="mt-2">
                {plan.prepTasks.map((task) => (
                  <PrepTaskReadOnlyRow key={task.id} task={task} />
                ))}
              </div>
            )}
          </Card>

          <p className="text-xs text-neutral-400">
            Kế hoạch mang tính tham khảo cho đến khi số học sinh được xác nhận và plan bị khóa (BR-55).
          </p>
        </div>
      </div>

      <div className="mt-6">
        <Button variant="ghost" onClick={() => navigate(`/school-rep/bookings/${bookingId}`)}>
          Quay lại booking
        </Button>
      </div>
    </>
  )
}

export default ReviewOperationPlanPage
