import { afterEach, describe, expect, test, vi } from 'vitest'

import { axiosClient } from '../../../core/network/axiosClient'
import {
  getAnalyticsOverview,
  getMonthlyRevenue,
  getMonthlyRevenueDetail,
  getTourManagerDailyOps,
} from './analyticsApi'

vi.mock('../../../core/network/axiosClient', () => ({
  axiosClient: {
    get: vi.fn(),
  },
}))

afterEach(() => {
  vi.clearAllMocks()
})

describe('analyticsApi', () => {
  test('getAnalyticsOverview gửi audience/from/to và trả về body.data', async () => {
    axiosClient.get.mockResolvedValue({
      data: { success: true, data: { totalRevenue: 1000, bookingCount: 4 } },
    })

    await expect(
      getAnalyticsOverview({ audience: 'sales', from: '2026-01-01', to: '2026-03-31' }),
    ).resolves.toEqual({ totalRevenue: 1000, bookingCount: 4 })

    expect(axiosClient.get).toHaveBeenCalledWith('/v1/analytics/overview', {
      params: { audience: 'sales', from: '2026-01-01', to: '2026-03-31' },
    })
  })

  test('getMonthlyRevenue mặc định audience=sales và truyền year', async () => {
    axiosClient.get.mockResolvedValue({
      data: { success: true, data: { year: 2026, currency: 'VND', months: [] } },
    })

    await getMonthlyRevenue({ year: 2026 })

    expect(axiosClient.get).toHaveBeenCalledWith('/v1/analytics/revenue/monthly', {
      params: { audience: 'sales', year: 2026 },
    })
  })

  test('getMonthlyRevenueDetail truyền year + month', async () => {
    axiosClient.get.mockResolvedValue({ data: { success: true, data: { month: 4, items: [] } } })

    await getMonthlyRevenueDetail({ year: 2026, month: 4 })

    expect(axiosClient.get).toHaveBeenCalledWith('/v1/analytics/revenue/monthly/detail', {
      params: { audience: 'sales', year: 2026, month: 4 },
    })
  })

  test('getTourManagerDailyOps mặc định audience=tour_manager', async () => {
    axiosClient.get.mockResolvedValue({ data: { success: true, data: { actionRequired: {} } } })

    await getTourManagerDailyOps()

    expect(axiosClient.get).toHaveBeenCalledWith('/v1/analytics/tour-manager/daily-ops', {
      params: { audience: 'tour_manager' },
    })
  })

  test('ném lỗi khi success=false', async () => {
    axiosClient.get.mockResolvedValue({ data: { success: false, message: 'Bị từ chối' } })

    await expect(getAnalyticsOverview({ audience: 'sales' })).rejects.toMatchObject({
      message: 'Bị từ chối',
    })
  })
})