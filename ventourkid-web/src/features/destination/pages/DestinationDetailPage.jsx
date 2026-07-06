import { useEffect, useState } from 'react'
import { zodResolver } from '@hookform/resolvers/zod'
import { ChevronDown, ChevronRight } from 'lucide-react'
import { useForm } from 'react-hook-form'
import { useNavigate, useParams } from 'react-router-dom'
import { toast } from 'sonner'

import ConfirmDialog from '../../../shared/components/ConfirmDialog'
import Button from '../../../shared/components/ui/Button'
import Card from '../../../shared/components/ui/Card'
import PageHeader from '../../../shared/components/ui/PageHeader'
import StatusPill from '../../../shared/components/ui/StatusPill'
import { PERMISSIONS, hasAnyPermission } from '../../auth/accessControl'
import { useAuthStore } from '../../auth/store/authStore'
import {
  activateDestination,
  createDestination,
  deactivateDestination,
  getDestination,
  updateDestination,
} from '../api/destinationApi'
import { destinationSchema, toDestinationPayload } from '../schemas/destinationSchema'

const STATUS_LABELS = { ACTIVE: 'Đang hợp tác', INACTIVE: 'Ngừng hợp tác' }

const EMPTY_FORM = {
  name: '',
  contactFullName: '',
  phone: '',
  email: '',
  address: '',
  lastUpdatedPrice: '',
  latitude: '',
  longitude: '',
}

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

