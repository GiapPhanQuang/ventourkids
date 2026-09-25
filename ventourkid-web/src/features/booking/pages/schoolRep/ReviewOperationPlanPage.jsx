import { useCallback, useEffect, useMemo, useState } from 'react'
import { Bus, CheckCircle2, ChevronDown, ClipboardList, ListChecks, MapPin, Users, UserCheck } from 'lucide-react'
import { useNavigate, useParams } from 'react-router-dom'
import { toast } from 'sonner'

import Button from '../../../../shared/components/ui/Button'
import Card from '../../../../shared/components/ui/Card'
import EmptyState from '../../../../shared/components/ui/EmptyState'
import PageHeader from '../../../../shared/components/ui/PageHeader'
import StatusPill from '../../../../shared/components/ui/StatusPill'
import {
  CHECKPOINT_KIND_LABELS,
  PLAN_ITEM_KIND_LABELS,
  PREP_TASK_CATEGORY_LABELS,
  PREP_TASK_STATUS_LABELS,
  STATUS_LABELS,
} from '../../../operation-plan/constants'
import {
  confirmOperationPlanRoster,
  getOperationPlanByBooking,
} from '../../../operation-plan/api/operationPlanApi'
import SchoolInsuranceReadOnlyPanel from '../../../operation-plan/components/SchoolInsuranceReadOnlyPanel'
import { VehicleInspectionFailEvidence } from '../../../operation-plan/components/VehicleInspectionFailEvidence'
import { accompanyingRoleLabel, displayPersonName } from '../../../roster/constants'
import { rosterApi } from '../../../roster/api/rosterApi'
import { getBooking } from '../../api/bookingApi'
import {
  buildVehicleSeatingBoard,
  formatCheckpointTime,
  formatExecutionSummary,
  formatPlanInstant,
  sortPlanItemsChronologically,
  summarizePrepTasks,
} from '../../utils/schoolRepPrepUtils'

async function loadAllActiveStudents(bookingId) {
  const pageSize = 100
  let page = 0
  let totalPages = 1
  const all = []
  while (page < totalPages) {
    const result = await rosterApi.listStudents(bookingId, {
      status: 'ACTIVE',
      page,
      size: pageSize,
    })
    all.push(...(result?.content || []))
    totalPages = Math.max(1, result?.totalPages ?? 1)
    page += 1
    if (page > 50) break
  }
  return all
}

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

function PersonList({ people, emptyLabel, showRole = false }) {
  if (!people?.length) {
    return <p className="text-xs text-neutral-400">{emptyLabel}</p>
  }
  return (
    <ul className="space-y-1">
      {people.map((person) => {
        const classLabel = person.className || person.assignedClassName
        const roleText = showRole
          ? person.roleLabel || accompanyingRoleLabel(person.participantRole)
          : null
        return (
          <li key={person.id} className="text-sm text-neutral-700">
            {displayPersonName(person.fullName, person.fullNameMasked)}
            {classLabel ? <span className="text-neutral-400"> · {classLabel}</span> : null}
            {roleText && roleText !== '—' ? (
              <span className="text-neutral-400"> · {roleText}</span>
            ) : null}
          </li>
        )
      })}
    </ul>
  )
}

function VehicleSeatingAccordion({
  title,
  subtitle,
  students,
  accompanying,
  expanded,
  onToggle,
  tone = 'neutral',
}) {
  const borderClass =
    tone === 'warning' ? 'border-amber-100 bg-amber-50/40' : 'border-neutral-100 bg-white'
  const titleClass = tone === 'warning' ? 'text-amber-900' : 'text-neutral-900'
  const labelClass = tone === 'warning' ? 'text-amber-700/80' : 'text-neutral-400'

  return (
    <div className={`rounded-lg border ${borderClass}`}>
      <button
        type="button"
        onClick={onToggle}
        className="flex w-full items-center gap-2 px-4 py-3 text-left"
        aria-expanded={expanded}
      >
        <ChevronDown
          size={16}
          className={`shrink-0 text-neutral-400 transition-transform ${expanded ? '' : '-rotate-90'}`}
        />
        <div className="min-w-0 flex-1">
          <p className={`text-sm font-medium ${titleClass}`}>{title}</p>
          {subtitle ? <p className="mt-0.5 text-xs text-neutral-400">{subtitle}</p> : null}
        </div>
      </button>
      {expanded ? (
        <div className="grid gap-4 border-t border-neutral-100 px-4 py-3 sm:grid-cols-2">
          <div>
            <p className={`mb-1.5 text-xs font-medium uppercase tracking-wide ${labelClass}`}>Học sinh</p>
            <PersonList people={students} emptyLabel="Chưa xếp học sinh lên xe này." />
          </div>
          <div>
            <p className={`mb-1.5 text-xs font-medium uppercase tracking-wide ${labelClass}`}>Người đi kèm</p>
            <PersonList
              people={accompanying}
              emptyLabel="Không có người đi kèm trên xe này."
              showRole
            />
          </div>
        </div>
      ) : null}
    </div>
  )
}

