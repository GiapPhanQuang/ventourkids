import { useEffect, useMemo, useState } from 'react'
import { AlertTriangle, ArrowLeft, Bus, Trash2, Upload, Users } from 'lucide-react'
import { toast } from 'sonner'

import Button from '../../../shared/components/ui/Button'
import Card from '../../../shared/components/ui/Card'
import EmptyState from '../../../shared/components/ui/EmptyState'
import RosterImportModal from '../../roster/components/RosterImportModal'
import { rosterApi } from '../../roster/api/rosterApi'
import {
  assignOperationVehicleTracker,
  createOperationVehicle,
  deleteOperationVehicle,
  linkOperationVehicleToRegistry,
  updateOperationVehicle,
} from '../api/operationVehicleApi'
import { listVehicles } from '../../resource/api/vehicleApi'
import { listTrackers } from '../../resource/api/trackerApi'
import LockRosterButton from './LockRosterButton'

function bookingLabel(booking) {
  if (!booking) return ''
  return booking.code || booking.bookingCode || booking.id || ''
}

function VehicleCard({ vehicle, onOpen }) {
  const overCapacity = vehicle.seatCapacity != null && vehicle.studentCount > vehicle.seatCapacity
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
      ) : (
        <p className="mt-1 text-[11px] text-neutral-400">Chưa gán tracker</p>
      )}
    </button>
  )
}

