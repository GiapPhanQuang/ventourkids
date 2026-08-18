import { useEffect, useState } from 'react'
import { zodResolver } from '@hookform/resolvers/zod'
import { useForm } from 'react-hook-form'
import { useNavigate, useParams } from 'react-router-dom'
import { toast } from 'sonner'

import Button from '../../../../shared/components/ui/Button'
import Card from '../../../../shared/components/ui/Card'
import InlineSpinner from '../../../../shared/components/ui/InlineSpinner'
import PageHeader from '../../../../shared/components/ui/PageHeader'
import { listPublicTourPackages } from '../../../tourpackage/api/publicTourPackageApi'
import { createBooking } from '../../api/bookingApi'
import { createBookingRequestSchema } from '../../schemas/bookingSchemas'

const inputClass = (hasError) =>
  `w-full rounded-xl border px-4 py-2.5 text-sm outline-none ${hasError ? 'border-red-400' : 'border-neutral-200'}`

function CreateBookingRequestPage() {
  const { packageId } = useParams()
  const navigate = useNavigate()
  const [packages, setPackages] = useState([])
  const [loadingPackages, setLoadingPackages] = useState(true)
  const {
    register,
    handleSubmit,
    formState: { errors, isSubmitting },
  } = useForm({
    resolver: zodResolver(createBookingRequestSchema),
    defaultValues: {
      tourPackageId: packageId ?? '',
      expectedStudentCount: '',
      expectedTeacherCount: 0,
      expectedParentCount: 0,
      expectedTourGuideCount: 0,
      targetGrade: '',
      desiredTourDate: '',
      specialRequirements: '',
    },
  })

  useEffect(() => {
    listPublicTourPackages()
      .then(setPackages)
      .catch((error) => toast.error(error?.message || 'Không tải được danh sách gói chuyến tham quan.'))
      .finally(() => setLoadingPackages(false))
  }, [])

  const onSubmit = async (values) => {
    const tourPackageId = values.tourPackageId || packageId || undefined

    try {
      const payload = { ...values, tourPackageId }
      const booking = await createBooking(payload)
      toast.success('Đã gửi yêu cầu đặt chuyến tham quan.')
      navigate(`/school-rep/bookings/${booking.id}`)
    } catch (error) {
      toast.error(error?.message || 'Không thể tạo yêu cầu đặt chuyến tham quan.')
    }
  }

  return (
    <>
      <PageHeader
        crumbs={[{ label: 'Danh sách booking', to: '/school-rep/bookings' }, { label: 'Tạo yêu cầu' }]}
        title="Tạo yêu cầu đặt chuyến tham quan"
        description={packageId ? 'Gửi yêu cầu đặt chuyến tham quan cho gói đã chọn.' : 'Gửi yêu cầu đặt chuyến tham quan mới.'}
      />
      <Card className="max-w-2xl">
        <form noValidate onSubmit={handleSubmit(onSubmit)}>
          <div className="grid gap-4 sm:grid-cols-2">
            <label className="block sm:col-span-2">
              <span className="mb-1.5 block text-xs font-medium text-neutral-500">Gói chuyến tham quan</span>
              <select
                disabled={!!packageId}
                className={`${inputClass(errors.tourPackageId)} ${packageId ? 'bg-neutral-50 text-neutral-500' : ''}`}
                {...register('tourPackageId')}
              >
                <option value="">
                  {loadingPackages ? 'Đang tải gói chuyến tham quan...' : 'Chọn gói chuyến tham quan hoặc để trống'}
                </option>
                {packageId && !packages.some((tourPackage) => tourPackage.id === packageId) ? (
                  <option value={packageId}>Gói chuyến tham quan đã chọn</option>
                ) : null}
                {packages.map((tourPackage) => (
                  <option key={tourPackage.id} value={tourPackage.id}>
                    {tourPackage.name}
                    {tourPackage.basePrice != null
                      ? ` · từ ${Number(tourPackage.basePrice).toLocaleString('vi-VN')} đ/HS`
                      : ''}
                  </option>
                ))}
              </select>
              {errors.tourPackageId ? (
                <p className="mt-1 text-xs text-red-500">{errors.tourPackageId.message}</p>
              ) : !packageId ? (
                <p className="mt-1 text-xs text-neutral-400">
                  Có thể để trống nếu trường muốn được tư vấn gói phù hợp.
                </p>
              ) : null}
            </label>
            <label className="block">
              <span className="mb-1.5 block text-xs font-medium text-neutral-500">Số học sinh dự kiến</span>
              <input
                type="number"
                min={0}
                placeholder="Ví dụ: 84"
                onWheel={(e) => e.currentTarget.blur()}
                className={inputClass(errors.expectedStudentCount)}
                {...register('expectedStudentCount')}
              />
              {errors.expectedStudentCount && (
                <p className="mt-1 text-xs text-red-500">{errors.expectedStudentCount.message}</p>
              )}
            </label>
            <label className="block">
              <span className="mb-1.5 block text-xs font-medium text-neutral-500">Số giáo viên dự kiến</span>
              <input
                type="number"
                min={0}
                placeholder="Ví dụ: 2"
                onWheel={(e) => e.currentTarget.blur()}
                className={inputClass(errors.expectedTeacherCount)}
                {...register('expectedTeacherCount')}
              />
              {errors.expectedTeacherCount && (
                <p className="mt-1 text-xs text-red-500">{errors.expectedTeacherCount.message}</p>
              )}
            </label>
            <label className="block">
              <span className="mb-1.5 block text-xs font-medium text-neutral-500">Số phụ huynh dự kiến</span>
              <input
                type="number"
                min={0}
                placeholder="Ví dụ: 10"
                onWheel={(e) => e.currentTarget.blur()}
                className={inputClass(errors.expectedParentCount)}
                {...register('expectedParentCount')}
              />
              {errors.expectedParentCount && (
                <p className="mt-1 text-xs text-red-500">{errors.expectedParentCount.message}</p>
              )}
            </label>
            <label className="block">
              <span className="mb-1.5 block text-xs font-medium text-neutral-500">Số HDV dự kiến</span>
              <input
                type="number"
                min={0}
                placeholder="Ví dụ: 2"
                onWheel={(e) => e.currentTarget.blur()}
                className={inputClass(errors.expectedTourGuideCount)}
                {...register('expectedTourGuideCount')}
              />
              {errors.expectedTourGuideCount && (
                <p className="mt-1 text-xs text-red-500">{errors.expectedTourGuideCount.message}</p>
              )}
            </label>
            <label className="block">
              <span className="mb-1.5 block text-xs font-medium text-neutral-500">Ngày chuyến tham quan dự kiến</span>
              <input type="date" className={inputClass(errors.desiredTourDate)} {...register('desiredTourDate')} />
              {errors.desiredTourDate && <p className="mt-1 text-xs text-red-500">{errors.desiredTourDate.message}</p>}
            </label>
            <label className="block">
              <span className="mb-1.5 block text-xs font-medium text-neutral-500">Khối lớp mục tiêu</span>
              <input
                placeholder="Ví dụ: Khối 3, Lớp 4A, Khối 6-7..."
                className={inputClass(errors.targetGrade)}
                {...register('targetGrade')}
              />
              {errors.targetGrade && <p className="mt-1 text-xs text-red-500">{errors.targetGrade.message}</p>}
            </label>
            <label className="block sm:col-span-2">
              <span className="mb-1.5 block text-xs font-medium text-neutral-500">Yêu cầu đặc biệt</span>
              <textarea
                rows={4}
                className={inputClass()}
                placeholder="Ví dụ: có 3 học sinh dị ứng hải sản, cần bố trí xe có điều hòa tốt..."
                {...register('specialRequirements')}
              />
            </label>
          </div>
          <div className="mt-5 flex gap-2">
            <Button type="submit" disabled={isSubmitting}>
              {isSubmitting ? (
                <>
                  <InlineSpinner size={12} className="border-t-white" />
                  Đang gửi…
                </>
              ) : (
                'Gửi yêu cầu'
              )}
            </Button>
          </div>
        </form>
      </Card>
    </>
  )
}

export default CreateBookingRequestPage
