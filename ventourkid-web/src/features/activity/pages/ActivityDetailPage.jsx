import { useEffect, useMemo, useState } from 'react'
import { zodResolver } from '@hookform/resolvers/zod'
import { useForm, useWatch } from 'react-hook-form'
import { useNavigate, useParams } from 'react-router-dom'
import { toast } from 'sonner'

import ConfirmDialog from '../../../shared/components/ConfirmDialog'
import Button from '../../../shared/components/ui/Button'
import Card from '../../../shared/components/ui/Card'
import PageHeader from '../../../shared/components/ui/PageHeader'
import StatusPill from '../../../shared/components/ui/StatusPill'
import { PERMISSIONS, hasAnyPermission } from '../../auth/accessControl'
import { useAuthStore } from '../../auth/store/authStore'
import { listDestinations } from '../../destination/api/destinationApi'
import {
  activateActivity,
  createActivity,
  deactivateActivity,
  getActivity,
  updateActivity,
} from '../api/activityApi'
import { activitySchema, toActivityPayload } from '../schemas/activitySchema'

const STATUS_LABELS = { ACTIVE: 'Đang cung cấp', INACTIVE: 'Ngừng cung cấp' }

function Field({ label, error, children }) {
  return (
    <label className="block">
      <span className="mb-1.5 block text-xs font-medium text-neutral-500">{label}</span>
      {children}
      {error ? <span className="mt-1 block text-xs text-red-500">{error.message}</span> : null}
    </label>
  )
}

const inputClasses =
  'w-full rounded-xl border border-neutral-200 px-4 py-2.5 text-sm outline-none focus:border-neutral-400 disabled:bg-neutral-50 disabled:text-neutral-400'

