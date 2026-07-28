import { useCallback, useEffect, useMemo, useState } from 'react'
import { toast } from 'sonner'
import { ChevronLeft, ChevronRight, Lock, MessageSquare, Navigation, ShieldCheck, Upload, Users } from 'lucide-react'

import Button from '../../../shared/components/ui/Button'
import Card from '../../../shared/components/ui/Card'
import EmptyState from '../../../shared/components/ui/EmptyState'
import { useAuthStore } from '../../auth/store/authStore'
import { canInviteParents, canRecordAuthorizationsAsStaff } from '../../auth/accessControl'
import { assignStudentToVehicle, lockOperationPlanRoster } from '../api/operationPlanApi'
import {
  AUTHORIZATION_SCOPE_LABELS,
  listAuthorizationRecords,
} from '../api/authorizationRecordApi'
import { autoAssignOperationVehicles } from '../api/operationVehicleApi'
import {
  assignSelectedStudentTracker,
  listAvailableGpsDevices,
  listPlanTrackerAssignments,
  unassignTracker,
} from '../api/opPlanTrackingApi'
import { rosterApi } from '../../roster/api/rosterApi'
import { parentInvitationApi, fieldInvitationApi } from '../../roster/api/parentInvitationApi'
import RosterImportModal from '../../roster/components/RosterImportModal'
import InviteParentDialog from '../../roster/components/InviteParentDialog'
import RecordAuthorizationDialog from './RecordAuthorizationDialog'

const INVITE_OUTCOME_LABEL = {
  INVITED: 'Đã mời',
  RESENT: 'Gửi lại',
  LINKED_EXISTING_ACTIVE: 'Đã liên kết',
  LINKED_EXISTING: 'Đã liên kết',
  SKIPPED_NO_PHONE: 'Thiếu SĐT',
  FAILED: 'Lỗi',
  NOT_INVITED: 'Chưa mời',
}

const FIELD_LINKED_OUTCOMES = new Set(['INVITED', 'RESENT', 'LINKED_EXISTING', 'LINKED_EXISTING_ACTIVE'])

function formatVehicleOption(v) {
  const label = v.externalLabel || v.vehicleType || 'Xe'
  const plate = v.plateNumber ? ` (${v.plateNumber})` : ''
  const typeHint = v.externalLabel && v.vehicleType ? ` · ${v.vehicleType}` : ''
  return `${label}${plate}${typeHint}`
}

const AUTH_SCOPE_SHORT = {
  FACE_ATTENDANCE: 'Face',
  MEDIA_VISIBILITY: 'Media',
  LIVESTREAM_ACCESS: 'Live',
  INDIVIDUAL_TRACKER: 'GPS',
}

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

