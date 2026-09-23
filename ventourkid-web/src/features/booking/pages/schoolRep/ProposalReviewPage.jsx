import { useEffect, useState } from 'react'
import { zodResolver } from '@hookform/resolvers/zod'
import { CalendarClock, CheckCircle2, XCircle } from 'lucide-react'
import { useForm } from 'react-hook-form'
import { useNavigate, useParams } from 'react-router-dom'
import { toast } from 'sonner'

import Button from '../../../../shared/components/ui/Button'
import Card from '../../../../shared/components/ui/Card'
import PageHeader from '../../../../shared/components/ui/PageHeader'
import StatusPill from '../../../../shared/components/ui/StatusPill'
import { acceptProposal, getActiveProposal, getBooking, rejectProposal } from '../../api/bookingApi'
import { rejectProposalSchema } from '../../schemas/bookingSchemas'

const itineraryKindLabel = (kind) => {
  if (kind === 'PICKUP') return 'Đón'
  if (kind === 'DROPOFF') return 'Trả'
  return 'Hoạt động'
}

/** Slot description only — Activity.detail is catalog text shared by sibling stops and must not leak. */
function itineraryBodyText(item) {
  const description = String(item?.description || '').trim()
  if (description) return description
  return String(item?.activityDetail || '').trim() || null
}

