import { toast } from 'sonner'
import { Users } from 'lucide-react'

import Card from '../../../shared/components/ui/Card'
import EmptyState from '../../../shared/components/ui/EmptyState'
import { assignStudentToVehicle } from '../api/operationPlanApi'

/**
 * Không có thư viện kéo-thả trong dự án — thay "kéo em vào xe" (EDS-003 §3.2 Tab E) bằng dropdown
 * chọn xe trên từng dòng học sinh, cùng hiệu quả cuối cùng (gọi đúng POST .../students/{id}/vehicle).
 */
function StudentRow({ student, plan, canEdit, reload }) {
  const handleChange = async (e) => {
    try {
      await assignStudentToVehicle(plan.id, student.id, { operationVehicleId: e.target.value || null })
      reload()
    } catch (error) {
      toast.error(error?.message || 'Xếp xe không thành công.')
    }
  }

  return (
    <div className="flex items-center justify-between gap-3 border-b border-neutral-100 py-2.5 last:border-0">
      <div className="min-w-0">
        <p className="truncate text-sm font-medium text-neutral-900">{student.fullName || student.fullNameMasked}</p>
        <p className="text-xs text-neutral-500">{student.className || '—'}</p>
      </div>
      <select
        value={student.operationVehicleId || ''}
        disabled={!canEdit}
        onChange={handleChange}
        className="w-40 shrink-0 rounded-lg border border-neutral-300 px-2 py-1 text-xs disabled:bg-neutral-50"
      >
        <option value="">Chưa xếp xe</option>
        {plan.vehicles.map((v) => (
          <option key={v.id} value={v.id}>
            {v.vehicleType} {v.plateNumber ? `(${v.plateNumber})` : ''}
          </option>
        ))}
      </select>
    </div>
  )
}

function StudentsTab({ plan, students, canEdit, reload }) {
  if (students.length === 0) {
    return (
      <EmptyState
        icon={Users}
        title="Chưa có học sinh trong roster"
        description="Danh sách học sinh được nhập ở tính năng Roster của booking."
      />
    )
  }

  const unassigned = students.filter((s) => !s.operationVehicleId)

  return (
    <div className="space-y-4">
      {unassigned.length > 0 && (
        <p className="rounded-lg bg-amber-50 px-4 py-2.5 text-sm text-amber-700">
          {unassigned.length} em chưa xếp xe.
        </p>
      )}
      <div className="grid gap-4 lg:grid-cols-2">
        <Card>
          <p className="text-xs font-medium uppercase tracking-wide text-neutral-400">
            Chưa xếp xe ({unassigned.length})
          </p>
          <div className="mt-2">
            {unassigned.length > 0 ? (
              unassigned.map((s) => <StudentRow key={s.id} student={s} plan={plan} canEdit={canEdit} reload={reload} />)
            ) : (
              <p className="py-4 text-center text-xs text-neutral-400">Tất cả đã được xếp xe.</p>
            )}
          </div>
        </Card>
        {plan.vehicles.map((vehicle) => {
          const members = students.filter((s) => s.operationVehicleId === vehicle.id)
          return (
            <Card key={vehicle.id}>
              <p className="text-xs font-medium uppercase tracking-wide text-neutral-400">
                {vehicle.vehicleType} {vehicle.plateNumber ? `(${vehicle.plateNumber})` : ''} ({members.length})
              </p>
              <div className="mt-2">
                {members.length > 0 ? (
                  members.map((s) => <StudentRow key={s.id} student={s} plan={plan} canEdit={canEdit} reload={reload} />)
                ) : (
                  <p className="py-4 text-center text-xs text-neutral-400">Chưa có học sinh nào trên xe.</p>
                )}
              </div>
            </Card>
          )
        })}
      </div>
    </div>
  )
}

export default StudentsTab
