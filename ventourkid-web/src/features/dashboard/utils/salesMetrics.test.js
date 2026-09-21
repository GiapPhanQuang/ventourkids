import { describe, expect, test } from 'vitest'

import {
  computeSalesInsights,
  formatVnd,
  isStageOverdue,
  stageAgeDays,
  stageSlaDays,
  sumMonthlyRevenue,
  toMonthlyChartData,
} from './salesMetrics'

const NOW = new Date('2026-05-20T09:00:00+07:00')

describe('stageAgeDays / isStageOverdue', () => {
  test('đo theo updatedAt, fallback createdAt, null khi thiếu dữ liệu', () => {
    expect(stageAgeDays({ updatedAt: '2026-05-15T00:00:00Z' }, NOW)).toBe(5)
    expect(stageAgeDays({ createdAt: '2026-05-18T00:00:00Z' }, NOW)).toBe(2)
    expect(stageAgeDays({}, NOW)).toBeNull()
  })

  test('không trả số âm khi updatedAt ở tương lai', () => {
    expect(stageAgeDays({ updatedAt: '2026-06-01T00:00:00Z' }, NOW)).toBe(0)
  })

  test('SLA quy định theo từng giai đoạn', () => {
    expect(stageSlaDays('PENDING')).toBe(1)
    expect(stageSlaDays('PROPOSAL_SENT')).toBe(5)
    expect(stageSlaDays('UNKNOWN')).toBeNull()
  })

  test('quá hạn đúng theo SLA từng giai đoạn', () => {
    expect(isStageOverdue({ status: 'PENDING', updatedAt: '2026-05-19T00:00:00Z' }, NOW)).toBe(false)
    expect(isStageOverdue({ status: 'PENDING', updatedAt: '2026-05-17T00:00:00Z' }, NOW)).toBe(true)
    expect(isStageOverdue({ status: 'PROPOSAL_SENT', updatedAt: '2026-05-17T00:00:00Z' }, NOW)).toBe(false)
    expect(isStageOverdue({ status: 'PROPOSAL_SENT', updatedAt: '2026-05-10T00:00:00Z' }, NOW)).toBe(true)
    // Trạng thái không có SLA thì không bao giờ bị coi là quá hạn.
    expect(isStageOverdue({ status: 'TERMINATED', updatedAt: '2020-01-01T00:00:00Z' }, NOW)).toBe(false)
  })
})

describe('định dạng & doanh thu', () => {
  test('formatVnd hiển thị tiền Việt, trả — khi giá trị không hợp lệ', () => {
    expect(formatVnd(1234567)).toBe('1.234.567 ₫')
    expect(formatVnd('500000', 'USD')).toBe('500.000 USD')
    expect(formatVnd(null)).toBe('—')
  })

  test('sumMonthlyRevenue cộng các tháng và bỏ qua giá trị rác', () => {
    expect(sumMonthlyRevenue({ months: [{ revenue: 100 }, { revenue: '250' }, { revenue: null }] })).toBe(350)
    expect(sumMonthlyRevenue(undefined)).toBe(0)
  })

  test('toMonthlyChartData luôn trả đủ 12 tháng, tháng thiếu = 0', () => {
    const data = toMonthlyChartData({ months: [{ month: 3, revenue: 900, contractCount: 2 }] })
    expect(data).toHaveLength(12)
    expect(data[0]).toMatchObject({ month: 1, label: 'T1', revenue: 0, contractCount: 0 })
    expect(data[2]).toMatchObject({ month: 3, label: 'T3', revenue: 900, contractCount: 2 })
    expect(data[11].label).toBe('T12')
  })
})

describe('computeSalesInsights', () => {
  const overview = {
    totalRevenue: 900000000,
    recognizedContractCount: 3,
    bookingCount: 8,
    currency: 'VND',
    cancellationIncome: 12000000,
    cancellationCount: 1,
    averageRating: 4.5,
    ratingCount: 6,
  }

  test('tổng hợp KPI từ overview + monthly + bookings', () => {
    const insights = computeSalesInsights({
      overview,
      monthly: { months: [{ month: 1, revenue: 400000000 }, { month: 2, revenue: 500000000 }] },
      bookings: [
        { status: 'PENDING', updatedAt: '2026-05-01T00:00:00Z' },
        { status: 'IN_CONSULTATION', updatedAt: '2026-05-19T00:00:00Z' },
        { status: 'CONFIRMED', updatedAt: '2026-05-01T00:00:00Z' },
      ],
      now: NOW,
    })

    expect(insights.revenueYtd).toBe(900000000)
    expect(insights.conversionRatePct).toBe(37.5)
    expect(insights.convertedBookingCount).toBe(3)
    expect(insights.averageContractValue).toBe(300000000)
    expect(insights.activeDealCount).toBe(2)
    expect(insights.overdueDealCount).toBe(1)
    expect(insights.cancellationIncome).toBe(12000000)
    expect(insights.averageRating).toBe(4.5)
  })

  test('tỉ lệ chuyển đổi không vượt 100% và lấy số booking đã có HĐ', () => {
    const insights = computeSalesInsights({
      overview: {
        totalRevenue: 270000000,
        recognizedContractCount: 9,
        bookingCount: 7,
        eligibleBookingCount: 7,
        convertedBookingCount: 7,
      },
    })
    expect(insights.conversionRatePct).toBe(100)
    expect(insights.convertedBookingCount).toBe(7)
    expect(insights.convertedBookingCount).toBeLessThanOrEqual(insights.bookingCount)
  })

  test('không chia cho 0 khi chưa có booking/hợp đồng', () => {
    const insights = computeSalesInsights({ overview: { bookingCount: 0, recognizedContractCount: 0 } })
    expect(insights.conversionRatePct).toBeNull()
    expect(insights.averageContractValue).toBeNull()
    expect(insights.activeDealCount).toBe(0)
    expect(insights.currency).toBe('VND')
  })

  test('chịu được input rỗng', () => {
    const insights = computeSalesInsights()
    expect(insights.revenueYtd).toBe(0)
    expect(insights.activeDealCount).toBe(0)
    expect(insights.overdueDealCount).toBe(0)
  })
})