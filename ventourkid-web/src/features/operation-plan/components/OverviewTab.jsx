import { Bus, ListChecks, MapPin, Users } from 'lucide-react'

import Card from '../../../shared/components/ui/Card'

/** Tổng quan — số HS ở đây là ROSTER THỰC TẾ (đã nhập), khác số cam kết ban đầu ở BookingSummaryHeader phía trên (ước tính lúc chốt đề xuất). */
function OverviewTab({ plan, booking, students }) {
  const unassignedStudents = students.filter((s) => !s.operationVehicleId && !s.operationGroupId).length
  const linkedVehicles = plan.vehicles.filter((v) => v.vehicleId).length
  const importantPending = plan.prepTasks.filter((t) => t.important && t.status !== 'DONE').length
  const donePrepTasks = plan.prepTasks.filter((t) => t.status === 'DONE' || t.status === 'NOT_APPLICABLE').length
  const committedCount = booking?.expectedStudentCount
  const countDiffers = committedCount != null && committedCount !== students.length

  const cards = [
    {
      icon: MapPin,
      label: 'Lịch trình',
      value: `${plan.checkpoints.length} checkpoint`,
      hint: plan.checkpoints.some((c) => c.latitude == null) ? 'Có checkpoint chưa có toạ độ' : 'Đã có toạ độ đầy đủ',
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
      value: `${students.length} em`,
      hint: countDiffers
        ? `Khác số cam kết ban đầu (${committedCount} em) — kiểm tra lại nếu chưa chủ đích`
        : unassignedStudents > 0
          ? `${unassignedStudents} em chưa xếp nhóm`
          : 'Đã xếp nhóm đầy đủ',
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
        <p className="text-xs font-medium uppercase tracking-wide text-neutral-400">Nhóm</p>
        {plan.groups.length > 0 ? (
          <div className="mt-3 grid gap-2 sm:grid-cols-2 lg:grid-cols-3">
            {plan.groups.map((g) => (
              <div key={g.id} className="rounded-lg border border-neutral-200 px-3 py-2 text-sm">
                <p className="font-medium text-neutral-900">{g.name}</p>
                <p className="text-xs text-neutral-500">
                  {g.studentCount} học sinh · {g.tourGuideFullName || 'chưa có HDV'} ·{' '}
                  {g.trackerDeviceCode || 'chưa gán tracker'}
                </p>
              </div>
            ))}
          </div>
        ) : (
          <p className="mt-2 text-sm text-neutral-500">Chưa tạo nhóm nào — sang tab "Nhóm" để bắt đầu.</p>
        )}
      </Card>
    </div>
  )
}

export default OverviewTab
