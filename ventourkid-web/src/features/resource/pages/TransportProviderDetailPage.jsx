import { useEffect, useState } from 'react'
import { zodResolver } from '@hookform/resolvers/zod'
import { Bus, Plus } from 'lucide-react'
import { useForm } from 'react-hook-form'
import { Link, useNavigate, useParams } from 'react-router-dom'
import { toast } from 'sonner'

import ConfirmDialog from '../../../shared/components/ConfirmDialog'
import Button from '../../../shared/components/ui/Button'
import Card from '../../../shared/components/ui/Card'
import PageHeader from '../../../shared/components/ui/PageHeader'
import StatusPill from '../../../shared/components/ui/StatusPill'
import { PERMISSIONS, hasAnyPermission } from '../../auth/accessControl'
import { useAuthStore } from '../../auth/store/authStore'
import {
  activateTransportProvider,
  createTransportProvider,
  deactivateTransportProvider,
  getTransportProvider,
  updateTransportProvider,
} from '../api/transportProviderApi'
import { listVehicles } from '../api/vehicleApi'
import { toTransportProviderPayload, transportProviderSchema } from '../schemas/transportProviderSchema'
import { Field, inputClasses } from '../components/formPrimitives'

const STATUS_LABELS = { ACTIVE: 'Đang hợp tác', INACTIVE: 'Ngừng hợp tác' }
const VEHICLE_STATUS_LABELS = { ACTIVE: 'Đang sử dụng', INACTIVE: 'Ngừng sử dụng' }
const EMPTY = { name: '', contactPersonFullName: '', contactPersonGender: '', contact: '', address: '' }

