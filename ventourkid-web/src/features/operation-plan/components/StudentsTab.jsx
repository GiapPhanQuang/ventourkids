import { useCallback, useEffect, useState } from 'react'
import { toast } from 'sonner'
import { ChevronLeft, ChevronRight, Lock, Upload, Users } from 'lucide-react'

import Button from '../../../shared/components/ui/Button'
import Card from '../../../shared/components/ui/Card'
import EmptyState from '../../../shared/components/ui/EmptyState'
import { assignStudentToVehicle, lockOperationPlanRoster } from '../api/operationPlanApi'
import { rosterApi } from '../../roster/api/rosterApi'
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

function StudentRow({ student, plan, canEdit, onAssigned }) {
  const handleChange = async (e) => {
    try {
      await assignStudentToVehicle(plan.id, student.id, { operationVehicleId: e.target.value || null })
      onAssigned?.()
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

const PAGE_SIZE = 50

/**
 * Self-paginated student list for opplan (masked names; detail decrypt is on school roster).
 */
function StudentsTab({ plan, booking, canEdit, reload, onStatsChange }) {
  const [importOpen, setImportOpen] = useState(false)
  const [students, setStudents] = useState([])
  const [page, setPage] = useState(0)
  const [totalElements, setTotalElements] = useState(0)
  const [totalActive, setTotalActive] = useState(0)
  const [totalPages, setTotalPages] = useState(0)
  const [loading, setLoading] = useState(true)

  const loadPage = useCallback(async (nextPage = page) => {
    if (!plan.bookingId) {
      setStudents([])
      setTotalElements(0)
      setTotalActive(0)
      setTotalPages(0)
      setLoading(false)
      onStatsChange?.({ totalActive: 0, totalElements: 0 })
      return
    }
    setLoading(true)
    try {
      const data = await rosterApi.listStudents(plan.bookingId, {
        status: 'ACTIVE',
        page: nextPage,
        size: PAGE_SIZE,
      })
      setStudents(data.content || [])
      setTotalElements(data.totalElements ?? 0)
      setTotalActive(data.totalActive ?? 0)
      setTotalPages(data.totalPages ?? 0)
      setPage(data.page ?? nextPage)
      onStatsChange?.({
        totalActive: data.totalActive ?? 0,
        totalElements: data.totalElements ?? 0,
      })
    } catch (error) {
      toast.error(error?.message || 'Không tải được danh sách học sinh.')
      setStudents([])
    } finally {
      setLoading(false)
    }
  }, [onStatsChange, page, plan.bookingId])

  useEffect(() => {
    void loadPage(0)
    // eslint-disable-next-line react-hooks/exhaustive-deps -- reload when plan/booking changes
  }, [plan.bookingId, plan.rosterLockedAt, plan.vehicles?.length])

  const handleImported = () => {
    reload()
    void loadPage(0)
  }

  const refresh = () => {
    reload()
    void loadPage(page)
  }

  const importButton = canEdit && !plan.rosterLockedAt ? (
    <Button variant="dark" size="sm" icon={<Upload size={14} />} onClick={() => setImportOpen(true)}>
      Import danh sách
    </Button>
  ) : null

  const importModal = (
    <RosterImportModal
      open={importOpen}
      onClose={() => setImportOpen(false)}
      bookingId={plan.bookingId}
      bookingLabel={bookingLabel(booking)}
      onImported={handleImported}
    />
  )

  if (loading && students.length === 0) {
    return (
      <>
        <p className="py-8 text-center text-sm text-neutral-500">Đang tải học sinh...</p>
        {importModal}
      </>
    )
  }

  if (totalActive === 0 && students.length === 0) {
    return (
      <>
        <EmptyState
          icon={Users}
          title="Chưa có học sinh trong roster"
          description="Import 1 file danh sách — hệ thống tự nhận cả học sinh lẫn GV/PH đi kèm. Trường cũng có thể tự import ở màn Roster của booking."
          action={importButton}
        />
        {importModal}
      </>
    )
  }

  const unassigned = students.filter((s) => !s.operationVehicleId)

  return (
    <div className="space-y-4">
      <div className="flex items-center justify-between gap-3">
        <p className="text-xs text-neutral-500">
          {totalActive} học sinh ACTIVE · trang {page + 1}/{Math.max(totalPages, 1)} ({PAGE_SIZE}/trang).
          Tên hiển thị dạng masked — xem chi tiết đầy đủ ở màn Roster trường.
        </p>
        <div className="flex items-center gap-2">
          <LockRosterButton plan={plan} canEdit={canEdit} studentCount={totalActive} reload={refresh} />
          {importButton}
        </div>
      </div>
      {unassigned.length > 0 && (
        <p className="rounded-lg bg-amber-50 px-4 py-2.5 text-sm text-amber-700">
          {unassigned.length} em trên trang này chưa xếp xe (có thể còn em ở trang khác).
        </p>
      )}
      <div className="grid gap-4 lg:grid-cols-2">
        <Card>
          <p className="text-xs font-medium uppercase tracking-wide text-neutral-400">
            Chưa xếp xe (trang này · {unassigned.length})
          </p>
          <div className="mt-2">
            {unassigned.length > 0 ? (
              unassigned.map((s) => (
                <StudentRow key={s.id} student={s} plan={plan} canEdit={canEdit} onAssigned={refresh} />
              ))
            ) : (
              <p className="py-4 text-center text-xs text-neutral-400">Tất cả trên trang đã xếp xe.</p>
            )}
          </div>
        </Card>
        {plan.vehicles.map((vehicle) => {
          const members = students.filter((s) => s.operationVehicleId === vehicle.id)
          return (
            <Card key={vehicle.id}>
              <p className="text-xs font-medium uppercase tracking-wide text-neutral-400">
                {vehicle.vehicleType} {vehicle.plateNumber ? `(${vehicle.plateNumber})` : ''} · trang này ({members.length})
                {typeof vehicle.studentCount === 'number' ? ` · tổng xe ${vehicle.studentCount}` : ''}
              </p>
              <div className="mt-2">
                {members.length > 0 ? (
                  members.map((s) => (
                    <StudentRow key={s.id} student={s} plan={plan} canEdit={canEdit} onAssigned={refresh} />
                  ))
                ) : (
                  <p className="py-4 text-center text-xs text-neutral-400">Không có học sinh trang này trên xe.</p>
                )}
              </div>
            </Card>
          )
        })}
      </div>

      {totalPages > 1 && (
        <div className="flex items-center justify-center gap-3">
          <Button
            size="sm"
            variant="outline"
            icon={<ChevronLeft size={14} />}
            disabled={page <= 0 || loading}
            onClick={() => void loadPage(page - 1)}
          >
            Trước
          </Button>
          <span className="text-xs text-neutral-500">
            {page * PAGE_SIZE + 1}–{Math.min((page + 1) * PAGE_SIZE, totalElements)} / {totalElements}
          </span>
          <Button
            size="sm"
            variant="outline"
            icon={<ChevronRight size={14} />}
            disabled={page + 1 >= totalPages || loading}
            onClick={() => void loadPage(page + 1)}
          >
            Sau
          </Button>
        </div>
      )}
      {importModal}
    </div>
  )
}

export default StudentsTab
