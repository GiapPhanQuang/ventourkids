import { useEffect, useState } from 'react'
import { CheckCircle2, FileText } from 'lucide-react'
import { useNavigate, useParams } from 'react-router-dom'
import { toast } from 'sonner'

import Button from '../../../../shared/components/ui/Button'
import Card from '../../../../shared/components/ui/Card'
import PageHeader from '../../../../shared/components/ui/PageHeader'
import { getContract, submitContract } from '../../api/bookingApi'

function SubmitApprovalPage() {
  const { contractId } = useParams()
  const navigate = useNavigate()
  const [contract, setContract] = useState(null)
  const [submitting, setSubmitting] = useState(false)

  useEffect(() => {
    getContract(contractId).then(setContract).catch((error) => toast.error(error?.message))
  }, [contractId])

  if (!contract) return null

  const handleSubmit = async () => {
    setSubmitting(true)
    try {
      await submitContract(contractId)
      toast.success('Đã gửi hợp đồng cho Tour Manager duyệt.')
      navigate('/sales/bookings')
    } catch (error) {
      toast.error(error?.message || 'Gửi duyệt thất bại.')
    } finally {
      setSubmitting(false)
    }
  }

  return (
    <>
      <PageHeader title="Gửi Hợp đồng cho Tour Manager duyệt" />
      <Card className="max-w-xl">
        <div className="flex items-center gap-3 rounded-lg bg-neutral-50 p-4">
          <span className="flex size-10 items-center justify-center rounded-full bg-white shadow-sm">
            <FileText size={16} className="text-neutral-600" />
          </span>
          <div>
            <p className="text-sm font-medium text-neutral-900">Hợp đồng #{contract.id.slice(0, 8)}</p>
            <p className="text-xs text-neutral-400">Đã upload thành công</p>
          </div>
        </div>
        <p className="mt-4 flex items-start gap-2 text-xs text-neutral-500">
          <CheckCircle2 size={14} className="mt-0.5 shrink-0 text-emerald-500" />
          Sales Staff không thể tự duyệt hợp đồng (BR-12). Sau khi gửi, Tour Manager sẽ nhận thông báo để xem xét.
        </p>
        <div className="mt-5 flex gap-2">
          <Button disabled={submitting} onClick={handleSubmit}>
            Gửi cho Tour Manager
          </Button>
        </div>
      </Card>
    </>
  )
}

export default SubmitApprovalPage
