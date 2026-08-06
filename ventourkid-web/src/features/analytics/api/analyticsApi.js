import { axiosClient } from '../../../core/network/axiosClient'

function unwrap(response, fallback) {
  const body = response.data
  if (!body?.success) {
    throw {
      status: body?.status,
      message: body?.message || 'Yêu cầu không thành công.',
      details: body,
    }
  }
  return body.data ?? fallback
}

function withParams(params = {}) {
  const query = {}
  if (params.audience) query.audience = params.audience
  if (params.from) query.from = params.from
  if (params.to) query.to = params.to
  if (params.year != null) query.year = params.year
  if (params.month != null) query.month = params.month
  if (params.limit != null) query.limit = params.limit
  if (params.tourPackageId) query.tourPackageId = params.tourPackageId
  return query
}

export async function getAnalyticsOverview({ audience, from, to } = {}) {
  const response = await axiosClient.get('/v1/analytics/overview', {
    params: withParams({ audience, from, to }),
  })
  return unwrap(response)
}

export async function getMonthlyRevenue({ audience = 'sales', year } = {}) {
  const response = await axiosClient.get('/v1/analytics/revenue/monthly', {
    params: withParams({ audience, year }),
  })
  return unwrap(response)
}

export async function getMonthlyRevenueDetail({ audience = 'sales', year, month } = {}) {
  const response = await axiosClient.get('/v1/analytics/revenue/monthly/detail', {
    params: withParams({ audience, year, month }),
  })
  return unwrap(response)
}

export async function getTourStatusAnalytics({ audience, from, to } = {}) {
  const response = await axiosClient.get('/v1/analytics/tour-status', {
    params: withParams({ audience, from, to }),
  })
  return unwrap(response)
}

export async function getTourPackageStats({ audience, from, to, limit = 20 } = {}) {
  const response = await axiosClient.get('/v1/analytics/tour-packages', {
    params: withParams({ audience, from, to, limit }),
  })
  return unwrap(response)
}

export async function getFeedbackAnalytics({ audience = 'tour_manager', from, to, tourPackageId } = {}) {
  const response = await axiosClient.get('/v1/analytics/feedback', {
    params: withParams({ audience, from, to, tourPackageId }),
  })
  return unwrap(response)
}

export async function getTourManagerDailyOps({ audience = 'tour_manager', from, to } = {}) {
  const response = await axiosClient.get('/v1/analytics/tour-manager/daily-ops', {
    params: withParams({ audience, from, to }),
  })
  return unwrap(response)
}
