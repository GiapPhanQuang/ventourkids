import { afterEach, describe, expect, it } from 'vitest'

import { useNotificationBadgeStore } from './notificationBadgeStore'

describe('notificationBadgeStore inbox', () => {
  afterEach(() => {
    useNotificationBadgeStore.setState({
      unreadCount: 0,
      hydrated: false,
      inboxItems: [],
      inboxHydrated: false,
    })
  })

  it('prepends an SSE item that only has id, not recipientId', () => {
    useNotificationBadgeStore.getState().prependInboxItem({
      id: 'r-sse',
      title: 'Sự cố mới',
      read: false,
    })

    expect(useNotificationBadgeStore.getState().inboxItems).toHaveLength(1)
    expect(useNotificationBadgeStore.getState().inboxItems[0].recipientId).toBe('r-sse')
  })

  it('prepends a pushed notification without waiting for a bell click', () => {
    useNotificationBadgeStore.getState().prependInboxItem({
      recipientId: 'r-1',
      title: 'Booking mới',
      body: 'Trường A vừa gửi yêu cầu',
      read: false,
    })

    expect(useNotificationBadgeStore.getState().inboxItems).toHaveLength(1)
    expect(useNotificationBadgeStore.getState().inboxItems[0].title).toBe('Booking mới')
    expect(useNotificationBadgeStore.getState().inboxHydrated).toBe(true)
  })

  it('sorts merged inbox by createdAt so an older leftover cannot jump to the top', () => {
    useNotificationBadgeStore.setState({
      inboxItems: [
        {
          recipientId: 'assign',
          title: 'Bạn được giao phụ trách booking',
          createdAt: '2026-08-28T21:56:00+07:00',
        },
        {
          recipientId: 'complete',
          title: 'Tour đã hoàn tất',
          createdAt: '2026-08-28T17:47:00+07:00',
        },
        {
          recipientId: 'reject',
          title: 'Trường đã từ chối đề xuất',
          createdAt: '2026-08-28T15:01:00+07:00',
        },
      ],
    })

    useNotificationBadgeStore.getState().replaceInboxItems([
      {
        recipientId: 'new-booking',
        title: 'Booking mới',
        createdAt: '2026-08-28T21:57:00+07:00',
      },
      {
        recipientId: 'assign',
        title: 'Bạn được giao phụ trách booking',
        createdAt: '2026-08-28T21:56:00+07:00',
      },
      {
        recipientId: 'complete',
        title: 'Tour đã hoàn tất',
        createdAt: '2026-08-28T17:47:00+07:00',
      },
    ])

    const titles = useNotificationBadgeStore.getState().inboxItems.map((row) => row.title)
    expect(titles[0]).toBe('Booking mới')
    expect(titles).not.toContainEqual(undefined)
    expect(titles.indexOf('Trường đã từ chối đề xuất')).toBeGreaterThan(titles.indexOf('Tour đã hoàn tất'))
  })

  it('keeps a live SSE item first when REST is still stale', () => {
    useNotificationBadgeStore.getState().prependInboxItem({
      recipientId: 'sse-new',
      title: 'Realtime',
      read: false,
      createdAt: '2026-08-28T22:00:00+07:00',
    })
    useNotificationBadgeStore.getState().replaceInboxItems([
      {
        recipientId: 'older',
        title: 'Cũ',
        read: true,
        createdAt: '2026-08-28T15:01:00+07:00',
      },
    ])

    const ids = useNotificationBadgeStore.getState().inboxItems.map((row) => row.recipientId)
    expect(ids[0]).toBe('sse-new')
    expect(ids).toEqual(['sse-new', 'older'])
  })
})
