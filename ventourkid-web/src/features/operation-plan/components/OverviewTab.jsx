import { Bus, ListChecks, MapPin, Users } from 'lucide-react'

import Card from '../../../shared/components/ui/Card'

/** Tổng quan — số HS dùng totalActive từ API (không đếm theo trang hiện tại). */
function OverviewTab({ plan, booking, studentTotalActive = 0 }) {
  const assignedOnVehicles = plan.vehicles.reduce((sum, v) => sum + (v.studentCount || 0), 0)
  const unassignedStudents = Math.max(0, studentTotalActive - assignedOnVehicles)
  const linkedVehicles = plan.vehicles.filter((v) => v.vehicleId).length
  const importantPending = plan.prepTasks.filter((t) => t.important && t.status !== 'DONE').length
  const donePrepTasks = plan.prepTasks.filter((t) => t.status === 'DONE' || t.status === 'NOT_APPLICABLE').length
  const committedCount = booking?.expectedStudentCount
  const countDiffers = committedCount != null && committedCount !== studentTotalActive

  const cards = [
    {
      icon: MapPin,
      label: 'Lịch trình',
      value: `${plan.checkpoints.length} checkpoint`,
      hint: [
        plan.checkpoints.some((c) => c.latitude == null) ? 'Có checkpoint chưa có toạ độ' : 'Đã có toạ độ đầy đủ',
        (plan.planItems || []).filter((i) => i.itemKind === 'ATTENDANCE' && i.required).length
          ? `· ${(plan.planItems || []).filter((i) => i.itemKind === 'ATTENDANCE' && i.required).length} điểm danh lên xe`
          : null,
      ]
        .filter(Boolean)
        .join(' '),
    },
    {
      icon: Bus,
      label: 'Xe',
      value: `${plan.vehicles.length} dòng xe`,
      hint: `${linkedVehicles}/${plan.vehicles.length} đã gán xe thật từ registry`,
    },
    {
      icon: Users,
      label: 'Học sinh (roster thực tế)',
      value: `${studentTotalActive} em`,
      hint: countDiffers
        ? `Khác số cam kết ban đầu (${committedCount} em) — kiểm tra lại nếu chưa chủ đích`
        : unassignedStudents > 0
          ? `${unassignedStudents} em chưa xếp xe`
          : studentTotalActive > 0
            ? 'Đã xếp xe đầy đủ'
            : 'Chưa có học sinh',
    },
    {
      icon: ListChecks,
      label: 'Chuẩn bị',
      value: `${donePrepTasks}/${plan.prepTasks.length} việc xong`,
      hint: importantPending > 0 ? `${importantPending} việc quan trọng chưa xong` : 'Không còn việc quan trọng tồn đọng',
    },
  ]

  return (
    <div className="grid gap-4 sm:grid-cols-2 lg:grid-cols-4">
      {cards.map(({ icon: Icon, label, value, hint }) => (
        <Card key={label}>
          <p className="flex items-center gap-2 text-xs font-medium uppercase tracking-wide text-neutral-400">
            <Icon size={13} /> {label}
          </p>
          <p className="mt-3 text-lg font-semibold text-neutral-900">{value}</p>
          <p className="mt-1 text-xs text-neutral-500">{hint}</p>
        </Card>
      ))}
      <Card className="sm:col-span-2 lg:col-span-4">
        <p className="text-xs font-medium uppercase tracking-wide text-neutral-400">Xe</p>
        {plan.vehicles.length > 0 ? (
          <div className="mt-3 grid gap-2 sm:grid-cols-2 lg:grid-cols-3">
            {plan.vehicles.map((v) => (
              <div key={v.id} className="rounded-lg border border-neutral-200 px-3 py-2 text-sm">
                <p className="font-medium text-neutral-900">{v.vehicleType}</p>
                <p className="text-xs text-neutral-500">
                  {v.studentCount} học sinh · {v.tourGuideFullName || 'chưa có HDV'} ·{' '}
                  {v.trackerDeviceCode || 'chưa gán tracker'}
                </p>
              </div>
            ))}
          </div>
        ) : (
          <p className="mt-2 text-sm text-neutral-500">Chưa tạo dòng xe nào — sang tab "Xe" để bắt đầu.</p>
        )}
      </Card>
    </div>
  )
}

export default OverviewTab