function TransportProviderDetailPage() {
  const { id } = useParams()
  const isNew = id === undefined || id === 'new'
  const navigate = useNavigate()
  const user = useAuthStore((state) => state.user)
  const canManage = hasAnyPermission(user, [PERMISSIONS.TRANSPORT_PROVIDER_MANAGE])

  const [provider, setProvider] = useState(null)
  const [vehicles, setVehicles] = useState([])
  const [loading, setLoading] = useState(!isNew)
  const [loadingVehicles, setLoadingVehicles] = useState(!isNew)
  const [saving, setSaving] = useState(false)
  const [confirmAction, setConfirmAction] = useState(null)

  const {
    register,
    handleSubmit,
    reset,
    formState: { errors },
  } = useForm({ resolver: zodResolver(transportProviderSchema), defaultValues: EMPTY })

  useEffect(() => {
    if (isNew) return
    setLoading(true)
    getTransportProvider(id)
      .then((data) => {
        setProvider(data)
        reset({
          name: data.name ?? '',
          contactPersonFullName: data.contactPersonFullName ?? '',
          contactPersonGender: data.contactPersonGender ?? '',
          contact: data.contact ?? '',
          address: data.address ?? '',
        })
      })
      .catch((error) => {
        toast.error(error?.message || 'Không tải được dữ liệu.')
        navigate('/management/transport-providers')
      })
      .finally(() => setLoading(false))

    setLoadingVehicles(true)
    listVehicles({ providerId: id })
      .then(setVehicles)
      .catch(() => setVehicles([]))
      .finally(() => setLoadingVehicles(false))
  }, [id, isNew, navigate, reset])

  const onSubmit = async (values) => {
    setSaving(true)
    try {
      const payload = toTransportProviderPayload(values)
      if (isNew) {
        const created = await createTransportProvider(payload)
        toast.success(`Đã thêm nhà xe ${created.name}.`)
        navigate(`/management/transport-providers/${created.id}`)
      } else {
        const updated = await updateTransportProvider(id, payload)
        setProvider(updated)
        toast.success(`Đã lưu thay đổi cho ${updated.name}.`)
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
        action === 'activate' ? await activateTransportProvider(id) : await deactivateTransportProvider(id)
      setProvider(updated)
      toast.success(action === 'activate' ? `Đã kích hoạt nhà xe. Trạng thái mới: ACTIVE` : `Đã ngừng hợp tác. Trạng thái mới: INACTIVE`)
    } catch (error) {
      toast.error(error?.message || 'Thao tác không thành công.')
    }
  }

  if (loading) return null

  const readOnly = !canManage

  return (
    <>
      <PageHeader
        eyebrow="Quản lý nguồn lực"
        title={isNew ? 'Thêm nhà xe đối tác' : provider?.name || 'Nhà xe đối tác'}
        description={isNew ? 'Khai báo thông tin nhà cung cấp phương tiện.' : undefined}
        actions={
          !isNew && provider ? (
            <div className="flex items-center gap-2">
              <StatusPill status={provider.status} label={STATUS_LABELS[provider.status]} />
              {canManage && provider.status === 'ACTIVE' ? (
                <Button variant="outline" size="sm" onClick={() => setConfirmAction('deactivate')}>
                  Ngừng hợp tác
                </Button>
              ) : null}
              {canManage && provider.status === 'INACTIVE' ? (
                <Button variant="outline" size="sm" onClick={() => setConfirmAction('activate')}>
                  Kích hoạt
                </Button>
              ) : null}
            </div>
          ) : undefined
        }
      />

      <div className="grid gap-6 lg:grid-cols-[1fr_400px]">
        <Card>
          <p className="text-sm font-semibold text-neutral-900">Thông tin nhà xe</p>
          <form className="mt-4 grid gap-4" onSubmit={handleSubmit(onSubmit)}>
            <Field label="Tên nhà xe" error={errors.name}>
              <input className={inputClasses} disabled={readOnly} {...register('name')} />
            </Field>
            <div className="grid grid-cols-2 gap-4">
              <Field label="Người liên hệ" error={errors.contactPersonFullName}>
                <input className={inputClasses} disabled={readOnly} {...register('contactPersonFullName')} />
              </Field>
              <Field label="Giới tính người liên hệ" error={errors.contactPersonGender}>
                <input className={inputClasses} disabled={readOnly} placeholder="Nam / Nữ" {...register('contactPersonGender')} />
              </Field>
            </div>
            <Field label="Thông tin liên hệ (SĐT/email)" error={errors.contact}>
              <input className={inputClasses} disabled={readOnly} {...register('contact')} />
            </Field>
            <Field label="Địa chỉ" error={errors.address}>
              <textarea className={inputClasses} rows={2} disabled={readOnly} {...register('address')} />
            </Field>

            <div className="mt-1 flex gap-2">
              {canManage ? (
                <Button type="submit" disabled={saving} data-testid="add-provider">
                  {isNew ? 'Lưu nhà xe' : 'Lưu thay đổi'}
                </Button>
              ) : null}
              <Button type="button" variant="ghost" onClick={() => navigate('/management/transport-providers')}>
                {readOnly ? 'Quay lại' : 'Huỷ'}
              </Button>
            </div>
          </form>
        </Card>

        {!isNew && (
          <Card>
            <div className="flex items-center justify-between">
              <p className="flex items-center gap-2 text-sm font-semibold text-neutral-900">
                <Bus size={16} className="text-neutral-500" />
                Vehicles under this provider ({vehicles.length})
              </p>
              {canManage && provider?.status === 'ACTIVE' && (
                <Link to={`/management/vehicles/new?providerId=${id}`}>
                  <Button size="sm" variant="ghost" icon={<Plus size={14} />}>
                    Thêm xe
                  </Button>
                </Link>
              )}
            </div>

            {loadingVehicles ? (
              <p className="mt-4 text-xs text-neutral-400">Đang tải danh sách xe…</p>
            ) : vehicles.length === 0 ? (
              <p className="mt-4 text-xs text-neutral-500">Chưa có phương tiện nào đăng ký dưới nhà xe này.</p>
            ) : (
              <div className="mt-3 divide-y divide-neutral-100">
                {vehicles.map((v) => (
                  <Link
                    key={v.id}
                    to={`/management/vehicles/${v.id}`}
                    className="flex items-center justify-between py-2.5 hover:bg-neutral-50 rounded-lg px-2 transition-colors"
                  >
                    <div>
                      <p className="text-sm font-bold text-neutral-900">{v.plateNumber}</p>
                      <p className="text-xs text-neutral-500">
                        {v.vehicleTypeName || 'Xe'} · {v.capacity ? `${v.capacity} chỗ` : 'Chưa xếp'}
                      </p>
                    </div>
                    <StatusPill status={v.status} label={VEHICLE_STATUS_LABELS[v.status]} />
                  </Link>
                ))}
              </div>
            )}
          </Card>
        )}
      </div>

      <ConfirmDialog
        open={confirmAction !== null}
        title={confirmAction === 'activate' ? 'Kích hoạt nhà xe?' : 'Ngừng hợp tác?'}
        description={
          confirmAction === 'activate'
            ? 'Nhà xe sẽ có thể được gán xe và sử dụng cho các tour mới.'
            : 'Không thể đăng ký xe mới dưới nhà xe này. Xe hiện có vẫn giữ nguyên.'
        }
        confirmText={confirmAction === 'activate' ? 'Kích hoạt' : 'Ngừng hợp tác'}
        cancelText="Huỷ"
        onClose={() => setConfirmAction(null)}
        onConfirm={onChangeStatus}
      />
    </>
  )
}

export default TransportProviderDetailPage
