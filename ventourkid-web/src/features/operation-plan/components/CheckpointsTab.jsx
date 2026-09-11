import { useEffect, useMemo, useState } from 'react'
import { AlertTriangle, ChevronDown, ChevronRight, ClipboardCheck, MapPin, Plus, ShieldCheck, UserCheck } from 'lucide-react'
import { toast } from 'sonner'

import Button from '../../../shared/components/ui/Button'
import ConfirmDialog from '../../../shared/components/ConfirmDialog'
import EmptyState from '../../../shared/components/ui/EmptyState'
import InlineSpinner from '../../../shared/components/ui/InlineSpinner'
import { listActivities } from '../../activity/api/activityApi'
import {
  createOperationCheckpoint,
  deleteOperationCheckpoint,
  deleteOperationPlanItem,
  updateOperationCheckpoint,
  updateOperationPlanItem,
} from '../api/operationPlanApi'
import { CHECKPOINT_KIND_LABELS, PLAN_ITEM_KIND_LABELS } from '../constants'
import Map4dCoordinatePicker from './Map4dCoordinatePicker'
import { ActualHeadcountEvidence } from './ActualHeadcountEvidence'
import { VehicleInspectionFailEvidence } from './VehicleInspectionFailEvidence'

const VN_TIME_ZONE = 'Asia/Ho_Chi_Minh'

const toVietnamInput = (value) => {
  if (!value) return ''
  const date = value instanceof Date ? value : new Date(value)
  const parts = Object.fromEntries(new Intl.DateTimeFormat('en-GB', {
    timeZone: VN_TIME_ZONE,
    year: 'numeric', month: '2-digit', day: '2-digit', hour: '2-digit', minute: '2-digit', hourCycle: 'h23',
  }).formatToParts(date).filter((part) => part.type !== 'literal').map((part) => [part.type, part.value]))
  return `${parts.year}-${parts.month}-${parts.day}T${parts.hour}:${parts.minute}`
}

const vietnamInputToIso = (value) => value ? new Date(`${value}:00+07:00`).toISOString() : undefined

const formatTime = (iso) => {
  if (!iso) return '—'
  return new Date(iso).toLocaleTimeString('vi-VN', { timeZone: VN_TIME_ZONE, hour: '2-digit', minute: '2-digit' })
}

/** Prefer kind-specific JSON maps from API; fall back to legacy `config`. */
function resolveItemConfig(item) {
  if (!item) return {}
  if (item.itemKind === 'ATTENDANCE') {
    return item.attendanceConfig || item.config || {}
  }
  if (item.itemKind === 'VEHICLE_INSPECTION') {
    return item.vehicleInspectionConfig || item.config || {}
  }
  if (item.itemKind === 'ACTUAL_HEADCOUNT') {
    return item.actualHeadcountConfig || item.config || {}
  }
  return item.config || {}
}

/** Nhóm checkpoint theo destination → activity; PICKUP/DROPOFF đứng riêng. */
function buildItineraryTree(checkpoints) {
  const sorted = checkpoints.slice().sort((a, b) => a.sortOrder - b.sortOrder)
  const nodes = []
  let currentDest = null

  const flushDest = () => {
    if (currentDest) {
      nodes.push(currentDest)
      currentDest = null
    }
  }

  for (const cp of sorted) {
    if (cp.kind === 'PICKUP' || cp.kind === 'DROPOFF') {
      flushDest()
      nodes.push({ type: 'terminal', checkpoint: cp })
      continue
    }

    const destName = cp.destinationName?.trim() || 'Điểm đến chưa gắn'
    const destId = cp.destinationId || null
    if (!currentDest || currentDest.destinationName !== destName) {
      flushDest()
      currentDest = {
        type: 'destination',
        destinationName: destName,
        destinationId: destId,
        activities: [],
        checkpoints: [],
      }
    } else if (!currentDest.destinationId && destId) {
      currentDest.destinationId = destId
    }

    currentDest.checkpoints.push(cp)

    const activityKey = cp.activityId || `name:${cp.activityName || cp.name}`
    let activity = currentDest.activities.find((a) => a.key === activityKey)
    if (!activity) {
      activity = {
        key: activityKey,
        activityId: cp.activityId || null,
        activityName: cp.activityName || cp.name,
        checkpoints: [],
      }
      currentDest.activities.push(activity)
    }
    activity.checkpoints.push(cp)
  }
  flushDest()
  return nodes
}

