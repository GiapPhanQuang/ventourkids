import { axiosClient } from '../../../core/network/axiosClient'

function unwrap(response) {
  return response?.data?.data ?? response?.data
}

export async function listNotifications({ filter = 'ALL', page = 0, size = 20 } = {}) {
  const response = await axiosClient.get('/v1/notifications', {
    params: { filter, page, size },
  })
  return unwrap(response)
}

export async function getUnreadNotificationCount() {
  const response = await axiosClient.get('/v1/notifications/unread-count', {
    // Avoid any intermediary caching of the badge count between demo creates.
    params: { _ts: Date.now() },
    headers: { 'Cache-Control': 'no-cache', Pragma: 'no-cache' },
  })
  return unwrap(response)
}

export async function markNotificationRead(recipientId) {
  const response = await axiosClient.patch(`/v1/notifications/${recipientId}/read`)
  return unwrap(response)
}

export async function markAllNotificationsRead() {
  const response = await axiosClient.patch('/v1/notifications/read-all')
  return unwrap(response)
}

export async function createDemoNotification(payload) {
  const response = await axiosClient.post('/v1/notifications/demo', payload)
  return unwrap(response)
}
