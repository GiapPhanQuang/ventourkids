import { useEffect, useState } from 'react'
import { AlertTriangle, Plus, Trash2, Users } from 'lucide-react'
import { toast } from 'sonner'

import Button from '../../../shared/components/ui/Button'
import Card from '../../../shared/components/ui/Card'
import EmptyState from '../../../shared/components/ui/EmptyState'
import {
  assignOperationGroupGuide,
  assignOperationGroupTracker,
  assignOperationGroupVehicle,
  createOperationGroup,
  deleteOperationGroup,
  updateOperationGroup,
} from '../api/operationGroupApi'
import { listTourGuides } from '../../resource/api/tourGuideApi'
import { listTrackers } from '../../resource/api/trackerApi'

function GroupRow({ group, plan, canEdit, reload, guides, trackers }) {
  const [draft, setDraft] = useState({ name: group.name, teacherName: group.teacherName || '', teacherPhone: group.teacherPhone || '' })
  const [saving, setSaving] = useState(false)

  const dirty =
    draft.name !== group.name ||
    draft.teacherName !== (group.teacherName || '') ||
    draft.teacherPhone !== (group.teacherPhone || '')

  const assignedVehicle = plan.vehicles.find((v) => v.id === group.operationVehicleId)
  const overCapacity = assignedVehicle?.seatCapacity != null && group.studentCount > assignedVehicle.seatCapacity

  const handleSave = async () => {
    setSaving(true)
    try {
      await updateOperationGroup(plan.id, group.id, draft)
      toast.success('Đã lưu nhóm.')
      reload()
    } catch (error) {
      toast.error(error?.message || 'Lưu không thành công.')
    } finally {
      setSaving(false)
    }
  }

  const handleDelete = async () => {
    try {
      await deleteOperationGroup(plan.id, group.id)
      toast.success('Đã xoá nhóm.')
      reload()
    } catch (error) {
      toast.error(error?.message || 'Xoá không thành công (có thể vẫn còn học sinh trong nhóm).')
    }
  }

  const handleVehicle = async (e) => {
    try {
      await assignOperationGroupVehicle(plan.id, group.id, { operationVehicleId: e.target.value || null })
      reload()
    } catch (error) {
      toast.error(error?.message || 'Gán xe không thành công.')
    }
  }

  const handleGuide = async (e) => {
    try {
      await assignOperationGroupGuide(plan.id, group.id, { tourGuideProfileId: e.target.value || null })
      reload()
    } catch (error) {
      toast.error(error?.message || 'Gán hướng dẫn viên không thành công.')
    }
  }

  const handleTracker = async (e) => {
    try {
      await assignOperationGroupTracker(plan.id, group.id, { deviceCode: e.target.value || null })
      reload()
    } catch (error) {
      toast.error(error?.message || 'Gán tracker không thành công.')
    }
  }

  return (
    <Card>
      <div className="flex items-center justify-between gap-2">
        <input
          value={draft.name}
          disabled={!canEdit}
          onChange={(e) => setDraft((d) => ({ ...d, name: e.target.value }))}
          className="flex-1 rounded-lg border border-neutral-300 px-2.5 py-1.5 text-sm font-medium disabled:border-transparent disabled:bg-transparent disabled:px-0"
        />
        {canEdit && (
          <button onClick={handleDelete} className="text-neutral-400 hover:text-red-500" title="Xoá nhóm">
            <Trash2 size={15} />
          </button>
        )}
      </div>

      <p className={`mt-2 flex items-center gap-1.5 text-xs ${overCapacity ? 'text-red-600' : 'text-neutral-500'}`}>
        <Users size={12} /> {group.studentCount} học sinh
        {assignedVehicle?.seatCapacity != null ? ` / ${assignedVehicle.seatCapacity} chỗ xe` : ''}
        {overCapacity && <AlertTriangle size={12} />}
      </p>

      <div className="mt-3 grid gap-3 sm:grid-cols-2">
        <label className="text-xs text-neutral-500">
          Giáo viên
          <input
            value={draft.teacherName}
            disabled={!canEdit}
            onChange={(e) => setDraft((d) => ({ ...d, teacherName: e.target.value }))}
            className="mt-1 w-full rounded-lg border border-neutral-300 px-2.5 py-1.5 text-sm disabled:bg-neutral-50"
          />
        </label>
        <label className="text-xs text-neutral-500">
          SĐT giáo viên
          <input
            value={draft.teacherPhone}
            disabled={!canEdit}
            onChange={(e) => setDraft((d) => ({ ...d, teacherPhone: e.target.value }))}
            className="mt-1 w-full rounded-lg border border-neutral-300 px-2.5 py-1.5 text-sm disabled:bg-neutral-50"
          />
        </label>
        <label className="text-xs text-neutral-500">
          Xe
          <select
            value={group.operationVehicleId || ''}
            disabled={!canEdit}
            onChange={handleVehicle}
            className="mt-1 w-full rounded-lg border border-neutral-300 px-2.5 py-1.5 text-sm disabled:bg-neutral-50"
          >
            <option value="">— Chưa gán —</option>
            {plan.vehicles.map((v) => (
              <option key={v.id} value={v.id}>
                {v.vehicleType} {v.plateNumber ? `(${v.plateNumber})` : ''}
              </option>
            ))}
          </select>
        </label>
        <label className="text-xs text-neutral-500">
          Hướng dẫn viên
          <select
            value={group.tourGuideProfileId || ''}
            disabled={!canEdit}
            onChange={handleGuide}
            className="mt-1 w-full rounded-lg border border-neutral-300 px-2.5 py-1.5 text-sm disabled:bg-neutral-50"
          >
            <option value="">— Chưa gán —</option>
            {guides.map((g) => (
              <option key={g.id} value={g.id}>
                {g.fullName} ({g.guideCode})
              </option>
            ))}
          </select>
        </label>
        <label className="text-xs text-neutral-500 sm:col-span-2">
          Tracker
          <select
            value={group.trackerDeviceCode || ''}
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

function GroupsTab({ plan, canEdit, reload }) {
  const [guides, setGuides] = useState([])
  const [trackers, setTrackers] = useState([])
  const [newName, setNewName] = useState('')
  const [creating, setCreating] = useState(false)

  useEffect(() => {
    listTourGuides({ status: 'ACTIVE' }).then(setGuides).catch(() => setGuides([]))
    listTrackers({ status: 'AVAILABLE' }).then(setTrackers).catch(() => setTrackers([]))
  }, [])

  const handleCreate = async () => {
    if (!newName.trim()) return
    setCreating(true)
    try {
      await createOperationGroup(plan.id, { name: newName.trim() })
      toast.success('Đã tạo nhóm.')
      setNewName('')
      reload()
    } catch (error) {
      toast.error(error?.message || 'Tạo nhóm không thành công.')
    } finally {
      setCreating(false)
    }
  }

  return (
    <div className="space-y-4">
      {canEdit && (
        <Card className="flex flex-wrap items-end gap-3">
          <label className="text-xs text-neutral-500">
            Tên nhóm mới
            <input
              value={newName}
              onChange={(e) => setNewName(e.target.value)}
              placeholder="VD: Nhóm 1 – Lớp 4A"
              className="mt-1 w-64 rounded-lg border border-neutral-300 px-2.5 py-1.5 text-sm"
            />
          </label>
          <Button size="sm" icon={<Plus size={14} />} onClick={handleCreate} disabled={!newName.trim() || creating}>
            Tạo nhóm
          </Button>
        </Card>
      )}

      {plan.groups.length > 0 ? (
        <div className="grid gap-3 sm:grid-cols-2">
          {plan.groups.map((g) => (
            <GroupRow key={g.id} group={g} plan={plan} canEdit={canEdit} reload={reload} guides={guides} trackers={trackers} />
          ))}
        </div>
      ) : (
        <EmptyState icon={Users} title="Chưa có nhóm nào" description="Tạo nhóm ở form phía trên rồi xếp học sinh vào nhóm ở tab Học sinh." />
      )}
    </div>
  )
}

export default GroupsTab
