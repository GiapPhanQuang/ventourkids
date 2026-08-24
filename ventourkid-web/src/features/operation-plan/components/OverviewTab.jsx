import { Bus, ClipboardCheck, ListChecks, MapPin, ScanFace, Users } from 'lucide-react'

import Card from '../../../shared/components/ui/Card'
import OpPlanMetricCard from './OpPlanMetricCard'
import {
  formatImportedVsContracted,
  resolveContractedStudentCount,
  rosterCountDiffers,
} from '../utils/rosterContractCount'

/** Tổng quan — số HS: đã import / theo hợp đồng (vd. 40/30). */
function OverviewTab({
  plan,
  booking,
  proposal,
  studentTotalActive = 0,
  faceEnrolledCount = 0,
  loadingRosterStats = false,
  onNavigateTab,
}) {
  const assignedOnVehicles = plan.vehicles.reduce((sum, v) => sum + (v.studentCount || 0), 0)
  const unassignedStudents = Math.max(0, studentTotalActive - assignedOnVehicles)
  const vehiclesWithDriverInfo = plan.vehicles.filter(
    (v) => v.plateNumber && v.driverName && v.driverPhone,
  ).length
  const importantPending = plan.prepTasks.filter((t) => t.important && t.status !== 'DONE').length
  const donePrepTasks = plan.prepTasks.filter((t) => t.status === 'DONE' || t.status === 'NOT_APPLICABLE').length
  const contractedCount = resolveContractedStudentCount({ booking, proposal })
  const countDiffers = rosterCountDiffers(studentTotalActive, contractedCount)
  const missingCoords = plan.checkpoints.some((c) => c.latitude == null)
  const faceMissing = Math.max(0, studentTotalActive - faceEnrolledCount)
  const faceComplete = studentTotalActive > 0 && faceMissing === 0

  const cards = [
    {
      icon: MapPin,
      label: 'Lịch trình',
      value: `${plan.checkpoints.length} checkpoint`,
      hint: missingCoords ? 'Có checkpoint chưa có toạ độ' : 'Đã có toạ độ đầy đủ',
      tone: missingCoords ? 'warning' : 'success',
      tab: 'Lịch trình',
    },
    {
      icon: Bus,
      label: 'Phân xe',
      value: `${plan.vehicles.length} xe`,
      hint:
        plan.vehicles.length === 0
          ? 'Chưa có xe'
          : `${vehiclesWithDriverInfo}/${plan.vehicles.length} đã nhập biển số & tài xế`,
      tone:
        plan.vehicles.length === 0 || vehiclesWithDriverInfo < plan.vehicles.length ? 'warning' : 'success',
      tab: 'Danh sách phân xe',
    },
    {
      icon: Users,
      label: 'Học sinh',
      value: loadingRosterStats
        ? '—'
        : contractedCount != null
          ? formatImportedVsContracted(studentTotalActive, contractedCount)
          : `${studentTotalActive} em`,
      hint: loadingRosterStats
        ? 'Đang tải sĩ số'
        : countDiffers
          ? `Đã import ${studentTotalActive} / theo hợp đồng ${contractedCount}`
          : unassignedStudents > 0
            ? `${unassignedStudents} em chưa phân xe`
            : studentTotalActive > 0
              ? 'Khớp sĩ số hợp đồng'
              : 'Chưa có học sinh',
      tone: unassignedStudents > 0 || countDiffers ? 'warning' : studentTotalActive > 0 ? 'success' : 'neutral',
      tab: 'Danh sách phân xe',
    },
    {
      icon: ScanFace,
      label: 'Khuôn mặt',
      value: loadingRosterStats ? '—' : studentTotalActive > 0 ? `${faceEnrolledCount}/${studentTotalActive}` : '0/0',
      hint: loadingRosterStats ? 'Đang tải dữ liệu khuôn mặt' : studentTotalActive === 0
        ? 'Chưa có học sinh'
        : faceComplete
          ? 'Đủ dữ liệu khuôn mặt'
          : `${faceMissing} em còn thiếu — cần đồng thuận trước khi thu thập`,
      tone: studentTotalActive === 0 ? 'neutral' : faceComplete ? 'success' : 'warning',
      tab: plan.rosterLockedAt ? 'Đồng thuận' : 'Danh sách',
    },
    {
      icon: ListChecks,
      label: 'Chuẩn bị',
      value: `${donePrepTasks}/${plan.prepTasks.length}`,
      hint: importantPending > 0 ? `${importantPending} việc quan trọng chưa xong` : 'Không còn việc quan trọng tồn đọng',
      tone: importantPending > 0 ? 'danger' : 'success',
      tab: 'Chuẩn bị',
    },
  ]

  return (
    <div className="space-y-4">
      <div className="grid gap-4 sm:grid-cols-2 lg:grid-cols-3 xl:grid-cols-5">
        {cards.map(({ icon, label, value, hint, tone, tab }) => (
          <OpPlanMetricCard
            key={label}
            icon={icon}
            label={label}
            value={value}
            hint={hint}
            tone={tone}
            onClick={onNavigateTab ? () => onNavigateTab(tab) : undefined}
          />
        ))}
      </div>

      <Card>
        <div className="flex flex-wrap items-center justify-between gap-2">
          <p className="flex items-center gap-2 text-[11px] font-semibold uppercase tracking-wide text-slate-500">
            <ClipboardCheck size={13} />
            Tóm tắt xe
          </p>
          {onNavigateTab ? (
            <button
              type="button"
              onClick={() => onNavigateTab('Danh sách phân xe')}
              className="cursor-pointer text-xs font-medium text-blue-600 hover:underline"
            >
              Mở danh sách phân xe →
            </button>
          ) : null}
        </div>
        {plan.vehicles.length > 0 ? (
          <div className="mt-4 grid gap-3 sm:grid-cols-2 lg:grid-cols-3">
            {plan.vehicles.map((v) => (
              <div
                key={v.id}
                className="rounded-lg border border-slate-200 bg-slate-50/50 px-3 py-3 text-sm transition-colors hover:border-blue-200 hover:bg-white"
              >
                <p className="font-semibold text-slate-900">{v.externalLabel || v.vehicleType}</p>
                <dl className="mt-2 space-y-1 text-xs text-slate-600">
                  <div className="flex justify-between gap-2">
                    <dt>Học sinh</dt>
                    <dd className="font-medium tabular-nums text-slate-800">{v.studentCount ?? 0}</dd>
                  </div>
                  <div className="flex justify-between gap-2">
                    <dt>Biển số</dt>
                    <dd className="truncate text-right">{v.plateNumber || '—'}</dd>
                  </div>
                  <div className="flex justify-between gap-2">
                    <dt>Tài xế</dt>
                    <dd className="truncate text-right">
                      {v.driverName || '—'}
                      {v.driverPhone ? ` · ${v.driverPhone}` : ''}
                    </dd>
                  </div>
                  <div className="flex justify-between gap-2">
                    <dt>HDV</dt>
                    <dd className="truncate text-right">{v.tourGuideFullName || '—'}</dd>
                  </div>
                </dl>
              </div>
            ))}
          </div>
        ) : (
          <p className="mt-3 text-sm text-slate-500">Chưa có xe — import danh sách hoặc thêm thủ công ở tab phân xe.</p>
        )}
      </Card>
    </div>
  )
}

export default OverviewTab