// KTBMS-DESTINATION-EDS-002 §4.2 — shared create/edit form. Status changes go
// through two separate action buttons (never a free status dropdown, Gap G3);
// read-only when the user lacks DESTINATION_MANAGE.
function DestinationDetailPage() {
  const { id } = useParams()
  const isNew = id === undefined || id === 'new'
  const navigate = useNavigate()
  const user = useAuthStore((state) => state.user)
  const canManage = hasAnyPermission(user, [PERMISSIONS.DESTINATION_MANAGE])

  const [destination, setDestination] = useState(null)
  const [loading, setLoading] = useState(!isNew)
  const [saving, setSaving] = useState(false)
  const [showExtra, setShowExtra] = useState(false)
  const [confirmAction, setConfirmAction] = useState(null) // 'activate' | 'deactivate'

  const {
    register,
    handleSubmit,
    reset,
    formState: { errors },
  } = useForm({ resolver: zodResolver(destinationSchema), defaultValues: EMPTY_FORM })

  useEffect(() => {
    if (isNew) return
    getDestination(id)
      .then((data) => {
        setDestination(data)
        reset({
          name: data.name ?? '',
          contactFullName: data.contactFullName ?? '',
          phone: data.phone ?? '',
          email: data.email ?? '',
          address: data.address ?? '',
          lastUpdatedPrice: data.lastUpdatedPrice ?? '',
          latitude: data.latitude ?? '',
          longitude: data.longitude ?? '',
        })
        if (data.lastUpdatedPrice != null || data.latitude != null || data.longitude != null) {
          setShowExtra(true)
        }
      })
      .catch((error) => {
        toast.error(error?.message || 'Không tải được thông tin đối tác.')
        navigate('/management/destinations')
      })
      .finally(() => setLoading(false))
  }, [id, isNew, navigate, reset])

  const onSubmit = async (values) => {
    setSaving(true)
    try {
      if (isNew) {
        const created = await createDestination(toDestinationPayload(values))
        toast.success('Đã tạo đối tác điểm đến.')
        navigate(`/management/destinations/${created.id}`)
      } else {
        const updated = await updateDestination(id, toDestinationPayload(values))
        setDestination(updated)
        toast.success('Đã lưu thay đổi.')
      }
    } catch (error) {
      toast.error(error?.message || 'Lưu không thành công.')
    } finally {
      setSaving(false)
    }
  }

  const onChangeStatus = async () => {
    const action = confirmAction
    setConfirmAction(null)
    try {
      const updated =
        action === 'activate' ? await activateDestination(id) : await deactivateDestination(id)
      setDestination(updated)
      toast.success(action === 'activate' ? 'Đã kích hoạt đối tác.' : 'Đã ngừng hợp tác với đối tác.')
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
        title={isNew ? 'Thêm đối tác điểm đến' : destination?.name || 'Đối tác điểm đến'}
        description={isNew ? 'Tạo mới một đối tác điểm đến trong danh mục.' : undefined}
        actions={
          !isNew && destination ? (
            <div className="flex items-center gap-2">
              <StatusPill status={destination.status} label={STATUS_LABELS[destination.status]} />
              {canManage && destination.status === 'ACTIVE' ? (
                <Button variant="outline" size="sm" onClick={() => setConfirmAction('deactivate')}>
                  Ngừng hợp tác
                </Button>
              ) : null}
              {canManage && destination.status === 'INACTIVE' ? (
                <Button variant="outline" size="sm" onClick={() => setConfirmAction('activate')}>
                  Kích hoạt
                </Button>
              ) : null}
            </div>
          ) : undefined
        }
      />

      <Card className="max-w-2xl">
        <p className="text-sm font-semibold text-neutral-900">Thông tin đối tác</p>
        <form className="mt-4 grid gap-4" onSubmit={handleSubmit(onSubmit)}>
          <Field label="Tên đối tác / điểm đến" error={errors.name}>
            <input className={inputClasses} disabled={readOnly} {...register('name')} />
          </Field>
          <Field label="Địa chỉ" error={errors.address}>
            <textarea className={inputClasses} rows={2} disabled={readOnly} {...register('address')} />
          </Field>
          <div className="grid gap-4 sm:grid-cols-2">
            <Field label="Người liên hệ" error={errors.contactFullName}>
              <input className={inputClasses} disabled={readOnly} {...register('contactFullName')} />
            </Field>
            <Field label="Số điện thoại" error={errors.phone}>
              <input className={inputClasses} disabled={readOnly} {...register('phone')} />
            </Field>
          </div>
          <Field label="Email" error={errors.email}>
            <input className={inputClasses} disabled={readOnly} {...register('email')} />
          </Field>

          <button
            type="button"
            className="flex items-center gap-1 text-xs font-medium text-neutral-500 hover:text-neutral-800"
            onClick={() => setShowExtra((v) => !v)}
          >
            {showExtra ? <ChevronDown size={14} /> : <ChevronRight size={14} />}
            Thông tin bổ sung (giá tham khảo, toạ độ)
          </button>
          {showExtra ? (
            <div className="grid gap-4 sm:grid-cols-3">
              <Field label="Giá tham khảo (VNĐ)" error={errors.lastUpdatedPrice}>
                <input type="number" step="any" className={inputClasses} disabled={readOnly} {...register('lastUpdatedPrice')} />
              </Field>
              <Field label="Vĩ độ" error={errors.latitude}>
                <input type="number" step="any" className={inputClasses} disabled={readOnly} {...register('latitude')} />
              </Field>
              <Field label="Kinh độ" error={errors.longitude}>
                <input type="number" step="any" className={inputClasses} disabled={readOnly} {...register('longitude')} />
              </Field>
            </div>
          ) : null}

          <div className="mt-1 flex gap-2">
            {canManage ? (
              <Button type="submit" disabled={saving}>
                {isNew ? 'Lưu đối tác' : 'Lưu thay đổi'}
              </Button>
            ) : null}
            <Button type="button" variant="ghost" onClick={() => navigate('/management/destinations')}>
              {readOnly ? 'Quay lại' : 'Huỷ'}
            </Button>
          </div>
        </form>
      </Card>

      <ConfirmDialog
        open={confirmAction !== null}
        title={confirmAction === 'activate' ? 'Kích hoạt đối tác?' : 'Ngừng hợp tác?'}
        description={
          confirmAction === 'activate'
            ? 'Đối tác sẽ có thể được gắn vào hoạt động/gói tour mới.'
            : 'Đối tác sẽ không thể được gắn vào hoạt động/gói tour mới. Dữ liệu lịch sử vẫn được giữ nguyên.'
        }
        confirmText={confirmAction === 'activate' ? 'Kích hoạt' : 'Ngừng hợp tác'}
        cancelText="Huỷ"
        onClose={() => setConfirmAction(null)}
        onConfirm={onChangeStatus}
      />
    </>
  )
}

export default DestinationDetailPage