// KTBMS-ACTIVITY-EDS-002 §4.2 — the destination select lists ACTIVE destinations
// only (UI affordance for the "ACTIVE destinations only for new references"
// rule; the backend re-validates with ACT_DESTINATION_NOT_ACTIVE). In edit
// mode the CURRENT destination stays selectable even if it went INACTIVE, with
// a warning — switching to another INACTIVE destination is rejected.
function ActivityDetailPage() {
  const { id } = useParams()
  const isNew = id === undefined || id === 'new'
  const navigate = useNavigate()
  const user = useAuthStore((state) => state.user)
  const canManage = hasAnyPermission(user, [PERMISSIONS.ACTIVITY_MANAGE])

  const [activity, setActivity] = useState(null)
  const [destinations, setDestinations] = useState([])
  const [loading, setLoading] = useState(true)
  const [saving, setSaving] = useState(false)
  const [confirmAction, setConfirmAction] = useState(null)
  const [destinationError, setDestinationError] = useState(null)

  const {
    register,
    handleSubmit,
    reset,
    control,
    formState: { errors },
  } = useForm({
    resolver: zodResolver(activitySchema),
    defaultValues: { name: '', detail: '', destinationId: '' },
  })

  useEffect(() => {
    const requests = [listDestinations({ status: 'ACTIVE' })]
    if (!isNew) requests.push(getActivity(id))

    Promise.all(requests)
      .then(([activeDestinations, activityData]) => {
        setDestinations(activeDestinations)
        if (activityData) {
          setActivity(activityData)
          reset({
            name: activityData.name ?? '',
            detail: activityData.detail ?? '',
            destinationId: activityData.destinationId ?? '',
          })
        }
      })
      .catch((error) => {
        toast.error(error?.message || 'Không tải được dữ liệu.')
        navigate('/management/activities')
      })
      .finally(() => setLoading(false))
  }, [id, isNew, navigate, reset])

  // Edit mode: if the current destination is INACTIVE it will be absent from
  // the ACTIVE-only options — keep it visible so no information is lost.
  const destinationOptions = useMemo(() => {
    if (!activity) return destinations
    const currentIncluded = destinations.some((d) => d.id === activity.destinationId)
    if (currentIncluded) return destinations
    return [
      { id: activity.destinationId, name: `${activity.destinationName} (không hoạt động)` },
      ...destinations,
    ]
  }, [destinations, activity])

  const selectedDestinationId = useWatch({ control, name: 'destinationId' })
  const currentDestinationInactive =
    activity && selectedDestinationId === activity.destinationId
    && !destinations.some((d) => d.id === activity.destinationId)

  const onSubmit = async (values) => {
    setSaving(true)
    setDestinationError(null)
    try {
      if (isNew) {
        const created = await createActivity(toActivityPayload(values))
        toast.success('Đã tạo hoạt động.')
        navigate(`/management/activities/${created.id}`)
      } else {
        const updated = await updateActivity(id, toActivityPayload(values))
        setActivity(updated)
        toast.success('Đã lưu thay đổi.')
      }
    } catch (error) {
      // ACT_DESTINATION_NOT_ACTIVE attaches to the destination field — the user
      // must know exactly which field to change (EDS-002 §4.2 error handling).
      if (error?.details?.message?.includes('ACTIVE') || error?.status === 409) {
        setDestinationError(error?.message || 'Điểm đến phải đang hoạt động.')
      } else {
        toast.error(error?.message || 'Lưu không thành công.')
      }
    } finally {
      setSaving(false)
    }
  }

  const onChangeStatus = async () => {
    const action = confirmAction
    setConfirmAction(null)
    try {
      const updated = action === 'activate' ? await activateActivity(id) : await deactivateActivity(id)
      setActivity(updated)
      toast.success(action === 'activate' ? 'Đã kích hoạt hoạt động.' : 'Đã ngừng cung cấp hoạt động.')
    } catch (error) {
      toast.error(error?.message || 'Thao tác không thành công.')
    }
  }

  if (loading) return null

  const readOnly = !canManage

  return (
    <>
      <PageHeader
        eyebrow="Quản lý danh mục"
        title={isNew ? 'Thêm hoạt động trải nghiệm' : activity?.name || 'Hoạt động trải nghiệm'}
        description={isNew ? 'Tạo mới một hoạt động gắn với điểm đến đang hoạt động.' : undefined}
        actions={
          !isNew && activity ? (
            <div className="flex items-center gap-2">
              <StatusPill status={activity.status} label={STATUS_LABELS[activity.status]} />
              {canManage && activity.status === 'ACTIVE' ? (
                <Button variant="outline" size="sm" onClick={() => setConfirmAction('deactivate')}>
                  Ngừng cung cấp
                </Button>
              ) : null}
              {canManage && activity.status === 'INACTIVE' ? (
                <Button variant="outline" size="sm" onClick={() => setConfirmAction('activate')}>
                  Kích hoạt
                </Button>
              ) : null}
            </div>
          ) : undefined
        }
      />

      <Card className="max-w-2xl">
        <p className="text-sm font-semibold text-neutral-900">Thông tin hoạt động</p>
        <form className="mt-4 grid gap-4" onSubmit={handleSubmit(onSubmit)}>
          <Field label="Tên hoạt động" error={errors.name}>
            <input className={inputClasses} disabled={readOnly} {...register('name')} />
          </Field>
          <Field label="Mô tả chi tiết" error={errors.detail}>
            <textarea className={inputClasses} rows={4} disabled={readOnly} {...register('detail')} />
          </Field>
          <Field label="Điểm đến" error={errors.destinationId || (destinationError ? { message: destinationError } : null)}>
            <select className={inputClasses} disabled={readOnly} aria-invalid={Boolean(destinationError)} {...register('destinationId')}>
              <option value="">— Chọn điểm đến —</option>
              {destinationOptions.map((d) => (
                <option key={d.id} value={d.id}>
                  {d.name}
                </option>
              ))}
            </select>
            {currentDestinationInactive ? (
              <span className="mt-1 block text-xs text-amber-600">
                Điểm đến này hiện không hoạt động — hoạt động vẫn giữ liên kết cũ, nhưng không thể đổi sang một điểm đến khác cũng không hoạt động.
              </span>
            ) : null}
          </Field>

          <div className="mt-1 flex gap-2">
            {canManage ? (
              <Button type="submit" disabled={saving}>
                {isNew ? 'Lưu hoạt động' : 'Lưu thay đổi'}
              </Button>
            ) : null}
            <Button type="button" variant="ghost" onClick={() => navigate('/management/activities')}>
              {readOnly ? 'Quay lại' : 'Huỷ'}
            </Button>
          </div>
        </form>
      </Card>

      <ConfirmDialog
        open={confirmAction !== null}
        title={confirmAction === 'activate' ? 'Kích hoạt hoạt động?' : 'Ngừng cung cấp?'}
        description={
          confirmAction === 'activate'
            ? 'Hoạt động sẽ có thể được thêm vào lịch trình gói tour mới.'
            : 'Hoạt động sẽ không thể được thêm vào lịch trình gói tour mới. Dữ liệu lịch sử vẫn được giữ nguyên.'
        }
        confirmText={confirmAction === 'activate' ? 'Kích hoạt' : 'Ngừng cung cấp'}
        cancelText="Huỷ"
        onClose={() => setConfirmAction(null)}
        onConfirm={onChangeStatus}
      />
    </>
  )
}

export default ActivityDetailPage
