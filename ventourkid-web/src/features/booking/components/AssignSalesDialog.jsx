import { useEffect, useState } from 'react'
import { toast } from 'sonner'

import Button from '../../../shared/components/ui/Button'
import { assignBooking, listAssignableSalesStaff } from '../api/bookingApi'
import { SALES_BOOKING_UI } from './salesBookingUi'

export default function AssignSalesDialog({ open, booking, onClose, onAssigned }) {
  const [staff, setStaff] = useState([])
  const [selected, setSelected] = useState('')
  const [loading, setLoading] = useState(false)
  const [submitting, setSubmitting] = useState(false)

  useEffect(() => {
    if (!open) return
    setSelected('')
    setLoading(true)
    listAssignableSalesStaff()
      .then(setStaff)
      .catch((error) => toast.error(error?.message || 'Không tải được danh sách sales.'))
      .finally(() => setLoading(false))
  }, [open])

  if (!open || !booking) return null

  const handleAssign = async () => {
    if (!selected) {
      toast.error('Chọn nhân viên kinh doanh để gán.')
      return
    }
    setSubmitting(true)
    try {
      await assignBooking(booking.id, selected)
      const name = staff.find((item) => item.profileId === selected)?.fullName || 'sales'
      toast.success(`Đã gán booking cho ${name}.`)
      onAssigned?.()
      onClose?.()
    } catch (error) {
      if (error?.code === 'BKG_ALREADY_CLAIMED' || error?.details?.code === 'BKG_ALREADY_CLAIMED') {
        toast.error('Booking đã có người nhận.')
        onAssigned?.()
        onClose?.()
      } else {
        toast.error(error?.message || 'Không gán được booking.')
      }
    } finally {
      setSubmitting(false)
    }
  }

  return (
    <div className="fixed inset-0 z-50 flex items-center justify-center bg-slate-900/40 p-4" onClick={onClose}>
      <div
        className="w-full max-w-md rounded-2xl border border-slate-200 bg-white p-5 shadow-xl"
        onClick={(event) => event.stopPropagation()}
      >
        <h2 className="text-base font-semibold text-slate-900">Gán nhân viên phụ trách</h2>
        <p className="mt-1 text-sm text-slate-500">
          {booking.displayName || booking.schoolName || 'Booking'} sẽ chuyển sang đang tư vấn sau khi gán.
        </p>
        <label className={`${SALES_BOOKING_UI.label} mt-4`} htmlFor="assign-sales">
          Nhân viên kinh doanh
        </label>
        <select
          id="assign-sales"
          className={SALES_BOOKING_UI.input}
          value={selected}
          disabled={loading || submitting}
          onChange={(event) => setSelected(event.target.value)}
        >
          <option value="">{loading ? 'Đang tải…' : 'Chọn sales'}</option>
          {staff.map((item) => (
            <option key={item.profileId} value={item.profileId}>
              {item.fullName}
              {item.email ? ` · ${item.email}` : ''}
            </option>
          ))}
        </select>
        {!loading && staff.length === 0 ? (
          <p className="mt-2 text-xs text-amber-700">Chưa có tài khoản sales đang hoạt động để gán.</p>
        ) : null}
        <div className="mt-5 flex justify-end gap-2">
          <Button variant="ghost" size="sm" onClick={onClose} disabled={submitting}>
            Huỷ
          </Button>
          <Button size="sm" onClick={handleAssign} disabled={submitting || loading || !selected}>
            {submitting ? 'Đang gán…' : 'Gán booking'}
          </Button>
        </div>
      </div>
    </div>
  )
}
