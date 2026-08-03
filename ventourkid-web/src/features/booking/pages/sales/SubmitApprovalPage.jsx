import { useEffect, useState } from 'react'
import { CheckCircle2, FileText } from 'lucide-react'
import { useParams } from 'react-router-dom'
import { toast } from 'sonner'

import Button from '../../../../shared/components/ui/Button'
import Card from '../../../../shared/components/ui/Card'
import PageHeader from '../../../../shared/components/ui/PageHeader'
import StatusPill from '../../../../shared/components/ui/StatusPill'
import { SalesBookingDetailSkeleton } from '../../components/SalesBookingSkeleton'
import { finalizeContract, getBooking, getContract } from '../../api/bookingApi'
import { bookingStatusLabel } from '../../constants'

function SubmitApprovalPage() {
  const { contractId } = useParams()
  const [contract, setContract] = useState(null)
  const [booking, setBooking] = useState(null)
  const [loading, setLoading] = useState(true)
  const [submitting, setSubmitting] = useState(false)
  const [justFinalized, setJustFinalized] = useState(false)

  const reload = async () => {
    setLoading(true)
    try {
      const data = await getContract(contractId)
      setContract(data)
      if (data?.bookingId) {
        const b = await getBooking(data.bookingId).catch(() => null)
        setBooking(b)
      } else {
        setBooking(null)
      }
    } catch (error) {
      toast.error(error?.message)
      setContract(null)
      setBooking(null)
    } finally {
      setLoading(false)
    }
  }

  useEffect(() => {
    void reload()
  }, [contractId])

  if (loading || !contract) {
    return <SalesBookingDetailSkeleton />
  }

  const tourConfirmed = justFinalized || booking?.status === 'CONFIRMED'
  const canFinalize = contract.status === 'SIGNED' && !tourConfirmed

  const handleFinalize = async () => {
    setSubmitting(true)
    try {
      await finalizeContract(contractId)
      setJustFinalized(true)
      if (contract.bookingId) {
        const updated = await getBooking(contract.bookingId).catch(() => null)
        if (updated) setBooking(updated)
      }
      toast.success('Chuyến tham quan đã được xác nhận — đã chuyển sang lập kế hoạch vận hành.')
    } catch (error) {
      toast.error(error?.message || 'Hoàn tất hợp đồng thất bại.')
      await reload()
    } finally {
      setSubmitting(false)
    }
  }

  return (
    <>
      <PageHeader
        crumbs={[
          { label: 'Danh sách booking', to: '/sales/bookings' },
          ...(contract.bookingId
            ? [{ label: contract.bookingId.slice(0, 8), to: `/sales/bookings/${contract.bookingId}` }]
            : []),
          { label: 'Xác nhận chuyến' },
        ]}
        title={tourConfirmed ? 'Chuyến tham quan đã xác nhận' : 'Hoàn tất hợp đồng & xác nhận chuyến tham quan'}
        description={
          tourConfirmed
            ? 'Booking đã chuyển sang vận hành. Operator sẽ tiếp nhận kế hoạch.'
            : 'Xác nhận sau khi đã đính kèm bản scan có chữ ký.'
        }
        actions={booking ? <StatusPill status={booking.status} label={bookingStatusLabel(booking.status)} /> : null}
      />
      <Card className="max-w-xl">
        <div className="flex items-center gap-3 rounded-xl border border-slate-200 bg-slate-50 p-4">
          <span className="flex size-10 items-center justify-center rounded-full bg-white text-sky-700 shadow-sm ring-1 ring-slate-200">
            <FileText size={16} aria-hidden />
          </span>
          <div>
            <p className="text-sm font-semibold text-slate-900">Hợp đồng #{contract.id.slice(0, 8)}</p>
            <p className="mt-0.5 text-xs text-slate-500">
              {contract.signedDocumentId ? 'Đã đính kèm bản đã ký' : 'Chưa đính kèm bản đã ký'}
            </p>
          </div>
        </div>

        {tourConfirmed ? (
          <div className="mt-4 space-y-3 rounded-xl border border-emerald-200 bg-emerald-50 px-4 py-4">
            <p className="flex items-start gap-2 text-sm font-semibold text-emerald-900">
              <CheckCircle2 size={18} className="mt-0.5 shrink-0" aria-hidden />
              Chuyến đi đã được xác nhận
            </p>
            <p className="text-xs leading-relaxed text-emerald-800">
              Booking đã chuyển sang trạng thái{' '}
              <span className="font-semibold">đã xác nhận chuyến tham quan</span>. Hệ thống đã tạo kế hoạch vận hành —
              bước tiếp theo là operator lập kế hoạch / chuẩn bị vận hành (danh sách HS, phân xe, HDV…).
            </p>
            <div className="flex flex-wrap gap-2 pt-1">
              {contract.bookingId ? (
                <Button to={`/sales/bookings/${contract.bookingId}`} size="sm">
                  Xem booking
                </Button>
              ) : null}
              <Button to="/sales/bookings" variant="outline" size="sm">
                Về danh sách booking
              </Button>
            </div>
          </div>
        ) : (
          <>
            <p className="mt-4 flex items-start gap-2 text-xs leading-relaxed text-slate-600">
              <CheckCircle2 size={14} className="mt-0.5 shrink-0 text-emerald-500" aria-hidden />
              Sau khi hoàn tất, booking sẽ chuyển sang trạng thái{' '}
              <span className="font-semibold text-slate-800">đã xác nhận chuyến tham quan</span> và được chuyển sang bước
              lập kế hoạch vận hành.
            </p>
            <div className="mt-5 flex flex-wrap gap-2">
              <Button disabled={submitting || !canFinalize} onClick={handleFinalize}>
                {submitting ? 'Đang xác nhận…' : 'Hoàn tất & xác nhận chuyến tham quan'}
              </Button>
              <Button to="/sales/bookings" variant="ghost">
                Quay lại
              </Button>
            </div>
            {contract.status !== 'SIGNED' ? (
              <p className="mt-2 text-xs text-slate-500" role="status">
                Chỉ hoàn tất được sau khi bản scan có chữ ký đã được đính kèm.
              </p>
            ) : null}
          </>
        )}
      </Card>
    </>
  )
}

export default SubmitApprovalPage