function ReviewOperationPlanPage() {
  const { id: bookingId } = useParams()
  const navigate = useNavigate()
  const [booking, setBooking] = useState(null)
  const [plan, setPlan] = useState(null)
  const [students, setStudents] = useState([])
  const [accompanying, setAccompanying] = useState([])
  const [loading, setLoading] = useState(true)
  const [confirmingRoster, setConfirmingRoster] = useState(false)
  const [expandedVehicles, setExpandedVehicles] = useState(() => new Set())

  const reload = useCallback(() => {
    setLoading(true)
    Promise.all([
      getBooking(bookingId),
      getOperationPlanByBooking(bookingId).catch(() => null),
      loadAllActiveStudents(bookingId).catch(() => []),
      rosterApi.listAccompanying(bookingId, { status: 'ACTIVE' }).catch(() => []),
    ])
      .then(([bookingData, planData, studentData, accompanyingData]) => {
        setBooking(bookingData)
        setPlan(planData)
        setStudents(studentData || [])
        setAccompanying(accompanyingData || [])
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

  const planItems = useMemo(
    () => sortPlanItemsChronologically(plan?.planItems),
    [plan?.planItems],
  )

  const prep = useMemo(() => summarizePrepTasks(plan?.prepTasks), [plan?.prepTasks])

  const seating = useMemo(
    () => buildVehicleSeatingBoard(plan?.vehicles, students, accompanying),
    [plan?.vehicles, students, accompanying],
  )

  const toggleVehicle = (vehicleKey) => {
    setExpandedVehicles((prev) => {
      const next = new Set(prev)
      if (next.has(vehicleKey)) next.delete(vehicleKey)
      else next.add(vehicleKey)
      return next
    })
  }

  const canConfirmRoster =
    booking?.channel !== 'OFFLINE' &&
    booking?.status === 'CONFIRMED' &&
    plan &&
    !plan.schoolRosterConfirmedAt &&
    (students.length > 0 || (plan.activeStudentCount ?? 0) > 0)

  const rosterConfirmBlockedEmpty =
    booking?.channel !== 'OFFLINE' &&
    booking?.status === 'CONFIRMED' &&
    plan &&
    !plan.schoolRosterConfirmedAt &&
    students.length === 0 &&
    (plan.activeStudentCount ?? 0) <= 0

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

  const expectedHeadcount = [
    plan.expectedStudentCount != null ? `${plan.expectedStudentCount} HS` : null,
    plan.expectedTeacherCount != null ? `${plan.expectedTeacherCount} GV` : null,
    plan.expectedParentCount != null ? `${plan.expectedParentCount} PH` : null,
  ]
    .filter(Boolean)
    .join(' · ')

  const hasUnassigned =
    seating.unassigned.students.length > 0 || seating.unassigned.accompanying.length > 0

  return (
    <>
      <PageHeader
        crumbs={[
          { label: 'Danh sách booking', to: '/school-rep/bookings' },
          { label: bookingId, to: `/school-rep/bookings/${bookingId}` },
          { label: 'Kế hoạch vận hành' },
        ]}
        title={`Kế hoạch vận hành #${plan.id.slice(0, 8)}`}
        description={`${booking?.displayName || booking?.schoolName || plan.schoolName || 'Booking'} · Ngày tour ${plan.plannedDate || booking?.desiredTourDate || '—'}`}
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
          </>
        }
      />

      <Card className="mb-6">
        <p className="text-sm font-semibold text-neutral-900">Tổng quan</p>
        <div className="mt-4 grid gap-4 sm:grid-cols-2 lg:grid-cols-3">
          <div>
            <p className="text-xs font-medium uppercase tracking-wide text-neutral-400">Trạng thái</p>
            <p className="mt-1 text-sm font-medium text-neutral-900">
              {STATUS_LABELS[plan.status] || plan.status}
            </p>
          </div>
          <div>
            <p className="text-xs font-medium uppercase tracking-wide text-neutral-400">Ngày tour</p>
            <p className="mt-1 text-sm font-medium text-neutral-900">
              {plan.plannedDate || booking?.desiredTourDate || '—'}
            </p>
          </div>
          <div>
            <p className="text-xs font-medium uppercase tracking-wide text-neutral-400">Trường</p>
            <p className="mt-1 text-sm font-medium text-neutral-900">
              {plan.schoolName || booking?.schoolName || '—'}
            </p>
          </div>
          <div>
            <p className="text-xs font-medium uppercase tracking-wide text-neutral-400">Sĩ số dự kiến</p>
            <p className="mt-1 text-sm font-medium text-neutral-900">{expectedHeadcount || '—'}</p>
          </div>
          <div>
            <p className="text-xs font-medium uppercase tracking-wide text-neutral-400">Ops chốt danh sách</p>
            <p className="mt-1 text-sm font-medium text-neutral-900">
              {plan.rosterLockedAt ? formatPlanInstant(plan.rosterLockedAt) : 'Chưa chốt'}
            </p>
          </div>
          <div>
            <p className="text-xs font-medium uppercase tracking-wide text-neutral-400">Trường xác nhận sĩ số</p>
            <p className="mt-1 text-sm font-medium text-neutral-900">
              {plan.schoolRosterConfirmedAt
                ? formatPlanInstant(plan.schoolRosterConfirmedAt)
                : 'Chưa xác nhận'}
            </p>
            {rosterConfirmBlockedEmpty ? (
              <p className="mt-1 text-xs text-amber-700">
                Chưa import học sinh — không thể xác nhận sĩ số.
              </p>
            ) : null}
          </div>
        </div>
      </Card>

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
          <p className="text-xs font-medium uppercase tracking-wide text-neutral-400">Phương tiện</p>
          <p className="mt-2 text-2xl font-semibold text-neutral-900">{(plan.vehicles || []).length}</p>
          <p className="mt-1 text-xs text-neutral-500">{checkpoints.length} điểm dừng</p>
        </Card>
      </div>

      <div className="space-y-6">
        <Card>
          <p className="flex items-center gap-2 text-sm font-semibold text-neutral-900">
            <MapPin size={15} /> Lịch trình / checkpoints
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
                    <div className="mt-0.5 flex flex-wrap items-center gap-1.5 text-xs text-neutral-400">
                      {cp.kind ? (
                        <span className="rounded-full bg-neutral-100 px-2 py-0.5 text-neutral-600">
                          {CHECKPOINT_KIND_LABELS[cp.kind] || cp.kind}
                        </span>
                      ) : null}
                      {cp.destinationName ? <span>{cp.destinationName}</span> : null}
                    </div>
                    {cp.description ? <p className="mt-0.5 text-neutral-600">{cp.description}</p> : null}
                  </div>
                </div>
              ))}
            </div>
          )}
        </Card>

        <Card>
          <p className="flex items-center gap-2 text-sm font-semibold text-neutral-900">
            <Bus size={15} /> Phương tiện + HDV
          </p>
          {(plan.vehicles || []).length === 0 ? (
            <p className="mt-4 text-sm text-neutral-500">Chưa phân xe.</p>
          ) : (
            <div className="mt-4 grid gap-4 md:grid-cols-2">
              {plan.vehicles.map((vehicle) => (
                <div key={vehicle.id} className="rounded-lg border border-neutral-100 p-4">
                  <div className="space-y-1.5 text-sm text-neutral-700">
                    <p>
                      Biển số:{' '}
                      <span className="font-medium">{vehicle.plateNumber || vehicle.externalLabel || '—'}</span>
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
                    ) : (
                      <p className="text-xs text-amber-700">Chưa gán HDV</p>
                    )}
                    <p className="text-xs text-neutral-400">{vehicle.studentCount || 0} học sinh trên xe</p>
                  </div>
                </div>
              ))}
            </div>
          )}
        </Card>

        <Card>
          <p className="flex items-center gap-2 text-sm font-semibold text-neutral-900">
            <Users size={15} /> Phân xe chi tiết
          </p>
          <p className="mt-1 text-xs text-neutral-400">
            Chỉ xem — bấm từng xe để mở danh sách học sinh và người đi kèm.
          </p>
          {(plan.vehicles || []).length === 0 && !hasUnassigned ? (
            <p className="mt-4 text-sm text-neutral-500">Chưa có xe để hiển thị phân bổ.</p>
          ) : (
            <div className="mt-4 space-y-2">
              {seating.vehicles.map(({ vehicle, students: vehicleStudents, accompanying: vehicleAdults }) => {
                const key = vehicle.id
                const plate =
                  vehicle.plateNumber || vehicle.externalLabel || `Xe ${vehicle.id?.slice?.(0, 8) || ''}`
                return (
                  <VehicleSeatingAccordion
                    key={key}
                    title={plate}
                    subtitle={`${vehicleStudents.length} HS · ${vehicleAdults.length} người đi kèm`}
                    students={vehicleStudents}
                    accompanying={vehicleAdults}
                    expanded={expandedVehicles.has(key)}
                    onToggle={() => toggleVehicle(key)}
                  />
                )
              })}
              {hasUnassigned ? (
                <VehicleSeatingAccordion
                  title="Chưa phân xe"
                  subtitle={`${seating.unassigned.students.length} HS · ${seating.unassigned.accompanying.length} người đi kèm`}
                  students={seating.unassigned.students}
                  accompanying={seating.unassigned.accompanying}
                  expanded={expandedVehicles.has('__unassigned')}
                  onToggle={() => toggleVehicle('__unassigned')}
                  tone="warning"
                />
              ) : null}
            </div>
          )}
        </Card>

        <Card>
          <p className="flex items-center gap-2 text-sm font-semibold text-neutral-900">
            <ListChecks size={15} /> Hạng mục hiện trường
          </p>
          <p className="mt-1 text-xs text-neutral-400">Chỉ xem tiến độ — không thực thi từ trang này.</p>
          {planItems.length === 0 ? (
            <p className="mt-4 text-sm text-neutral-500">Chưa có hạng mục hiện trường.</p>
          ) : (
            <div className="mt-4 divide-y divide-neutral-100">
              {planItems.map((item) => {
                const execution = formatExecutionSummary(item.executionSummary)
                return (
                  <div key={item.id} className="py-3 first:pt-0 last:pb-0">
                    <div className="flex flex-wrap items-start justify-between gap-2">
                      <div>
                        <p className="text-sm font-medium text-neutral-900">{item.title || '—'}</p>
                        <div className="mt-1 flex flex-wrap items-center gap-1.5">
                          <span className="rounded-full bg-neutral-100 px-2 py-0.5 text-[11px] text-neutral-600">
                            {PLAN_ITEM_KIND_LABELS[item.itemKind] || item.itemKind}
                          </span>
                          {item.required ? (
                            <span className="rounded-full bg-blue-50 px-2 py-0.5 text-[11px] font-medium text-blue-700">
                              Bắt buộc
                            </span>
                          ) : null}
                        </div>
                      </div>
                      <p className="text-xs text-neutral-400">
                        {formatPlanInstant(item.plannedStart)}
                        {item.plannedEnd ? ` → ${formatPlanInstant(item.plannedEnd)}` : ''}
                      </p>
                    </div>
                    {execution ? <p className="mt-1.5 text-xs text-neutral-500">{execution}</p> : null}
                    {item.itemKind === 'VEHICLE_INSPECTION' ? (
                      <div className="mt-2">
                        <VehicleInspectionFailEvidence
                          config={item.vehicleInspectionConfig || item.config}
                          vehicles={plan.vehicles}
                          hideWhenEmpty
                        />
                      </div>
                    ) : null}
                  </div>
                )
              })}
            </div>
          )}
        </Card>

        <Card>
          <p className="flex items-center gap-2 text-sm font-semibold text-neutral-900">
            <ClipboardList size={15} /> Việc chuẩn bị
          </p>
          {(plan.prepTasks || []).length === 0 ? (
            <p className="mt-4 text-sm text-neutral-500">Chưa có hạng mục chuẩn bị.</p>
          ) : (
            <div className="mt-2">
              {plan.prepTasks.map((task) => (
                <PrepTaskReadOnlyRow key={task.id} task={task} />
              ))}
            </div>
          )}
        </Card>

        <SchoolInsuranceReadOnlyPanel planId={plan.id} />

        <p className="text-xs text-neutral-400">
          Kế hoạch mang tính tham khảo cho đến khi số học sinh được xác nhận và plan bị khóa (BR-55). Trang này
          chỉ đọc — thao tác vận hành (claim, duyệt, khóa, thực thi) thuộc đội Ops.
        </p>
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
