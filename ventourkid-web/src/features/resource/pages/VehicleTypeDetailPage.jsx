import { useEffect, useState } from 'react'
import { zodResolver } from '@hookform/resolvers/zod'
import { useForm } from 'react-hook-form'
import { useNavigate, useParams } from 'react-router-dom'
import { toast } from 'sonner'

import Button from '../../../shared/components/ui/Button'
import Card from '../../../shared/components/ui/Card'
import PageHeader from '../../../shared/components/ui/PageHeader'
import { PERMISSIONS, hasAnyPermission } from '../../auth/accessControl'
import { useAuthStore } from '../../auth/store/authStore'
import { createVehicleType, getVehicleType, updateVehicleType } from '../api/vehicleTypeApi'
import { toVehicleTypePayload, vehicleTypeSchema } from '../schemas/vehicleTypeSchema'
import { Field, inputClasses } from '../components/formPrimitives'

function VehicleTypeDetailPage() {
  const { id } = useParams()
  const isNew = id === undefined || id === 'new'
  const navigate = useNavigate()
  const user = useAuthStore((state) => state.user)
  const canManage = hasAnyPermission(user, [PERMISSIONS.VEHICLE_MANAGE])

  const [loading, setLoading] = useState(!isNew)
  const [saving, setSaving] = useState(false)

  const {
    register,
    handleSubmit,
    reset,
    formState: { errors },
  } = useForm({
    resolver: zodResolver(vehicleTypeSchema),
    defaultValues: { name: '', capacity: '', lastUpdatedPrice: '' },
  })

  useEffect(() => {
    if (isNew) return
    getVehicleType(id)
      .then((data) =>
        reset({
          name: data.name ?? '',
          capacity: data.capacity ?? '',
          lastUpdatedPrice: data.lastUpdatedPrice ?? '',
        }),
      )
      .catch((error) => {
        toast.error(error?.message || 'Không tải được dữ liệu.')
        navigate('/management/vehicle-types')
      })
      .finally(() => setLoading(false))
  }, [id, isNew, navigate, reset])

  const onSubmit = async (values) => {
    setSaving(true)
    try {
      const payload = toVehicleTypePayload(values)
      if (isNew) {
        const created = await createVehicleType(payload)
        toast.success('Đã thêm loại xe.')
        navigate(`/management/vehicle-types/${created.id}`)
      } else {
        await updateVehicleType(id, payload)
        toast.success('Đã lưu thay đổi.')
      }
    } catch (error) {
      toast.error(error?.message || 'Lưu không thành công.')
    } finally {
      setSaving(false)
    }
  }

  if (loading) return null

  const readOnly = !canManage

  return (
    <>
      <PageHeader
        eyebrow="Quản lý nguồn lực"
        title={isNew ? 'Thêm loại xe' : 'Loại xe'}
        description={isNew ? 'Khai báo loại phương tiện và sức chứa.' : undefined}
      />

      <Card className="max-w-xl">
        <p className="text-sm font-semibold text-neutral-900">Thông tin loại xe</p>
        <form className="mt-4 grid gap-4" onSubmit={handleSubmit(onSubmit)}>
          <Field label="Tên loại xe" error={errors.name}>
            <input className={inputClasses} disabled={readOnly} placeholder="VD: Xe 45 chỗ" {...register('name')} />
          </Field>
          <Field label="Sức chứa (số chỗ)" error={errors.capacity}>
            <input className={inputClasses} type="number" min={1} disabled={readOnly} {...register('capacity')} />
          </Field>
          <Field
            label="Giá tham khảo thị trường (đ, tuỳ chọn)"
            error={errors.lastUpdatedPrice}
            hint="Ước lượng chung cho việc lên kế hoạch ngân sách — KHÔNG phải giá hợp đồng của một nhà xe cụ thể (mỗi nhà xe có thể báo giá khác nhau cho cùng loại xe)."
          >
            <input className={inputClasses} type="number" min={0} disabled={readOnly} {...register('lastUpdatedPrice')} />
          </Field>

          <div className="mt-1 flex gap-2">
            {canManage ? (
              <Button type="submit" disabled={saving}>
                {isNew ? 'Lưu loại xe' : 'Lưu thay đổi'}
              </Button>
            ) : null}
            <Button type="button" variant="ghost" onClick={() => navigate('/management/vehicle-types')}>
              {readOnly ? 'Quay lại' : 'Huỷ'}
            </Button>
          </div>
        </form>
      </Card>
    </>
  )
}

export default VehicleTypeDetailPage
