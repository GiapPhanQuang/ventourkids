import { useCallback, useEffect, useMemo, useState } from 'react'
import { toast } from 'sonner'
import { ChevronLeft, ChevronRight, Lock, Navigation, Upload, Users } from 'lucide-react'

import Button from '../../../shared/components/ui/Button'
import Card from '../../../shared/components/ui/Card'
import EmptyState from '../../../shared/components/ui/EmptyState'
import { assignStudentToVehicle, lockOperationPlanRoster } from '../api/operationPlanApi'
import { autoAssignOperationVehicles } from '../api/operationVehicleApi'
import {
  assignSelectedStudentTracker,
  listAvailableGpsDevices,
  listPlanTrackerAssignments,
  unassignTracker,
} from '../api/opPlanTrackingApi'
import { rosterApi } from '../../roster/api/rosterApi'
import RosterImportModal from '../../roster/components/RosterImportModal'

function bookingLabel(booking) {
  if (!booking) return ''
  return booking.displayName || booking.name || `Booking ${booking.id?.slice(0, 8) || ''}`
}

function groupByClass(students, classKey = (s) => s.className || 'Chưa có lớp') {
  const map = new Map()
  for (const s of students) {
    const key = classKey(s)
    if (!map.has(key)) map.set(key, [])
    map.get(key).push(s)
  }
  return [...map.entries()].sort(([a], [b]) => a.localeCompare(b, 'vi'))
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

function StudentRow({ student, plan, canEdit, onAssigned, gpsAssignment, onAssignGps, onUnassignGps }) {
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
        <p className="text-xs text-neutral-500">
          {student.className || '—'}
          {gpsAssignment?.deviceCode ? ` · GPS ${gpsAssignment.deviceCode}` : ''}
        </p>
      </div>
      <div className="flex shrink-0 items-center gap-2">
        {canEdit && (
          gpsAssignment ? (
            <Button size="sm" variant="ghost" onClick={() => onUnassignGps?.(gpsAssignment)}>
              Gỡ GPS
            </Button>
          ) : (
            <Button size="sm" variant="ghost" icon={<Navigation size={12} />} onClick={() => onAssignGps?.(student)}>
              GPS
            </Button>
          )
        )}
        <select
          value={student.operationVehicleId || ''}
          disabled={!canEdit}
          onChange={handleChange}
          className="w-36 rounded-lg border border-neutral-300 px-2 py-1 text-xs disabled:bg-neutral-50"
        >
          <option value="">Chưa xếp xe</option>
          {plan.vehicles.map((v) => (
            <option key={v.id} value={v.id}>
              {v.vehicleType} {v.plateNumber ? `(${v.plateNumber})` : ''}
            </option>
          ))}
        </select>
      </div>
    </div>
  )
}

function ClassGroupedList({ students, plan, canEdit, onAssigned, gpsByStudent, onAssignGps, onUnassignGps, emptyText }) {
  const groups = useMemo(() => groupByClass(students), [students])

  if (students.length === 0) {
    return <p className="py-4 text-center text-xs text-neutral-400">{emptyText}</p>
  }

  const assignClass = async (classStudents, vehicleId) => {
    if (!vehicleId) return
    try {
      await Promise.all(
        classStudents.map((s) =>
          assignStudentToVehicle(plan.id, s.id, { operationVehicleId: vehicleId }),
        ),
      )
      toast.success(`Đã xếp ${classStudents.length} em cùng lớp lên xe.`)
      onAssigned?.()
    } catch (error) {
      toast.error(error?.message || 'Xếp lớp không thành công.')
    }
  }

  return (
    <div className="mt-2 space-y-3">
      {groups.map(([className, members]) => (
        <div key={className}>
          <div className="mb-1 flex flex-wrap items-center justify-between gap-2">
            <p className="text-xs font-semibold text-neutral-700">
              Lớp {className} · {members.length}
            </p>
            {canEdit && (
              <select
                defaultValue=""
                onChange={(e) => {
                  const value = e.target.value
                  e.target.value = ''
                  void assignClass(members, value)
                }}
                className="rounded-lg border border-neutral-300 px-2 py-1 text-[11px]"
              >
                <option value="">Xếp cả lớp vào xe…</option>
                {plan.vehicles.map((v) => (
                  <option key={v.id} value={v.id}>
                    {v.vehicleType} {v.plateNumber ? `(${v.plateNumber})` : ''}
                  </option>
                ))}
              </select>
            )}
          </div>
          {members.map((s) => (
            <StudentRow
              key={s.id}
              student={s}
              plan={plan}
              canEdit={canEdit}
              onAssigned={onAssigned}
              gpsAssignment={gpsByStudent[s.id]}
              onAssignGps={onAssignGps}
              onUnassignGps={onUnassignGps}
            />
          ))}
        </div>
      ))}
    </div>
  )
}

