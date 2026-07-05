import { zodResolver } from '@hookform/resolvers/zod'
import { useForm } from 'react-hook-form'
import { useNavigate, useParams } from 'react-router-dom'
import { toast } from 'sonner'

import Button from '../../../../shared/components/ui/Button'
import Card from '../../../../shared/components/ui/Card'
import PageHeader from '../../../../shared/components/ui/PageHeader'
import { createBooking } from '../../api/bookingApi'
import { createBookingRequestSchema } from '../../schemas/bookingSchemas'

const GRADE_OPTIONS = ['Khối 1', 'Khối 2', 'Khối 3', 'Khối 4', 'Khối 5']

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
      toast.success('Đã gửi yêu cầu đặt tour.')
      navigate(`/school-rep/bookings/${booking.id}`)
    } catch (error) {
      toast.error(error?.message || 'Không thể tạo booking request.')
    }
  }

  return (
    <>
      <PageHeader
        crumbs={[{ label: 'Booking List', to: '/school-rep/bookings' }, { label: 'Tạo yêu cầu' }]}
        title="Tạo yêu cầu đặt tour"
        description={packageId ? 'Gửi yêu cầu đặt tour cho gói đã chọn.' : 'Gửi yêu cầu đặt tour mới.'}
      />
      <Card className="max-w-2xl">
        <form noValidate onSubmit={handleSubmit(onSubmit)}>
          <div className="grid gap-4 sm:grid-cols-2">
            <label className="block sm:col-span-2">
              <span className="mb-1.5 block text-xs font-medium text-neutral-500">Mã gói tour (tourPackageId)</span>
              <input
                disabled={!!packageId}
                placeholder="Để trống nếu chưa chọn gói tour"
                className={`${inputClass(errors.tourPackageId)} ${packageId ? 'bg-neutral-50 text-neutral-500' : ''}`}
                {...register('tourPackageId')}
              />
              {errors.tourPackageId ? (
                <p className="mt-1 text-xs text-red-500">{errors.tourPackageId.message}</p>
              ) : !packageId ? (
                <p className="mt-1 text-xs text-neutral-400">
                  Không bắt buộc — có thể bổ sung sau khi có module chọn gói tour.
                </p>
              ) : null}
            </label>
            <label className="block">
              <span className="mb-1.5 block text-xs font-medium text-neutral-500">Số học sinh dự kiến</span>
              <input
                type="number"
                min={1}
                placeholder="Ví dụ: 84"
                className={inputClass(errors.expectedStudentCount)}
                {...register('expectedStudentCount')}
              />
              {errors.expectedStudentCount && (
                <p className="mt-1 text-xs text-red-500">{errors.expectedStudentCount.message}</p>
              )}
            </label>
            <label className="block">
              <span className="mb-1.5 block text-xs font-medium text-neutral-500">Ngày tour dự kiến</span>
              <input type="date" className={inputClass(errors.desiredTourDate)} {...register('desiredTourDate')} />
              {errors.desiredTourDate && <p className="mt-1 text-xs text-red-500">{errors.desiredTourDate.message}</p>}
            </label>
            <label className="block">
              <span className="mb-1.5 block text-xs font-medium text-neutral-500">Khối lớp mục tiêu</span>
              <select className={inputClass(errors.targetGrade)} defaultValue="" {...register('targetGrade')}>
                <option value="" disabled>
                  Chọn khối lớp
                </option>
                {GRADE_OPTIONS.map((grade) => (
                  <option key={grade} value={grade}>
                    {grade}
                  </option>
                ))}
              </select>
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
          <p className="mt-3 text-xs text-neutral-400">
            Sau khi gửi, yêu cầu sẽ chuyển từ Draft sang Pending và được Sales Staff tiếp nhận tư vấn (BR-117).
          </p>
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
