import { describe, expect, it } from 'vitest'

import { normalizeNotificationStreamMessage, resolveNotificationStreamUrl } from './notificationStream'

describe('resolveNotificationStreamUrl', () => {
  it('uses the same-origin /api path so the Vite proxy keeps cookies', () => {
    expect(resolveNotificationStreamUrl()).toMatch(/\/api\/v1\/notifications\/stream$/)
  })
})

describe('normalizeNotificationStreamMessage', () => {
  it('maps CREATED frames onto NOTIFICATION_CREATED', () => {
    const normalized = normalizeNotificationStreamMessage({
      type: 'CREATED',
      unreadCount: 2,
      notification: { recipientId: 'r-1', title: 'Sự cố' },
    })
    expect(normalized.type).toBe('NOTIFICATION_CREATED')
    expect(normalized.notification.title).toBe('Sự cố')
  })

  it('unwraps a nested payload envelope', () => {
    const normalized = normalizeNotificationStreamMessage({
      payload: {
        type: 'NOTIFICATION_CREATED',
        notification: { recipientId: 'r-2', title: 'Nested' },
        unreadCount: 1,
      },
    })
    expect(normalized.type).toBe('NOTIFICATION_CREATED')
    expect(normalized.notification.recipientId).toBe('r-2')
  })
})
