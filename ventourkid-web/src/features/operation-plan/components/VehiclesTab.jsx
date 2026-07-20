import { useEffect, useState } from 'react'
import { AlertTriangle, Bus, Plus, Trash2 } from 'lucide-react'
import { toast } from 'sonner'

import Button from '../../../shared/components/ui/Button'
import Card from '../../../shared/components/ui/Card'
import EmptyState from '../../../shared/components/ui/EmptyState'
import {
  createOperationVehicle,
  deleteOperationVehicle,
  linkOperationVehicleToRegistry,
  updateOperationVehicle,
} from '../api/operationVehicleApi'
import { listVehicles } from '../../resource/api/vehicleApi'

function VehicleRow({ vehicle, planId, canEdit, reload, registryVehicles }) {
  const [draft, setDraft] = useState({
    seatCapacity: vehicle.seatCapacity ?? '',
    plateNumber: vehicle.plateNumber || '',
    driverName: vehicle.driverName || '',
    driverPhone: vehicle.driverPhone || '',
  })
  const [saving, setSaving] = useState(false)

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

function VehiclesTab({ plan, students, canEdit, reload }) {
  const [registryVehicles, setRegistryVehicles] = useState([])
  const [newType, setNewType] = useState('')
  const [newCapacity, setNewCapacity] = useState('')
  const [creating, setCreating] = useState(false)

  useEffect(() => {
    listVehicles({ status: 'ACTIVE' })
      .then(setRegistryVehicles)
      .catch(() => setRegistryVehicles([]))
  }, [])

  const totalSeats = plan.vehicles.reduce((sum, v) => sum + (v.seatCapacity || 0), 0)
  const totalStudents = students.length
  const seatsShort = plan.vehicles.length > 0 && totalSeats < totalStudents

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

  return (
    <div className="space-y-4">
      {seatsShort && (
        <div className="flex items-center gap-2 rounded-lg bg-amber-50 px-4 py-2.5 text-sm text-amber-700">
          <AlertTriangle size={15} />
          Tổng sức chứa ({totalSeats} ghế) chưa đủ cho {totalStudents} học sinh (chưa tính người lớn đi kèm).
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
