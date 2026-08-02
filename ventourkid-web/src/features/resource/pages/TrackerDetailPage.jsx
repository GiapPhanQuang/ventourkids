import { useEffect, useState } from 'react'
import { zodResolver } from '@hookform/resolvers/zod'
import { useForm, useWatch } from 'react-hook-form'
import { useNavigate, useParams } from 'react-router-dom'
import { toast } from 'sonner'

import Button from '../../../shared/components/ui/Button'
import Card from '../../../shared/components/ui/Card'
import InlineSpinner from '../../../shared/components/ui/InlineSpinner'
import PageHeader from '../../../shared/components/ui/PageHeader'
import StatusPill from '../../../shared/components/ui/StatusPill'
import { PERMISSIONS, hasAnyPermission } from '../../auth/accessControl'
import { useAuthStore } from '../../auth/store/authStore'
import { changeTrackerStatus, getTracker, registerTracker } from '../api/trackerApi'
import {
  REASON_REQUIRED_STATUSES,
  TRACKER_STATUS_LABELS,
  TRACKER_TRANSITIONS,
  changeTrackerStatusSchema,
  registerTrackerSchema,
  toChangeStatusPayload,
} from '../schemas/trackerSchema'
import { Field, inputClasses } from '../components/formPrimitives'

function RegisterForm({ onRegistered }) {
  const {
    register,
    handleSubmit,
    formState: { errors },
  } = useForm({ resolver: zodResolver(registerTrackerSchema), defaultValues: { deviceCode: '' } })
  const [saving, setSaving] = useState(false)

  const onSubmit = async (values) => {
    setSaving(true)
    try {
      const created = await registerTracker(values)
      toast.success(`Đã đăng ký thiết bị ${created.deviceCode}.`)
      onRegistered(created)
    } catch (error) {
      toast.error(error?.message || 'Đăng ký không thành công.')
    } finally {
      setSaving(false)
    }
  }

  return (
    <form className="mt-4 grid gap-4" onSubmit={handleSubmit(onSubmit)}>
      <Field label="Mã thiết bị" error={errors.deviceCode} hint="Trùng với nội dung mã QR dán trên thiết bị.">
        <input className={inputClasses} placeholder="VD: VTK-0042" {...register('deviceCode')} />
      </Field>
      <div>
        <Button type="submit" disabled={saving}>
          {saving ? (
            <>
              <InlineSpinner size={12} className="border-t-white" />
              Đang đăng ký…
            </>
          ) : (
            'Đăng ký thiết bị'
          )}
        </Button>
      </div>
    </form>
  )
}

function TrackerDetailPage() {
  const { id } = useParams()
  const isNew = id === undefined || id === 'new'
  const navigate = useNavigate()
  const user = useAuthStore((state) => state.user)
  const canManage = hasAnyPermission(user, [PERMISSIONS.TRACKER_MANAGE])

  const [tracker, setTracker] = useState(null)
  const [loading, setLoading] = useState(!isNew)

  useEffect(() => {
    if (isNew) return
    getTracker(id)
      .then(setTracker)
      .catch((error) => {
        toast.error(error?.message || 'Không tải được dữ liệu.')
        navigate('/management/trackers')
      })
      .finally(() => setLoading(false))
  }, [id, isNew, navigate])

  const allowedTargets = tracker ? TRACKER_TRANSITIONS[tracker.status] ?? [] : []

  const {
    register,
    handleSubmit,
    control,
    reset,
    formState: { errors },
  } = useForm({
    resolver: zodResolver(changeTrackerStatusSchema),
    defaultValues: { status: '', reason: '' },
  })
  const [saving, setSaving] = useState(false)
  const selectedStatus = useWatch({ control, name: 'status' })
  const reasonRequired = REASON_REQUIRED_STATUSES.includes(selectedStatus)

  const onSubmit = async (values) => {
    setSaving(true)
    try {
      const updated = await changeTrackerStatus(id, toChangeStatusPayload(values))
      setTracker(updated)
      reset({ status: '', reason: '' })
      toast.success('Đã cập nhật trạng thái thiết bị.')
    } catch (error) {
      toast.error(error?.message || 'Thao tác không thành công.')
    } finally {
      setSaving(false)
    }
  }

  if (loading) return null

  if (isNew) {
    return (
      <>
        <PageHeader
          eyebrow="Quản lý nguồn lực"
          title="Đăng ký thiết bị giám sát"
          description="Nhập mã thiết bị in trên tracker. Thiết bị mới mặc định ở trạng thái Sẵn sàng."
        />
        <Card className="max-w-xl">
          <p className="text-sm font-semibold text-neutral-900">Thông tin thiết bị</p>
          {canManage ? (
            <RegisterForm onRegistered={(created) => navigate(`/management/trackers/${created.id}`)} />
          ) : (
            <p className="mt-4 text-sm text-neutral-500">Bạn không có quyền đăng ký thiết bị.</p>
          )}
        </Card>
      </>
    )
  }

  // getTracker() thất bại (404/mạng): catch() điều hướng đi nhưng navigate() không unmount
  // ngay lập tức — vẫn còn 1 lượt render với loading=false và tracker=null trước khi rời trang.
  if (!tracker) return null

  return (
    <>
      <PageHeader
        eyebrow="Quản lý nguồn lực"
        title={tracker?.deviceCode || 'Thiết bị'}
        actions={<StatusPill status={tracker.status} label={TRACKER_STATUS_LABELS[tracker.status]} />}
      />

      <Card className="max-w-xl">
        <p className="text-sm font-semibold text-neutral-900">Đổi trạng thái</p>
        {!canManage ? (
          <p className="mt-4 text-sm text-neutral-500">Bạn không có quyền đổi trạng thái thiết bị.</p>
        ) : allowedTargets.length === 0 ? (
          <p className="mt-4 text-sm text-neutral-500">Thiết bị đã thanh lý — không còn thao tác nào khả dụng.</p>
        ) : (
          <form className="mt-4 grid gap-4" onSubmit={handleSubmit(onSubmit)}>
            <Field label="Trạng thái mới" error={errors.status}>
              <select className={inputClasses} {...register('status')}>
                <option value="">— Chọn trạng thái —</option>
                {allowedTargets.map((target) => (
                  <option key={target} value={target}>
                    {TRACKER_STATUS_LABELS[target]}
                  </option>
                ))}
              </select>
            </Field>
            <Field
              label={`Lý do${reasonRequired ? ' (bắt buộc)' : ' (tuỳ chọn)'}`}
              error={errors.reason}
              hint={reasonRequired ? 'Bắt buộc khi báo mất hoặc thanh lý thiết bị — phục vụ audit trail.' : undefined}
            >
              <textarea className={inputClasses} rows={3} {...register('reason')} />
            </Field>
            <div>
              <Button type="submit" disabled={saving || !selectedStatus}>
                {saving ? (
                  <>
                    <InlineSpinner size={12} className="border-t-white" />
                    Đang cập nhật…
                  </>
                ) : (
                  'Cập nhật trạng thái'
                )}
              </Button>
            </div>
          </form>
        )}
      </Card>
    </>
  )
}

export default TrackerDetailPage
