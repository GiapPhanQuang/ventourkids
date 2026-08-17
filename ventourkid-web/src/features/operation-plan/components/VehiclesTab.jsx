import { useCallback, useEffect, useMemo, useState } from 'react'
import { AlertTriangle, ArrowLeft, Bus, Navigation, Pencil, Plus, ScanFace, Trash2, Upload, UserCog, Users } from 'lucide-react'
import { toast } from 'sonner'

import Button from '../../../shared/components/ui/Button'
import Card from '../../../shared/components/ui/Card'
import EmptyState from '../../../shared/components/ui/EmptyState'
import InlineSpinner from '../../../shared/components/ui/InlineSpinner'
import RosterImportModal from '../../roster/components/RosterImportModal'
import { rosterApi } from '../../roster/api/rosterApi'
import { assignStudentToVehicle } from '../api/operationPlanApi'
import {
  AUTHORIZATION_SCOPE_LABELS,
  listAuthorizationRecords,
} from '../api/authorizationRecordApi'
import {
  assignOperationVehicleTracker,
  clearVehicleGuidePlacement,
  createOperationVehicle,
  deleteOperationVehicle,
  linkOperationVehicleToRegistry,
  placeVehicleGuide,
  updateOperationVehicle,
} from '../api/operationVehicleApi'
import { listPlanTrackerAssignments, unassignTracker } from '../api/opPlanTrackingApi'
import { listVehicles } from '../../resource/api/vehicleApi'
import { listTrackers } from '../../resource/api/trackerApi'
import FaceEnrollmentBadge, { isFaceEnrollmentComplete } from './FaceEnrollmentBadge'
import LockRosterButton from './LockRosterButton'
import SelectedStudentGpsModal from './SelectedStudentGpsModal'
import RosterStudentFormDialog from '../../roster/components/RosterStudentFormDialog'
import {
  formatImportedVsContracted,
  resolveContractedStudentCount,
  rosterCountDiffers,
} from '../utils/rosterContractCount'

const AUTH_SCOPE_SHORT = {
  FACE_ATTENDANCE: 'Face',
}

function normalizeDriverPhone(value) {
  let normalized = String(value || '').trim().replace(/[\s().-]/g, '')
  if (normalized.startsWith('00')) normalized = `+${normalized.slice(2)}`
  if (/^0\d{8,10}$/.test(normalized)) normalized = `+84${normalized.slice(1)}`
  if (/^84\d{8,10}$/.test(normalized)) normalized = `+${normalized}`
  return normalized
}

function isValidDriverPhone(value) {
  return /^\+[1-9]\d{7,14}$/.test(normalizeDriverPhone(value))
}

const ACCOMPANYING_ROLE_LABELS = {
  TEACHER: 'Giáo viên',
  HOMEROOM_TEACHER: 'Giáo viên chủ nhiệm',
  ACCOMPANYING_PARENT: 'Phụ huynh đi kèm',
}

function bookingLabel(booking) {
  if (!booking) return ''
  return booking.code || booking.bookingCode || booking.id || ''
}

function guideSummaryForVehicle(vehicleId, accompanying) {
  const guides = (accompanying || []).filter(
    (a) => a.participantRole === 'TOUR_GUIDE' && a.operationVehicleId === vehicleId,
  )
  if (guides.length === 0) return null
  if (guides.length === 1) return guides[0].fullName || guides[0].fullNameMasked
  return `${guides.length} HDV`
}

function VehicleCard({ vehicle, accompanying, onOpen }) {
  const overCapacity = vehicle.seatCapacity != null && vehicle.studentCount > vehicle.seatCapacity
  const guideSummary = guideSummaryForVehicle(vehicle.id, accompanying)
  return (
    <button
      type="button"
      onClick={() => onOpen(vehicle)}
      className="w-full rounded-xl border border-neutral-200 bg-white p-4 text-left shadow-sm transition hover:border-sky-300 hover:shadow"
    >
      <div className="flex items-start justify-between gap-2">
        <div className="min-w-0">
          {vehicle.externalLabel ? (
            <p className="truncate text-sm font-semibold text-neutral-900">{vehicle.externalLabel}</p>
          ) : (
            <p className="truncate text-sm font-semibold text-neutral-900">{vehicle.vehicleType}</p>
          )}
          <p className="mt-0.5 text-xs text-neutral-500">{vehicle.vehicleType}</p>
        </div>
        <Bus size={18} className="shrink-0 text-sky-600" />
      </div>
      <p className={`mt-3 flex items-center gap-1.5 text-xs ${overCapacity ? 'text-red-600' : 'text-neutral-600'}`}>
        <Users size={12} />
        {vehicle.studentCount ?? 0} học sinh
        {vehicle.seatCapacity != null ? ` / ${vehicle.seatCapacity} chỗ` : ''}
        {overCapacity ? <AlertTriangle size={12} /> : null}
      </p>
      {vehicle.plateNumber ? (
        <p className="mt-1 text-[11px] text-neutral-500">Biển số: {vehicle.plateNumber}</p>
      ) : (
        <p className="mt-1 text-[11px] text-amber-700">Chưa gán xe thật / biển số</p>
      )}
      {vehicle.trackerDeviceCode ? (
        <p className="mt-1 text-[11px] text-emerald-700">Tracker: {vehicle.trackerDeviceCode}</p>
      ) : (vehicle.studentCount ?? 0) > 0 ? (
        <p className="mt-1 text-[11px] text-amber-700">Chưa gán tracker — bắt buộc trước READY</p>
      ) : (
        <p className="mt-1 text-[11px] text-neutral-400">Chưa gán tracker</p>
      )}
      {guideSummary ? (
        <p className="mt-1 text-[11px] text-violet-700">HDV: {guideSummary}</p>
      ) : (vehicle.studentCount ?? 0) > 0 ? (
        <p className="mt-1 text-[11px] text-amber-700">Chưa xếp HDV — bắt buộc trước READY</p>
      ) : (
        <p className="mt-1 text-[11px] text-neutral-400">Chưa xếp HDV</p>
      )}
    </button>
  )
}

