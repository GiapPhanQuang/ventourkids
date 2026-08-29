/**
 * SSE client for in-app notification push (cookie auth via Vite /api proxy).
 */

import { env } from '../../../core/config/env'
import { getAppLanguage } from '../../../shared/i18n/languageStore'

function resolveApiUrl(path) {
  const base = String(env.apiBaseUrl || '/api').replace(/\/$/, '')
  const suffix = path.startsWith('/') ? path : `/${path}`
  if (base.startsWith('http://') || base.startsWith('https://')) {
    return `${base}${suffix}`
  }
  const origin = typeof window === 'undefined' ? '' : window.location.origin
  const relative = base.startsWith('/') ? base : `/${base}`
  return `${origin}${relative}${suffix}`
}

export function resolveNotificationStreamUrl() {
  return resolveApiUrl('/v1/notifications/stream')
}

/**
 * Accept both the backend envelope and a wrapped `{ payload: ... }` frame.
 */
export function normalizeNotificationStreamMessage(body) {
  if (!body || typeof body !== 'object') return body
  const inner = body.payload && typeof body.payload === 'object'
    && (body.payload.type || body.payload.notification || body.payload.eventType)
    ? body.payload
    : body
  const rawType = String(inner.type || inner.eventType || '').toUpperCase()
  const type = rawType === 'CREATED' || rawType === 'NOTIFICATION_CREATED'
    ? 'NOTIFICATION_CREATED'
    : rawType === 'UNREAD' || rawType === 'UNREAD_COUNT'
      ? 'UNREAD_COUNT'
      : rawType === 'CONNECT' || rawType === 'CONNECTED'
        ? 'CONNECTED'
        : inner.type
  const notification = inner.notification
    ?? inner.data
    ?? (inner.recipientId || inner.payload ? inner : null)
  return {
    ...inner,
    type,
    notification: notification && typeof notification === 'object' ? notification : inner.notification,
    unreadCount: inner.unreadCount ?? inner.unread_count,
  }
}

function resolveAuthRefreshUrl() {
  return resolveApiUrl('/v1/auth/refresh')
}

async function refreshNotificationSession() {
  const response = await fetch(resolveAuthRefreshUrl(), {
    method: 'POST',
    credentials: 'include',
    headers: { 'Accept-Language': getAppLanguage() },
  })
  if (!response.ok) {
    throw new Error('Notification stream session refresh failed')
  }
  window.dispatchEvent(new Event('auth:session-refreshed'))
}

/**
 * Connects to the notification SSE stream.
 * @param {(message: object) => void} onMessage
 * @returns {{ disconnect: () => void }}
 */
export function connectNotificationStream(onMessage) {
  let closed = false
  let source = null
  let reconnectTimer = null
  let attempt = 0

  const clearReconnect = () => {
    if (reconnectTimer != null) {
      window.clearTimeout(reconnectTimer)
      reconnectTimer = null
    }
  }

  const handlePayload = (raw) => {
    try {
      const body = typeof raw === 'string' ? JSON.parse(raw) : raw
      onMessage?.(normalizeNotificationStreamMessage(body))
    } catch {
      // ignore malformed frames
    }
  }

  const reconnect = async () => {
    try {
      await refreshNotificationSession()
      attempt = 0
    } catch {
      closed = true
      return
    }

    if (closed) return
    const delay = Math.min(30_000, 1000 * (2 ** Math.min(attempt, 4)))
    attempt += 1
    reconnectTimer = window.setTimeout(connect, delay)
  }

  const connect = () => {
    if (closed) return
    clearReconnect()
    if (source) {
      try {
        source.close()
      } catch {
        // ignore
      }
    }

    source = new EventSource(resolveNotificationStreamUrl(), { withCredentials: true })

    source.addEventListener('notification', (event) => {
      handlePayload(event.data)
    })

    source.onmessage = (event) => {
      handlePayload(event.data)
    }

    source.onopen = () => {
      attempt = 0
    }

    source.onerror = () => {
      if (closed || !source) return
      // Browser auto-retries while CONNECTING; only schedule when fully CLOSED (e.g. 401).
      if (source.readyState !== EventSource.CLOSED) {
        return
      }
      try {
        source.close()
      } catch {
        // ignore
      }
      source = null
      void reconnect()
    }
  }

  connect()

  return {
    disconnect: () => {
      closed = true
      clearReconnect()
      if (source) {
        try {
          source.close()
        } catch {
          // ignore
        }
        source = null
      }
    },
  }
}
