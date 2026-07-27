import { useState } from 'react'
import { AlertTriangle, MapPin } from 'lucide-react'
import { toast } from 'sonner'

import Button from '../../../shared/components/ui/Button'
import Card from '../../../shared/components/ui/Card'
import EmptyState from '../../../shared/components/ui/EmptyState'
import { updateOperationCheckpoint } from '../api/operationPlanApi'
import { CHECKPOINT_KIND_LABELS } from '../constants'
import Map4dCoordinatePicker from './Map4dCoordinatePicker'

const pad = (n) => String(n).padStart(2, '0')
const toLocalInput = (isoString) => {
  if (!isoString) return ''
  const d = new Date(isoString)
  return `${d.getFullYear()}-${pad(d.getMonth() + 1)}-${pad(d.getDate())}T${pad(d.getHours())}:${pad(d.getMinutes())}`
}

function CheckpointRow({ checkpoint, planId, canEdit, canConfirmMealAllergy, reload }) {
  const [draft, setDraft] = useState({
    name: checkpoint.name,
    description: checkpoint.description || '',
    plannedStart: toLocalInput(checkpoint.plannedStart),
    plannedEnd: toLocalInput(checkpoint.plannedEnd),
    latitude: checkpoint.latitude ?? '',
    longitude: checkpoint.longitude ?? '',
  })
  const [showPicker, setShowPicker] = useState(false)
  const [saving, setSaving] = useState(false)

  const dirty =
    draft.name !== checkpoint.name ||
    draft.description !== (checkpoint.description || '') ||
    draft.plannedStart !== toLocalInput(checkpoint.plannedStart) ||
    draft.plannedEnd !== toLocalInput(checkpoint.plannedEnd) ||
    Number(draft.latitude) !== (checkpoint.latitude ?? '') ||
    Number(draft.longitude) !== (checkpoint.longitude ?? '')

  const handleSave = async () => {
    setSaving(true)
    try {
      await updateOperationCheckpoint(planId, checkpoint.id, {
        name: draft.name,
        description: draft.description || null,
        plannedStart: draft.plannedStart ? new Date(draft.plannedStart).toISOString() : null,
        plannedEnd: draft.plannedEnd ? new Date(draft.plannedEnd).toISOString() : null,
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

  const missingCoordinates = checkpoint.latitude == null || checkpoint.longitude == null
  const positionLocked = checkpoint.kind === 'PICKUP' || checkpoint.kind === 'DROPOFF'

  return (
    <Card>
      <div className="flex items-start justify-between gap-3">
        <div className="flex items-center gap-2">
          <span className="flex size-6 items-center justify-center rounded-full bg-neutral-100 text-xs font-medium text-neutral-600">
            {checkpoint.sortOrder + 1}
          </span>
          <span className="rounded-full bg-neutral-100 px-2.5 py-1 text-xs font-medium text-neutral-600">
            {CHECKPOINT_KIND_LABELS[checkpoint.kind] || checkpoint.kind}
          </span>
          {missingCoordinates && (
            <span className="inline-flex items-center gap-1 rounded-full bg-amber-50 px-2.5 py-1 text-xs font-medium text-amber-700">
              <AlertTriangle size={11} /> Chưa có toạ độ
            </span>
          )}
          {checkpoint.kind === 'MEAL' && (
            <span
              className={`inline-flex items-center gap-1 rounded-full px-2.5 py-1 text-xs font-medium ${
                checkpoint.mealAllergyConfirmedAt
                  ? 'bg-emerald-50 text-emerald-700'
                  : 'bg-amber-50 text-amber-700'
              }`}
            >
              {checkpoint.mealAllergyConfirmedAt ? 'G17 đã xác nhận dị ứng' : 'G17 chưa xác nhận dị ứng'}
            </span>
          )}
        </div>
      </div>

      <div className="mt-3 grid gap-3 sm:grid-cols-2">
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
          Giờ bắt đầu {positionLocked && '(vị trí đầu/cuối cố định, chỉ sửa giờ)'}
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
        <div className="mt-3 space-y-2">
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
        <div className="mt-3 flex justify-end">
          <Button size="sm" onClick={handleSave} disabled={!dirty || saving}>
            Lưu
          </Button>
        </div>
      )}

      {checkpoint.kind === 'MEAL' && canConfirmMealAllergy && (
        <div className="mt-3 flex flex-wrap items-center justify-between gap-2 border-t border-neutral-100 pt-3">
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
    </Card>
  )
}

function CheckpointsTab({ plan, canEdit, reload }) {
  if (plan.checkpoints.length === 0) {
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
    <div className="space-y-3">
      {plan.checkpoints
        .slice()
        .sort((a, b) => a.sortOrder - b.sortOrder)
        .map((cp) => (
          <CheckpointRow
            key={cp.id}
            checkpoint={cp}
            planId={plan.id}
            canEdit={canEdit}
            canConfirmMealAllergy={canConfirmMealAllergy}
            reload={reload}
          />
        ))}
    </div>
  )
}

export default CheckpointsTab