function CheckpointEditor({
  checkpoint,
  planId,
  canEdit,
  canDelete,
  canConfirmMealAllergy,
  reload,
  defaultOpen = false,
}) {
  const [open, setOpen] = useState(defaultOpen)
  const [draft, setDraft] = useState({
    name: checkpoint.name,
    description: checkpoint.description || '',
    plannedStart: toVietnamInput(checkpoint.plannedStart),
    latitude: checkpoint.latitude ?? '',
    longitude: checkpoint.longitude ?? '',
  })
  const [showPicker, setShowPicker] = useState(false)
  const [saving, setSaving] = useState(false)
  const [deleteOpen, setDeleteOpen] = useState(false)

  const dirty =
    draft.name !== checkpoint.name ||
    draft.description !== (checkpoint.description || '') ||
    draft.plannedStart !== toVietnamInput(checkpoint.plannedStart) ||
    Number(draft.latitude) !== (checkpoint.latitude ?? '') ||
    Number(draft.longitude) !== (checkpoint.longitude ?? '')

  const handleSave = async () => {
    setSaving(true)
    try {
      await updateOperationCheckpoint(planId, checkpoint.id, {
        name: draft.name,
        description: draft.description || null,
        plannedStart: vietnamInputToIso(draft.plannedStart) || null,
        latitude: draft.latitude === '' ? null : Number(draft.latitude),
        longitude: draft.longitude === '' ? null : Number(draft.longitude),
      })
      toast.success('Đã lưu checkpoint.')
      reload()
    } catch (error) {
      toast.error(error?.message || 'Lưu checkpoint không thành công.')
    } finally {
      setSaving(false)
    }
  }

  const handleDelete = async () => {
    if (!canDelete) return
    setSaving(true)
    try {
      await deleteOperationCheckpoint(planId, checkpoint.id)
      setDeleteOpen(false)
      toast.success('Đã xoá hoạt động.')
      reload()
    } catch (error) {
      toast.error(error?.message || 'Xoá hoạt động không thành công.')
    } finally {
      setSaving(false)
    }
  }

  const missingCoordinates = checkpoint.latitude == null || checkpoint.longitude == null
  const positionLocked = checkpoint.kind === 'PICKUP' || checkpoint.kind === 'DROPOFF'
  const g17Missing = checkpoint.kind === 'MEAL' && !checkpoint.mealAllergyConfirmedAt

  return (
    <div className="rounded-lg border border-neutral-200 bg-white">
      <button
        type="button"
        onClick={() => setOpen((v) => !v)}
        className="flex w-full items-start gap-2 px-3 py-2.5 text-left"
      >
        <span className="mt-0.5 text-neutral-400">
          {open ? <ChevronDown size={14} /> : <ChevronRight size={14} />}
        </span>
        <div className="min-w-0 flex-1">
          <div className="flex flex-wrap items-center gap-1.5">
            <span className="text-[11px] font-medium uppercase tracking-wide text-neutral-400">
              CONTENT
            </span>
            <span className="rounded bg-neutral-100 px-1.5 py-0.5 text-[11px] text-neutral-600">
              {CHECKPOINT_KIND_LABELS[checkpoint.kind] || checkpoint.kind}
            </span>
            {missingCoordinates && (
              <span className="inline-flex items-center gap-1 rounded bg-amber-50 px-1.5 py-0.5 text-[11px] font-medium text-amber-700">
                <AlertTriangle size={10} /> Thiếu toạ độ
              </span>
            )}
            {checkpoint.kind === 'MEAL' && (
              <span
                className={`inline-flex items-center gap-1 rounded px-1.5 py-0.5 text-[11px] font-medium ${
                  g17Missing ? 'bg-amber-50 text-amber-700' : 'bg-emerald-50 text-emerald-700'
                }`}
              >
                {g17Missing ? 'G17 chưa xác nhận' : 'G17 đã xác nhận'}
              </span>
            )}
          </div>
          <p className="mt-0.5 truncate text-sm font-medium text-neutral-900">{checkpoint.name}</p>
          <p className="text-xs text-neutral-500">
            {formatTime(checkpoint.plannedStart)}
          </p>
        </div>
      </button>

      {open && (
        <div className="space-y-3 border-t border-neutral-100 px-3 py-3">
          <div className="grid gap-3 sm:grid-cols-2">
            <label className="text-xs text-neutral-500">
              Tên
              <input
                value={draft.name}
                disabled={!canEdit}
                onChange={(e) => setDraft((d) => ({ ...d, name: e.target.value }))}
                className="mt-1 w-full rounded-lg border border-neutral-300 px-2.5 py-1.5 text-sm disabled:bg-neutral-50"
              />
            </label>
            <label className="text-xs text-neutral-500">
              Ghi chú
              <input
                value={draft.description}
                disabled={!canEdit}
                onChange={(e) => setDraft((d) => ({ ...d, description: e.target.value }))}
                className="mt-1 w-full rounded-lg border border-neutral-300 px-2.5 py-1.5 text-sm disabled:bg-neutral-50"
              />
            </label>
            <label className="text-xs text-neutral-500">
              Giờ theo lịch {positionLocked && '(vị trí đầu/cuối cố định, chỉ sửa giờ)'}
              <input
                type="datetime-local"
                value={draft.plannedStart}
                disabled={!canEdit}
                onChange={(e) => setDraft((d) => ({ ...d, plannedStart: e.target.value }))}
                className="mt-1 w-full rounded-lg border border-neutral-300 px-2.5 py-1.5 text-sm disabled:bg-neutral-50"
              />
            </label>
            <label className="text-xs text-neutral-500">
              Vĩ độ (latitude)
              <input
                value={draft.latitude}
                disabled={!canEdit}
                onChange={(e) => setDraft((d) => ({ ...d, latitude: e.target.value }))}
                className="mt-1 w-full rounded-lg border border-neutral-300 px-2.5 py-1.5 text-sm disabled:bg-neutral-50"
              />
            </label>
            <label className="text-xs text-neutral-500">
              Kinh độ (longitude)
              <input
                value={draft.longitude}
                disabled={!canEdit}
                onChange={(e) => setDraft((d) => ({ ...d, longitude: e.target.value }))}
                className="mt-1 w-full rounded-lg border border-neutral-300 px-2.5 py-1.5 text-sm disabled:bg-neutral-50"
              />
            </label>
          </div>

          {canEdit && (
            <div className="space-y-2">
              {showPicker ? (
                <Map4dCoordinatePicker
                  onPick={({ latitude, longitude }) => {
                    setDraft((d) => ({ ...d, latitude, longitude }))
                    setShowPicker(false)
                  }}
                />
              ) : (
                <Button variant="ghost" size="sm" icon={<MapPin size={13} />} onClick={() => setShowPicker(true)}>
                  Chọn toạ độ trên bản đồ
                </Button>
              )}
            </div>
          )}

          {canEdit && (
            <div className="flex justify-end gap-2">
              {canDelete && (
                <Button size="sm" variant="ghost" disabled={saving} onClick={() => setDeleteOpen(true)}>
                  Xoá
                </Button>
              )}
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
          )}

          {checkpoint.kind === 'MEAL' && canConfirmMealAllergy && (
            <div className="flex flex-wrap items-center justify-between gap-2 border-t border-neutral-100 pt-3">
              <p className="text-xs text-neutral-500">
                Gate G17: xác nhận đã kiểm tra dị ứng thực phẩm (học sinh CRITICAL / lưu ý) cho bữa ăn này.
              </p>
              <Button
                size="sm"
                variant={checkpoint.mealAllergyConfirmedAt ? 'outline' : 'dark'}
                disabled={saving}
                onClick={async () => {
                  setSaving(true)
                  try {
                    await updateOperationCheckpoint(planId, checkpoint.id, {
                      mealAllergyConfirmed: !checkpoint.mealAllergyConfirmedAt,
                    })
                    toast.success(
                      checkpoint.mealAllergyConfirmedAt
                        ? 'Đã gỡ xác nhận dị ứng.'
                        : 'Đã xác nhận kiểm tra dị ứng thực phẩm.',
                    )
                    reload()
                  } catch (error) {
                    toast.error(error?.message || 'Không cập nhật được xác nhận G17.')
                  } finally {
                    setSaving(false)
                  }
                }}
              >
                {checkpoint.mealAllergyConfirmedAt ? 'Gỡ xác nhận G17' : 'Xác nhận dị ứng (G17)'}
              </Button>
            </div>
          )}
        </div>
      )}

      <ConfirmDialog
        open={deleteOpen}
        title="Xoá hoạt động?"
        description={`Bạn sắp xoá "${checkpoint.name}" khỏi điểm đến này. Điểm danh gắn với hoạt động (nếu có) sẽ được chuyển sang hoạt động còn lại trong cùng điểm đến.`}
        confirmText={saving ? 'Đang xoá…' : 'Xoá hoạt động'}
        cancelText="Quay lại"
        onClose={() => {
          if (!saving) setDeleteOpen(false)
        }}
        onConfirm={handleDelete}
      />
    </div>
  )
}

