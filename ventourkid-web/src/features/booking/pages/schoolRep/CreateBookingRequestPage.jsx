import { zodResolver } from '@hookform/resolvers/zod'
import { useForm } from 'react-hook-form'
import { useNavigate, useParams } from 'react-router-dom'
import { toast } from 'sonner'

import Button from '../../../../shared/components/ui/Button'
import Card from '../../../../shared/components/ui/Card'
import PageHeader from '../../../../shared/components/ui/PageHeader'
import { createBooking } from '../../api/bookingApi'
import { createBookingRequestSchema } from '../../schemas/bookingSchemas'

const inputClass = (hasError) =>
  `w-full rounded-xl border px-4 py-2.5 text-sm outline-none ${hasError ? 'border-red-400' : 'border-neutral-200'}`

function CreateBookingRequestPage() {
  const { packageId } = useParams()
  const navigate = useNavigate()
  const {
    register,
    handleSubmit,
    formState: { errors, isSubmitting },
  } = useForm({
    resolver: zodResolver(createBookingRequestSchema),
    defaultValues: {
      tourPackageId: packageId ?? '',
      expectedStudentCount: '',
      targetGrade: '',
      desiredTourDate: '',
      specialRequirements: '',
    },
  })

  const onSubmit = async (values) => {
    try {
      const payload = { ...values, tourPackageId: values.tourPackageId || undefined }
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
              <span className="mb-1.5 block text-xs font-medium text-neutral-500">Mã gói chuyến tham quan (tourPackageId)</span>
              <input
                disabled={!!packageId}
                placeholder="Để trống nếu chưa chọn gói chuyến tham quan"
                className={`${inputClass(errors.tourPackageId)} ${packageId ? 'bg-neutral-50 text-neutral-500' : ''}`}
                {...register('tourPackageId')}
              />
              {errors.tourPackageId ? (
                <p className="mt-1 text-xs text-red-500">{errors.tourPackageId.message}</p>
              ) : !packageId ? (
                <p className="mt-1 text-xs text-neutral-400">
                  Không bắt buộc — có thể bổ sung sau khi có module chọn gói chuyến tham quan.
                </p>
              ) : null}
            </label>
            <label className="block">
              <span className="mb-1.5 block text-xs font-medium text-neutral-500">Số học sinh dự kiến</span>
              <input
                type="number"
                min={1}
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
              Gửi yêu cầu
            </Button>
          </div>
        </form>
      </Card>
    </>
  )
}

export default CreateBookingRequestPage
