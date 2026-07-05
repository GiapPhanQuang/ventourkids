import { useEffect, useState } from 'react'
import { useNavigate, useParams } from 'react-router-dom'
import { toast } from 'sonner'

import Button from '../../../../shared/components/ui/Button'
import Card from '../../../../shared/components/ui/Card'
import PageHeader from '../../../../shared/components/ui/PageHeader'
import StatusPill from '../../../../shared/components/ui/StatusPill'
import { getActiveProposal } from '../../api/bookingApi'

function remainingDays(dateString) {
  const diffMs = new Date(dateString).getTime() - Date.now()
  return Math.max(0, Math.ceil(diffMs / (1000 * 60 * 60 * 24)))
}

function ProposalReviewPage() {
  const { id: bookingId } = useParams()
  const navigate = useNavigate()
  const [proposal, setProposal] = useState(null)

  useEffect(() => {
    getActiveProposal(bookingId).then(setProposal).catch((error) => toast.error(error?.message))
  }, [bookingId])

  if (!proposal) return null

  return (
    <>
      <PageHeader
        crumbs={[
          { label: 'Booking List', to: '/school-rep/bookings' },
          { label: bookingId, to: `/school-rep/bookings/${bookingId}` },
          { label: 'Đề xuất' },
        ]}
        title={`Đề xuất phiên bản #${proposal.versionNo}`}
        actions={
          <>
            <StatusPill status={proposal.status} />
            {proposal.status === 'SENT' ? (
              <Button to={`/school-rep/bookings/${bookingId}/proposal/decide`} size="sm">
                Phản hồi đề xuất
              </Button>
            ) : null}
          </>
        }
      />
      <Card className="max-w-2xl">
        <dl className="grid gap-4 text-sm sm:grid-cols-2">
          <div>
            <dt className="text-neutral-400">Giá / học sinh</dt>
            <dd className="mt-1 font-medium text-neutral-900">{proposal.pricePerStudent?.toLocaleString('vi-VN')} đ</dd>
          </div>
          <div>
            <dt className="text-neutral-400">Đặt cọc yêu cầu</dt>
            <dd className="mt-1 font-medium text-neutral-900">{proposal.depositAmount?.toLocaleString('vi-VN')} đ</dd>
          </div>
          <div>
            <dt className="text-neutral-400">Hạn thanh toán</dt>
            <dd className="mt-1 font-medium text-neutral-900">{proposal.paymentDueDate}</dd>
          </div>
          <div>
            <dt className="text-neutral-400">Hiệu lực đến</dt>
            <dd className="mt-1 font-medium text-neutral-900">{proposal.proposalValidUntil}</dd>
          </div>
        </dl>
        <div className="mt-4 border-t border-neutral-100 pt-4">
          <p className="text-xs font-medium uppercase tracking-wide text-neutral-400">Điều khoản thanh toán</p>
          <p className="mt-1.5 text-sm text-neutral-700">{proposal.paymentTerms}</p>
        </div>
        {proposal.status === 'SENT' ? (
          <p className="mt-5 rounded-lg bg-neutral-50 p-3 text-xs text-neutral-500">
            Đề xuất có hiệu lực đến {proposal.proposalValidUntil} (còn {remainingDays(proposal.proposalValidUntil)} ngày).
            Sau khi Chấp nhận, đề xuất sẽ bị khóa và không thể chỉnh sửa (BR-112).
          </p>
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