function PlanItemRow({ item, plan, canEdit, reload }) {
  const itemConfig = resolveItemConfig(item)
  const [open, setOpen] = useState(false)
  const [savedTimes, setSavedTimes] = useState({
    plannedStart: item.plannedStart,
    plannedEnd: item.plannedEnd,
  })
  const [draft, setDraft] = useState({
    title: item.title || '',
    plannedStart: toVietnamInput(item.plannedStart),
    plannedEnd: toVietnamInput(item.plannedEnd),
  })
  const [saving, setSaving] = useState(false)
  const isAttendance = item.itemKind === 'ATTENDANCE'
  const isVehicleInspection = item.itemKind === 'VEHICLE_INSPECTION'
  const isActualHeadcount = item.itemKind === 'ACTUAL_HEADCOUNT'
  const missingTime = !savedTimes.plannedStart
  const Icon = isActualHeadcount ? ClipboardCheck : isVehicleInspection ? ShieldCheck : UserCheck

  useEffect(() => {
    setSavedTimes({ plannedStart: item.plannedStart, plannedEnd: item.plannedEnd })
  }, [item.plannedStart, item.plannedEnd])

  const handleSave = async () => {
    setSaving(true)
    try {
      const updatedItem = await updateOperationPlanItem(plan.id, item.id, {
        title: draft.title || null,
        plannedStart: vietnamInputToIso(draft.plannedStart) || null,
        plannedEnd: vietnamInputToIso(draft.plannedEnd) || null,
        operationVehicleId: null,
        config: itemConfig,
      })
      setSavedTimes({
        plannedStart: updatedItem.plannedStart,
        plannedEnd: updatedItem.plannedEnd,
      })
      toast.success('Đã lưu kế hoạch.')
      await reload?.()
    } catch (error) {
      toast.error(error?.message || 'Lưu không thành công.')
    } finally {
      setSaving(false)
    }
  }

  const handleDelete = async () => {
    if (item.required) {
      toast.error('Không thể xoá item điểm danh bắt buộc.')
      return
    }
    setSaving(true)
    try {
      await deleteOperationPlanItem(plan.id, item.id)
      toast.success('Đã xoá.')
      reload()
    } catch (error) {
      toast.error(error?.message || 'Xoá không thành công.')
    } finally {
      setSaving(false)
    }
  }

  return (
    <div className="rounded-lg border border-dashed border-neutral-300 bg-neutral-50/80">
      <button type="button" onClick={() => setOpen((v) => !v)} className="flex w-full items-start gap-2 px-3 py-2 text-left">
        <span className="mt-0.5 text-neutral-400">
          {open ? <ChevronDown size={14} /> : <ChevronRight size={14} />}
        </span>
        <Icon size={14} className="mt-0.5 shrink-0 text-neutral-500" />
        <div className="min-w-0 flex-1">
          <div className="flex flex-wrap items-center gap-1.5">
            <span className="text-[11px] font-medium uppercase tracking-wide text-neutral-500">
              {PLAN_ITEM_KIND_LABELS[item.itemKind] || item.itemKind}
            </span>
            {item.required && (
              <span className="rounded bg-sky-50 px-1.5 py-0.5 text-[11px] font-medium text-sky-700">Bắt buộc</span>
            )}
            {isAttendance && itemConfig?.perVehicle && (
              <span className="rounded bg-neutral-100 px-1.5 py-0.5 text-[11px] text-neutral-600">Theo từng xe</span>
            )}
            {isActualHeadcount && (
              <span className="rounded bg-neutral-100 px-1.5 py-0.5 text-[11px] text-neutral-600">Theo từng xe · HDV</span>
            )}
            {missingTime && (
              <span className="inline-flex items-center gap-1 rounded bg-amber-50 px-1.5 py-0.5 text-[11px] font-medium text-amber-700">
                <AlertTriangle size={10} /> Chưa có giờ
              </span>
            )}
            {item.executionSummary?.status && (
              <span className="rounded bg-indigo-50 px-1.5 py-0.5 text-[11px] font-medium text-indigo-700">
                {item.executionSummary.status}
              </span>
            )}
          </div>
          <p className="mt-0.5 truncate text-sm text-neutral-800">{item.title}</p>
          <p className="text-xs text-neutral-500">{formatTime(savedTimes.plannedStart)} – {formatTime(savedTimes.plannedEnd)}</p>
          {isVehicleInspection && (
            <p className="mt-1 text-xs leading-relaxed text-amber-800">
              Giáo viên phụ trách kiểm tra theo từng xe: camera, cảnh báo chống bỏ quên, dây đai/ghế,
              người quản lý và sĩ số không vượt sức chứa.
            </p>
          )}
          {isVehicleInspection &&
            (item.executionSummary?.status === 'FAILED' ||
              (itemConfig?.failures &&
                Object.keys(itemConfig.failures).length > 0 &&
                !(itemConfig?.confirmations && Object.keys(itemConfig.confirmations).length > 0))) && (
              <p className="mt-1 rounded border border-red-200 bg-red-50 px-2 py-1.5 text-xs font-medium text-red-800">
                Xe không đạt kiểm tra — cập nhật biển số/tài xế ở tab Xe, rồi giáo viên ký Pass lại.
                Trường dùng kênh hủy chuyến hiện có nếu cần dời/hủy.
              </p>
            )}
          {isActualHeadcount && (
            <p className="mt-1 text-xs leading-relaxed text-amber-800">
              Hướng dẫn viên từng xe ghi sĩ số thực tế (học sinh + giáo viên + phụ huynh) và chụp ảnh
              giấy xác nhận có chữ ký HDV + giáo viên để vận hành tính tiền.
            </p>
          )}
        </div>
      </button>

      {open && (
        <div className="space-y-3 border-t border-neutral-200 px-3 py-3">
          <label className="block text-xs text-neutral-500">
            Tiêu đề
            <input
              value={draft.title}
              disabled={!canEdit || item.required}
              onChange={(e) => setDraft((d) => ({ ...d, title: e.target.value }))}
              className="mt-1 w-full rounded-lg border border-neutral-300 px-2.5 py-1.5 text-sm disabled:bg-neutral-50"
            />
          </label>
          <div className="grid gap-3 sm:grid-cols-2">
            <label className="text-xs text-neutral-500">
              Giờ bắt đầu
              <input
                type="datetime-local"
                value={draft.plannedStart}
                disabled={!canEdit}
                onChange={(e) => setDraft((d) => ({ ...d, plannedStart: e.target.value }))}
                className="mt-1 w-full rounded-lg border border-neutral-300 px-2.5 py-1.5 text-sm disabled:bg-neutral-50"
              />
            </label>
            <label className="text-xs text-neutral-500">
              Giờ kết thúc
              <input
                type="datetime-local"
                value={draft.plannedEnd}
                disabled={!canEdit}
                onChange={(e) => setDraft((d) => ({ ...d, plannedEnd: e.target.value }))}
                className="mt-1 w-full rounded-lg border border-neutral-300 px-2.5 py-1.5 text-sm disabled:bg-neutral-50"
              />
            </label>
          </div>
          {item.executionSummary?.latestSessionId && (
            <p className="text-xs text-neutral-500">
              Phiên gần nhất: {item.executionSummary.latestSessionId}
              {item.executionSummary.scheduleWarning
                ? ` · ${item.executionSummary.scheduleWarning}`
                : ''}
              {isAttendance
                ? ` · ${item.executionSummary.completedVehicles}/${item.executionSummary.totalVehicles} xe`
                : ''}
            </p>
          )}
          {isVehicleInspection && (
            <div className="rounded-lg border border-amber-200 bg-amber-50 px-3 py-2 text-xs leading-relaxed text-amber-900">
              <p className="font-semibold">Bắt buộc trước khi điểm danh lên xe</p>
              <p className="mt-1">Giáo viên xác nhận tình trạng xe cho từng xe chở học sinh trước khi mở phiên điểm danh.</p>
            </div>
          )}
          {isVehicleInspection && (
            <VehicleInspectionFailEvidence
              config={itemConfig}
              vehicles={plan.vehicles}
              hideWhenEmpty
            />
          )}
          {isActualHeadcount && (
            <ActualHeadcountEvidence config={itemConfig} vehicles={plan.vehicles} />
          )}
          {canEdit && (
            <div className="flex justify-end gap-2">
              {!item.required && (
                <Button size="sm" variant="ghost" disabled={saving} onClick={handleDelete}>
                  {saving ? '…' : 'Xoá'}
                </Button>
              )}
              <Button size="sm" disabled={saving} onClick={handleSave}>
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
          )}
        </div>
      )}
    </div>
  )
}

