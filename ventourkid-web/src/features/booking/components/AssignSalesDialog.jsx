import { useEffect, useState } from 'react'
import { toast } from 'sonner'

import Button from '../../../shared/components/ui/Button'
import { assignBooking, listAssignableOperators, listAssignableSalesStaff, reassignBooking } from '../api/bookingApi'
import { assignOperationPlanLead, getOperationPlanByBooking } from '../../operation-plan/api/operationPlanApi'
import { SALES_BOOKING_UI } from './salesBookingUi'
import { isSalesTransferLocked, isTerminalPlan } from '../utils/salesAssignment'
import { displayPersonName } from '../../roster/constants'

const OPERATOR_ASSIGNABLE_STATUSES = ['CONFIRMED', 'ONGOING']

function isUnclaimed(booking) {
  return !booking.salesStaffProfileId && booking.status === 'PENDING'
}

function canAssignOperator(booking) {
  return OPERATOR_ASSIGNABLE_STATUSES.includes(booking.status)
    && !booking.operatorStaffProfileId
    && !isTerminalPlan(booking)
}

function canReassignOperator(booking, allowReassignOperator) {
  return Boolean(
    allowReassignOperator
    && booking?.operationPlanId
    && booking?.operatorStaffProfileId
    && !isTerminalPlan(booking),
  )
}

