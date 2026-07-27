import { useEffect, useState } from 'react'
import { AlertTriangle, Bus, Plus, Trash2, Users, Wand2 } from 'lucide-react'
import { toast } from 'sonner'

import Button from '../../../shared/components/ui/Button'
import Card from '../../../shared/components/ui/Card'
import EmptyState from '../../../shared/components/ui/EmptyState'
import {
  assignOperationVehicleTracker,
  autoAssignOperationVehicles,
  createOperationVehicle,
  deleteOperationVehicle,
  linkOperationVehicleToRegistry,
  updateOperationVehicle,
} from '../api/operationVehicleApi'
import { listVehicles } from '../../resource/api/vehicleApi'
import { listTrackers } from '../../resource/api/trackerApi'

function VehicleRow({ vehicle, planId, canEdit, reload, registryVehicles, trackers }) {
  const [draft, setDraft] = useState({
    seatCapacity: vehicle.seatCapacity ?? '',
    plateNumber: vehicle.plateNumber || '',
    driverName: vehicle.driverName || '',
    driverPhone: vehicle.driverPhone || '',
  })
  const [saving, setSaving] = useState(false)

  const overCapacity = vehicle.seatCapacity != null && vehicle.studentCount > vehicle.seatCapacity

  const dirty =
    Number(draft.seatCapacity) !== (vehicle.seatCapacity ?? '') ||
    draft.plateNumber !== (vehicle.plateNumber || '') ||
    draft.driverName !== (vehicle.driverName || '') ||
    draft.driverPhone !== (vehicle.driverPhone || '')

  const handleSave = async () => {
    setSaving(true)
    try {
      await updateOperationVehicle(planId, vehicle.id, {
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
      await linkOperationVehicleToRegistry(planId, vehicle.id, { vehicleId })
      toast.success('Đã gán xe từ danh sách xe.')
      reload()
    } catch (error) {
      toast.error(error?.message || 'Gán xe không thành công.')
    }
  }

  const handleDelete = async () => {
    try {
      await deleteOperationVehicle(planId, vehicle.id)
      toast.success('Đã xoá dòng xe.')
      reload()
    } catch (error) {
      toast.error(error?.message || 'Xoá không thành công.')
    }
  }

  const handleTracker = async (e) => {
    try {
      await assignOperationVehicleTracker(planId, vehicle.id, { deviceCode: e.target.value || null })
      reload()
    } catch (error) {
      toast.error(error?.message || 'Gán tracker không thành công.')
    }
  }

  return (
    <Card>
      <div className="flex items-center justify-between">
        <p className="text-sm font-medium text-neutral-900">{vehicle.vehicleType}</p>
        {canEdit && (
          <button onClick={handleDelete} className="text-neutral-400 hover:text-red-500" title="Xoá dòng xe">
            <Trash2 size={15} />
          </button>
        )}
      </div>

      <p className={`mt-1 flex items-center gap-1.5 text-xs ${overCapacity ? 'text-red-600' : 'text-neutral-500'}`}>
        <Users size={12} /> {vehicle.studentCount} học sinh
        {vehicle.seatCapacity != null ? ` / ${vehicle.seatCapacity} chỗ` : ''}
        {overCapacity && <AlertTriangle size={12} />}
      </p>

      {canEdit && (
        <select
          defaultValue=""
          onChange={handleLink}
          className="mt-2 w-full rounded-lg border border-neutral-300 px-2.5 py-1.5 text-sm"
        >
          <option value="">Gán xe thật từ danh sách...</option>
          {registryVehicles.map((v) => (
            <option key={v.id} value={v.id}>
              {v.plateNumber} — {v.vehicleTypeName} ({v.capacity} chỗ) · {v.providerName}
            </option>
          ))}
        </select>
      )}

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

      {canEdit && (
        <div className="mt-3 flex justify-end">
          <Button size="sm" onClick={handleSave} disabled={!dirty || saving}>
            Lưu
          </Button>
        </div>
      )}
    </Card>
  )
}

function VehiclesTab({ plan, students, studentTotalActive = 0, canEdit, reload }) {
  const [registryVehicles, setRegistryVehicles] = useState([])
  const [trackers, setTrackers] = useState([])
  const [newType, setNewType] = useState('')
  // 45 ghế/xe khách tiêu chuẩn — mặc định phổ biến trong ngành (nghiên cứu businessflow.md §8,
  // 2026-07-24), chỉ để đỡ gõ tay, operator sửa tự do theo xe thật.
  const [newCapacity, setNewCapacity] = useState('45')
  const [creating, setCreating] = useState(false)
  const [autoAssigning, setAutoAssigning] = useState(false)

  useEffect(() => {
    listVehicles({ status: 'ACTIVE' })
      .then(setRegistryVehicles)
      .catch(() => setRegistryVehicles([]))
    listTrackers({ status: 'AVAILABLE' }).then(setTrackers).catch(() => setTrackers([]))
  }, [])

  const totalSeats = plan.vehicles.reduce((sum, v) => sum + (v.seatCapacity || 0), 0)
  // Parent pages pass studentTotalActive (paginated roster); legacy callers may pass students[].
  const totalStudents = Array.isArray(students) ? students.length : studentTotalActive
  const seatsShort = plan.vehicles.length > 0 && totalStudents > 0 && totalSeats < totalStudents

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
      setNewCapacity('')
      reload()
    } catch (error) {
      toast.error(error?.message || 'Thêm dòng xe không thành công.')
    } finally {
      setCreating(false)
    }
  }

  const handleAutoAssign = async () => {
    setAutoAssigning(true)
    try {
      const result = await autoAssignOperationVehicles(plan.id)
      if (result.unassignedCount > 0) {
        toast.warning(
          `Đã xếp ${result.assignedCount} em, còn ${result.unassignedCount} em chưa đủ chỗ — thêm xe hoặc sửa sức chứa rồi chạy lại.`,
        )
      } else {
        toast.success(`Đã tự động xếp ${result.assignedCount} em vào xe theo lớp.`)
      }
      reload()
    } catch (error) {
      toast.error(error?.message || 'Tự động xếp xe không thành công.')
    } finally {
      setAutoAssigning(false)
    }
  }

  return (
    <div className="space-y-4">
      {seatsShort && (
        <div className="flex items-center gap-2 rounded-lg bg-amber-50 px-4 py-2.5 text-sm text-amber-700">
          <AlertTriangle size={15} />
          Tổng sức chứa ({totalSeats} ghế) chưa đủ cho {totalStudents} học sinh (chưa tính người lớn đi kèm).
        </div>
      )}

      {canEdit && plan.vehicles.length > 0 && totalStudents > 0 && (
        <div className="flex items-center justify-between gap-3 rounded-lg bg-neutral-50 px-4 py-2.5">
          <p className="text-xs text-neutral-500">
            Xếp học sinh chưa có xe vào xe còn trống, gom theo lớp, theo đúng sức chứa đã khai từng xe.
          </p>
          <Button
            size="sm"
            variant="outline"
            icon={<Wand2 size={14} />}
            onClick={handleAutoAssign}
            disabled={autoAssigning}
          >
            {autoAssigning ? 'Đang xếp...' : 'Tự động xếp xe theo lớp'}
          </Button>
        </div>
      )}

      {canEdit && (
        <Card className="flex flex-wrap items-end gap-3">
          <label className="text-xs text-neutral-500">
            Loại xe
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
          <Button size="sm" icon={<Plus size={14} />} onClick={handleCreate} disabled={!newType.trim() || creating}>
            Thêm xe
          </Button>
        </Card>
      )}

      {plan.vehicles.length > 0 ? (
        <div className="grid gap-3 sm:grid-cols-2">
          {plan.vehicles.map((v) => (
            <VehicleRow
              key={v.id}
              vehicle={v}
              planId={plan.id}
              canEdit={canEdit}
              reload={reload}
              registryVehicles={registryVehicles}
              trackers={trackers}
            />
          ))}
        </div>
      ) : (
        <EmptyState icon={Bus} title="Chưa có dòng xe nào" description="Thêm dòng xe ở form phía trên." />
      )}
    </div>
  )
}

export default VehiclesTab
