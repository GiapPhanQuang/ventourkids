import { useEffect, useState } from 'react'
import { zodResolver } from '@hookform/resolvers/zod'
import { AlertCircle, History, ShieldAlert } from 'lucide-react'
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
    setValue,
    formState: { errors },
  } = useForm({ resolver: zodResolver(registerTrackerSchema), defaultValues: { deviceCode: '' } })
  const [saving, setSaving] = useState(false)

  const onSubmit = async (values) => {
    setSaving(true)
    try {
      const created = await registerTracker({
        ...values,
        deviceCode: values.deviceCode ? values.deviceCode.toUpperCase().trim() : '',
      })
      toast.success(`Đã đăng ký thiết bị ${created.deviceCode}. Trạng thái: AVAILABLE`)
      onRegistered(created)
    } catch (error) {
      toast.error(error?.message || 'Đăng ký không thành công.')
    } finally {
      setSaving(false)
    }
  }

  return (
    <form className="mt-4 grid gap-4" onSubmit={handleSubmit(onSubmit)}>
      <Field label="Mã thiết bị" error={errors.deviceCode} hint="Tự động chuyển in hoa (VD: VTK-0042).">
        <input
          className={`${inputClasses} font-mono uppercase font-bold`}
          placeholder="VD: VTK-0042"
          {...register('deviceCode', {
            onChange: (e) => {
              const val = e.target.value.toUpperCase()
              setValue('deviceCode', val)
            },
          })}
        />
      </Field>
      <div>
        <Button type="submit" disabled={saving} data-testid="add-tracker">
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
  const [history, setHistory] = useState([])

  useEffect(() => {
    if (isNew) return
    getTracker(id)
      .then((data) => {
        setTracker(data)
        if (data.reasonHistory || data.lastReason) {
          setHistory(data.reasonHistory || [{ status: data.status, reason: data.lastReason, updatedAt: data.updatedAt }])
        }
      })
      .catch((error) => {
        toast.error(error?.message || 'Không tải được dữ liệu.')
        navigate('/management/trackers')
      })
      .finally(() => setLoading(false))
  }, [id, isNew, navigate])

  const isRetired = tracker?.status === 'RETIRED'
  const allowedTargets = tracker && !isRetired ? TRACKER_TRANSITIONS[tracker.status] ?? [] : []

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
  const reasonRequired = REASON_REQUIRED_STATUSES.includes(selectedStatus) || selectedStatus === 'LOST' || selectedStatus === 'RETIRED'

  const onSubmit = async (values) => {
    if (reasonRequired && !values.reason?.trim()) {
      toast.error('Vui lòng nhập lý do chuyển trạng thái.')
      return
    }
    setSaving(true)
    try {
      const updated = await changeTrackerStatus(id, toChangeStatusPayload(values))
      setTracker(updated)
      setHistory((prev) => [
        { status: updated.status, reason: values.reason, updatedAt: new Date().toISOString() },
        ...prev,
      ])
      reset({ status: '', reason: '' })
      toast.success(`Đã cập nhật trạng thái thiết bị sang ${updated.status}.`)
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

  if (!tracker) return null

  return (
    <>
      <PageHeader
        eyebrow="Quản lý nguồn lực"
        title={tracker?.deviceCode || 'Thiết bị'}
        actions={
          <div className="flex items-center gap-2">
            <StatusPill status={tracker.status} label={TRACKER_STATUS_LABELS[tracker.status]} />
            {isRetired && (
              <span className="inline-flex items-center gap-1.5 rounded-full bg-red-100 px-3 py-1 text-xs font-bold text-red-800 border border-red-200">
                <ShieldAlert size={13} />
                Terminal status
              </span>
            )}
          </div>
        }
      />

      <div className="grid gap-6 lg:grid-cols-2">
        <Card>
          <p className="text-sm font-semibold text-neutral-900">Trạng thái thiết bị & Thao tác</p>
          
          {isRetired ? (
            <div className="mt-4 rounded-xl border border-red-200 bg-red-50 p-4 text-sm text-red-800">
              <div className="flex items-center gap-2 font-bold">
                <AlertCircle size={16} />
                Terminal status (Trạng thái cuối)
              </div>
              <p className="mt-1 text-xs text-red-700">
                Thiết bị đã thanh lý (RETIRED) — toàn bộ thao tác đổi trạng thái bị vô hiệu hóa vĩnh viễn.
              </p>
            </div>
          ) : !canManage ? (
            <p className="mt-4 text-sm text-neutral-500">Bạn không có quyền đổi trạng thái thiết bị.</p>
          ) : allowedTargets.length === 0 ? (
            <p className="mt-4 text-sm text-neutral-500">Không còn thao tác chuyển trạng thái nào khả dụng.</p>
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
                hint={reasonRequired ? 'Bắt buộc khi báo mất (LOST) hoặc thanh lý (RETIRED) — phục vụ audit trail.' : undefined}
              >
                <textarea
                  className={inputClasses}
                  rows={3}
                  placeholder={reasonRequired ? 'Nhập lý do chi tiết...' : 'Ghi chú thêm...'}
                  {...register('reason')}
                />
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

        <Card>
          <p className="flex items-center gap-2 text-sm font-semibold text-neutral-900">
            <History size={16} className="text-neutral-500" />
            Lịch sử thay đổi trạng thái
          </p>
          {history.length === 0 ? (
            <p className="mt-4 text-xs text-neutral-500">Chưa ghi nhận lịch sử lý do.</p>
          ) : (
            <div className="mt-4 space-y-3">
              {history.map((item, idx) => (
                <div key={idx} className="rounded-lg border border-neutral-100 bg-neutral-50 p-3 text-xs">
                  <div className="flex items-center justify-between">
                    <StatusPill status={item.status} label={TRACKER_STATUS_LABELS[item.status] || item.status} />
                    <span className="text-neutral-400 font-mono">
                      {item.updatedAt ? new Date(item.updatedAt).toLocaleString('vi-VN') : '—'}
                    </span>
                  </div>
                  {item.reason && (
                    <p className="mt-2 text-neutral-700 font-medium">Lý do: &quot;{item.reason}&quot;</p>
                  )}
                </div>
              ))}
            </div>
          )}
        </Card>
      </div>
    </>
  )
}

export default TrackerDetailPage