function VehicleDetail({
  vehicle,
  plan,
  booking,
  canEdit,
  reload,
  registryVehicles,
  trackers,
  onBack,
}) {
  const [draft, setDraft] = useState({
    seatCapacity: vehicle.seatCapacity ?? '',
    plateNumber: vehicle.plateNumber || '',
    driverName: vehicle.driverName || '',
    driverPhone: vehicle.driverPhone || '',
  })
  const [saving, setSaving] = useState(false)
  const [students, setStudents] = useState([])
  const [loadingStudents, setLoadingStudents] = useState(true)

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

  const dirty =
    Number(draft.seatCapacity || 0) !== Number(vehicle.seatCapacity ?? 0) ||
    draft.plateNumber !== (vehicle.plateNumber || '') ||
    draft.driverName !== (vehicle.driverName || '') ||
    draft.driverPhone !== (vehicle.driverPhone || '')

  const handleSave = async () => {
    setSaving(true)
    try {
      await updateOperationVehicle(plan.id, vehicle.id, {
        seatCapacity: draft.seatCapacity === '' ? null : Number(draft.seatCapacity),
        plateNumber: draft.plateNumber || null,
        driverName: draft.driverName || null,
        driverPhone: draft.driverPhone || null,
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
    try {
      await linkOperationVehicleToRegistry(plan.id, vehicle.id, { vehicleId })
      toast.success('Đã gán xe từ danh sách xe.')
      reload()
    } catch (error) {
      toast.error(error?.message || 'Gán xe không thành công.')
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

  const handleTracker = async (e) => {
    try {
      await assignOperationVehicleTracker(plan.id, vehicle.id, { deviceCode: e.target.value || null })
      toast.success('Đã cập nhật tracker.')
      reload()
    } catch (error) {
      toast.error(error?.message || 'Gán tracker không thành công.')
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
          <select
            defaultValue=""
            onChange={handleLink}
            className="mt-3 w-full rounded-lg border border-neutral-300 px-2.5 py-1.5 text-sm"
          >
            <option value="">Gán xe thật từ danh sách...</option>
            {registryVehicles.map((v) => (
              <option key={v.id} value={v.id}>
                {v.plateNumber} — {v.vehicleTypeName} ({v.capacity} chỗ) · {v.providerName}
              </option>
            ))}
          </select>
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
              value={draft.driverPhone}
              disabled={!canEdit}
              onChange={(e) => setDraft((d) => ({ ...d, driverPhone: e.target.value }))}
              className="mt-1 w-full rounded-lg border border-neutral-300 px-2.5 py-1.5 text-sm disabled:bg-neutral-50"
            />
          </label>
        </div>

        <div className="mt-3">
          <label className="text-xs text-neutral-500">
            Tracker
            <select
              value={vehicle.trackerDeviceCode || ''}
              disabled={!canEdit}
              onChange={handleTracker}
              className="mt-1 w-full rounded-lg border border-neutral-300 px-2.5 py-1.5 text-sm disabled:bg-neutral-50"
            >
              <option value="">— Chưa gán —</option>
              {trackers.map((t) => (
                <option key={t.id} value={t.deviceCode}>
                  {t.deviceCode}
                </option>
              ))}
            </select>
          </label>
        </div>

        {canEdit ? (
          <div className="mt-3 flex justify-end">
            <Button size="sm" onClick={handleSave} disabled={!dirty || saving}>
              Lưu
            </Button>
          </div>
        ) : null}
      </Card>

      <Card>
        <h4 className="text-sm font-semibold text-neutral-900">Học sinh trên xe</h4>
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
                  <th className="py-2 font-medium">Ghi chú</th>
                </tr>
              </thead>
              <tbody>
                {students.map((s) => (
                  <tr key={s.id} className="border-b border-neutral-100">
                    <td className="py-2 pr-3 text-neutral-900">{s.fullName || s.fullNameMasked || '—'}</td>
                    <td className="py-2 pr-3 text-neutral-600">{s.className || '—'}</td>
                    <td className="py-2 pr-3 text-neutral-600">{s.parentPhoneMasked || s.parentPhone || '—'}</td>
                    <td className="py-2 text-neutral-500">{s.notes || '—'}</td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
        )}
        <p className="mt-2 text-[11px] text-neutral-400">
          Lưu ý y tế chi tiết xem tab &quot;Lưu ý đặc biệt&quot;. Mời PH / ủy quyền xem tab Người đi kèm khi cần.
          Booking: {bookingLabel(booking) || plan.bookingId}
        </p>
      </Card>
    </div>
  )
}

function VehiclesTab({ plan, booking, studentTotalActive = 0, canEdit, reload }) {
  const [registryVehicles, setRegistryVehicles] = useState([])
  const [trackers, setTrackers] = useState([])
  const [newType, setNewType] = useState('')
  const [newCapacity, setNewCapacity] = useState('45')
  const [creating, setCreating] = useState(false)
  const [importOpen, setImportOpen] = useState(false)
  const [selectedVehicleId, setSelectedVehicleId] = useState(null)

  useEffect(() => {
    listVehicles({ status: 'ACTIVE' })
      .then(setRegistryVehicles)
      .catch(() => setRegistryVehicles([]))
    listTrackers({ status: 'AVAILABLE' }).then(setTrackers).catch(() => setTrackers([]))
  }, [])

  const selectedVehicle = useMemo(
    () => (plan.vehicles || []).find((v) => v.id === selectedVehicleId) || null,
    [plan.vehicles, selectedVehicleId],
  )

  const totalSeats = (plan.vehicles || []).reduce((sum, v) => sum + (v.seatCapacity || 0), 0)
  const assigned = (plan.vehicles || []).reduce((sum, v) => sum + (v.studentCount || 0), 0)
  const seatsShort = plan.vehicles?.length > 0 && studentTotalActive > 0 && totalSeats < studentTotalActive
  const unassigned = Math.max(0, (studentTotalActive || 0) - assigned)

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
        canEdit={canEdit}
        reload={reload}
        registryVehicles={registryVehicles}
        trackers={trackers}
        onBack={() => setSelectedVehicleId(null)}
      />
    )
  }

  return (
    <div className="space-y-4">
      <div className="flex flex-wrap items-center justify-between gap-3">
        <p className="text-xs text-neutral-500">
          {(plan.vehicles || []).length} xe · {studentTotalActive || 0} học sinh ACTIVE
          {unassigned > 0 ? ` · ${unassigned} chưa phân xe` : ''}
        </p>
        <div className="flex flex-wrap items-center gap-2">
          <LockRosterButton
            plan={plan}
            booking={booking}
            canEdit={canEdit}
            studentCount={studentTotalActive}
            reload={reload}
          />
          {canEdit && !plan.rosterLockedAt ? (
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

      {seatsShort ? (
        <div className="flex items-center gap-2 rounded-lg bg-amber-50 px-4 py-2.5 text-sm text-amber-700">
          <AlertTriangle size={15} />
          Tổng sức chứa ({totalSeats} ghế) chưa đủ cho {studentTotalActive} học sinh.
        </div>
      ) : null}

      {unassigned > 0 ? (
        <div className="rounded-lg bg-amber-50 px-4 py-2.5 text-xs text-amber-800">
          Có {unassigned} học sinh chưa được gán xe — kiểm tra cột &quot;Số xe&quot; trong file import.
        </div>
      ) : null}

      {canEdit ? (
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
            Thêm xe
          </Button>
        </Card>
      ) : null}

      {(plan.vehicles || []).length > 0 ? (
        <div className="grid gap-3 sm:grid-cols-2 lg:grid-cols-3">
          {(plan.vehicles || []).map((v) => (
            <VehicleCard key={v.id} vehicle={v} onOpen={(vehicle) => setSelectedVehicleId(vehicle.id)} />
          ))}
        </div>
      ) : (
        <EmptyState
          icon={Bus}
          title="Chưa có danh sách phân xe"
          description="Import một file danh sách học sinh có cột Số xe / Loại Xe — hệ thống tạo xe và gán học sinh."
          action={
            canEdit && !plan.rosterLockedAt ? (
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
      )}

      <RosterImportModal
        open={importOpen}
        onClose={() => setImportOpen(false)}
        bookingId={plan.bookingId}
        bookingLabel={bookingLabel(booking)}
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
