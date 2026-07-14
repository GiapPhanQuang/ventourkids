import { useEffect, useState } from 'react'
import { zodResolver } from '@hookform/resolvers/zod'
import { CheckCircle2, XCircle } from 'lucide-react'
import { useForm } from 'react-hook-form'
import { useNavigate, useParams } from 'react-router-dom'
import { toast } from 'sonner'

import Button from '../../../../shared/components/ui/Button'
import Card from '../../../../shared/components/ui/Card'
import PageHeader from '../../../../shared/components/ui/PageHeader'
import StatusPill from '../../../../shared/components/ui/StatusPill'
import { acceptProposal, getActiveProposal, rejectProposal } from '../../api/bookingApi'
import { rejectProposalSchema } from '../../schemas/bookingSchemas'

function ProposalReviewPage() {
  const { id: bookingId } = useParams()
  const navigate = useNavigate()
  const [proposal, setProposal] = useState(null)
  const [rejecting, setRejecting] = useState(false)
  const [submitting, setSubmitting] = useState(false)
  const {
    register,
    handleSubmit,
    formState: { errors },
  } = useForm({ resolver: zodResolver(rejectProposalSchema), defaultValues: { reason: '' } })

  useEffect(() => {
    getActiveProposal(bookingId).then(setProposal).catch((error) => toast.error(error?.message))
  }, [bookingId])

  if (!proposal) return null

  const canDecide = proposal.status === 'SENT'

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
          { label: 'Đề xuất' },
        ]}
        title={`Đề xuất phiên bản #${proposal.versionNo}`}
        actions={<StatusPill status={proposal.status} />}
      />
      <Card className="max-w-2xl">
        <dl className="grid gap-4 text-sm sm:grid-cols-2">
          <div>
            <dt className="text-neutral-400">Số học sinh</dt>
            <dd className="mt-1 font-medium text-neutral-900">{proposal.numberOfStudents}</dd>
          </div>
          <div>
            <dt className="text-neutral-400">Hướng dẫn viên</dt>
            <dd className="mt-1 font-medium text-neutral-900">{proposal.numberOfTourGuides} HDV</dd>
          </div>
          <div className="sm:col-span-2">
            <dt className="text-neutral-400">Phương tiện</dt>
            <dd className="mt-1 font-medium text-neutral-900">
              {Array.isArray(proposal.vehicles) && proposal.vehicles.length
                ? proposal.vehicles.map((v) => `${v.quantity} ${v.vehicleType}${v.note ? ` (${v.note})` : ''}`).join(', ')
                : proposal.numberOfVehicles || proposal.vehicleType
                  ? `${proposal.numberOfVehicles || ''} ${proposal.vehicleType || 'xe'}`.trim()
                  : '—'}
            </dd>
          </div>
          <div>
            <dt className="text-neutral-400">Giá / học sinh</dt>
            <dd className="mt-1 font-medium text-neutral-900">{proposal.pricePerStudent?.toLocaleString('vi-VN')} đ</dd>
          </div>
          <div>
            <dt className="text-neutral-400">Đặt cọc</dt>
            <dd className="mt-1 font-medium text-neutral-900">
              {proposal.depositAmount?.toLocaleString('vi-VN')} đ
              {proposal.depositPercent ? ` (${proposal.depositPercent}%)` : ''}
            </dd>
          </div>
        </dl>
        {proposal.itineraryItems?.length > 0 ? (
          <div className="mt-4 border-t border-neutral-100 pt-4">
            <p className="text-xs font-medium uppercase tracking-wide text-neutral-400">Hoạt động</p>
            <ul className="mt-1.5 space-y-1 text-sm text-neutral-700">
              {proposal.itineraryItems.map((it, index) => (
                <li key={it.activityId || `${it.kind || 'SLOT'}-${index}`}>
                  • {it.activityName}
                  {it.destinationName ? <span className="text-neutral-400"> · {it.destinationName}</span> : null}
                  {it.startDatetime ? (
                    <span className="text-neutral-400"> · {new Date(it.startDatetime).toLocaleString('vi-VN')}</span>
                  ) : null}
                </li>
              ))}
            </ul>
          </div>
        ) : null}
        {proposal.otherInfo ? (
          <div className="mt-4 border-t border-neutral-100 pt-4">
            <p className="text-xs font-medium uppercase tracking-wide text-neutral-400">Thông tin khác</p>
            <p className="mt-1.5 whitespace-pre-wrap text-sm text-neutral-700">{proposal.otherInfo}</p>
          </div>
        ) : null}

        {canDecide ? (
          <div className="mt-5 border-t border-neutral-100 pt-5">
            {!rejecting ? (
              <div className="flex flex-wrap gap-2">
                <Button icon={<CheckCircle2 size={15} />} disabled={submitting} onClick={handleAccept}>
                  Chấp nhận đề xuất
                </Button>
                <Button variant="outline" icon={<XCircle size={15} />} onClick={() => setRejecting(true)}>
                  Từ chối
                </Button>
              </div>
            ) : (
              <form noValidate onSubmit={handleSubmit(onReject)}>
                <label className="block">
                  <span className="mb-1.5 block text-xs font-medium text-neutral-500">Lý do từ chối</span>
                  <textarea
                    rows={3}
                    className={`w-full rounded-xl border px-4 py-2.5 text-sm outline-none ${
                      errors.reason ? 'border-red-400' : 'border-neutral-200'
                    }`}
                    placeholder="Ví dụ: mức giá vượt ngân sách, cần điều chỉnh lịch trình phù hợp hơn..."
                    {...register('reason')}
                  />
                  {errors.reason && <p className="mt-1 text-xs text-red-500">{errors.reason.message}</p>}
                </label>
                <div className="mt-4 flex gap-2">
                  <Button type="submit" variant="danger" disabled={submitting}>
                    Xác nhận từ chối
                  </Button>
                  <Button type="button" variant="ghost" onClick={() => setRejecting(false)}>
                    Quay lại
                  </Button>
                </div>
              </form>
            )}
            <p className="mt-3 text-xs text-neutral-400">Sau khi Chấp nhận, đề xuất sẽ bị khóa và không thể chỉnh sửa.</p>
          </div>
        ) : null}
      </Card>
      <div className="mt-6">
        <Button variant="ghost" onClick={() => navigate(`/school-rep/bookings/${bookingId}`)}>
          Quay lại
        </Button>
      </div>
    </>
  )
}

export default ProposalReviewPage
