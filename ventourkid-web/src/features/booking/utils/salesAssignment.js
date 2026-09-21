const TERMINAL_PLAN_STATUSES = ['COMPLETED', 'CANCELLED']
const TERMINAL_BOOKING_STATUSES = ['COMPLETED', 'CANCELLED']
const FINALIZED_BOOKING_STATUSES = ['CONFIRMED', 'ONGOING', ...TERMINAL_BOOKING_STATUSES]

export function isTerminalPlan(booking) {
  return TERMINAL_PLAN_STATUSES.includes(booking?.operationPlanStatus)
    || TERMINAL_BOOKING_STATUSES.includes(booking?.status)
}

/** After the contract is signed/finalized, sales owner cannot be changed. */
export function isSalesTransferLocked(booking) {
  if (!booking) return false
  if (booking.salesTransferLocked) return true
  if (FINALIZED_BOOKING_STATUSES.includes(booking.status)) return true
  return isTerminalPlan(booking)
}