function LockRosterButton({ plan, booking, canEdit, studentCount, reload }) {
  const [loading, setLoading] = useState(false)
  const [dialogOpen, setDialogOpen] = useState(false)
  const [phoneConfirmed, setPhoneConfirmed] = useState(false)
  const [note, setNote] = useState('')

  const needsPhoneAttestation =
    booking?.channel === 'OFFLINE' || !plan.schoolRosterConfirmedAt

  // ONLINE with school confirm already done → simple lock; otherwise dialog (attestation or remind).
  const useDialog =
    booking?.channel === 'OFFLINE' ||
    (booking?.channel !== 'OFFLINE' && !plan.schoolRosterConfirmedAt)

  if (plan.rosterLockedAt) {
    return (
      <div className="flex flex-wrap items-center gap-2">
        <span className="inline-flex items-center gap-1.5 rounded-lg bg-emerald-50 px-3 py-1.5 text-xs font-medium text-emerald-700">
          <Lock size={14} />
          Đã chốt danh sách ({new Date(plan.rosterLockedAt).toLocaleString('vi-VN')})
        </span>
        {plan.schoolRosterConfirmedAt ? (
          <span className="rounded-lg bg-sky-50 px-2.5 py-1 text-[11px] font-medium text-sky-800">
            {plan.schoolRosterConfirmationChannel === 'PHONE_PROXY'
              ? 'Xác nhận hộ (ĐT)'
              : 'Trường đã xác nhận sĩ số'}
          </span>
        ) : null}
      </div>
    )
  }

  if (!canEdit) {
    return plan.schoolRosterConfirmedAt ? (
      <span className="rounded-lg bg-sky-50 px-2.5 py-1 text-[11px] font-medium text-sky-800">
        {plan.schoolRosterConfirmationChannel === 'PHONE_PROXY'
          ? 'Xác nhận hộ (ĐT) — chờ chốt danh sách'
          : 'Trường đã xác nhận sĩ số — chờ Ops chốt'}
      </span>
    ) : null
  }

  const doLock = async (payload) => {
    setLoading(true)
    try {
      await lockOperationPlanRoster(plan.id, payload)
      toast.success('Đã chốt danh sách học sinh.')
      setDialogOpen(false)
      reload()
    } catch (error) {
      toast.error(error?.message || 'Chốt danh sách không thành công.')
    } finally {
      setLoading(false)
    }
  }

  const handleClick = () => {
    if (useDialog) {
      setPhoneConfirmed(false)
      setNote('')
      setDialogOpen(true)
      return
    }
    void doLock({})
  }

  const handleConfirmDialog = () => {
    if (needsPhoneAttestation && booking?.channel === 'OFFLINE' && !phoneConfirmed) {
      toast.error('Cần xác nhận đã liên hệ trường qua điện thoại/tin nhắn.')
      return
    }
    if (booking?.channel !== 'OFFLINE' && !plan.schoolRosterConfirmedAt) {
      toast.error('Trường chưa xác nhận sĩ số trên web. Nhờ School Rep xác nhận, hoặc dùng kênh OFFLINE.')
      return
    }
    void doLock({
      schoolConfirmedViaPhone: booking?.channel === 'OFFLINE' ? true : undefined,
      confirmationNote: note.trim() || undefined,
    })
  }

  return (
    <>
      <div className="flex flex-wrap items-center gap-2">
        {plan.schoolRosterConfirmedAt ? (
          <span className="rounded-lg bg-sky-50 px-2.5 py-1 text-[11px] font-medium text-sky-800">
            {plan.schoolRosterConfirmationChannel === 'PHONE_PROXY'
              ? 'Xác nhận hộ (ĐT)'
              : 'Trường đã xác nhận sĩ số'}
          </span>
        ) : (
          <span className="rounded-lg bg-amber-50 px-2.5 py-1 text-[11px] font-medium text-amber-800">
            Chưa xác nhận sĩ số
          </span>
        )}
        <Button
          variant="outline"
          size="sm"
          icon={<Lock size={14} />}
          onClick={handleClick}
          disabled={loading || studentCount === 0}
          title={studentCount === 0 ? 'Chưa có học sinh nào để chốt' : undefined}
        >
          {loading ? 'Đang chốt...' : 'Chốt danh sách'}
        </Button>
      </div>

      {dialogOpen ? (
        <div className="fixed inset-0 z-50 flex items-center justify-center bg-black/40 p-4">
          <div className="w-full max-w-md space-y-3 rounded-xl bg-white p-4 shadow-xl">
            <h3 className="text-sm font-semibold text-neutral-900">Chốt danh sách học sinh</h3>
            {booking?.channel === 'OFFLINE' ? (
              <>
                <p className="text-xs text-neutral-600">
                  Booking OFFLINE — trường không dùng web. Xác nhận đã đối chiếu sĩ số với trường qua
                  điện thoại hoặc tin nhắn trước khi chốt.
                </p>
                <label className="flex items-start gap-2 text-xs text-neutral-800">
                  <input
                    type="checkbox"
                    className="mt-0.5"
                    checked={phoneConfirmed}
                    onChange={(e) => setPhoneConfirmed(e.target.checked)}
                  />
                  Đã xác nhận với trường qua điện thoại/tin nhắn
                </label>
                <label className="block text-xs text-neutral-500">
                  Ghi chú (tuỳ chọn)
                  <textarea
                    value={note}
                    onChange={(e) => setNote(e.target.value)}
                    rows={2}
                    className="mt-1 w-full rounded-lg border border-neutral-300 px-2.5 py-1.5 text-sm"
                    placeholder="Ví dụ: Đã gọi cô Mai — xác nhận 45 HS"
                  />
                </label>
              </>
            ) : (
              <p className="text-xs text-amber-700">
                Booking ONLINE — cần School Rep bấm &quot;Xác nhận sĩ số&quot; trên web trước khi Ops
                chốt danh sách.
              </p>
            )}
            <div className="flex justify-end gap-2 pt-1">
              <Button type="button" size="sm" variant="ghost" onClick={() => setDialogOpen(false)} disabled={loading}>
                Huỷ
              </Button>
              <Button
                type="button"
                size="sm"
                onClick={handleConfirmDialog}
                disabled={loading || (booking?.channel !== 'OFFLINE' && !plan.schoolRosterConfirmedAt)}
              >
                {loading ? 'Đang chốt…' : 'Xác nhận chốt'}
              </Button>
            </div>
          </div>
        </div>
      ) : null}
    </>
  )
}

