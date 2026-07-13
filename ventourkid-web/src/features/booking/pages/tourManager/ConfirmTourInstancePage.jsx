import { useEffect, useState } from 'react'
import { CheckCircle2 } from 'lucide-react'
import { useNavigate, useParams } from 'react-router-dom'
import { toast } from 'sonner'

import Button from '../../../../shared/components/ui/Button'
import Card from '../../../../shared/components/ui/Card'
import PageHeader from '../../../../shared/components/ui/PageHeader'
import { confirmBooking, getContract } from '../../api/bookingApi'

const CHECKS = [
  'Đề xuất/báo giá đã được nhà trường chấp nhận',
  'Hợp đồng đã được Quản lý chuyến tham quan duyệt',
  'Số lượng học sinh đăng ký đã khớp với hợp đồng',
  'Điều kiện tiên quyết khác (thanh toán đặt cọc, hồ sơ HS) đã đầy đủ',
]

function ConfirmTourInstancePage() {
  const { id: contractId } = useParams()
  const navigate = useNavigate()
  const [contract, setContract] = useState(null)
  const [confirming, setConfirming] = useState(false)

  useEffect(() => {
    getContract(contractId).then(setContract).catch((error) => toast.error(error?.message))
  }, [contractId])

  if (!contract) return null

  const handleConfirm = async () => {
    setConfirming(true)
    try {
      // BKG_CONTRACT_NOT_APPROVED (409) nếu hợp đồng chưa duyệt — điều hướng lại trang review.
      await confirmBooking(contract.bookingId)
      toast.success('Chuyến tham quan đã được xác nhận chính thức.')
      navigate('/tour-manager/contracts')
    } catch (error) {
      if (error?.details?.code === 'BKG_CONTRACT_NOT_APPROVED') {
        toast.error('Hợp đồng chưa được duyệt.')
        navigate(`/tour-manager/contracts/${contractId}/review`)
        return
      }
      toast.error(error?.message || 'Không thể xác nhận chuyến tham quan.')
    } finally {
      setConfirming(false)
    }
  }

  return (
    <>
      <PageHeader
        crumbs={[
          { label: 'Hợp đồng chờ duyệt', to: '/tour-manager/contracts' },
          { label: contract.id, to: `/tour-manager/contracts/${contract.id}/review` },
          { label: 'Xác nhận chuyến tham quan' },
        ]}
        title="Xác nhận chuyến tham quan chính thức"
      />
      <Card className="max-w-2xl">
        <p className="text-sm font-semibold text-neutral-900">Danh mục kiểm tra xác nhận</p>
        <div className="mt-4 space-y-3">
          {CHECKS.map((c) => (
            <div key={c} className="flex items-center gap-2.5 rounded-lg bg-emerald-50/60 px-3.5 py-2.5 text-sm text-neutral-700">
              <CheckCircle2 size={16} className="shrink-0 text-emerald-500" />
              {c}
            </div>
          ))}
        </div>
        <p className="mt-4 text-xs text-neutral-400">
          Sau khi xác nhận, booking sẽ chuyển sang trạng thái Đã xác nhận chuyến tham quan và có thể phân công nhân viên điều hành chuyến tham quan phụ trách vận hành.
        </p>
        <div className="mt-5 flex gap-2">
          <Button disabled={confirming} onClick={handleConfirm}>
            Xác nhận chuyến tham quan chính thức
          </Button>
          <Button to={`/tour-manager/contracts/${contract.id}/review`} variant="ghost">
            Quay lại
          </Button>
        </div>
      </Card>
    </>
  )
}

export default ConfirmTourInstancePage
