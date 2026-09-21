import { useEffect, useState } from 'react'
import { toast } from 'sonner'

import Button from '../../../shared/components/ui/Button'
import { declineBooking } from '../api/bookingApi'
import { SALES_BOOKING_UI } from './salesBookingUi'

export default function DeclineBookingDialog({ open, booking, onClose, onDeclined }) {
  const [reason, setReason] = useState('')
  const [submitting, setSubmitting] = useState(false)

  useEffect(() => {
    if (!open) return
    setReason('')
  }, [open])

  if (!open || !booking) return null

  const handleSubmit = async () => {
    const trimmed = reason.trim()
    if (!trimmed) {
      toast.error('Nhập lý do bạn bận / cần chuyển booking.')
      return
    }
    setSubmitting(true)
    try {
      await declineBooking(booking.id, trimmed)
      toast.success('Đã ghi nhận bạn bận. Hệ thống sẽ chuyển booking sang sale khác.')
      onDeclined?.()
      onClose?.()
    } catch (error) {
      if (error?.code === 'BKG_SALES_LOCKED' || error?.details?.code === 'BKG_SALES_LOCKED') {
        toast.error('Hợp đồng đã ký hoặc đã chốt — không chuyển sales.')
      } else {
        toast.error(error?.message || 'Không thể chuyển booking sang sale khác.')
      }
    } finally {
      setSubmitting(false)
    }
  }

  return (
    <div
      className="fixed inset-0 z-50 flex items-center justify-center bg-slate-900/40 p-4"
      onClick={submitting ? undefined : onClose}
    >
      <div
        className="w-full max-w-md rounded-2xl border border-slate-200 bg-white p-5 shadow-xl"
        onClick={(event) => event.stopPropagation()}
      >
        <h2 className="text-base font-semibold text-slate-900">Bận / chuyển sales</h2>
        <p className="mt-1 text-sm text-slate-500">
          {booking.displayName || booking.schoolName || 'Booking'} sẽ được hệ thống gán cho sale phù hợp tiếp theo.
          Bạn sẽ không còn phụ trách booking này.
        </p>

        <label className={`${SALES_BOOKING_UI.label} mt-4 block`} htmlFor="decline-reason">
          Lý do chuyển giao
          <textarea
            id="decline-reason"
            rows={3}
            className={`mt-1 ${SALES_BOOKING_UI.input}`}
            value={reason}
            disabled={submitting}
            onChange={(event) => setReason(event.target.value)}
            placeholder="VD: đang tư vấn tour khác, họp khách, nghỉ phép..."
          />
        </label>

        <div className="mt-5 flex justify-end gap-2">
          <Button variant="ghost" size="sm" onClick={onClose} disabled={submitting}>
            Huỷ
          </Button>
          <Button size="sm" onClick={handleSubmit} disabled={submitting || !reason.trim()}>
            {submitting ? 'Đang chuyển…' : 'Xác nhận chuyển'}
          </Button>
        </div>
      </div>
    </div>
  )
}