function AddActivityDialog({ open, onClose, planId, destinationId, destinationName, afterCheckpointId, reload }) {
  const [activities, setActivities] = useState([])
  const [loading, setLoading] = useState(false)
  const [saving, setSaving] = useState(false)
  const [activityId, setActivityId] = useState('')
  const [name, setName] = useState('')
  const [description, setDescription] = useState('')
  const [plannedStart, setPlannedStart] = useState('')

  useEffect(() => {
    if (!open || !destinationId) return
    let cancelled = false
    setLoading(true)
    setActivityId('')
    setName('')
    setDescription('')
    setPlannedStart('')
    listActivities({ destinationId, status: 'ACTIVE' })
      .then((rows) => {
        if (!cancelled) setActivities(Array.isArray(rows) ? rows : [])
      })
      .catch((error) => {
        if (!cancelled) {
          setActivities([])
          toast.error(error?.message || 'Không tải được danh sách hoạt động.')
        }
      })
      .finally(() => {
        if (!cancelled) setLoading(false)
      })
    return () => {
      cancelled = true
    }
  }, [open, destinationId])

  if (!open) return null

  const selectedCatalog = activities.find((a) => a.id === activityId)
  const canSubmit = Boolean(activityId || name.trim())

  const handleCatalogChange = (value) => {
    setActivityId(value)
    if (value) {
      const picked = activities.find((a) => a.id === value)
      if (picked?.name) setName(picked.name)
    }
  }

  const handleSubmit = async () => {
    if (!activityId && !name.trim()) {
      toast.error('Nhập tên hoạt động hoặc chọn từ danh mục.')
      return
    }
    setSaving(true)
    try {
      const payload = {
        plannedStart: vietnamInputToIso(plannedStart) || null,
        afterCheckpointId: afterCheckpointId || null,
      }
      if (activityId) {
        payload.activityId = activityId
        if (name.trim() && name.trim() !== selectedCatalog?.name) {
          payload.name = name.trim()
        }
        if (description.trim()) payload.description = description.trim()
      } else {
        payload.destinationId = destinationId
        payload.name = name.trim()
        if (description.trim()) payload.description = description.trim()
      }
      await createOperationCheckpoint(planId, payload)
      toast.success('Đã thêm hoạt động.')
      onClose()
      reload()
    } catch (error) {
      toast.error(error?.message || 'Thêm hoạt động không thành công.')
    } finally {
      setSaving(false)
    }
  }

  return (
    <div className="fixed inset-0 z-50 flex items-center justify-center bg-black/40 p-4">
      <div className="w-full max-w-md rounded-xl border border-neutral-200 bg-white p-4 shadow-lg">
        <h3 className="text-sm font-semibold text-neutral-900">Thêm hoạt động</h3>
        <p className="mt-1 text-xs text-neutral-500">
          Điểm đến cố định: <span className="font-medium text-neutral-700">{destinationName}</span>
          <span className="block mt-0.5 text-neutral-400">
            Không tạo điểm đến mới — chỉ thêm hoạt động dưới điểm đến đã có trên plan.
          </span>
        </p>

        <div className="mt-4 space-y-3">
          <label className="block text-xs text-neutral-500">
            Tên hoạt động
            <input
              type="text"
              value={name}
              disabled={saving}
              onChange={(e) => setName(e.target.value)}
              placeholder="VD: Check-in, ăn trưa phát sinh…"
              className="mt-1 w-full rounded-lg border border-neutral-300 px-2.5 py-1.5 text-sm disabled:bg-neutral-50"
            />
          </label>
          <label className="block text-xs text-neutral-500">
            Mô tả (tuỳ chọn)
            <textarea
              value={description}
              disabled={saving}
              onChange={(e) => setDescription(e.target.value)}
              rows={2}
              className="mt-1 w-full rounded-lg border border-neutral-300 px-2.5 py-1.5 text-sm disabled:bg-neutral-50"
            />
          </label>
          <label className="block text-xs text-neutral-500">
            Hoặc chọn từ catalog (tuỳ chọn)
            <select
              value={activityId}
              disabled={loading || saving}
              onChange={(e) => handleCatalogChange(e.target.value)}
              className="mt-1 w-full rounded-lg border border-neutral-300 px-2.5 py-1.5 text-sm disabled:bg-neutral-50"
            >
              <option value="">{loading ? 'Đang tải…' : '— Tự nhập tên (không dùng catalog) —'}</option>
              {activities.map((a) => (
                <option key={a.id} value={a.id}>
                  {a.name}
                </option>
              ))}
            </select>
          </label>
          <label className="block text-xs text-neutral-500">
            Giờ theo lịch
            <input
              type="datetime-local"
              value={plannedStart}
              disabled={saving}
              onChange={(e) => setPlannedStart(e.target.value)}
              className="mt-1 w-full rounded-lg border border-neutral-300 px-2.5 py-1.5 text-sm disabled:bg-neutral-50"
            />
          </label>
        </div>

        <div className="mt-4 flex justify-end gap-2">
          <Button size="sm" variant="ghost" disabled={saving} onClick={onClose}>
            Huỷ
          </Button>
          <Button size="sm" disabled={saving || loading || !canSubmit} onClick={handleSubmit}>
            {saving ? (
              <>
                <InlineSpinner size={12} className="border-t-white" />
                Đang thêm…
              </>
            ) : (
              'Thêm'
            )}
          </Button>
        </div>
      </div>
    </div>
  )
}

