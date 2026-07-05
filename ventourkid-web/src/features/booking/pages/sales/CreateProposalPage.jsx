import { zodResolver } from '@hookform/resolvers/zod'
import { useForm } from 'react-hook-form'
import { useNavigate, useParams } from 'react-router-dom'
import { toast } from 'sonner'

import Button from '../../../../shared/components/ui/Button'
import Card from '../../../../shared/components/ui/Card'
import PageHeader from '../../../../shared/components/ui/PageHeader'
import { createProposal } from '../../api/bookingApi'
import { createProposalSchema } from '../../schemas/bookingSchemas'

const inputClass = (hasError) =>
  `w-full rounded-xl border px-4 py-2.5 text-sm outline-none ${hasError ? 'border-red-400' : 'border-neutral-200'}`

function CreateProposalPage() {
  const { id: bookingId } = useParams()
  const navigate = useNavigate()
  const {
    register,
    handleSubmit,
    formState: { errors, isSubmitting },
  } = useForm({
    resolver: zodResolver(createProposalSchema),
    defaultValues: {
      numberOfStudents: '',
      numberOfTourGuides: 0,
      numberOfTrackers: 0,
      pricePerStudent: '',
      depositAmount: '',
      paymentDueDate: '',
      proposalValidUntil: '',
      paymentTerms: '',
    },
  })

  const onSubmit = async (values) => {
    try {
      await createProposal(bookingId, values)
      toast.success('Đã gửi đề xuất.')
      navigate(`/sales/bookings/${bookingId}`)
    } catch (error) {
      toast.error(error?.message || 'Không thể tạo đề xuất.')
    }
  }

  return (
    <>
      <PageHeader
        crumbs={[
          { label: 'Booking Queue', to: '/sales/bookings' },
          { label: bookingId, to: `/sales/bookings/${bookingId}` },
          { label: 'Tạo đề xuất' },
        ]}
        title="Tạo Đề xuất / Báo giá"
      />
      <Card className="max-w-2xl">
        <form noValidate onSubmit={handleSubmit(onSubmit)}>
          <div className="grid gap-4 sm:grid-cols-2">
            <label className="block">
              <span className="mb-1.5 block text-xs font-medium text-neutral-500">Số học sinh</span>
              <input
                type="number"
                className={inputClass(errors.numberOfStudents)}
                {...register('numberOfStudents')}
              />
              {errors.numberOfStudents && <p className="mt-1 text-xs text-red-500">{errors.numberOfStudents.message}</p>}
            </label>
            <label className="block">
              <span className="mb-1.5 block text-xs font-medium text-neutral-500">Số hướng dẫn viên</span>
              <input type="number" className={inputClass()} {...register('numberOfTourGuides')} />
            </label>
            <label className="block">
              <span className="mb-1.5 block text-xs font-medium text-neutral-500">Giá ước tính / học sinh</span>
              <input
                className={inputClass(errors.pricePerStudent)}
                placeholder="1.250.000đ"
                {...register('pricePerStudent')}
              />
              {errors.pricePerStudent && <p className="mt-1 text-xs text-red-500">{errors.pricePerStudent.message}</p>}
            </label>
            <label className="block">
              <span className="mb-1.5 block text-xs font-medium text-neutral-500">Đặt cọc yêu cầu</span>
              <input className={inputClass(errors.depositAmount)} {...register('depositAmount')} />
              {errors.depositAmount && <p className="mt-1 text-xs text-red-500">{errors.depositAmount.message}</p>}
            </label>
            <label className="block">
              <span className="mb-1.5 block text-xs font-medium text-neutral-500">Hạn thanh toán</span>
              <input type="date" className={inputClass(errors.paymentDueDate)} {...register('paymentDueDate')} />
              {errors.paymentDueDate && <p className="mt-1 text-xs text-red-500">{errors.paymentDueDate.message}</p>}
            </label>
            <label className="block">
              <span className="mb-1.5 block text-xs font-medium text-neutral-500">Thời hạn hiệu lực đề xuất</span>
              <input type="date" className={inputClass(errors.proposalValidUntil)} {...register('proposalValidUntil')} />
              {errors.proposalValidUntil && <p className="mt-1 text-xs text-red-500">{errors.proposalValidUntil.message}</p>}
            </label>
            <label className="block sm:col-span-2">
              <span className="mb-1.5 block text-xs font-medium text-neutral-500">Điều khoản thanh toán</span>
              <textarea
                rows={3}
                className={inputClass(errors.paymentTerms)}
                placeholder="Đặt cọc 30% trong 3 ngày sau khi ký, phần còn lại thanh toán trước ngày khởi hành 7 ngày."
                {...register('paymentTerms')}
              />
              {errors.paymentTerms && <p className="mt-1 text-xs text-red-500">{errors.paymentTerms.message}</p>}
            </label>
          </div>
          <p className="mt-3 text-xs text-neutral-400">Chỉ 1 đề xuất active tại một thời điểm cho mỗi booking (BR-10).</p>
          <div className="mt-5 flex gap-2">
            <Button type="submit" disabled={isSubmitting}>
              Gửi đề xuất
            </Button>
            <Button to={`/sales/bookings/${bookingId}`} variant="ghost">
              Huỷ
            </Button>
          </div>
        </form>
      </Card>
    </>
  )
}

export default CreateProposalPage
