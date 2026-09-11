import { useCallback, useEffect, useMemo, useState } from 'react'
import { AlertTriangle, ArrowLeft, Bus, Pencil, Plus, ScanFace, Trash2, Upload, UserCog, Users } from 'lucide-react'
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
  clearVehicleGuidePlacement,
  createOperationVehicle,
  deleteOperationVehicle,
  placeVehicleGuide,
  updateOperationVehicle,
} from '../api/operationVehicleApi'
import FaceEnrollmentBadge, { isFaceEnrollmentComplete } from './FaceEnrollmentBadge'
import LockRosterButton from './LockRosterButton'
import { VehicleInspectionFailEvidence } from './VehicleInspectionFailEvidence'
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

function looksLikeUuid(value) {
  return /^[0-9a-f]{8}-[0-9a-f]{4}-[1-5][0-9a-f]{3}-[89ab][0-9a-f]{3}-[0-9a-f]{12}$/i.test(
    String(value || ''),
  )
}

function bookingLabel(booking) {
  if (!booking) return ''
  const school = booking.schoolName || booking.displayName || booking.name
  const tour = booking.tourName || booking.tourPackageName
  const code = booking.code || booking.bookingCode
  if (school && tour) return `${school} · ${tour}`
  return [school, tour, code].find((value) => value && !looksLikeUuid(value)) || ''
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
        <p className="mt-1 text-[11px] text-amber-700">Chưa nhập biển số</p>
      )}
      {vehicle.driverName ? (
        <p className="mt-1 text-[11px] text-neutral-500">
          Tài xế: {vehicle.driverName}
          {vehicle.driverPhone ? ` · ${vehicle.driverPhone}` : ''}
        </p>
      ) : (
        <p className="mt-1 text-[11px] text-amber-700">Chưa nhập tài xế / SĐT</p>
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
  onBack,
}) {
  const [draft, setDraft] = useState({
    seatCapacity: vehicle.seatCapacity ?? '',
    plateNumber: vehicle.plateNumber || '',
    driverName: vehicle.driverName || '',
    driverPhone: vehicle.driverPhone || '',
  })
  const [saving, setSaving] = useState(false)
  const [assigningGuide, setAssigningGuide] = useState(false)
  const [unassigningGuideId, setUnassigningGuideId] = useState(null)
  const [students, setStudents] = useState([])
  const [loadingStudents, setLoadingStudents] = useState(true)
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

        <div className="mt-3 grid gap-3 sm:grid-cols-2">
          <label className="text-xs text-neutral-500">
            Tên tài xế
            <input
              value={draft.driverName}
              disabled={!canEdit}
              onChange={(e) => setDraft((d) => ({ ...d, driverName: e.target.value }))}
              placeholder="Nguyễn Văn A"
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
          <label className="text-xs text-neutral-500">
            Biển số xe
            <input
              value={draft.plateNumber}
              disabled={!canEdit}
              onChange={(e) => setDraft((d) => ({ ...d, plateNumber: e.target.value }))}
              placeholder="51B-123.45"
              className="mt-1 w-full rounded-lg border border-neutral-300 px-2.5 py-1.5 text-sm disabled:bg-neutral-50"
            />
          </label>
          <label className="text-xs text-neutral-500">
            Sức chứa (ghế)
            <input
              value={draft.seatCapacity}
              disabled={!canEdit}
              onChange={(e) => setDraft((d) => ({ ...d, seatCapacity: e.target.value }))}
              className="mt-1 w-full rounded-lg border border-neutral-300 px-2.5 py-1.5 text-sm disabled:bg-neutral-50"
            />
          </label>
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
                  {canEditRoster ? <th className="py-2 font-medium">Thao tác</th> : null}
                </tr>
              </thead>
              <tbody>
                {students.map((s) => {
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
          Mỗi xe cần HDV phụ trách. Vị trí realtime là GPS điện thoại HDV đang cầm — không phải GPS gắn xe hay học sinh. Hết pin, mất mạng, hoặc HDV rời xe thì chấm trên bản đồ không còn là xe.
          {bookingLabel(booking) ? ` Booking: ${bookingLabel(booking)}.` : ''}
        </p>
      </Card>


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
  const [newType, setNewType] = useState('')
  const [newCapacity, setNewCapacity] = useState('45')
  const [newPlate, setNewPlate] = useState('')
  const [newDriverName, setNewDriverName] = useState('')
  const [newDriverPhone, setNewDriverPhone] = useState('')
  const [creating, setCreating] = useState(false)
  const [importOpen, setImportOpen] = useState(false)
  const [selectedVehicleId, setSelectedVehicleId] = useState(null)

  const contractedCount = resolveContractedStudentCount({ booking, proposal })
  const countDiffers = rosterCountDiffers(studentTotalActive, contractedCount)
  const rosterRatio = formatImportedVsContracted(studentTotalActive, contractedCount)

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
  const hasInspectionFail = (plan.planItems || plan.items || []).some((item) => {
    if (item.itemKind !== 'VEHICLE_INSPECTION') return false
    if (item.executionSummary?.status === 'FAILED') return true
    const cfg = item.vehicleInspectionConfig || item.config || {}
    const failures = cfg.failures || {}
    const confirmations = cfg.confirmations || {}
    return Object.keys(failures).length > 0 && Object.keys(confirmations).length === 0
  })
  const showVehicleGrid = showSeating || showResources

  const handleCreate = async () => {
    if (!newType.trim()) return
    if (newDriverPhone.trim() && !isValidDriverPhone(newDriverPhone)) {
      toast.error('SĐT tài xế không hợp lệ. Nhập ví dụ: 0912345678 hoặc +84912345678.')
      return
    }
    setCreating(true)
    try {
      const created = await createOperationVehicle(plan.id, {
        vehicleType: newType.trim(),
        seatCapacity: newCapacity === '' ? null : Number(newCapacity),
      })
      if (created?.id && (newPlate.trim() || newDriverName.trim() || newDriverPhone.trim())) {
        await updateOperationVehicle(plan.id, created.id, {
          seatCapacity: newCapacity === '' ? null : Number(newCapacity),
          plateNumber: newPlate.trim() || null,
          driverName: newDriverName.trim() || null,
          driverPhone: newDriverPhone.trim() ? normalizeDriverPhone(newDriverPhone) : null,
        })
      }
      toast.success('Đã thêm xe.')
      setNewType('')
      setNewCapacity('45')
      setNewPlate('')
      setNewDriverName('')
      setNewDriverPhone('')
      reload()
    } catch (error) {
      toast.error(error?.message || 'Thêm xe không thành công.')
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
        onBack={() => setSelectedVehicleId(null)}
      />
    )
  }

  return (
    <div className="space-y-4">
      {showResources && hasInspectionFail ? (
        <div className="space-y-2">
          <div className="rounded-lg border border-red-200 bg-red-50 px-3 py-2 text-sm text-red-900">
            Giáo viên đã ký <strong>xe không đạt</strong>. Cập nhật biển số/tài xế thay thế bên dưới —
            hệ thống sẽ gửi email cho nhà trường và yêu cầu giáo viên kiểm tra lại.
          </div>
          <VehicleInspectionFailEvidence plan={plan} vehicles={plan.vehicles} hideWhenEmpty />
        </div>
      ) : null}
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
            Loại xe
            <input
              value={newType}
              onChange={(e) => setNewType(e.target.value)}
              placeholder="VD: Xe 45 chỗ"
              className="mt-1 w-40 rounded-lg border border-neutral-300 px-2.5 py-1.5 text-sm"
            />
          </label>
          <label className="text-xs text-neutral-500">
            Sức chứa
            <input
              value={newCapacity}
              onChange={(e) => setNewCapacity(e.target.value)}
              className="mt-1 w-20 rounded-lg border border-neutral-300 px-2.5 py-1.5 text-sm"
            />
          </label>
          <label className="text-xs text-neutral-500">
            Tên tài xế
            <input
              value={newDriverName}
              onChange={(e) => setNewDriverName(e.target.value)}
              placeholder="Nguyễn Văn A"
              className="mt-1 w-40 rounded-lg border border-neutral-300 px-2.5 py-1.5 text-sm"
            />
          </label>
          <label className="text-xs text-neutral-500">
            SĐT tài xế
            <input
              type="tel"
              value={newDriverPhone}
              onChange={(e) => setNewDriverPhone(e.target.value)}
              placeholder="0912345678"
              className="mt-1 w-36 rounded-lg border border-neutral-300 px-2.5 py-1.5 text-sm"
            />
          </label>
          <label className="text-xs text-neutral-500">
            Biển số xe
            <input
              value={newPlate}
              onChange={(e) => setNewPlate(e.target.value)}
              placeholder="51B-123.45"
              className="mt-1 w-32 rounded-lg border border-neutral-300 px-2.5 py-1.5 text-sm"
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
