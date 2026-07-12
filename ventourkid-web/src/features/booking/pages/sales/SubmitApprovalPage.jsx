import { useEffect, useState } from 'react'
import { CheckCircle2, FileText } from 'lucide-react'
import { useNavigate, useParams } from 'react-router-dom'
import { toast } from 'sonner'

import Button from '../../../../shared/components/ui/Button'
import Card from '../../../../shared/components/ui/Card'
import PageHeader from '../../../../shared/components/ui/PageHeader'
import { finalizeContract, getContract } from '../../api/bookingApi'

function SubmitApprovalPage() {
  const { contractId } = useParams()
  const navigate = useNavigate()
  const [contract, setContract] = useState(null)
  const [submitting, setSubmitting] = useState(false)

  useEffect(() => {
    getContract(contractId).then(setContract).catch((error) => toast.error(error?.message))
  }, [contractId])

  if (!contract) return null

  const handleFinalize = async () => {
    setSubmitting(true)
    try {
      // Vòng đời mới (ADR-ALT-02): nội dung đã duyệt TRƯỚC khi ký; finalize yêu cầu bản ký (SIGNED).
      // Kênh OFFLINE: bản ký = trường chấp nhận đề xuất → booking ACCEPTED rồi CONFIRMED + operation plan.
      await finalizeContract(contractId)
      toast.success('Đã hoàn tất hợp đồng. Chuyến tham quan đã được xác nhận.')
      navigate('/sales/bookings')
    } catch (error) {
      toast.error(error?.message || 'Hoàn tất hợp đồng thất bại.')
    } finally {
      setSubmitting(false)
    }
  }

  return (
    <>
      <PageHeader title="Hoàn tất hợp đồng & xác nhận chuyến tham quan" />
      <Card className="max-w-xl">
        <div className="flex items-center gap-3 rounded-lg bg-neutral-50 p-4">
          <span className="flex size-10 items-center justify-center rounded-full bg-white shadow-sm">
            <FileText size={16} className="text-neutral-600" />
          </span>
          <div>
            <p className="text-sm font-medium text-neutral-900">Hợp đồng #{contract.id.slice(0, 8)}</p>
            <p className="text-xs text-neutral-400">
              {contract.signedDocumentId ? 'Đã đính kèm bản đã ký' : 'Chưa đính kèm bản đã ký'}
            </p>
          </div>
        </div>
        <p className="mt-4 flex items-start gap-2 text-xs text-neutral-500">
          <CheckCircle2 size={14} className="mt-0.5 shrink-0 text-emerald-500" />
          Sau khi hoàn tất, booking sẽ chuyển sang trạng thái Đã xác nhận chuyến tham quan và được chuyển sang bước lập kế hoạch vận hành.
        </p>
        <div className="mt-5 flex gap-2">
          <Button disabled={submitting || contract.status !== 'SIGNED'} onClick={handleFinalize}>
            Hoàn tất & xác nhận chuyến tham quan
          </Button>
        </div>
        {contract.status !== 'SIGNED' ? (
          <p className="mt-2 text-xs text-neutral-400">
            Chỉ hoàn tất được sau khi nội dung đã duyệt và bản scan có chữ ký đã được đính kèm.
          </p>
        ) : null}
      </Card>
    </>
  )
}

export default SubmitApprovalPage
