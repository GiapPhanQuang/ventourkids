import { toast } from 'sonner'
import { Users2 } from 'lucide-react'

import Card from '../../../shared/components/ui/Card'
import EmptyState from '../../../shared/components/ui/EmptyState'
import { assignAccompanyingVehicle } from '../api/operationVehicleApi'
import { accompanyingRoleLabel } from '../../roster/constants'

/**
 * GV/PH/y tế đi kèm — HDV (participantRole=TOUR_GUIDE) tách sang tab "Hướng dẫn viên" riêng
 * (2026-07-24, cùng đặc thù với HDV registry chính thức, xem GuideAssignmentTab).
 */
function AccompanyingRow({ adult, plan, canEdit, reload }) {
  const handleChange = async (e) => {
    try {
      await assignAccompanyingVehicle(plan.id, adult.id, { operationVehicleId: e.target.value || null })
      reload()
    } catch (error) {
      toast.error(error?.message || 'Xếp xe không thành công.')
    }
  }

  return (
    <div className="flex items-center justify-between gap-3 border-b border-neutral-100 py-2.5 last:border-0">
      <div className="min-w-0">
        <p className="truncate text-sm font-medium text-neutral-900">{adult.fullName || adult.fullNameMasked}</p>
        <p className="text-xs text-neutral-500">
          {accompanyingRoleLabel(adult.participantRole)}
          {adult.assignedClassName ? ` · ${adult.assignedClassName}` : ''}
        </p>
      </div>
      <select
        value={adult.operationVehicleId || ''}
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

function AccompanyingTab({ plan, accompanying, canEdit, reload }) {
  const people = accompanying.filter((a) => a.participantRole !== 'TOUR_GUIDE')

  if (people.length === 0) {
    return (
      <EmptyState
        icon={Users2}
        title="Chưa có người lớn đi kèm"
        description='Giáo viên/phụ huynh đi kèm được import cùng danh sách học sinh — bấm "Import GV/PH đi kèm" ở tab Học sinh.'
      />
    )
  }

  const unassigned = people.filter((a) => !a.operationVehicleId)

  return (
    <div className="space-y-4">
      <p className="text-xs text-neutral-500">
        Giáo viên/phụ huynh đi kèm — xem và xếp xe tại đây. Import file ở tab Học sinh (cùng roster của trường).
      </p>
      {unassigned.length > 0 && (
        <p className="rounded-lg bg-amber-50 px-4 py-2.5 text-sm text-amber-700">
          {unassigned.length} người chưa xếp xe.
        </p>
      )}
      <div className="grid gap-4 lg:grid-cols-2">
        <Card>
          <p className="text-xs font-medium uppercase tracking-wide text-neutral-400">
            Chưa xếp xe ({unassigned.length})
          </p>
          <div className="mt-2">
            {unassigned.length > 0 ? (
              unassigned.map((a) => (
                <AccompanyingRow key={a.id} adult={a} plan={plan} canEdit={canEdit} reload={reload} />
              ))
            ) : (
              <p className="py-4 text-center text-xs text-neutral-400">Tất cả đã được xếp xe.</p>
            )}
          </div>
        </Card>
        {plan.vehicles.map((vehicle) => {
          const members = people.filter((a) => a.operationVehicleId === vehicle.id)
          return (
            <Card key={vehicle.id}>
              <p className="text-xs font-medium uppercase tracking-wide text-neutral-400">
                {vehicle.vehicleType} {vehicle.plateNumber ? `(${vehicle.plateNumber})` : ''} ({members.length})
              </p>
              <div className="mt-2">
                {members.length > 0 ? (
                  members.map((a) => (
                    <AccompanyingRow key={a.id} adult={a} plan={plan} canEdit={canEdit} reload={reload} />
                  ))
                ) : (
                  <p className="py-4 text-center text-xs text-neutral-400">Chưa có ai trên xe.</p>
                )}
              </div>
            </Card>
          )
        })}
      </div>
    </div>
  )
}

export default AccompanyingTab