function VehicleDetail({
  vehicle,
  plan,
  booking,
  accompanying = [],
  canEdit,
  reload,
  registryVehicles,
  trackers,
  loadingTrackers,
  reloadTrackers,
  onBack,
}) {
  const [draft, setDraft] = useState({
    seatCapacity: vehicle.seatCapacity ?? '',
    plateNumber: vehicle.plateNumber || '',
    driverName: vehicle.driverName || '',
    driverPhone: vehicle.driverPhone || '',
  })
  const [saving, setSaving] = useState(false)
  const [assigningTracker, setAssigningTracker] = useState(false)
  const [linkingVehicle, setLinkingVehicle] = useState(false)
  const [assigningGuide, setAssigningGuide] = useState(false)
  const [unassigningGuideId, setUnassigningGuideId] = useState(null)
  const [unassigningGpsId, setUnassigningGpsId] = useState(null)
  const [students, setStudents] = useState([])
  const [loadingStudents, setLoadingStudents] = useState(true)
  const [gpsAssignments, setGpsAssignments] = useState([])
  const [gpsTarget, setGpsTarget] = useState(null)
  const [authRecords, setAuthRecords] = useState([])
  const [studentForm, setStudentForm] = useState({ open: false, mode: 'create', studentId: null })
  const canEditRoster = Boolean(canEdit && plan.bookingId && !plan.rosterLockedAt)

  const planGuides = useMemo(
    () => accompanying.filter((a) => a.participantRole === 'TOUR_GUIDE'),
    [accompanying],
  )
  const guidesOnVehicle = useMemo(
    () => planGuides.filter((g) => g.operationVehicleId === vehicle.id),
    [planGuides, vehicle.id],
  )
  const unassignedGuides = useMemo(
    () => planGuides.filter((g) => !g.operationVehicleId),
    [planGuides],
  )
  const accompanyingOnVehicle = useMemo(
    () => accompanying.filter(
      (person) => person.participantRole !== 'TOUR_GUIDE' && person.operationVehicleId === vehicle.id,
    ),
    [accompanying, vehicle.id],
  )
  const requiredSeatCount = Math.max(0, Number(vehicle.studentCount ?? 0) + accompanyingOnVehicle.length)
  const eligibleRegistryVehicles = useMemo(
    () => registryVehicles.filter((registryVehicle) => Number(registryVehicle.capacity) >= requiredSeatCount),
    [registryVehicles, requiredSeatCount],
  )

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

  const authByStudentId = useMemo(() => {
    const map = {}
    for (const row of authRecords) {
      if (!row?.rosterStudentId || !row.scope) continue
      if (row.scope !== 'FACE_ATTENDANCE') continue
      if (!map[row.rosterStudentId]) map[row.rosterStudentId] = []
      map[row.rosterStudentId].push({
        scope: row.scope,
        authorized: Boolean(row.authorized),
        short: AUTH_SCOPE_SHORT[row.scope] || row.scope,
      })
    }
    return map
  }, [authRecords])

  useEffect(() => {
    void loadAuthRecords()
  }, [loadAuthRecords, vehicle.id])

  const loadGps = useCallback(async () => {
    try {
      const list = await listPlanTrackerAssignments(plan.id)
      setGpsAssignments((list || []).filter((a) => a.active && a.targetType === 'SELECTED_STUDENT'))
    } catch {
      setGpsAssignments([])
    }
  }, [plan.id])

  const gpsByStudent = useMemo(() => {
    const map = {}
    for (const a of gpsAssignments) {
      if (a.rosterStudentId) map[a.rosterStudentId] = a
    }
    return map
  }, [gpsAssignments])

  useEffect(() => {
    void loadGps()
  }, [loadGps])

  useEffect(() => {
    setDraft({
      seatCapacity: vehicle.seatCapacity ?? '',
      plateNumber: vehicle.plateNumber || '',
      driverName: vehicle.driverName || '',
      driverPhone: vehicle.driverPhone || '',
    })
  }, [vehicle])

  useEffect(() => {
    let active = true
    async function load() {
      if (!plan.bookingId) {
        setStudents([])
        setLoadingStudents(false)
        return
      }
      setLoadingStudents(true)
      try {
        const page = await rosterApi.listStudents(plan.bookingId, {
          status: 'ACTIVE',
          page: 0,
          size: 2000,
        })
        if (!active) return
        const members = (page?.content || []).filter((s) => s.operationVehicleId === vehicle.id)
        setStudents(members)
      } catch {
        if (active) setStudents([])
      } finally {
        if (active) setLoadingStudents(false)
      }
    }
    load()
    return () => {
      active = false
    }
  }, [plan.bookingId, vehicle.id, vehicle.studentCount])

  const reloadStudents = useCallback(async () => {
    if (!plan.bookingId) return
    try {
      const page = await rosterApi.listStudents(plan.bookingId, {
        status: 'ACTIVE',
        page: 0,
        size: 2000,
      })
      setStudents((page?.content || []).filter((s) => s.operationVehicleId === vehicle.id))
    } catch {
      setStudents([])
    }
  }, [plan.bookingId, vehicle.id])

  const handleDeleteStudent = async (student) => {
    if (!plan.bookingId || !student?.id) return
    const name = student.fullName || student.fullNameMasked || 'học sinh này'
    if (!window.confirm(`Xoá ${name} khỏi danh sách?`)) return
    try {
      await rosterApi.deleteStudent(plan.bookingId, student.id)
      toast.success('Đã xoá học sinh.')
      await reloadStudents()
      reload?.()
    } catch (error) {
      toast.error(error?.message || 'Không xoá được học sinh.')
    }
  }

  const dirty =
    Number(draft.seatCapacity || 0) !== Number(vehicle.seatCapacity ?? 0) ||
    draft.plateNumber !== (vehicle.plateNumber || '') ||
    draft.driverName !== (vehicle.driverName || '') ||
    draft.driverPhone !== (vehicle.driverPhone || '')

  const handleSave = async () => {
    if (draft.driverPhone.trim() && !isValidDriverPhone(draft.driverPhone)) {
      toast.error('SĐT tài xế không hợp lệ. Nhập ví dụ: 0912345678 hoặc +84912345678.')
      return
    }
    setSaving(true)
    try {
      await updateOperationVehicle(plan.id, vehicle.id, {
        seatCapacity: draft.seatCapacity === '' ? null : Number(draft.seatCapacity),
        plateNumber: draft.plateNumber || null,
        driverName: draft.driverName || null,
        driverPhone: draft.driverPhone ? normalizeDriverPhone(draft.driverPhone) : null,
      })
      toast.success('Đã lưu thông tin xe.')
      reload()
    } catch (error) {
      toast.error(error?.message || 'Lưu không thành công.')
    } finally {
      setSaving(false)
    }
  }

  const handleLink = async (e) => {
    const vehicleId = e.target.value || null
    if (!vehicleId) return
    setLinkingVehicle(true)
    try {
      await linkOperationVehicleToRegistry(plan.id, vehicle.id, { vehicleId })
      toast.success('Đã gán xe từ danh sách xe.')
      reload()
    } catch (error) {
      toast.error(error?.message || 'Gán xe không thành công.')
    } finally {
      setLinkingVehicle(false)
    }
  }

  const handleDelete = async () => {
    if (!window.confirm('Xoá dòng xe này? Học sinh sẽ mất phân công xe.')) return
    try {
      await deleteOperationVehicle(plan.id, vehicle.id)
      toast.success('Đã xoá dòng xe.')
      onBack()
      reload()
    } catch (error) {
      toast.error(error?.message || 'Xoá không thành công.')
    }
  }

  const reservedByOtherVehicle = useMemo(() => {
    const map = new Map()
    for (const other of plan.vehicles || []) {
      if (other.id === vehicle.id || !other.trackerDeviceCode) continue
      const code = String(other.trackerDeviceCode).toUpperCase()
      map.set(
        code,
        other.externalLabel || other.plateNumber || other.vehicleType || 'xe khác',
      )
    }
    return map
  }, [plan.vehicles, vehicle.id])

  const trackerOptions = useMemo(() => {
    const current = vehicle.trackerDeviceCode || ''
    const currentUpper = current.toUpperCase()
    const options = [...trackers]
    if (current && !options.some((t) => String(t.deviceCode || '').toUpperCase() === currentUpper)) {
      options.unshift({ id: current, deviceCode: current, status: 'IN_USE' })
    }
    return options.map((t) => {
      const code = t.deviceCode || ''
      const codeUpper = String(code).toUpperCase()
      const isCurrent = Boolean(current) && codeUpper === currentUpper
      const inUseElsewhere = t.status === 'IN_USE' && !isCurrent
      const reservedHere = reservedByOtherVehicle.has(codeUpper) && !isCurrent
      const disabled = inUseElsewhere || reservedHere
      let label = code
      if (isCurrent) {
        label += t.status === 'IN_USE' ? ' · đang gắn xe này' : ' · đang chọn'
      } else if (inUseElsewhere) {
        label += ' · đang sử dụng (không gắn được)'
      } else if (reservedHere) {
        label += ` · đã gán ${reservedByOtherVehicle.get(codeUpper)}`
      } else if (t.status === 'AVAILABLE') {
        label += ' · sẵn sàng'
      }
      return { ...t, deviceCode: code, disabled, label }
    })
  }, [trackers, vehicle.trackerDeviceCode, reservedByOtherVehicle])

  const handleTracker = async (e) => {
    const nextCode = e.target.value || ''
    const selected = trackerOptions.find((t) => t.deviceCode === nextCode)
    if (selected?.disabled) {
      e.target.value = vehicle.trackerDeviceCode || ''
      toast.error('Tracker này đang được sử dụng, không thể gắn.')
      return
    }
    setAssigningTracker(true)
    try {
      await assignOperationVehicleTracker(plan.id, vehicle.id, {
        deviceCode: nextCode || null,
      })
      await reloadTrackers?.()
      toast.success('Đã cập nhật tracker.')
      reload()
    } catch (error) {
      e.target.value = vehicle.trackerDeviceCode || ''
      toast.error(error?.message || 'Gán tracker không thành công.')
    } finally {
      setAssigningTracker(false)
    }
  }

  const handleUnassignGps = async (assignment) => {
    const assignmentId = assignment.assignmentId || assignment.id
    setUnassigningGpsId(assignmentId)
    try {
      await unassignTracker(assignmentId)
      await reloadTrackers?.()
      toast.success('Đã gỡ GPS.')
      void loadGps()
    } catch (error) {
      toast.error(error?.message || 'Gỡ GPS không thành công.')
    } finally {
      setUnassigningGpsId(null)
    }
  }

  const handleAssignGuide = async (guideId) => {
    if (!guideId) return
    const guide = planGuides.find((g) => g.id === guideId)
    if (!guide) return
    setAssigningGuide(true)
    try {
      await placeVehicleGuide(plan.id, vehicle.id, { accompanyingId: guide.id })
      toast.success('Đã xếp HDV lên xe.')
      reload()
    } catch (error) {
      toast.error(error?.message || 'Xếp HDV không thành công.')
    } finally {
      setAssigningGuide(false)
    }
  }

  const handleUnassignGuide = async (guide) => {
    setUnassigningGuideId(guide.id)
    try {
      await clearVehicleGuidePlacement(plan.id, vehicle.id)
      toast.success('Đã gỡ HDV khỏi xe.')
      reload()
    } catch (error) {
      toast.error(error?.message || 'Gỡ HDV không thành công.')
    } finally {
      setUnassigningGuideId(null)
    }
  }

  return (
    <div className="space-y-4">
      <div className="flex flex-wrap items-center justify-between gap-2">
        <Button size="sm" variant="ghost" icon={<ArrowLeft size={14} />} onClick={onBack}>
          Tất cả xe
        </Button>
        {canEdit ? (
          <button onClick={handleDelete} className="text-neutral-400 hover:text-red-500" title="Xoá dòng xe">
            <Trash2 size={16} />
          </button>
        ) : null}
      </div>

      <Card>
        <div className="flex flex-wrap items-start justify-between gap-3">
          <div>
            <h3 className="text-base font-semibold text-neutral-900">
              {vehicle.externalLabel || vehicle.vehicleType}
            </h3>
            <p className="text-xs text-neutral-500">{vehicle.vehicleType}</p>
            <p className="mt-1 text-xs text-neutral-600">
              {students.length} học sinh trên xe này
              {vehicle.seatCapacity != null ? ` · sức chứa ${vehicle.seatCapacity}` : ''}
            </p>
          </div>
        </div>

        {canEdit ? (
          <label className="mt-3 block text-xs text-neutral-500">
            <span className="flex items-center gap-1.5">
              Xe thật từ danh sách
              {linkingVehicle ? <InlineSpinner size={12} /> : null}
            </span>
            <select
              defaultValue=""
              disabled={linkingVehicle}
              onChange={handleLink}
              className="mt-1 w-full rounded-lg border border-neutral-300 px-2.5 py-1.5 text-sm disabled:bg-neutral-50 disabled:text-neutral-400"
            >
              <option value="">{linkingVehicle ? 'Đang gán xe…' : 'Gán xe thật từ danh sách...'}</option>
              {eligibleRegistryVehicles.map((v) => (
                <option key={v.id} value={v.id}>
                  {v.plateNumber} — {v.vehicleTypeName} ({v.capacity} chỗ) · {v.providerName}
                </option>
              ))}
            </select>
            <span className="mt-1 block text-[11px] text-neutral-500">
              Chỉ hiển thị xe có ít nhất {requiredSeatCount} chỗ cho {vehicle.studentCount ?? 0} học sinh và {accompanyingOnVehicle.length} người đi kèm.
              {eligibleRegistryVehicles.length === 0 ? ' Chưa có xe phù hợp trong danh sách.' : ''}
            </span>
          </label>
        ) : null}

        <div className="mt-3 grid gap-3 sm:grid-cols-2">
          <label className="text-xs text-neutral-500">
            Sức chứa (ghế)
            <input
              value={draft.seatCapacity}
              disabled={!canEdit}
              onChange={(e) => setDraft((d) => ({ ...d, seatCapacity: e.target.value }))}
              className="mt-1 w-full rounded-lg border border-neutral-300 px-2.5 py-1.5 text-sm disabled:bg-neutral-50"
            />
          </label>
          <label className="text-xs text-neutral-500">
            Biển số
            <input
              value={draft.plateNumber}
              disabled={!canEdit}
              onChange={(e) => setDraft((d) => ({ ...d, plateNumber: e.target.value }))}
              className="mt-1 w-full rounded-lg border border-neutral-300 px-2.5 py-1.5 text-sm disabled:bg-neutral-50"
            />
          </label>
          <label className="text-xs text-neutral-500">
            Tài xế
            <input
              value={draft.driverName}
              disabled={!canEdit}
              onChange={(e) => setDraft((d) => ({ ...d, driverName: e.target.value }))}
              className="mt-1 w-full rounded-lg border border-neutral-300 px-2.5 py-1.5 text-sm disabled:bg-neutral-50"
            />
          </label>
          <label className="text-xs text-neutral-500">
            SĐT tài xế
            <input
              type="tel"
              value={draft.driverPhone}
              disabled={!canEdit}
              onChange={(e) => setDraft((d) => ({ ...d, driverPhone: e.target.value }))}
              placeholder="0912345678"
              className="mt-1 w-full rounded-lg border border-neutral-300 px-2.5 py-1.5 text-sm disabled:bg-neutral-50"
            />
          </label>
        </div>

        <div className="mt-3">
          <label className="block text-xs text-neutral-500">
            <span className="flex items-center gap-1.5">
              Tracker
              {(assigningTracker || loadingTrackers) ? <InlineSpinner size={12} /> : null}
            </span>
            <select
              value={vehicle.trackerDeviceCode || ''}
              disabled={!canEdit || assigningTracker || loadingTrackers}
              onChange={handleTracker}
              className="mt-1 w-full rounded-lg border border-neutral-300 px-2.5 py-1.5 text-sm disabled:bg-neutral-50 disabled:text-neutral-400"
            >
              <option value="">
                {loadingTrackers ? 'Đang tải thiết bị…' : assigningTracker ? 'Đang gán tracker…' : '— Chưa gán —'}
              </option>
              {trackerOptions.map((t) => (
                <option key={t.id || t.deviceCode} value={t.deviceCode} disabled={t.disabled}>
                  {t.label || t.deviceCode}
                </option>
              ))}
            </select>
          </label>
          <p className="mt-1 text-[11px] text-neutral-400">
            Tracker đang sử dụng (IN_USE) hoặc đã gán xe khác trong plan sẽ bị khoá, không chọn được.
            {(vehicle.studentCount ?? 0) > 0 && !vehicle.trackerDeviceCode
              ? ' Xe đang chở học sinh phải gán tracker trước khi chuyển READY.'
              : ''}
          </p>
        </div>

        {canEdit ? (
          <div className="mt-3 flex justify-end">
            <Button size="sm" onClick={handleSave} disabled={!dirty || saving}>
              {saving ? (
                <>
                  <InlineSpinner size={12} className="border-t-white" />
                  Đang lưu…
                </>
              ) : (
                'Lưu'
              )}
            </Button>
          </div>
        ) : null}
      </Card>

      <Card>
        <div className="flex items-center gap-1.5">
          <Users size={15} className="text-sky-600" />
          <h4 className="text-sm font-semibold text-neutral-900">Giáo viên & phụ huynh đi cùng xe</h4>
        </div>
        {accompanyingOnVehicle.length === 0 ? (
          <p className="mt-3 text-sm text-neutral-500">Chưa có giáo viên hoặc phụ huynh đi kèm được xếp lên xe này.</p>
        ) : (
          <ul className="mt-3 space-y-2">
            {accompanyingOnVehicle.map((person) => (
              <li key={person.id} className="rounded-lg border border-neutral-100 px-3 py-2">
                <div className="flex flex-wrap items-center justify-between gap-1">
                  <p className="text-sm font-medium text-neutral-900">{person.fullName || person.fullNameMasked || '—'}</p>
                  <span className="rounded bg-sky-50 px-1.5 py-0.5 text-[10px] font-medium text-sky-700">
                    {ACCOMPANYING_ROLE_LABELS[person.participantRole] || person.participantRole}
                  </span>
                </div>
                <p className="mt-0.5 text-xs text-neutral-500">
                  {person.assignedClassName ? `Phụ trách: ${person.assignedClassName}` : '—'}
                  {person.phone || person.phoneMasked ? ` · ${person.phone || person.phoneMasked}` : ''}
                  {person.email ? ` · ${person.email}` : ''}
                </p>
              </li>
            ))}
          </ul>
        )}
      </Card>

      <Card>
        <div className="flex flex-wrap items-center justify-between gap-2">
          <h4 className="flex items-center gap-1.5 text-sm font-semibold text-neutral-900">
            <UserCog size={15} className="text-violet-600" />
            Hướng dẫn viên trên xe
            {assigningGuide ? <InlineSpinner size={12} /> : null}
          </h4>
          {canEdit && guidesOnVehicle.length === 0 && unassignedGuides.length > 0 ? (
            <select
              defaultValue=""
              disabled={assigningGuide}
              onChange={(e) => {
                void handleAssignGuide(e.target.value)
                e.target.value = ''
              }}
              className="rounded-lg border border-neutral-300 px-2.5 py-1.5 text-xs disabled:bg-neutral-50 disabled:text-neutral-400"
            >
              <option value="">{assigningGuide ? 'Đang xếp HDV…' : '+ Xếp HDV lên xe...'}</option>
              {unassignedGuides.map((g) => (
                <option key={g.id} value={g.id}>
                  {g.fullName || g.fullNameMasked}
                  {g.phone || g.phoneMasked ? ` · ${g.phone || g.phoneMasked}` : ''}
                </option>
              ))}
            </select>
          ) : null}
        </div>

        {planGuides.length === 0 ? (
          <p className="mt-3 text-sm text-neutral-500">
            Chưa có HDV trong chuyến — thêm ở tab &quot;Tài nguyên&quot; trước.
          </p>
        ) : guidesOnVehicle.length === 0 ? (
          <p className="mt-3 text-sm text-neutral-500">Chưa xếp HDV nào lên xe này.</p>
        ) : (
          <ul className="mt-3 space-y-2">
            {guidesOnVehicle.map((g) => (
              <li
                key={g.id}
                className="flex flex-wrap items-center justify-between gap-2 rounded-lg border border-neutral-100 px-3 py-2"
              >
                <div className="min-w-0">
                  <p className="truncate text-sm font-medium text-neutral-900">
                    {g.fullName || g.fullNameMasked}
                  </p>
                  <p className="text-xs text-neutral-500">{g.phone || g.phoneMasked || '—'}</p>
                </div>
                {canEdit ? (
                  <Button
                    size="sm"
                    variant="ghost"
                    disabled={unassigningGuideId === g.id}
                    onClick={() => handleUnassignGuide(g)}
                  >
                    {unassigningGuideId === g.id ? 'Đang gỡ…' : 'Gỡ'}
                  </Button>
                ) : null}
              </li>
            ))}
          </ul>
        )}

        <p className="mt-2 text-[11px] text-neutral-400">
          Mỗi xe chỉ 1 HDV. Xe đang chở học sinh bắt buộc có HDV trước khi chuyển READY.
        </p>
      </Card>

      <Card>
        <div className="flex flex-wrap items-center justify-between gap-2">
          <h4 className="text-sm font-semibold text-neutral-900">Học sinh trên xe</h4>
          <div className="flex flex-wrap items-center gap-2">
            {students.length > 0 ? (
              <span className="inline-flex items-center gap-1 text-xs text-neutral-500">
                <ScanFace size={12} />
                {students.filter((s) => isFaceEnrollmentComplete(s.faceEnrollmentStatus)).length}/{students.length} đủ KM
              </span>
            ) : null}
            {canEditRoster ? (
              <Button
                size="sm"
                variant="outline"
                icon={<Plus size={14} />}
                onClick={() => setStudentForm({ open: true, mode: 'create', studentId: null })}
              >
                Thêm HS
              </Button>
            ) : null}
          </div>
        </div>
        {loadingStudents ? (
          <p className="mt-3 text-sm text-neutral-500">Đang tải danh sách...</p>
        ) : students.length === 0 ? (
          <p className="mt-3 text-sm text-neutral-500">Chưa có học sinh được gán vào xe này.</p>
        ) : (
          <div className="mt-3 overflow-x-auto">
            <table className="min-w-full text-left text-sm">
              <thead className="border-b border-neutral-200 text-xs text-neutral-500">
                <tr>
                  <th className="py-2 pr-3 font-medium">Họ tên</th>
                  <th className="py-2 pr-3 font-medium">Lớp</th>
                  <th className="py-2 pr-3 font-medium">SĐT PH</th>
                  <th className="py-2 pr-3 font-medium">Khuôn mặt</th>
                  <th className="py-2 pr-3 font-medium">Ghi chú</th>
                  <th className="py-2 pr-3 font-medium">Ủy quyền</th>
                  <th className="py-2 pr-3 font-medium">GPS cá nhân</th>
                  {canEditRoster ? <th className="py-2 font-medium">Thao tác</th> : null}
                </tr>
              </thead>
              <tbody>
                {students.map((s) => {
                  const gpsAssignment = gpsByStudent[s.id]
                  const authBadges = authByStudentId[s.id] || []
                  return (
                    <tr key={s.id} className="border-b border-neutral-100">
                      <td className="py-2 pr-3 text-neutral-900">{s.fullName || s.fullNameMasked || '—'}</td>
                      <td className="py-2 pr-3 text-neutral-600">{s.className || '—'}</td>
                      <td className="py-2 pr-3 text-neutral-600">{s.parentPhone || s.parentPhoneMasked || '—'}</td>
                      <td className="py-2 pr-3">
                        <FaceEnrollmentBadge status={s.faceEnrollmentStatus} />
                      </td>
                      <td className="py-2 pr-3 text-neutral-500">{s.notes || '—'}</td>
                      <td className="py-2 pr-3">
                        {authBadges.length === 0 ? (
                          <span className="text-xs text-neutral-400">Chưa ghi</span>
                        ) : (
                          <div className="flex flex-wrap gap-1">
                            {authBadges.map((b) => (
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
                        )}
                      </td>
                      <td className="py-2">
                        {gpsAssignment?.deviceCode ? (
                          <div className="flex flex-wrap items-center gap-2">
                            <span className="text-xs font-medium text-emerald-700">{gpsAssignment.deviceCode}</span>
                            {canEdit ? (
                              <Button
                                size="sm"
                                variant="ghost"
                                disabled={unassigningGpsId === (gpsAssignment.assignmentId || gpsAssignment.id)}
                                onClick={() => handleUnassignGps(gpsAssignment)}
                              >
                                {unassigningGpsId === (gpsAssignment.assignmentId || gpsAssignment.id)
                                  ? 'Đang gỡ…'
                                  : 'Gỡ'}
                              </Button>
                            ) : null}
                          </div>
                        ) : canEdit ? (
                          <Button
                            size="sm"
                            variant="ghost"
                            icon={<Navigation size={12} />}
                            onClick={() => setGpsTarget(s)}
                          >
                            Gán GPS
                          </Button>
                        ) : (
                          <span className="text-xs text-neutral-400">—</span>
                        )}
                      </td>
                      {canEditRoster ? (
                        <td className="py-2">
                          <div className="flex items-center gap-1">
                            <Button
                              size="sm"
                              variant="ghost"
                              icon={<Pencil size={12} />}
                              onClick={() => setStudentForm({ open: true, mode: 'edit', studentId: s.id })}
                            >
                              Sửa
                            </Button>
                            <Button
                              size="sm"
                              variant="ghost"
                              icon={<Trash2 size={12} />}
                              onClick={() => handleDeleteStudent(s)}
                            >
                              Xoá
                            </Button>
                          </div>
                        </td>
                      ) : null}
                    </tr>
                  )
                })}
              </tbody>
            </table>
          </div>
        )}
        <p className="mt-2 text-[11px] text-neutral-400">
          Cột Khuôn mặt = dữ liệu enroll (Đủ/Thiếu), khác trạng thái consent do phụ huynh tự xác nhận.
          GPS xe là điều khoản vận hành bắt buộc của chuyến đi; tracker xe được gán ở phần trên.
          Booking: {bookingLabel(booking) || plan.bookingId}
        </p>
      </Card>


      <SelectedStudentGpsModal
        open={Boolean(gpsTarget)}
        student={gpsTarget}
        plan={plan}
        onClose={() => setGpsTarget(null)}
        onDone={() => void loadGps()}
      />

      <RosterStudentFormDialog
        open={studentForm.open}
        mode={studentForm.mode}
        bookingId={plan.bookingId}
        studentId={studentForm.studentId}
        onClose={() => setStudentForm({ open: false, mode: 'create', studentId: null })}
        onSaved={async (saved) => {
          if (studentForm.mode === 'create' && saved?.id) {
            try {
              await assignStudentToVehicle(plan.id, saved.id, { operationVehicleId: vehicle.id })
            } catch (error) {
              toast.error(error?.message || 'Đã thêm HS nhưng chưa gán được vào xe này.')
            }
          }
          await reloadStudents()
          reload?.()
        }}
      />
    </div>
  )
}

function VehiclesTab({
  plan,
  booking,
  proposal,
  accompanying = [],
  studentTotalActive = 0,
  faceEnrolledCount = 0,
  canEdit,
  canImport = canEdit,
  reload,
  stage = 'all',
}) {
  const [registryVehicles, setRegistryVehicles] = useState([])
  const [trackers, setTrackers] = useState([])
  const [loadingTrackers, setLoadingTrackers] = useState(true)
  const [newType, setNewType] = useState('')
  const [newCapacity, setNewCapacity] = useState('45')
  const [creating, setCreating] = useState(false)
  const [importOpen, setImportOpen] = useState(false)
  const [selectedVehicleId, setSelectedVehicleId] = useState(null)

  const contractedCount = resolveContractedStudentCount({ booking, proposal })
  const countDiffers = rosterCountDiffers(studentTotalActive, contractedCount)
  const rosterRatio = formatImportedVsContracted(studentTotalActive, contractedCount)

  const loadTrackers = useCallback(() => {
    setLoadingTrackers(true)
    return listTrackers()
      .then((items) => setTrackers((items || []).filter((item) => item.status === 'AVAILABLE' || item.status === 'IN_USE')))
      .catch(() => setTrackers([]))
      .finally(() => setLoadingTrackers(false))
  }, [])

  useEffect(() => {
    listVehicles({ status: 'ACTIVE' })
      .then(setRegistryVehicles)
      .catch(() => setRegistryVehicles([]))
    void loadTrackers()
  }, [loadTrackers])

  const selectedVehicle = useMemo(
    () => (plan.vehicles || []).find((v) => v.id === selectedVehicleId) || null,
    [plan.vehicles, selectedVehicleId],
  )

  const totalSeats = (plan.vehicles || []).reduce((sum, v) => sum + (v.seatCapacity || 0), 0)
  const assigned = (plan.vehicles || []).reduce((sum, v) => sum + (v.studentCount || 0), 0)
  const seatsShort = plan.vehicles?.length > 0 && studentTotalActive > 0 && totalSeats < studentTotalActive
  const unassigned = Math.max(0, (studentTotalActive || 0) - assigned)
  const faceMissing = Math.max(0, (studentTotalActive || 0) - (faceEnrolledCount || 0))
  const showRoster = stage === 'roster' || stage === 'all'
  const showSeating = stage === 'seating' || stage === 'all'
  const showResources = stage === 'resources' || stage === 'all'
  const showVehicleGrid = showSeating || showResources

  const handleCreate = async () => {
    if (!newType.trim()) return
    setCreating(true)
    try {
      await createOperationVehicle(plan.id, {
        vehicleType: newType.trim(),
        seatCapacity: newCapacity === '' ? null : Number(newCapacity),
      })
      toast.success('Đã thêm dòng xe.')
      setNewType('')
      setNewCapacity('45')
      reload()
    } catch (error) {
      toast.error(error?.message || 'Thêm dòng xe không thành công.')
    } finally {
      setCreating(false)
    }
  }

  if (selectedVehicle) {
    return (
      <VehicleDetail
        vehicle={selectedVehicle}
        plan={plan}
        booking={booking}
        accompanying={accompanying}
        canEdit={canEdit}
        reload={reload}
        registryVehicles={registryVehicles}
        trackers={trackers}
        loadingTrackers={loadingTrackers}
        reloadTrackers={loadTrackers}
        onBack={() => setSelectedVehicleId(null)}
      />
    )
  }

  return (
    <div className="space-y-4">
      <div className="flex flex-wrap items-center justify-between gap-3">
        <p className={`text-xs ${countDiffers ? 'font-medium text-amber-800' : 'text-neutral-500'}`}>
          {(plan.vehicles || []).length} xe · {rosterRatio} học sinh
          {contractedCount != null ? ' (đã import / theo hợp đồng)' : ' ACTIVE'}
          {unassigned > 0 ? ` · ${unassigned} chưa phân xe` : ''}
          {studentTotalActive > 0
            ? ` · ${faceEnrolledCount || 0}/${studentTotalActive} đủ khuôn mặt`
            : ''}
        </p>
        <div className="flex flex-wrap items-center gap-2">
          {showRoster ? (
            <LockRosterButton
              plan={plan}
              booking={booking}
              canEdit={canEdit}
              studentCount={studentTotalActive}
              contractedCount={contractedCount}
              reload={reload}
            />
          ) : null}
          {showRoster && canImport && !plan.rosterLockedAt ? (
            <Button
              variant="dark"
              size="sm"
              icon={<Upload size={14} />}
              onClick={() => setImportOpen(true)}
              disabled={!plan.bookingId}
            >
              Import danh sách
            </Button>
          ) : null}
        </div>
      </div>

      {showRoster && countDiffers ? (
        <div className="flex items-center gap-2 rounded-lg bg-amber-50 px-4 py-2.5 text-sm text-amber-800">
          <AlertTriangle size={15} className="shrink-0" />
          Sĩ số đã import ({studentTotalActive}) khác sĩ số theo hợp đồng ({contractedCount}).
          Operator cần đối chiếu với trường trước khi chốt danh sách.
        </div>
      ) : null}

      {showSeating && seatsShort ? (
        <div className="flex items-center gap-2 rounded-lg bg-amber-50 px-4 py-2.5 text-sm text-amber-700">
          <AlertTriangle size={15} />
          Tổng sức chứa ({totalSeats} ghế) chưa đủ cho {studentTotalActive} học sinh.
        </div>
      ) : null}

      {showSeating && unassigned > 0 ? (
        <div className="rounded-lg bg-amber-50 px-4 py-2.5 text-xs text-amber-800">
          Có {unassigned} học sinh chưa được gán xe — kiểm tra cột &quot;Số xe&quot; trong file import.
        </div>
      ) : null}

      {showRoster && faceMissing > 0 ? (
        <div className="flex items-center gap-2 rounded-lg bg-amber-50 px-4 py-2.5 text-xs text-amber-800">
          <ScanFace size={14} className="shrink-0" />
          {faceMissing} học sinh chưa có dữ liệu khuôn mặt ({faceEnrolledCount}/{studentTotalActive}).
          Cần hoàn tất đồng thuận (tab Đồng thuận — PH phản hồi qua link) trước khi được phép thu thập khuôn mặt.
        </div>
      ) : null}

      {showRoster && !showVehicleGrid ? (
        <Card className="border-blue-100 bg-blue-50/50">
          <p className="text-sm font-medium text-slate-900">Hoàn tất danh sách trước</p>
          <p className="mt-1 text-xs leading-relaxed text-slate-600">
            Import danh sách, đối chiếu sĩ số và khoá danh sách. Sang tab <strong>Phân xe</strong> để xếp học sinh vào xe.
          </p>
        </Card>
      ) : null}

      {showSeating && canEdit ? (
        <Card className="flex flex-wrap items-end gap-3">
          <label className="text-xs text-neutral-500">
            Loại xe (thêm thủ công)
            <input
              value={newType}
              onChange={(e) => setNewType(e.target.value)}
              placeholder="VD: Xe 45 chỗ"
              className="mt-1 w-48 rounded-lg border border-neutral-300 px-2.5 py-1.5 text-sm"
            />
          </label>
          <label className="text-xs text-neutral-500">
            Sức chứa
            <input
              value={newCapacity}
              onChange={(e) => setNewCapacity(e.target.value)}
              className="mt-1 w-24 rounded-lg border border-neutral-300 px-2.5 py-1.5 text-sm"
            />
          </label>
          <Button size="sm" onClick={handleCreate} disabled={!newType.trim() || creating}>
            {creating ? (
              <>
                <InlineSpinner size={12} className="border-t-white" />
                Đang thêm…
              </>
            ) : (
              'Thêm xe'
            )}
          </Button>
        </Card>
      ) : null}

      {showVehicleGrid && (plan.vehicles || []).length > 0 ? (
        <div className="grid gap-3 sm:grid-cols-2 lg:grid-cols-3">
          {(plan.vehicles || []).map((v) => (
            <VehicleCard key={v.id} vehicle={v} accompanying={accompanying} onOpen={(vehicle) => setSelectedVehicleId(vehicle.id)} />
          ))}
        </div>
      ) : showVehicleGrid ? (
        <EmptyState
          icon={Bus}
          title="Chưa có danh sách phân xe"
          description="Import một file danh sách học sinh có cột Số xe / Loại Xe — hệ thống tạo xe và gán học sinh."
          action={
            showRoster && canImport && !plan.rosterLockedAt ? (
              <Button
                variant="dark"
                size="sm"
                icon={<Upload size={14} />}
                onClick={() => setImportOpen(true)}
                disabled={!plan.bookingId}
              >
                Import danh sách
              </Button>
            ) : null
          }
        />
      ) : null}

      <RosterImportModal
        open={importOpen}
        onClose={() => setImportOpen(false)}
        bookingId={plan.bookingId}
        bookingLabel={bookingLabel(booking)}
        contractedStudentCount={contractedCount}
        importScope="STUDENTS"
        onImported={() => {
          setSelectedVehicleId(null)
          reload?.()
        }}
      />
    </div>
  )
}

export default VehiclesTab
