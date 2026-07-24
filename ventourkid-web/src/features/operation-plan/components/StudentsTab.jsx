import { useState } from 'react'
import { toast } from 'sonner'
import { Lock, Upload, Users } from 'lucide-react'

import Button from '../../../shared/components/ui/Button'
import Card from '../../../shared/components/ui/Card'
import EmptyState from '../../../shared/components/ui/EmptyState'
import { assignStudentToVehicle, lockOperationPlanRoster } from '../api/operationPlanApi'
import RosterImportModal from '../../roster/components/RosterImportModal'

function bookingLabel(booking) {
  if (!booking) return ''
  return booking.displayName || booking.name || `Booking ${booking.id?.slice(0, 8) || ''}`
}

function LockRosterButton({ plan, canEdit, studentCount, reload }) {
  const [loading, setLoading] = useState(false)

  if (plan.rosterLockedAt) {
    return (
      <span className="inline-flex items-center gap-1.5 rounded-lg bg-emerald-50 px-3 py-1.5 text-xs font-medium text-emerald-700">
        <Lock size={14} />
        Đã chốt danh sách ({new Date(plan.rosterLockedAt).toLocaleString('vi-VN')})
      </span>
    )
  }

  if (!canEdit) return null

  const handleLock = async () => {
    setLoading(true)
    try {
      await lockOperationPlanRoster(plan.id)
      toast.success('Đã chốt danh sách học sinh.')
      reload()
    } catch (error) {
      toast.error(error?.message || 'Chốt danh sách không thành công.')
    } finally {
      setLoading(false)
    }
  }

  return (
    <Button
      variant="outline"
      size="sm"
      icon={<Lock size={14} />}
      onClick={handleLock}
      disabled={loading || studentCount === 0}
      title={studentCount === 0 ? 'Chưa có học sinh nào để chốt' : undefined}
    >
      {loading ? 'Đang chốt...' : 'Chốt danh sách'}
    </Button>
  )
}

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

function StudentsTab({ plan, booking, students, canEdit, reload }) {
  const [importOpen, setImportOpen] = useState(false)
  const [importAccompanyingOpen, setImportAccompanyingOpen] = useState(false)

  // Không đóng modal ở đây — để RosterImportModal tự hiện màn kết quả (thành công/lỗi từng dòng),
  // người dùng bấm "Hoàn tất" mới đóng (đóng sớm sẽ làm mất luôn thông tin lỗi cần xem).
  const handleImported = () => {
    reload()
  }

  const importButton = canEdit && !plan.rosterLockedAt ? (
    <Button variant="dark" size="sm" icon={<Upload size={14} />} onClick={() => setImportOpen(true)}>
      Import roster (thay trường)
    </Button>
  ) : null

  // GV/PH/HDV-do-trường-khai-báo xem/xếp xe ở tab "Người đi kèm" riêng — import vẫn đặt cạnh
  // import học sinh vì cùng 1 file trường gửi, cùng luồng thao tác (2026-07-24).
  const importAccompanyingButton = canEdit && !plan.rosterLockedAt ? (
    <Button variant="outline" size="sm" icon={<Upload size={14} />} onClick={() => setImportAccompanyingOpen(true)}>
      Import GV/PH đi kèm
    </Button>
  ) : null

  const importModal = (
    <RosterImportModal
      open={importOpen}
      onClose={() => setImportOpen(false)}
      bookingId={plan.bookingId}
      bookingLabel={bookingLabel(booking)}
      importScope="STUDENTS"
      onImported={handleImported}
    />
  )

  const importAccompanyingModal = (
    <RosterImportModal
      open={importAccompanyingOpen}
      onClose={() => setImportAccompanyingOpen(false)}
      bookingId={plan.bookingId}
      bookingLabel={bookingLabel(booking)}
      importScope="ACCOMPANYING"
      onImported={handleImported}
    />
  )

  if (students.length === 0) {
    return (
      <>
        <EmptyState
          icon={Users}
          title="Chưa có học sinh trong roster"
          description="Trường có thể tự import ở màn Roster của booking, hoặc Operator import thay trường ngay tại đây."
          action={
            <div className="flex flex-wrap justify-center gap-2">
              {importButton}
              {importAccompanyingButton}
            </div>
          }
        />
        {importModal}
        {importAccompanyingModal}
      </>
    )
  }

  const unassigned = students.filter((s) => !s.operationVehicleId)

  return (
    <div className="space-y-4">
      <div className="flex items-center justify-between gap-3">
        <p className="text-xs text-neutral-500">
          Danh sách học sinh có thể được trường tự import, hoặc Operator import thay khi trường không dùng hệ thống.
          Giáo viên/phụ huynh đi kèm xem ở tab "Người đi kèm".
        </p>
        <div className="flex items-center gap-2">
          <LockRosterButton plan={plan} canEdit={canEdit} studentCount={students.length} reload={reload} />
          {importAccompanyingButton}
          {importButton}
        </div>
      </div>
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
      {importModal}
      {importAccompanyingModal}
    </div>
  )
}

export default StudentsTab
