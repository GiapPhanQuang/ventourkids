import { useEffect } from 'react'
import { useNavigate } from 'react-router-dom'
import { toast } from 'sonner'

import { getUnreadNotificationCount, listNotifications } from '../api/notificationApi'
import { connectNotificationStream } from '../api/notificationStream'
import { useNotificationBadgeStore } from '../store/notificationBadgeStore'
import { parseUnreadCount } from '../utils/parseUnreadCount'
import { resolveNotificationActionPath } from '../utils/resolveNotificationActionPath'
import { navigateFromNotification } from '../utils/navigateFromNotification'

const POLL_MS = 4000

function recipientKey(item) {
  const id = item?.recipientId ?? item?.id ?? item?.notificationId
  return id ? String(id) : ''
}

/**
 * SSE is the fast path. Polling covers cases where the EventSource is buffered,
 * dropped, or the API skipped the after-commit push — otherwise the inbox only
 * hydrates when the user opens the bell (REST).
 */
export function useNotificationLiveSync() {
  const navigate = useNavigate()
  const hydrateUnreadCount = useNotificationBadgeStore((s) => s.hydrateUnreadCount)
  const bumpUnreadCount = useNotificationBadgeStore((s) => s.bumpUnreadCount)
  const incrementUnread = useNotificationBadgeStore((s) => s.incrementUnread)
  const prependInboxItem = useNotificationBadgeStore((s) => s.prependInboxItem)
  const setUnreadCount = useNotificationBadgeStore((s) => s.setUnreadCount)

  useEffect(() => {
    let cancelled = false
    let lastPolledUnread = null
    let primed = false

    const announce = (notification, unreadCount, options = {}) => {
      if (!notification) return
      const key = recipientKey(notification)
      const already = key
        && useNotificationBadgeStore.getState().inboxItems.some((row) => recipientKey(row) === key)
      prependInboxItem(notification)
      const parsedUnread = parseUnreadCount(unreadCount)
      if (parsedUnread != null) bumpUnreadCount(parsedUnread)
      else if (!already) incrementUnread()

      if (!already && !options.silent) {
        window.dispatchEvent(new CustomEvent('notifications-created', {
          detail: {
            type: 'NOTIFICATION_CREATED',
            notification,
            unreadCount: parsedUnread,
          },
        }))
      }

      if (already || options.silent) return
      try {
        const actionPath = resolveNotificationActionPath(notification.payload)
        toast.message(notification.title || 'Thông báo mới', {
          description: notification.body || undefined,
          action: actionPath
            ? {
                label: 'Mở',
                onClick: () => navigateFromNotification(navigate, actionPath),
              }
            : undefined,
        })
      } catch {
        toast.message(notification.title || 'Thông báo mới', {
          description: notification.body || undefined,
        })
      }
    }

    getUnreadNotificationCount()
      .then((data) => {
        if (cancelled) return
        hydrateUnreadCount(data?.unreadCount ?? 0)
      })
      .catch(() => {
        if (!cancelled) hydrateUnreadCount(0)
      })

    const stream = connectNotificationStream((message) => {
      const created = message?.type === 'NOTIFICATION_CREATED' || Boolean(message?.notification)
      if (created && (message.notification || message.recipientId)) {
        announce(message.notification ?? message, message.unreadCount)
        return
      }
      if (message?.type === 'UNREAD_COUNT') {
        setUnreadCount(message?.unreadCount)
        window.dispatchEvent(new CustomEvent('notifications-unread-updated', {
          detail: { unreadCount: message?.unreadCount },
        }))
        return
      }
      hydrateUnreadCount(message?.unreadCount)
    })

    const poll = async () => {
      if (cancelled || document.visibilityState === 'hidden') return
      try {
        const data = await getUnreadNotificationCount()
        if (cancelled) return
        const next = parseUnreadCount(data?.unreadCount)
        if (next == null) return
        const { unreadCount, inboxItems } = useNotificationBadgeStore.getState()
        const unreadInInbox = inboxItems.filter((row) => !row.read).length
        const grew = next > unreadCount || unreadInInbox < next
        if (!grew) {
          primed = true
          hydrateUnreadCount(next)
          return
        }
        if (lastPolledUnread === next && unreadInInbox >= Math.min(next, inboxItems.length)) {
          primed = true
          bumpUnreadCount(next)
          return
        }
        lastPolledUnread = next
        const page = await listNotifications({ filter: 'UNREAD', page: 0, size: 8 })
        if (cancelled) return
        const items = Array.isArray(page?.items) ? page.items : []
        bumpUnreadCount(parseUnreadCount(page?.unreadCount) ?? next)
        const silent = !primed
        primed = true
        for (const item of [...items].reverse()) {
          announce(item, next, { silent })
        }
      } catch {
        // REST poll is a fallback; keep the SSE path running.
      }
    }

    const interval = window.setInterval(poll, POLL_MS)
    const onVisible = () => {
      if (document.visibilityState === 'visible') void poll()
    }
    document.addEventListener('visibilitychange', onVisible)
    void poll()

    return () => {
      cancelled = true
      stream.disconnect()
      window.clearInterval(interval)
      document.removeEventListener('visibilitychange', onVisible)
    }
  }, [
    bumpUnreadCount,
    hydrateUnreadCount,
    incrementUnread,
    navigate,
    prependInboxItem,
    setUnreadCount,
  ])
}
