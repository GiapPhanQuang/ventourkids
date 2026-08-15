import { useEffect, useMemo, useState } from 'react'
import { zodResolver } from '@hookform/resolvers/zod'
import { useForm } from 'react-hook-form'
import { useNavigate, useParams } from 'react-router-dom'
import { toast } from 'sonner'

import ConfirmDialog from '../../../shared/components/ConfirmDialog'
import Button from '../../../shared/components/ui/Button'
import Card from '../../../shared/components/ui/Card'
import InlineSpinner from '../../../shared/components/ui/InlineSpinner'
import PageHeader from '../../../shared/components/ui/PageHeader'
import StatusPill from '../../../shared/components/ui/StatusPill'
import { PERMISSIONS, hasAnyPermission } from '../../auth/accessControl'
import { useAuthStore } from '../../auth/store/authStore'
import {
  activateVehicle,
  createVehicle,
  deactivateVehicle,
  getVehicle,
  updateVehicle,
} from '../api/vehicleApi'
import { listTransportProviders } from '../api/transportProviderApi'
import { toVehiclePayload, vehicleSchema } from '../schemas/vehicleSchema'
import { Field, inputClasses } from '../components/formPrimitives'

const STATUS_LABELS = { ACTIVE: 'Đang sử dụng', INACTIVE: 'Ngừng sử dụng' }