export default function AssignSalesDialog({
  open,
  booking,
  onClose,
  onAssigned,
  allowReassignSales = false,
  allowReassignOperator = false,
}) {
  const [salesStaff, setSalesStaff] = useState([])
  const [operators, setOperators] = useState([])
  const [selectedSales, setSelectedSales] = useState('')
  const [selectedOperator, setSelectedOperator] = useState('')
  const [reassignReason, setReassignReason] = useState('')
  const [operatorReason, setOperatorReason] = useState('')
  const [loading, setLoading] = useState(false)
  const [submitting, setSubmitting] = useState(false)

  const needsSales = Boolean(booking && isUnclaimed(booking))
  const canReassignSales = Boolean(
    booking && allowReassignSales && booking.salesStaffProfileId && !isSalesTransferLocked(booking),
  )
  const operatorReady = Boolean(booking && canAssignOperator(booking))
  const operatorReassign = Boolean(booking && canReassignOperator(booking, allowReassignOperator))
  const showOperatorPicker = operatorReady || operatorReassign

  useEffect(() => {
    if (!open || !booking) return
    const nextSalesId = (isUnclaimed(booking) || canReassignSales) && booking.salesStaffProfileId
      ? String(booking.salesStaffProfileId)
      : ''
    const nextOperatorId =
      (canAssignOperator(booking) || canReassignOperator(booking, allowReassignOperator))
      && booking.operatorStaffProfileId
        ? String(booking.operatorStaffProfileId)
        : ''
    setSelectedSales(nextSalesId)
    setSelectedOperator(nextOperatorId)
    setReassignReason('')
    setOperatorReason('')
    setLoading(true)
    const requests = []
    if (isUnclaimed(booking) || canReassignSales) {
      requests.push(
        listAssignableSalesStaff()
          .then((list) => {
            const rows = Array.isArray(list) ? [...list] : []
            const currentId = booking.salesStaffProfileId
            if (currentId && !rows.some((item) => String(item.profileId) === String(currentId))) {
              rows.unshift({
                profileId: currentId,
                fullName: booking.salesStaffName || 'Sales hiện tại',
                email: null,
              })
            }
            setSalesStaff(rows)
          })
          .catch((error) => toast.error(error?.message || 'Không tải được danh sách sales.')),
      )
    } else {
      setSalesStaff([])
    }
    if (canAssignOperator(booking) || canReassignOperator(booking, allowReassignOperator)) {
      requests.push(
        listAssignableOperators()
          .then((list) => {
            const rows = Array.isArray(list) ? [...list] : []
            const currentId = booking.operatorStaffProfileId
            if (currentId && !rows.some((item) => String(item.profileId) === String(currentId))) {
              rows.unshift({
                profileId: currentId,
                fullName: booking.operatorStaffName || 'Operator hiện tại',
                email: null,
              })
            }
            setOperators(rows)
          })
          .catch((error) => toast.error(error?.message || 'Không tải được danh sách nhân viên vận hành.')),
      )
    } else {
      setOperators([])
    }
    Promise.all(requests).finally(() => setLoading(false))
  }, [open, booking, canReassignSales, allowReassignOperator])

  if (!open || !booking) return null

  const title = (() => {
    if (canReassignSales && operatorReassign) return 'Đổi phân công'
    if (canReassignSales) return 'Đổi nhân viên sale'
    if (operatorReassign) return 'Đổi nhân viên vận hành'
    return 'Gán nhân viên'
  })()

  const currentSalesId = booking.salesStaffProfileId ? String(booking.salesStaffProfileId) : ''
  const currentOperatorId = booking.operatorStaffProfileId ? String(booking.operatorStaffProfileId) : ''
  const salesChanged = Boolean(canReassignSales && selectedSales && selectedSales !== currentSalesId)
  const operatorChanged = Boolean(operatorReassign && selectedOperator && selectedOperator !== currentOperatorId)
  const assigningFirstOperator = Boolean(operatorReady && selectedOperator)
  const assigningFirstSales = Boolean(needsSales && selectedSales)
  const hasWork = assigningFirstSales || salesChanged || assigningFirstOperator || operatorChanged

  const handleAssign = async () => {
    if (!hasWork) {
      toast.error('Chọn nhân viên khác người đang phụ trách để lưu thay đổi.')
      return
    }
    if (assigningFirstSales && !selectedSales) {
      toast.error('Chọn nhân viên sale để gán.')
      return
    }
    if (salesChanged && !reassignReason.trim()) {
      toast.error('Nhập lý do đổi nhân viên sale.')
      return
    }
    if (assigningFirstOperator && !selectedOperator) {
      toast.error('Chọn nhân viên vận hành để gán.')
      return
    }
    if (operatorChanged && !operatorReason.trim()) {
      toast.error('Nhập lý do đổi nhân viên vận hành.')
      return
    }

    setSubmitting(true)
    try {
      if (assigningFirstSales) {
        await assignBooking(booking.id, selectedSales)
        const salesName = displayPersonName(
          salesStaff.find((item) => String(item.profileId) === String(selectedSales))?.fullName,
          null,
          'sales',
        )
        toast.success(`Đã gán nhân viên sale ${salesName}.`)
      }
      if (salesChanged) {
        await reassignBooking(booking.id, selectedSales, reassignReason.trim())
        const salesName = displayPersonName(
          salesStaff.find((item) => String(item.profileId) === String(selectedSales))?.fullName,
          null,
          'sales',
        )
        toast.success(`Đã chuyển booking sang ${salesName}.`)
      }
      if (assigningFirstOperator || operatorChanged) {
        const planId =
          booking.operationPlanId || (await getOperationPlanByBooking(booking.id).then((plan) => plan?.id))
        if (!planId) {
          toast.error('Chưa thể gán nhân viên vận hành vì booking chưa có kế hoạch vận hành.')
        } else {
          const payload = { operatorProfileId: selectedOperator }
          if (operatorChanged) {
            payload.reason = operatorReason.trim()
          }
          await assignOperationPlanLead(planId, payload)
          const operatorName = displayPersonName(
            operators.find((item) => String(item.profileId) === String(selectedOperator))?.fullName,
            null,
            'nhân viên vận hành',
          )
          toast.success(
            operatorChanged
              ? `Đã chuyển vận hành sang ${operatorName}.`
              : `Đã gán ${operatorName} phụ trách vận hành.`,
          )
        }
      }
      onAssigned?.()
      onClose?.()
    } catch (error) {
      if (error?.code === 'BKG_ALREADY_CLAIMED' || error?.details?.code === 'BKG_ALREADY_CLAIMED') {
        toast.error('Booking đã có người nhận.')
        onAssigned?.()
        onClose?.()
      } else if (error?.code === 'BKG_SALES_LOCKED' || error?.details?.code === 'BKG_SALES_LOCKED') {
        toast.error('Hợp đồng đã ký hoặc đã chốt — không đổi nhân viên sale.')
      } else {
        toast.error(error?.message || 'Không gán được nhân viên.')
      }
    } finally {
      setSubmitting(false)
    }
  }

  const submitDisabled =
    submitting
    || loading
    || !hasWork
    || (salesChanged && !reassignReason.trim())
    || (operatorChanged && !operatorReason.trim())

  return (
    <div className="fixed inset-0 z-50 flex items-center justify-center bg-slate-900/40 p-4" onClick={onClose}>
      <div
        className="w-full max-w-md rounded-2xl border border-slate-200 bg-white p-5 shadow-xl"
        onClick={(event) => event.stopPropagation()}
      >
        <h2 className="text-base font-semibold text-slate-900">{title}</h2>
        <p className="mt-1 text-sm text-slate-500">
          {booking.displayName || booking.schoolName || 'Booking'}
        </p>

        {needsSales || canReassignSales ? (
          <>
            <label className={`${SALES_BOOKING_UI.label} mt-4`} htmlFor="assign-sales">
              {canReassignSales ? 'Nhân viên sale' : 'Nhân viên sale'}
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
                <option key={item.profileId} value={String(item.profileId)}>
                  {displayPersonName(item.fullName, item.fullNameMasked)}
                  {String(item.profileId) === currentSalesId ? ' (hiện tại)' : ''}
                  {item.email ? ` · ${item.email}` : ''}
                </option>
              ))}
            </select>
            {!loading && salesStaff.length === 0 ? (
              <p className="mt-2 text-xs text-amber-700">Chưa có tài khoản sales đang hoạt động để gán.</p>
            ) : null}
            {canReassignSales ? (
              <label className={`${SALES_BOOKING_UI.label} mt-4 block`} htmlFor="reassign-reason">
                Lý do chuyển giao sales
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

        {isSalesTransferLocked(booking) && !needsSales && !canReassignSales && !isTerminalPlan(booking) ? (
          <p className="mt-4 rounded-xl bg-slate-50 px-3 py-2 text-xs leading-5 text-slate-600">
            Hợp đồng đã ký hoặc đã chốt — không đổi nhân viên sale.
          </p>
        ) : null}

        {showOperatorPicker ? (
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
                <option key={item.profileId} value={String(item.profileId)}>
                  {displayPersonName(item.fullName, item.fullNameMasked)}
                  {String(item.profileId) === currentOperatorId ? ' (hiện tại)' : ''}
                  {item.email ? ` · ${item.email}` : ''}
                </option>
              ))}
            </select>
            {!loading && operators.length === 0 ? (
              <p className="mt-2 text-xs text-amber-700">Chưa có tài khoản vận hành đang hoạt động để gán.</p>
            ) : null}
            {operatorReassign ? (
              <label className={`${SALES_BOOKING_UI.label} mt-4 block`} htmlFor="operator-reason">
                Lý do đổi nhân viên vận hành
                <textarea
                  id="operator-reason"
                  rows={3}
                  className={`mt-1 ${SALES_BOOKING_UI.input}`}
                  value={operatorReason}
                  disabled={loading || submitting}
                  onChange={(event) => setOperatorReason(event.target.value)}
                  placeholder="VD: operator nghỉ phép, bàn giao ca vận hành..."
                />
              </label>
            ) : null}
          </>
        ) : !booking.operatorStaffProfileId ? (
          <p className="mt-4 rounded-xl bg-amber-50 px-3 py-2 text-xs leading-5 text-amber-800">
            Chưa thể gán nhân viên vận hành. Điều kiện: chuyến tham quan đã được xác nhận và đã có kế hoạch
            vận hành. Trước bước đó sales đang tiếp nhận, tư vấn hoặc gửi đề xuất.
          </p>
        ) : isTerminalPlan(booking) ? (
          <p className="mt-4 rounded-xl bg-slate-50 px-3 py-2 text-xs leading-5 text-slate-600">
            Kế hoạch/booking đã hoàn thành hoặc hủy — không đổi sales / nhân viên vận hành.
          </p>
        ) : null}

        <div className="mt-5 flex justify-end gap-2">
          <Button variant="outline" size="sm" className="min-w-[5.5rem]" onClick={onClose} disabled={submitting}>
            Huỷ
          </Button>
          <Button size="sm" className="min-w-[5.5rem]" onClick={handleAssign} disabled={submitDisabled}>
            {submitting ? 'Đang lưu…' : 'Lưu'}
          </Button>
        </div>
      </div>
    </div>
  )
}