function SelectedStudentGpsModal({ open, student, plan, onClose, onDone }) {
  const [deviceCode, setDeviceCode] = useState('')
  const [reason, setReason] = useState('')
  const [schoolConfirmed, setSchoolConfirmed] = useState(false)
  const [trackers, setTrackers] = useState([])
  const [saving, setSaving] = useState(false)

  useEffect(() => {
    if (!open) return
    listAvailableGpsDevices()
      .then(setTrackers)
      .catch(() => setTrackers([]))
  }, [open])

  if (!open || !student) return null

  const handleSubmit = async (e) => {
    e.preventDefault()
    if (!deviceCode.trim()) {
      toast.error('Chọn hoặc nhập mã thiết bị GPS.')
      return
    }
    if (!reason.trim()) {
      toast.error('Nhập lý do theo dõi học sinh.')
      return
    }
    if (!schoolConfirmed) {
      toast.error('Cần xác nhận nhà trường đã ủy quyền.')
      return
    }
    setSaving(true)
    try {
      await assignSelectedStudentTracker({
        deviceCode: deviceCode.trim(),
        operationPlanId: plan.id,
        rosterStudentId: student.id,
        selectedTrackerReason: reason.trim(),
        schoolConfirmedAuthorization: true,
      })
      toast.success('Đã gán GPS cho học sinh.')
      onDone?.()
      onClose?.()
    } catch (error) {
      toast.error(error?.message || 'Gán GPS không thành công.')
    } finally {
      setSaving(false)
    }
  }

  return (
    <div className="fixed inset-0 z-50 flex items-center justify-center bg-black/40 p-4">
      <form onSubmit={handleSubmit} className="w-full max-w-md space-y-3 rounded-xl bg-white p-4 shadow-xl">
        <h3 className="text-sm font-semibold text-neutral-900">Gán GPS học sinh đặc biệt</h3>
        <p className="text-xs text-neutral-500">
          {student.fullName || student.fullNameMasked}
          {student.className ? ` · ${student.className}` : ''}
        </p>
        <label className="block text-xs text-neutral-500">
          Thiết bị GPS
          <select
            value={deviceCode}
            onChange={(e) => setDeviceCode(e.target.value)}
            className="mt-1 w-full rounded-lg border border-neutral-300 px-2.5 py-1.5 text-sm"
          >
            <option value="">Chọn thiết bị available…</option>
            {trackers.map((t) => (
              <option key={t.id || t.deviceCode} value={t.deviceCode}>
                {t.deviceCode}
              </option>
            ))}
          </select>
        </label>
        <label className="block text-xs text-neutral-500">
          Hoặc nhập mã thiết bị
          <input
            value={deviceCode}
            onChange={(e) => setDeviceCode(e.target.value)}
            className="mt-1 w-full rounded-lg border border-neutral-300 px-2.5 py-1.5 text-sm"
            placeholder="VTK-…"
          />
        </label>
        <label className="block text-xs text-neutral-500">
          Lý do theo dõi
          <textarea
            value={reason}
            onChange={(e) => setReason(e.target.value)}
            rows={2}
            className="mt-1 w-full rounded-lg border border-neutral-300 px-2.5 py-1.5 text-sm"
            placeholder="Ví dụ: HS cần theo dõi y tế theo yêu cầu nhà trường"
          />
        </label>
        <label className="flex items-start gap-2 text-xs text-neutral-700">
          <input
            type="checkbox"
            checked={schoolConfirmed}
            onChange={(e) => setSchoolConfirmed(e.target.checked)}
            className="mt-0.5"
          />
          Nhà trường đã xác nhận ủy quyền gán GPS cho học sinh này
        </label>
        <div className="flex justify-end gap-2 pt-1">
          <Button type="button" size="sm" variant="ghost" onClick={onClose} disabled={saving}>
            Huỷ
          </Button>
          <Button type="submit" size="sm" disabled={saving}>
            {saving ? 'Đang gán…' : 'Gán GPS'}
          </Button>
        </div>
      </form>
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
  const [autoAssigning, setAutoAssigning] = useState(false)
  const [gpsAssignments, setGpsAssignments] = useState([])
  const [gpsTarget, setGpsTarget] = useState(null)

  const loadGps = useCallback(async () => {
    try {
      const list = await listPlanTrackerAssignments(plan.id)
      setGpsAssignments((list || []).filter((a) => a.active && a.targetType === 'SELECTED_STUDENT'))
    } catch {
      setGpsAssignments([])
    }
  }, [plan.id])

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
    void loadGps()
    // eslint-disable-next-line react-hooks/exhaustive-deps -- reload when plan/booking changes
  }, [plan.bookingId, plan.rosterLockedAt, plan.vehicles?.length])

  const handleImported = () => {
    reload()
    void loadPage(0)
  }

  const refresh = () => {
    reload()
    void loadPage(page)
    void loadGps()
  }

  const gpsByStudent = useMemo(() => {
    const map = {}
    for (const a of gpsAssignments) {
      if (a.rosterStudentId) map[a.rosterStudentId] = a
    }
    return map
  }, [gpsAssignments])

  const handleAutoAssign = async () => {
    setAutoAssigning(true)
    try {
      const result = await autoAssignOperationVehicles(plan.id)
      toast.success(`Đã tự động xếp ${result.assignedCount} em theo lớp.`)
      refresh()
    } catch (error) {
      toast.error(error?.message || 'Tự động xếp xe không thành công.')
    } finally {
      setAutoAssigning(false)
    }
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
      <div className="flex flex-wrap items-center justify-between gap-3">
        <p className="text-xs text-neutral-500">
          {totalActive} học sinh ACTIVE · trang {page + 1}/{Math.max(totalPages, 1)} ({PAGE_SIZE}/trang).
          Gom theo lớp để xếp xe; GPS học sinh đặc biệt cần lý do + ủy quyền trường.
        </p>
        <div className="flex flex-wrap items-center gap-2">
          {canEdit && (
            <Button size="sm" variant="outline" disabled={autoAssigning} onClick={handleAutoAssign}>
              {autoAssigning ? 'Đang xếp…' : 'Tự động xếp theo lớp'}
            </Button>
          )}
          <LockRosterButton plan={plan} canEdit={canEdit} studentCount={totalActive} reload={refresh} />
          {importButton}
        </div>
      </div>

      {gpsAssignments.length > 0 && (
        <Card>
          <p className="text-xs font-medium uppercase tracking-wide text-neutral-400">
            GPS học sinh đặc biệt ({gpsAssignments.length})
          </p>
          <ul className="mt-2 space-y-1.5">
            {gpsAssignments.map((a) => {
              const student = students.find((s) => s.id === a.rosterStudentId)
              return (
                <li key={a.assignmentId || a.id} className="flex items-center justify-between gap-2 text-sm">
                  <span className="text-neutral-800">
                    {student?.fullName || student?.fullNameMasked || a.rosterStudentId?.slice(0, 8)}
                    <span className="text-xs text-neutral-500"> · {a.deviceCode}</span>
                  </span>
                  {canEdit && (
                    <Button
                      size="sm"
                      variant="ghost"
                      onClick={async () => {
                        try {
                          await unassignTracker(a.assignmentId || a.id)
                          toast.success('Đã gỡ GPS.')
                          void loadGps()
                        } catch (error) {
                          toast.error(error?.message || 'Gỡ GPS không thành công.')
                        }
                      }}
                    >
                      Gỡ
                    </Button>
                  )}
                </li>
              )
            })}
          </ul>
        </Card>
      )}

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
          <ClassGroupedList
            students={unassigned}
            plan={plan}
            canEdit={canEdit}
            onAssigned={refresh}
            gpsByStudent={gpsByStudent}
            onAssignGps={setGpsTarget}
            onUnassignGps={async (assignment) => {
              try {
                await unassignTracker(assignment.assignmentId || assignment.id)
                toast.success('Đã gỡ GPS.')
                void loadGps()
              } catch (error) {
                toast.error(error?.message || 'Gỡ GPS không thành công.')
              }
            }}
            emptyText="Tất cả trên trang đã xếp xe."
          />
        </Card>
        {plan.vehicles.map((vehicle) => {
          const members = students.filter((s) => s.operationVehicleId === vehicle.id)
          return (
            <Card key={vehicle.id}>
              <p className="text-xs font-medium uppercase tracking-wide text-neutral-400">
                {vehicle.vehicleType} {vehicle.plateNumber ? `(${vehicle.plateNumber})` : ''} · trang này ({members.length})
                {typeof vehicle.studentCount === 'number' ? ` · tổng xe ${vehicle.studentCount}` : ''}
              </p>
              <ClassGroupedList
                students={members}
                plan={plan}
                canEdit={canEdit}
                onAssigned={refresh}
                gpsByStudent={gpsByStudent}
                onAssignGps={setGpsTarget}
                onUnassignGps={async (assignment) => {
                  try {
                    await unassignTracker(assignment.assignmentId || assignment.id)
                    toast.success('Đã gỡ GPS.')
                    void loadGps()
                  } catch (error) {
                    toast.error(error?.message || 'Gỡ GPS không thành công.')
                  }
                }}
                emptyText="Không có học sinh trang này trên xe."
              />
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
      <SelectedStudentGpsModal
        open={Boolean(gpsTarget)}
        student={gpsTarget}
        plan={plan}
        onClose={() => setGpsTarget(null)}
        onDone={() => void loadGps()}
      />
    </div>
  )
}

export default StudentsTab
