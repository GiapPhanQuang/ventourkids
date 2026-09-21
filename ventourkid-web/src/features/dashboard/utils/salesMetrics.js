// Pure helpers cho Sales Dashboard — không phụ thuộc React/MUI nên unit-test được trực tiếp.

/** Booking vẫn cần sale xử lý (chưa chốt xong). */
export const SALES_OPEN_STATUSES = Object.freeze([
  'PENDING',
  'IN_CONSULTATION',
  'PROPOSAL_SENT',
  'ACCEPTED',
])

/**
 * SLA số ngày tối đa một booking được nằm ở giai đoạn hiện tại trước khi bị coi là "quá hạn".
 * Nguồn: 02-Requirement/screen-requirements/10-sales-management-web.md (§3.3.47/§3.3.48).
 */
export const STAGE_SLA_DAYS = Object.freeze({
  PENDING: 1,
  IN_CONSULTATION: 3,
  PROPOSAL_SENT: 5,
  ACCEPTED: 3,
  CONFIRMED: 7,
})

export const MONTH_LABELS = Object.freeze([
  'T1', 'T2', 'T3', 'T4', 'T5', 'T6', 'T7', 'T8', 'T9', 'T10', 'T11', 'T12',
])

function toDate(value) {
  if (!value) return null
  const date = value instanceof Date ? value : new Date(value)
  return Number.isNaN(date.getTime()) ? null : date
}

function startOfDay(date) {
  const copy = new Date(date)
  copy.setHours(0, 0, 0, 0)
  return copy
}

/** Số ngày booking đã nằm ở giai đoạn hiện tại (theo updatedAt, fallback createdAt). */
export function stageAgeDays(booking = {}, now = new Date()) {
  const since = toDate(booking.updatedAt) || toDate(booking.createdAt)
  const reference = toDate(now)
  if (!since || !reference) return null
  const diff = Math.floor((startOfDay(reference) - startOfDay(since)) / 86400000)
  return diff < 0 ? 0 : diff
}

export function stageSlaDays(status) {
  return STAGE_SLA_DAYS[status] ?? null
}

/** True khi booking đã nằm ở giai đoạn hiện tại lâu hơn SLA cho phép. */
export function isStageOverdue(booking = {}, now = new Date()) {
  const sla = stageSlaDays(booking.status)
  const age = stageAgeDays(booking, now)
  if (sla == null || age == null) return false
  return age > sla
}

export function formatVnd(value, currency = 'VND') {
  const amount = Number(value)
  if (!Number.isFinite(amount)) return '—'
  return `${Math.round(amount).toLocaleString('vi-VN')} ${currency === 'VND' ? '₫' : currency}`
}

/** Σ doanh thu ghi nhận của 12 tháng trong năm (Revenue YTD). */
export function sumMonthlyRevenue(monthly) {
  const months = Array.isArray(monthly?.months) ? monthly.months : []
  return months.reduce((total, point) => total + (Number(point?.revenue) || 0), 0)
}

/** Chuẩn hoá `/analytics/revenue/monthly` thành 12 điểm luôn đủ tháng (tháng trống = 0). */
export function toMonthlyChartData(monthly) {
  const months = Array.isArray(monthly?.months) ? monthly.months : []
  const byMonth = new Map(months.map((point) => [Number(point?.month), point]))
  return MONTH_LABELS.map((label, index) => {
    const month = index + 1
    const point = byMonth.get(month)
    return {
      month,
      label,
      revenue: Number(point?.revenue) || 0,
      contractCount: Number(point?.contractCount) || 0,
    }
  })
}

/** Gộp KPI từ `/analytics/overview` + `/analytics/revenue/monthly` + danh sách booking. */
export function computeSalesInsights({ overview, monthly, bookings = [], now = new Date() } = {}) {
  const bookingCount = Number(overview?.eligibleBookingCount ?? overview?.bookingCount) || 0
  const recognizedContractCount = Number(overview?.recognizedContractCount) || 0
  const convertedBookingCount = Number(
    overview?.convertedBookingCount ?? Math.min(recognizedContractCount, bookingCount),
  )
  const totalRevenue = Number(overview?.totalRevenue) || 0
  const openBookings = (Array.isArray(bookings) ? bookings : []).filter((booking) =>
    SALES_OPEN_STATUSES.includes(booking?.status),
  )
  const conversionPct =
    bookingCount > 0 ? Math.round((convertedBookingCount / bookingCount) * 1000) / 10 : null

  return {
    currency: overview?.currency || 'VND',
    revenueYtd: sumMonthlyRevenue(monthly),
    totalRevenue,
    bookingCount,
    recognizedContractCount,
    convertedBookingCount,
    // Conversion = booking đã có HĐ / tổng booking cùng kỳ — không dùng số dòng HĐ.
    conversionRatePct: conversionPct == null ? null : Math.min(100, conversionPct),
    averageContractValue:
      convertedBookingCount > 0 ? Math.round(totalRevenue / convertedBookingCount) : null,
    activeDealCount: openBookings.length,
    overdueDealCount: openBookings.filter((booking) => isStageOverdue(booking, now)).length,
    cancellationIncome: Number(overview?.cancellationIncome) || 0,
    cancellationCount: Number(overview?.cancellationCount) || 0,
    averageRating: overview?.averageRating ?? null,
    ratingCount: Number(overview?.ratingCount) || 0,
  }
}