function VehicleDetailPage() {
  const { id } = useParams()
  const isNew = id === undefined || id === 'new'
  const navigate = useNavigate()
  const user = useAuthStore((state) => state.user)
  const canManage = hasAnyPermission(user, [PERMISSIONS.VEHICLE_MANAGE])
  const canReplaceTracker = hasAnyPermission(user, [PERMISSIONS.TRACKING_REPLACE])

  const [vehicle, setVehicle] = useState(null)
  const [providers, setProviders] = useState([])
  const [loading, setLoading] = useState(true)
  const [saving, setSaving] = useState(false)
  const [confirmAction, setConfirmAction] = useState(null)

  const {
    register,
    handleSubmit,
    reset,
    formState: { errors },
  } = useForm({
    resolver: zodResolver(vehicleSchema),
    defaultValues: { plateNumber: '', typeName: '', seatCapacity: '', lastUpdatedPrice: '', providerId: '' },
  })

  useEffect(() => {
    // Load ALL transport providers so we can display status warnings for inactive ones
    const requests = [listTransportProviders()]
    if (!isNew) requests.push(getVehicle(id))
    Promise.all(requests)
      .then(([providerData, vehicleData]) => {
        setProviders(providerData)
        if (vehicleData) {
          setVehicle(vehicleData)
          reset({
            plateNumber: vehicleData.plateNumber ?? '',
            typeName: vehicleData.vehicleTypeName ?? '',
            seatCapacity: vehicleData.capacity ?? '',
            lastUpdatedPrice: vehicleData.lastUpdatedPrice ?? '',
            providerId: vehicleData.providerId ?? '',
          })
        }
      })
      .catch((error) => {
        toast.error(error?.message || 'Không tải được dữ liệu.')
        navigate('/management/vehicles')
      })
      .finally(() => setLoading(false))
  }, [id, isNew, navigate, reset])

  const providerOptions = useMemo(() => {
    return providers
  }, [providers])

  const onSubmit = async (values) => {
    setSaving(true)
    try {
      const normalizedValues = {
        ...values,
        plateNumber: values.plateNumber ? values.plateNumber.toUpperCase().trim() : '',
      }
      const payload = toVehiclePayload(normalizedValues)
      if (isNew) {
        const created = await createVehicle(payload)
        toast.success(`Đã thêm xe ${created.plateNumber}. Trạng thái: ${created.status || 'ACTIVE'}`)
        navigate(`/management/vehicles/${created.id}`)
      } else {
        const updated = await updateVehicle(id, payload)
        setVehicle(updated)
        toast.success(`Đã lưu thay đổi cho xe ${updated.plateNumber}.`)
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
      const updated = action === 'activate' ? await activateVehicle(id) : await deactivateVehicle(id)
      setVehicle(updated)
      toast.success(action === 'activate' ? 'Đã chuyển trạng thái xe sang ACTIVE' : 'Đã ngừng sử dụng xe. Trạng thái mới: INACTIVE')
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
        title={isNew ? 'Thêm xe' : vehicle?.plateNumber || 'Xe'}
        description={isNew ? 'Đăng ký xe thuộc một nhà xe đang hợp tác.' : undefined}
        actions={
          !isNew && vehicle ? (
            <div className="flex items-center gap-2">
              <StatusPill status={vehicle.status} label={STATUS_LABELS[vehicle.status]} />
              {canManage && vehicle.status === 'ACTIVE' ? (
                <Button variant="outline" size="sm" onClick={() => setConfirmAction('deactivate')}>
                  Ngừng sử dụng
                </Button>
              ) : null}
              {canManage && vehicle.status === 'INACTIVE' ? (
                <Button variant="outline" size="sm" onClick={() => setConfirmAction('activate')}>
                  Kích hoạt
                </Button>
              ) : null}
            </div>
          ) : undefined
        }
      />

      <Card className="max-w-2xl">
        <p className="text-sm font-semibold text-neutral-900">Thông tin xe</p>
        <form className="mt-4 grid gap-4" onSubmit={handleSubmit(onSubmit)}>
          <Field label="Biển số" error={errors.plateNumber} hint="Hệ thống tự động in hoa và xóa khoảng trắng thừa (VD: 43A-123.45).">
            <input
              className={`${inputClasses} font-mono font-semibold uppercase`}
              disabled={readOnly}
              placeholder="VD: 51B-123.45"
              {...register('plateNumber', {
                onChange: (e) => {
                  e.target.value = e.target.value.toUpperCase()
                },
              })}
            />
          </Field>
          <Field label="Loại xe" error={errors.typeName}>
            <input className={inputClasses} disabled={readOnly} placeholder="VD: Xe 45 chỗ" {...register('typeName')} />
          </Field>
          <Field label="Sức chứa (số chỗ)" error={errors.seatCapacity}>
            <input className={inputClasses} type="number" min={1} disabled={readOnly} {...register('seatCapacity')} />
          </Field>
          <Field
            label="Giá tham khảo thị trường (đ, tuỳ chọn)"
            error={errors.lastUpdatedPrice}
            hint="Ước lượng chung cho việc lên kế hoạch ngân sách — KHÔNG phải giá hợp đồng chính thức."
          >
            <input className={inputClasses} type="number" min={0} disabled={readOnly} {...register('lastUpdatedPrice')} />
          </Field>
          <Field
            label="Nhà xe"
            error={errors.providerId}
            hint="Nhà xe ở trạng thái INACTIVE sẽ bị vô hiệu hóa."
          >
            <select className={inputClasses} disabled={readOnly} {...register('providerId')}>
              <option value="">— Chọn nhà xe —</option>
              {providerOptions.map((p) => {
                const isInactive = p.status === 'INACTIVE'
                return (
                  <option
                    key={p.id}
                    value={p.id}
                    disabled={isInactive}
                    title={isInactive ? 'Nhà xe đang ngưng hoạt động (INACTIVE)' : undefined}
                  >
                    {p.name} {isInactive ? '(Ngừng hợp tác - INACTIVE)' : ''}
                  </option>
                )
              })}
            </select>
          </Field>

          <div className="mt-1 flex gap-2">
            {canManage ? (
              <Button type="submit" disabled={saving} data-testid="add-vehicle">
                {saving ? (
                  <>
                    <InlineSpinner size={12} className="border-t-white" />
                    Đang lưu…
                  </>
                ) : isNew ? (
                  'Lưu xe'
                ) : (
                  'Lưu thay đổi'
                )}
              </Button>
            ) : null}
            <Button type="button" variant="ghost" onClick={() => navigate('/management/vehicles')}>
              {readOnly ? 'Quay lại' : 'Huỷ'}
            </Button>
          </div>
        </form>
      </Card>

      {!isNew && vehicle && canReplaceTracker ? (
        <Card className="mt-4 max-w-2xl">
          <p className="text-sm font-semibold text-neutral-900">Thiết bị GPS</p>
          <p className="mt-1 text-sm text-neutral-600">
            Việc thay thiết bị được ghi nhận theo assignment của xe trong chuyến đi đang vận hành.
          </p>
          <Button className="mt-4" variant="outline" onClick={() => navigate('/operations/gps-replacements')}>
            Thay thiết bị GPS
          </Button>
        </Card>
      ) : null}

      <ConfirmDialog
        open={confirmAction !== null}
        title={confirmAction === 'activate' ? 'Kích hoạt xe?' : 'Ngừng sử dụng xe?'}
        description={
          confirmAction === 'activate'
            ? 'Xe sẽ có thể được phân bổ cho các tour mới.'
            : 'Xe sẽ không thể được phân bổ cho tour mới. Dữ liệu lịch sử vẫn được giữ nguyên.'
        }
        confirmText={confirmAction === 'activate' ? 'Kích hoạt' : 'Ngừng sử dụng'}
        cancelText="Huỷ"
        onClose={() => setConfirmAction(null)}
        onConfirm={onChangeStatus}
      />
    </>
  )
}

export default VehicleDetailPage
