/**
 * SSE client for in-app notification push (cookie auth via Vite /api proxy).
 */

import { getAppLanguage } from '../../../shared/i18n/languageStore'

export function resolveNotificationStreamUrl() {
  if (typeof window === 'undefined') {
    return '/api/v1/notifications/stream'
  }
  return `${window.location.origin}/api/v1/notifications/stream`
}

function resolveAuthRefreshUrl() {
  if (typeof window === 'undefined') {
    return '/api/v1/auth/refresh'
  }
  return `${window.location.origin}/api/v1/auth/refresh`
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
      onMessage?.(body)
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
