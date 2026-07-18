import { useEffect, useState } from 'react'
import { zodResolver } from '@hookform/resolvers/zod'
import { CheckCircle2, XCircle } from 'lucide-react'
import { useForm } from 'react-hook-form'
import { useNavigate, useParams } from 'react-router-dom'
import { toast } from 'sonner'

import Button from '../../../../shared/components/ui/Button'
import Card from '../../../../shared/components/ui/Card'
import PageHeader from '../../../../shared/components/ui/PageHeader'
import { acceptProposal, getActiveProposal, rejectProposal } from '../../api/bookingApi'
import { rejectProposalSchema } from '../../schemas/bookingSchemas'

function ProposalDecisionPage() {
  const { id: bookingId } = useParams()
  const navigate = useNavigate()
  const [proposal, setProposal] = useState(null)
  const [decision, setDecision] = useState(null) // 'accept' | 'reject'
  const [submitting, setSubmitting] = useState(false)
  const [loading, setLoading] = useState(true)
  const {
    register,
    handleSubmit,
    formState: { errors },
  } = useForm({ resolver: zodResolver(rejectProposalSchema), defaultValues: { reason: '' } })

  useEffect(() => {
    getActiveProposal(bookingId)
      .then(setProposal)
      .catch((error) => toast.error(error?.message || 'Không tải được đề xuất.'))
      .finally(() => setLoading(false))
  }, [bookingId])

  if (loading) {
    return (
      <Card>
        <p className="text-sm text-neutral-500">Đang tải đề xuất...</p>
      </Card>
    )
  }

  if (!proposal) {
    return (
      <Card>
        <p className="text-sm text-neutral-500">Không tìm thấy đề xuất để phản hồi.</p>
      </Card>
    )
  }

  const handleAccept = async () => {
    setSubmitting(true)
    try {
      await acceptProposal(proposal.id)
      toast.success('Đã chấp nhận đề xuất.')
      navigate(`/school-rep/bookings/${bookingId}`)
    } catch (error) {
      toast.error(error?.message || 'Không thể chấp nhận đề xuất.')
    } finally {
      setSubmitting(false)
    }
  }

  const onReject = async (values) => {
    setSubmitting(true)
    try {
      await rejectProposal(proposal.id, values.reason)
      toast.success('Đã từ chối đề xuất.')
      navigate(`/school-rep/bookings/${bookingId}`)
    } catch (error) {
      toast.error(error?.message || 'Không thể từ chối đề xuất.')
    } finally {
      setSubmitting(false)
    }
  }

  return (
    <>
      <PageHeader
        crumbs={[
          { label: 'Danh sách booking', to: '/school-rep/bookings' },
          { label: bookingId, to: `/school-rep/bookings/${bookingId}` },
          { label: 'Đề xuất', to: `/school-rep/bookings/${bookingId}/proposal` },
          { label: 'Phản hồi' },
        ]}
        title="Chấp nhận hoặc Từ chối Đề xuất"
        description={`Đề xuất phiên bản #${proposal.versionNo} · ${proposal.pricePerStudent?.toLocaleString('vi-VN')} đ/học sinh`}
      />
      <Card className="max-w-xl">
        <div className="grid gap-3 sm:grid-cols-2">
          <button
            type="button"
            onClick={() => setDecision('accept')}
            className={`flex flex-col items-center gap-2 rounded-xl border-2 px-4 py-6 text-center transition-colors ${
              decision === 'accept' ? 'border-emerald-500 bg-emerald-50' : 'border-neutral-200 hover:bg-neutral-50'
            }`}
          >
            <CheckCircle2 size={22} className="text-emerald-500" />
            <span className="text-sm font-semibold text-neutral-900">Chấp nhận đề xuất</span>
            <span className="text-xs text-neutral-500">Đề xuất sẽ bị khóa, không thể chỉnh sửa</span>
          </button>
          <button
            type="button"
            onClick={() => setDecision('reject')}
            className={`flex flex-col items-center gap-2 rounded-xl border-2 px-4 py-6 text-center transition-colors ${
              decision === 'reject' ? 'border-red-500 bg-red-50' : 'border-neutral-200 hover:bg-neutral-50'
            }`}
          >
            <XCircle size={22} className="text-red-500" />
            <span className="text-sm font-semibold text-neutral-900">Từ chối đề xuất</span>
            <span className="text-xs text-neutral-500">Nhân viên kinh doanh sẽ nhận thông báo</span>
          </button>
        </div>

        {decision === 'reject' && (
          <form noValidate onSubmit={handleSubmit(onReject)}>
            <label className="mt-5 block">
              <span className="mb-1.5 block text-xs font-medium text-neutral-500">Lý do từ chối</span>
              <textarea
                rows={4}
                className={`w-full rounded-xl border px-4 py-2.5 text-sm outline-none ${
                  errors.reason ? 'border-red-400' : 'border-neutral-200'
                }`}
                placeholder="Ví dụ: mức giá vượt ngân sách nhà trường, cần điều chỉnh lịch trình phù hợp hơn..."
                {...register('reason')}
              />
              {errors.reason && <p className="mt-1 text-xs text-red-500">{errors.reason.message}</p>}
            </label>
            <div className="mt-5 flex gap-2">
              <Button type="submit" variant="danger" disabled={submitting}>
                Xác nhận từ chối
              </Button>
              <Button type="button" variant="ghost" onClick={() => setDecision(null)}>
                Quay lại
              </Button>
            </div>
          </form>
        )}

        {decision === 'accept' && (
          <div className="mt-5 flex gap-2">
            <Button disabled={submitting} onClick={handleAccept}>
              Xác nhận chấp nhận
            </Button>
            <Button variant="ghost" onClick={() => setDecision(null)}>
              Quay lại
            </Button>
          </div>
        )}

        {!decision && (
          <div className="mt-5 flex gap-2">
            <Button variant="light" disabled>
              Chọn một phương án ở trên
            </Button>
          </div>
        )}
      </Card>
    </>
  )
}

export default ProposalDecisionPage