function ProposalReviewPage() {
  const { id: bookingId } = useParams()
  const navigate = useNavigate()
  const [proposal, setProposal] = useState(null)
  const [booking, setBooking] = useState(null)
  const [loading, setLoading] = useState(true)
  const [decision, setDecision] = useState(null) // 'accept' | 'reject'
  const [submitting, setSubmitting] = useState(false)
  const {
    register,
    handleSubmit,
    formState: { errors },
  } = useForm({ resolver: zodResolver(rejectProposalSchema), defaultValues: { reason: '' } })

  const reload = () => {
    setLoading(true)
    Promise.all([
      getActiveProposal(bookingId).catch((error) => {
        toast.error(error?.message || 'Không tải được đề xuất.')
        return null
      }),
      getBooking(bookingId).catch(() => null),
    ])
      .then(([proposalData, bookingData]) => {
        setProposal(proposalData)
        setBooking(bookingData)
      })
      .finally(() => setLoading(false))
  }

  useEffect(reload, [bookingId])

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
        <p className="text-sm text-neutral-500">Không tìm thấy đề xuất cho booking này.</p>
      </Card>
    )
  }

  const isOffline = booking?.channel === 'OFFLINE'
  // ADR-ALT-02: OFFLINE decisions go through signed contract / Sales proxy — not this page.
  const canDecide = !isOffline && proposal.status === 'SENT'
  const totalAmount = Number(
    proposal.expectedTotalAmount
      ?? (Number(proposal.pricePerStudent || 0) * Number(proposal.numberOfStudents || 0)
        + Number(proposal.pricePerTeacher || 0) * Number(proposal.numberOfTeachers || 0)
        + Number(proposal.pricePerParent || 0) * Number(proposal.numberOfParents || 0)),
  )

  return (
    <>
      <PageHeader
        crumbs={[
          { label: 'Danh sách booking', to: '/school-rep/bookings' },
          { label: bookingId, to: `/school-rep/bookings/${bookingId}` },
          { label: 'Đề xuất' },
        ]}
        title={`Đề xuất phiên bản #${proposal.versionNo}`}
        onRefresh={reload}
        actions={(
          <div className="flex flex-wrap items-center gap-2">
            {proposal.modifiedFromPackage ? (
              <span className="rounded-full bg-amber-100 px-2.5 py-1 text-xs font-semibold text-amber-800">
                Đã chỉnh so với gói
              </span>
            ) : null}
            <StatusPill status={proposal.status} />
          </div>
        )}
      />
      <Card className="max-w-3xl">
        <dl className="grid gap-4 text-sm sm:grid-cols-2">
          <div>
            <dt className="text-neutral-400">Số học sinh</dt>
            <dd className="mt-1 font-medium text-neutral-900">{proposal.numberOfStudents}</dd>
          </div>
          <div>
            <dt className="text-neutral-400">Số giáo viên</dt>
            <dd className="mt-1 font-medium text-neutral-900">{proposal.numberOfTeachers ?? 0}</dd>
          </div>
          <div>
            <dt className="text-neutral-400">Số phụ huynh</dt>
            <dd className="mt-1 font-medium text-neutral-900">{proposal.numberOfParents ?? 0}</dd>
          </div>
          <div className="sm:col-span-2">
            <dt className="text-neutral-400">Phương tiện</dt>
            <dd className="mt-1 font-medium text-neutral-900">
              {Array.isArray(proposal.vehicles) && proposal.vehicles.length
                ? proposal.vehicles.map((v) => `${v.quantity} ${v.vehicleType}${v.note ? ` (${v.note})` : ''}`).join(', ')
                : '—'}
            </dd>
          </div>
          <div>
            <dt className="text-neutral-400">Giá / học sinh</dt>
            <dd className="mt-1 font-medium text-neutral-900">{proposal.pricePerStudent?.toLocaleString('vi-VN')} đ</dd>
          </div>
          <div>
            <dt className="text-neutral-400">Giá / giáo viên</dt>
            <dd className="mt-1 font-medium text-neutral-900">{Number(proposal.pricePerTeacher || 0).toLocaleString('vi-VN')} đ</dd>
          </div>
          <div>
            <dt className="text-neutral-400">Giá / phụ huynh</dt>
            <dd className="mt-1 font-medium text-neutral-900">{Number(proposal.pricePerParent || 0).toLocaleString('vi-VN')} đ</dd>
          </div>
          <div>
            <dt className="text-neutral-400">Tổng dự kiến</dt>
            <dd className="mt-1 font-medium text-neutral-900">{totalAmount.toLocaleString('vi-VN')} đ</dd>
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
            <p className="flex items-center gap-2 text-xs font-medium uppercase tracking-wide text-neutral-400">
              <CalendarClock size={13} /> Lịch trình
            </p>
            <ol className="mt-3 space-y-3">
              {proposal.itineraryItems.map((it, index) => {
                const body = itineraryBodyText(it)
                return (
                <li key={it.activityId || `${it.kind || 'SLOT'}-${index}`} className="flex gap-3">
                  <span className="flex h-7 w-7 shrink-0 items-center justify-center rounded-full bg-neutral-100 text-xs font-semibold text-neutral-600">
                    {index + 1}
                  </span>
                  <div className="min-w-0">
                    <div className="flex flex-wrap items-center gap-2">
                      <span className="rounded-full bg-neutral-100 px-2 py-0.5 text-[11px] font-semibold text-neutral-600">
                        {itineraryKindLabel(it.kind)}
                      </span>
                      {it.origin === 'ADDED' ? (
                        <span className="rounded-full bg-violet-100 px-2 py-0.5 text-[11px] font-semibold text-violet-700">
                          Thêm mới
                        </span>
                      ) : null}
                      <p className="text-sm font-semibold text-neutral-900">{it.title || it.activityName}</p>
                    </div>
                    <p className="mt-0.5 text-xs text-neutral-400">
                      {it.startDatetime ? new Date(it.startDatetime).toLocaleString('vi-VN') : 'Chưa có thời gian'}
                      {it.destinationName ? ` · ${it.destinationName}` : ''}
                    </p>
                    {body ? <p className="mt-1 text-xs text-neutral-500">{body}</p> : null}
                  </div>
                </li>
                )
              })}
            </ol>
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
            <p className="mb-3 text-sm font-semibold text-neutral-900">Phản hồi đề xuất</p>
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
                <span className="text-xs text-neutral-500">Gửi yêu cầu chỉnh — Sale sẽ tạo đề xuất mới</span>
              </button>
            </div>

            {decision === 'reject' && (
              <form noValidate onSubmit={handleSubmit(onReject)}>
                <label className="mt-5 block">
                  <span className="mb-1.5 block text-xs font-medium text-neutral-500">Lý do từ chối / yêu cầu chỉnh sửa</span>
                  <textarea
                    rows={4}
                    className={`w-full rounded-xl border px-4 py-2.5 text-sm outline-none ${
                      errors.reason ? 'border-red-400' : 'border-neutral-200'
                    }`}
                    placeholder="Ví dụ: cần bỏ điểm A, thêm bảo tàng B; hoặc mức giá vượt ngân sách nhà trường..."
                    {...register('reason')}
                  />
                  <p className="mt-1.5 text-xs text-neutral-400">
                    Nếu cần đổi lịch trình, giá hoặc sĩ số — ghi rõ yêu cầu. Sale sẽ gửi đề xuất mới.
                  </p>
                  {errors.reason && <p className="mt-1 text-xs text-red-500">{errors.reason.message}</p>}
                </label>
                <div className="mt-5 flex gap-2">
                  <Button type="submit" variant="danger" disabled={submitting}>
                    Xác nhận từ chối
                  </Button>
                  <Button type="button" variant="ghost" onClick={() => setDecision(null)}>
                    Huỷ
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
                  Huỷ
                </Button>
              </div>
            )}
          </div>
        ) : isOffline ? (
          <div className="mt-5 rounded-xl border border-amber-200 bg-amber-50 px-4 py-3 text-sm text-amber-900">
            Booking OFFLINE — chấp nhận đề xuất chỉ qua hợp đồng đã ký; từ chối do Sales ghi nhận hộ.
            Trường không phản hồi đề xuất trên portal.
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