function StudentRow({
  student,
  plan,
  canEdit,
  onAssigned,
  gpsAssignment,
  onAssignGps,
  onUnassignGps,
  canInvite,
  selected,
  onToggleSelect,
  inviteOutcome,
  dualRoleHint,
  authBadges,
}) {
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
      <div className="flex min-w-0 items-start gap-2">
        {canInvite || canEdit ? (
          <input
            type="checkbox"
            className="mt-1"
            checked={selected}
            onChange={() => onToggleSelect?.(student.id)}
            aria-label={`Chọn ${student.fullName || student.fullNameMasked}`}
          />
        ) : null}
        <div className="min-w-0">
          <p className="truncate text-sm font-medium text-neutral-900">{student.fullName || student.fullNameMasked}</p>
          <p className="text-xs text-neutral-500">
            {student.className || '—'}
            {student.parentPhoneMasked ? ` · ${student.parentPhoneMasked}` : ''}
            {gpsAssignment?.deviceCode ? ` · GPS ${gpsAssignment.deviceCode}` : ''}
          </p>
          <div className="mt-1 flex flex-wrap gap-1">
            {inviteOutcome ? (
              <span className="rounded bg-sky-50 px-1.5 py-0.5 text-[10px] font-medium text-sky-700">
                {INVITE_OUTCOME_LABEL[inviteOutcome] || inviteOutcome}
              </span>
            ) : null}
            {dualRoleHint ? (
              <span
                className="rounded bg-amber-50 px-1.5 py-0.5 text-[10px] font-medium text-amber-800"
                title={dualRoleHint}
              >
                {dualRoleHint}
              </span>
            ) : null}
            {(authBadges || []).map((b) => (
              <span
                key={b.scope}
                className={`rounded px-1.5 py-0.5 text-[10px] font-medium ${
                  b.authorized ? 'bg-emerald-50 text-emerald-800' : 'bg-neutral-100 text-neutral-500'
                }`}
                title={AUTHORIZATION_SCOPE_LABELS[b.scope] || b.scope}
              >
                {b.short}
              </span>
            ))}
          </div>
        </div>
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
              {formatVehicleOption(v)}
            </option>
          ))}
        </select>
      </div>
    </div>
  )
}