function CheckpointsTab({ plan, canEdit, reload }) {
  const [addDialog, setAddDialog] = useState(null)
  const checkpoints = useMemo(() => {
    const seen = new Set()
    return (plan.checkpoints || [])
      .slice()
      .sort((a, b) => a.sortOrder - b.sortOrder)
      .filter((cp) => {
        if (!cp?.id || seen.has(cp.id)) return false
        seen.add(cp.id)
        return true
      })
  }, [plan.checkpoints])

  const tree = useMemo(() => buildItineraryTree(checkpoints), [checkpoints])

  const planItems = useMemo(() => {
    const seen = new Set()
    return (plan.planItems || []).filter((item) => {
      if (item?.itemKind === 'LIVESTREAM') return false
      if (!item?.id || seen.has(item.id)) return false
      seen.add(item.id)
      return true
    })
  }, [plan.planItems])

  const itemsForAnchor = (checkpointId) => {
    const seen = new Set()
    return planItems
      .filter((i) => i.anchorCheckpointId === checkpointId)
      .sort((a, b) => a.sortOrder - b.sortOrder)
      .filter((i) => {
        // One item per attendance leg at an anchor; BOARDING and ALIGHTING are distinct activities.
        if (i.itemKind === 'ATTENDANCE' && i.required) {
          const key = `att:${i.anchorCheckpointId}:${resolveItemConfig(i).legType || 'BOARDING'}`
          if (seen.has(key)) return false
          seen.add(key)
        }
        return true
      })
  }

  if (!checkpoints.length) {
    return (
      <EmptyState
        icon={MapPin}
        title="Chưa có checkpoint"
        description="Checkpoint được tạo tự động từ lịch trình đề xuất đã chấp nhận."
      />
    )
  }

  const canConfirmMealAllergy = ['PLANNING', 'APPROVED'].includes(plan.status)

  return (
    <div className="space-y-4">
      <p className="text-xs text-neutral-500">
        Lịch trình theo cây điểm đến → hoạt động → nội dung. Điểm đến giữ nguyên từ đề xuất;
        có thể thêm/sửa/xoá hoạt động CONTENT bên trong từng điểm đến.
      </p>

      {tree.map((node) => {
        if (node.type === 'terminal') {
          const cp = node.checkpoint
          const afterItems = itemsForAnchor(cp.id)
          return (
            <div key={cp.id} className="space-y-2 rounded-xl border border-neutral-200 bg-white p-3">
              <CheckpointEditor
                checkpoint={cp}
                planId={plan.id}
                canEdit={canEdit}
                canDelete={false}
                canConfirmMealAllergy={canConfirmMealAllergy}
                reload={reload}
              />
              {afterItems.map((item) => (
                <PlanItemRow key={item.id} item={item} plan={plan} canEdit={canEdit} reload={reload} />
              ))}
            </div>
          )
        }

        const destContentCount = (node.checkpoints || []).length
        const destKey = `${node.destinationName}-${node.activities[0]?.checkpoints[0]?.id || node.destinationName}`
        const lastCp = node.checkpoints?.[node.checkpoints.length - 1]
        return (
          <div key={destKey} className="space-y-3 rounded-xl border border-neutral-200 bg-white p-3">
            <div className="flex flex-wrap items-center gap-2 border-b border-neutral-100 pb-2">
              <MapPin size={14} className="text-neutral-500" />
              <h3 className="text-sm font-semibold text-neutral-900">{node.destinationName}</h3>
              <span className="text-xs text-neutral-400">{node.activities.length} hoạt động</span>
              {canEdit && node.destinationId && (
                <div className="ml-auto">
                  <Button
                    size="sm"
                    variant="ghost"
                    icon={<Plus size={13} />}
                    onClick={() =>
                      setAddDialog({
                        destinationId: node.destinationId,
                        destinationName: node.destinationName,
                        afterCheckpointId: lastCp?.id || null,
                      })
                    }
                  >
                    Thêm hoạt động
                  </Button>
                </div>
              )}
            </div>

            {node.activities.map((activity) => {
              const firstCp = activity.checkpoints[0]
              const lastCpOfActivity = activity.checkpoints[activity.checkpoints.length - 1]
              const alightingAtArrival = firstCp
                ? itemsForAnchor(firstCp.id).filter(
                    (i) =>
                      i.itemKind === 'ATTENDANCE' &&
                      resolveItemConfig(i).legType === 'ALIGHTING',
                  )
                : []
              const boardingAfterActivity = lastCpOfActivity
                ? itemsForAnchor(lastCpOfActivity.id).filter(
                    (i) =>
                      i.itemKind === 'ATTENDANCE' &&
                      resolveItemConfig(i).legType !== 'ALIGHTING',
                  )
                : []

              return (
                <div key={activity.key} className="ml-1 space-y-2 border-l-2 border-neutral-100 pl-3">
                  <p className="text-xs font-medium uppercase tracking-wide text-neutral-400">
                    Activity · {activity.activityName}
                  </p>

                  {alightingAtArrival.map((item) => (
                    <PlanItemRow key={item.id} item={item} plan={plan} canEdit={canEdit} reload={reload} />
                  ))}

                  {activity.checkpoints.map((cp, idx) => {
                    const isLast = idx === activity.checkpoints.length - 1
                    const midItems = isLast
                      ? []
                      : itemsForAnchor(cp.id).filter(
                          (i) => resolveItemConfig(i).legType !== 'ALIGHTING',
                        )
                    return (
                      <div key={cp.id} className="space-y-2">
                        <CheckpointEditor
                          checkpoint={cp}
                          planId={plan.id}
                          canEdit={canEdit}
                          canDelete={canEdit && destContentCount > 1}
                          canConfirmMealAllergy={canConfirmMealAllergy}
                          reload={reload}
                        />
                        {midItems.map((item) => (
                          <PlanItemRow key={item.id} item={item} plan={plan} canEdit={canEdit} reload={reload} />
                        ))}
                      </div>
                    )
                  })}

                  {boardingAfterActivity.map((item) => (
                    <PlanItemRow key={item.id} item={item} plan={plan} canEdit={canEdit} reload={reload} />
                  ))}
                </div>
              )
            })}
          </div>
        )
      })}

      <AddActivityDialog
        open={Boolean(addDialog)}
        onClose={() => setAddDialog(null)}
        planId={plan.id}
        destinationId={addDialog?.destinationId}
        destinationName={addDialog?.destinationName}
        afterCheckpointId={addDialog?.afterCheckpointId}
        reload={reload}
      />
    </div>
  )
}

export default CheckpointsTab
