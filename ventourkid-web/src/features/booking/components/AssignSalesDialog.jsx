import { useEffect, useState } from 'react'
import { toast } from 'sonner'

import Button from '../../../shared/components/ui/Button'
import { assignBooking, listAssignableOperators, listAssignableSalesStaff, reassignBooking } from '../api/bookingApi'
import { assignOperationPlanLead, getOperationPlanByBooking } from '../../operation-plan/api/operationPlanApi'
import { SALES_BOOKING_UI } from './salesBookingUi'

const OPERATOR_ASSIGNABLE_STATUSES = ['CONFIRMED', 'ONGOING', 'COMPLETED']

function isUnclaimed(booking) {
  return !booking.salesStaffProfileId && booking.status === 'PENDING'
}

function canAssignOperator(booking) {
  return OPERATOR_ASSIGNABLE_STATUSES.includes(booking.status) && !booking.operatorStaffProfileId
}

export default function AssignSalesDialog({ open, booking, onClose, onAssigned, allowReassignSales = false }) {
  const [salesStaff, setSalesStaff] = useState([])
  const [operators, setOperators] = useState([])
  const [selectedSales, setSelectedSales] = useState('')
  const [selectedOperator, setSelectedOperator] = useState('')
  const [reassignReason, setReassignReason] = useState('')
  const [loading, setLoading] = useState(false)
  const [submitting, setSubmitting] = useState(false)

  const needsSales = Boolean(booking && isUnclaimed(booking))
  const canReassignSales = Boolean(booking && allowReassignSales && booking.salesStaffProfileId)
  const operatorReady = Boolean(booking && canAssignOperator(booking))

  useEffect(() => {
    if (!open || !booking) return
    setSelectedSales('')
    setSelectedOperator('')
    setReassignReason('')
    setLoading(true)
    const requests = []
    if (isUnclaimed(booking) || canReassignSales) {
      requests.push(
        listAssignableSalesStaff()
          .then(setSalesStaff)
          .catch((error) => toast.error(error?.message || 'Không tải được danh sách sales.')),
      )
    } else {
      setSalesStaff([])
    }
    if (canAssignOperator(booking)) {
      requests.push(
        listAssignableOperators()
          .then(setOperators)
          .catch((error) => toast.error(error?.message || 'Không tải được danh sách nhân viên vận hành.')),
      )
    } else {
      setOperators([])
    }
    Promise.all(requests).finally(() => setLoading(false))
  }, [open, booking, canReassignSales])

  if (!open || !booking) return null

  const handleAssign = async () => {
    if (needsSales && !selectedSales) {
      toast.error('Chọn nhân viên sale để gán.')
      return
    }
    if (canReassignSales && !selectedSales && (!operatorReady || !selectedOperator)) {
      toast.error(operatorReady ? 'Chọn sales mới hoặc nhân viên vận hành.' : 'Chọn nhân viên sale mới.')
      return
    }
    if (canReassignSales && selectedSales && selectedSales === booking.salesStaffProfileId) {
      toast.error('Chọn nhân viên sale khác người đang phụ trách.')
      return
    }
    if (canReassignSales && selectedSales && !reassignReason.trim()) {
      toast.error('Nhập lý do đổi nhân viên sale.')
      return
    }
    if (operatorReady && !selectedOperator && !needsSales && !canReassignSales) {
      toast.error('Chọn nhân viên vận hành để gán.')
      return
    }
    if (!needsSales && !canReassignSales && !operatorReady) return

    setSubmitting(true)
    try {
      if (needsSales && selectedSales) {
        await assignBooking(booking.id, selectedSales)
        const salesName = salesStaff.find((item) => item.profileId === selectedSales)?.fullName || 'sales'
        toast.success(`Đã gán nhân viên sale ${salesName}.`)
      }
      if (canReassignSales && selectedSales) {
        await reassignBooking(booking.id, selectedSales, reassignReason.trim())
        const salesName = salesStaff.find((item) => item.profileId === selectedSales)?.fullName || 'sales'
        toast.success(`Đã chuyển booking sang ${salesName}.`)
      }
      if (operatorReady && selectedOperator) {
        const planId =
          booking.operationPlanId || (await getOperationPlanByBooking(booking.id).then((plan) => plan?.id))
        if (!planId) {
          toast.error('Chưa thể gán nhân viên vận hành vì booking chưa có kế hoạch vận hành.')
        } else {
          await assignOperationPlanLead(planId, { operatorProfileId: selectedOperator })
          const operatorName =
            operators.find((item) => item.profileId === selectedOperator)?.fullName || 'nhân viên vận hành'
          toast.success(`Đã gán ${operatorName} phụ trách vận hành.`)
        }
      }
      onAssigned?.()
      onClose?.()
    } catch (error) {
      if (error?.code === 'BKG_ALREADY_CLAIMED' || error?.details?.code === 'BKG_ALREADY_CLAIMED') {
        toast.error('Booking đã có người nhận.')
        onAssigned?.()
        onClose?.()
      } else {
        toast.error(error?.message || 'Không gán được nhân viên.')
      }
    } finally {
      setSubmitting(false)
    }
  }

  const submitDisabled =
    submitting ||
    loading ||
    (needsSales && !selectedSales) ||
    (!needsSales && !canReassignSales && operatorReady && !selectedOperator) ||
    (canReassignSales && selectedSales && (selectedSales === booking?.salesStaffProfileId || !reassignReason.trim())) ||
    (canReassignSales && !selectedSales && (!operatorReady || !selectedOperator))

  return (
    <div className="fixed inset-0 z-50 flex items-center justify-center bg-slate-900/40 p-4" onClick={onClose}>
      <div
        className="w-full max-w-md rounded-2xl border border-slate-200 bg-white p-5 shadow-xl"
        onClick={(event) => event.stopPropagation()}
      >
        <h2 className="text-base font-semibold text-slate-900">
          {canReassignSales ? 'Đổi nhân viên sale' : 'Gán nhân viên'}
        </h2>
        <p className="mt-1 text-sm text-slate-500">
          {booking.displayName || booking.schoolName || 'Booking'}
        </p>

        {needsSales || canReassignSales ? (
          <>
            <label className={`${SALES_BOOKING_UI.label} mt-4`} htmlFor="assign-sales">
              {canReassignSales ? 'Nhân viên sale mới' : 'Nhân viên sale'}
            </label>
            <select
              id="assign-sales"
              className={SALES_BOOKING_UI.input}
              value={selectedSales}
              disabled={loading || submitting}
              onChange={(event) => setSelectedSales(event.target.value)}
            >
              <option value="">{loading ? 'Đang tải…' : 'Chọn nhân viên sale'}</option>
              {salesStaff.map((item) => (
                <option key={item.profileId} value={item.profileId}>
                  {item.fullName}
                  {item.email ? ` · ${item.email}` : ''}
                </option>
              ))}
            </select>
            {!loading && salesStaff.length === 0 ? (
              <p className="mt-2 text-xs text-amber-700">Chưa có tài khoản sales đang hoạt động để gán.</p>
            ) : null}
            {canReassignSales ? (
              <label className={`${SALES_BOOKING_UI.label} mt-4 block`} htmlFor="reassign-reason">
                Lý do chuyển giao
                <textarea
                  id="reassign-reason"
                  rows={3}
                  className={`mt-1 ${SALES_BOOKING_UI.input}`}
                  value={reassignReason}
                  disabled={loading || submitting}
                  onChange={(event) => setReassignReason(event.target.value)}
                  placeholder="VD: sales bận, cần chuyển sang người đang rảnh hơn..."
                />
              </label>
            ) : null}
          </>
        ) : null}

        {operatorReady ? (
          <>
            <label className={`${SALES_BOOKING_UI.label} mt-4`} htmlFor="assign-operator">
              Nhân viên vận hành
            </label>
            <select
              id="assign-operator"
              className={SALES_BOOKING_UI.input}
              value={selectedOperator}
              disabled={loading || submitting}
              onChange={(event) => setSelectedOperator(event.target.value)}
            >
              <option value="">{loading ? 'Đang tải…' : 'Chọn nhân viên vận hành'}</option>
              {operators.map((item) => (
                <option key={item.profileId} value={item.profileId}>
                  {item.fullName}
                  {item.email ? ` · ${item.email}` : ''}
                </option>
              ))}
            </select>
            {!loading && operators.length === 0 ? (
              <p className="mt-2 text-xs text-amber-700">Chưa có tài khoản vận hành đang hoạt động để gán.</p>
            ) : null}
          </>
        ) : !booking.operatorStaffProfileId ? (
          <p className="mt-4 rounded-xl bg-amber-50 px-3 py-2 text-xs leading-5 text-amber-800">
            Chưa thể gán nhân viên vận hành. Điều kiện: chuyến tham quan đã được xác nhận và đã có kế hoạch
            vận hành. Trước bước đó sales đang tiếp nhận, tư vấn hoặc gửi đề xuất.
          </p>
        ) : null}

        <div className="mt-5 flex justify-end gap-2">
          <Button variant="ghost" size="sm" onClick={onClose} disabled={submitting}>
            Huỷ
          </Button>
          <Button size="sm" onClick={handleAssign} disabled={submitDisabled}>
            {submitting ? 'Đang lưu…' : canReassignSales ? 'Đổi sales' : 'Gán'}
          </Button>
        </div>
      </div>
    </div>
  )
}