function ClassGroupedList({
  students,
  plan,
  canEdit,
  onAssigned,
  gpsByStudent,
  onAssignGps,
  onUnassignGps,
  emptyText,
  canInvite,
  selectedIds,
  onToggleSelect,
  inviteStatusMap,
  dualRoleByStudentId,
  authByStudentId,
}) {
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
                    {formatVehicleOption(v)}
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
              canInvite={canInvite}
              selected={selectedIds?.has(s.id)}
              onToggleSelect={onToggleSelect}
              inviteOutcome={inviteStatusMap?.[s.id]}
              dualRoleHint={dualRoleByStudentId?.[s.id]}
              authBadges={authByStudentId?.[s.id]}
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
function StudentsTab({ plan, booking, accompanying = [], canEdit, reload, onStatsChange }) {
  const user = useAuthStore((state) => state.user)
  const canInvite = canInviteParents(user)
  const canRecordAuth = canRecordAuthorizationsAsStaff(user)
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
  const [selectedIds, setSelectedIds] = useState(() => new Set())
  const [inviteStatusMap, setInviteStatusMap] = useState({})
  const [fieldInviteByPhone, setFieldInviteByPhone] = useState({})
  const [parentInviteModal, setParentInviteModal] = useState({ open: false, isResend: false })
  const [authRecords, setAuthRecords] = useState([])
  const [authDialogOpen, setAuthDialogOpen] = useState(false)

  const loadAuthRecords = useCallback(async () => {
    if (!plan.id) {
      setAuthRecords([])
      return
    }
    try {
      const rows = await listAuthorizationRecords(plan.id)
      setAuthRecords(rows || [])
    } catch {
      setAuthRecords([])
    }
  }, [plan.id])

  const loadGps = useCallback(async () => {
    try {
      const list = await listPlanTrackerAssignments(plan.id)
      setGpsAssignments((list || []).filter((a) => a.active && a.targetType === 'SELECTED_STUDENT'))
    } catch {
      setGpsAssignments([])
    }
  }, [plan.id])

  const loadInviteStatuses = useCallback(async () => {
    if (!canInvite || !plan.id) {
      setInviteStatusMap({})
      setFieldInviteByPhone({})
      return
    }
    try {
      const [parentInvites, fieldInvites] = await Promise.all([
        parentInvitationApi.listInvitations(plan.id),
        fieldInvitationApi.listFieldInvitations(plan.id),
      ])
      const parentMap = {}
      for (const inv of parentInvites || []) {
        if (inv.rosterStudentId) parentMap[inv.rosterStudentId] = inv.outcome
      }
      setInviteStatusMap(parentMap)

      const phoneMap = {}
      for (const inv of fieldInvites || []) {
        const phone = inv.phoneMasked
        if (phone && FIELD_LINKED_OUTCOMES.has(inv.outcome)) {
          phoneMap[phone] = inv.outcome
        }
      }
      setFieldInviteByPhone(phoneMap)
    } catch {
      setInviteStatusMap({})
      setFieldInviteByPhone({})
    }
  }, [canInvite, plan.id])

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
    void loadInviteStatuses()
    void loadAuthRecords()
    setSelectedIds(new Set())
    // eslint-disable-next-line react-hooks/exhaustive-deps -- reload when plan/booking changes
  }, [plan.bookingId, plan.rosterLockedAt, plan.vehicles?.length])

  const accompanyingParentPhones = useMemo(() => {
    const set = new Set()
    for (const a of accompanying) {
      if (a.participantRole !== 'ACCOMPANYING_PARENT') continue
      const phone = a.phoneMasked || a.parentPhoneMasked
      if (phone) set.add(phone)
    }
    return set
  }, [accompanying])

  const dualRoleByStudentId = useMemo(() => {
    const map = {}
    for (const s of students) {
      const phone = s.parentPhoneMasked
      if (!phone || !accompanyingParentPhones.has(phone)) continue
      const fieldDone = FIELD_LINKED_OUTCOMES.has(fieldInviteByPhone[phone])
      map[s.id] = fieldDone
        ? 'Cũng là PH đi kèm'
        : 'Cũng là PH đi kèm — cần mời field để điểm danh/livestream'
    }
    return map
  }, [students, accompanyingParentPhones, fieldInviteByPhone])

  const authByStudentId = useMemo(() => {
    const map = {}
    for (const row of authRecords) {
      if (!row?.rosterStudentId || !row.scope) continue
      if (!map[row.rosterStudentId]) map[row.rosterStudentId] = []
      map[row.rosterStudentId].push({
        scope: row.scope,
        authorized: Boolean(row.authorized),
        short: AUTH_SCOPE_SHORT[row.scope] || row.scope,
      })
    }
    return map
  }, [authRecords])

  const handleImported = () => {
    reload()
    void loadPage(0)
    void loadInviteStatuses()
    void loadAuthRecords()
  }

  const refresh = () => {
    reload()
    void loadPage(page)
    void loadGps()
    void loadInviteStatuses()
    void loadAuthRecords()
  }

  const toggleSelect = (id) => {
    setSelectedIds((prev) => {
      const next = new Set(prev)
      if (next.has(id)) next.delete(id)
      else next.add(id)
      return next
    })
  }

  const selectedStudentsForInvite = useMemo(
    () => students.filter((s) => selectedIds.has(s.id)),
    [students, selectedIds],
  )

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

  const listProps = {
    plan,
    canEdit,
    onAssigned: refresh,
    gpsByStudent,
    onAssignGps: setGpsTarget,
    onUnassignGps: async (assignment) => {
      try {
        await unassignTracker(assignment.assignmentId || assignment.id)
        toast.success('Đã gỡ GPS.')
        void loadGps()
      } catch (error) {
        toast.error(error?.message || 'Gỡ GPS không thành công.')
      }
    },
    canInvite: canInvite || canRecordAuth,
    selectedIds,
    onToggleSelect: toggleSelect,
    inviteStatusMap,
    dualRoleByStudentId,
    authByStudentId,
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

  const inviteDialog = canInvite ? (
    <InviteParentDialog
      open={parentInviteModal.open}
      onClose={() => setParentInviteModal({ open: false, isResend: false })}
      operationPlanId={plan.id}
      isResend={parentInviteModal.isResend}
      selectedStudents={selectedStudentsForInvite}
      onSuccess={() => {
        void loadInviteStatuses()
        setSelectedIds(new Set())
      }}
    />
  ) : null

  const authDialog = canRecordAuth ? (
    <RecordAuthorizationDialog
      open={authDialogOpen}
      onClose={() => setAuthDialogOpen(false)}
      operationPlanId={plan.id}
      students={selectedStudentsForInvite}
      bookingChannel={booking?.channel}
      mode="staff"
      onSuccess={() => {
        void loadAuthRecords()
        setSelectedIds(new Set())
      }}
    />
  ) : null

  if (loading && students.length === 0) {
    return (
      <>
        <p className="py-8 text-center text-sm text-neutral-500">Đang tải học sinh...</p>
        {importModal}
        {inviteDialog}
        {authDialog}
      </>
    )
  }

  if (totalActive === 0 && students.length === 0) {
    return (
      <>
        <EmptyState
          icon={Users}
          title="Chưa có học sinh trong roster"
          description="Import file danh sách học sinh (+ PH/GV) — không gồm cột Xe. Phân xe import riêng ở tab Xe."
          action={importButton}
        />
        {importModal}
        {inviteDialog}
        {authDialog}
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
          {canInvite && (
            <>
              <Button
                size="sm"
                variant="outline"
                icon={<MessageSquare size={14} />}
                disabled={selectedIds.size === 0}
                onClick={() => setParentInviteModal({ open: true, isResend: false })}
              >
                Mời phụ huynh ({selectedIds.size})
              </Button>
              <Button
                size="sm"
                variant="ghost"
                disabled={selectedIds.size === 0}
                onClick={() => setParentInviteModal({ open: true, isResend: true })}
              >
                Gửi lại
              </Button>
            </>
          )}
          {canRecordAuth && (
            <Button
              size="sm"
              variant="outline"
              icon={<ShieldCheck size={14} />}
              disabled={selectedIds.size === 0}
              onClick={() => setAuthDialogOpen(true)}
            >
              Ghi ủy quyền ({selectedIds.size})
            </Button>
          )}
          {canEdit && (
            <Button size="sm" variant="outline" disabled={autoAssigning} onClick={handleAutoAssign}>
              {autoAssigning ? 'Đang xếp…' : 'Tự động xếp theo lớp'}
            </Button>
          )}
          <LockRosterButton
            plan={plan}
            booking={booking}
            canEdit={canEdit}
            studentCount={totalActive}
            reload={refresh}
          />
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
            emptyText="Tất cả trên trang đã xếp xe."
            {...listProps}
          />
        </Card>
        {plan.vehicles.map((vehicle) => {
          const members = students.filter((s) => s.operationVehicleId === vehicle.id)
          return (
            <Card key={vehicle.id}>
              <p className="text-xs font-medium uppercase tracking-wide text-neutral-400">
                {formatVehicleOption(vehicle)} · trang này ({members.length})
                {typeof vehicle.studentCount === 'number' ? ` · tổng xe ${vehicle.studentCount}` : ''}
              </p>
              <ClassGroupedList
                students={members}
                emptyText="Không có học sinh trang này trên xe."
                {...listProps}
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
      {inviteDialog}
      {authDialog}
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
