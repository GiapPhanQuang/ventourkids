import { useCallback, useEffect, useRef, useState } from 'react'

import { env } from '../../../core/config/env'
import { trackingApi } from '../api/trackingApi'
import { locationKey } from '../utils/trackerState'

const FALLBACK_POLL_MS = 15_000
const MAX_RECONNECT_MS = 60_000

function unwrap(response) {
  return response?.data?.data ?? response?.data ?? null
}

function prependRecentFix(existing = [], value) {
  if (Array.isArray(value.recentPositions) && value.recentPositions.length) {
    return value.recentPositions.slice(0, 5)
  }
  if (value.latitude == null || value.longitude == null) return existing.slice(0, 5)
  const incoming = {
    latitude: value.latitude,
    longitude: value.longitude,
    accuracyMeters: value.accuracyMeters,
    recordedAt: value.recordedAt,
  }
  const rest = existing.filter((point) => point.recordedAt !== incoming.recordedAt)
  return [incoming, ...rest].slice(0, 5)
}

function upsertBy(items, value, key = 'operationVehicleId') {
  if (key === 'id') {
    if (!value?.id) return items
    const index = items.findIndex((item) => item.id === value.id)
    if (index < 0) return [...items, value]
    const next = [...items]
    next[index] = { ...items[index], ...value }
    return next
  }

  const nextKey = locationKey(value)
  if (!nextKey) return items
  const index = items.findIndex((item) => locationKey(item) === nextKey
    || (value.operationVehicleId && item.operationVehicleId === value.operationVehicleId)
    || (value.tourGuideId && item.tourGuideId === value.tourGuideId))
  if (index < 0) {
    return [...items, {
      ...value,
      freshness: value.freshness || 'LIVE',
      recentPositions: prependRecentFix([], value),
    }]
  }
  const next = [...items]
  next[index] = {
    ...items[index],
    ...value,
    freshness: value.freshness || 'LIVE',
    recentPositions: prependRecentFix(items[index].recentPositions, value),
  }
  return next
}

function streamUrl(ticket, lastEventId) {
  const base = String(env.apiBaseUrl || '/api').replace(/\/$/, '')
  const url = new URL(`${base}/v1/tracking/stream`, window.location.origin)
  url.searchParams.set('ticket', ticket)
  if (lastEventId) url.searchParams.set('lastEventId', lastEventId)
  return url.toString()
}

export function useTracking(operationPlanId) {
  const [snapshot, setSnapshot] = useState({
    locations: [],
    checkpoints: [],
    activeAlerts: [],
    generatedAt: null,
    operationStatus: null,
  })
  const [loading, setLoading] = useState(false)
  const [error, setError] = useState(null)
  const [connectionState, setConnectionState] = useState('IDLE')
  const lastEventIdRef = useRef('')
  const reconnectAttemptRef = useRef(0)

  const fetchSnapshot = useCallback(async ({ silent = false, shouldApply = () => true } = {}) => {
    if (!operationPlanId) return null
    if (!silent && shouldApply()) setLoading(true)
    try {
      const next = unwrap(await trackingApi.getSnapshot(operationPlanId))
      if (!shouldApply()) return null
      if (next) {
        setSnapshot({
          locations: next.locations ?? [],
          checkpoints: next.checkpoints ?? [],
          activeAlerts: next.activeAlerts ?? [],
          generatedAt: next.generatedAt ?? null,
          operationStatus: next.operationStatus ?? null,
        })
      }
      setError(null)
      return next
    } catch (reason) {
      if (shouldApply()) setError(reason?.message || 'Không thể tải dữ liệu theo dõi.')
      return null
    } finally {
      if (!silent && shouldApply()) setLoading(false)
    }
  }, [operationPlanId])

  useEffect(() => {
    const lifecycle = {
      disposed: false,
      source: null,
      pollTimer: null,
      reconnectTimer: null,
      bootstrapTimer: null,
    }
    lastEventIdRef.current = ''
    reconnectAttemptRef.current = 0
    const fetchCurrentSnapshot = (options = {}) => fetchSnapshot({
      ...options,
      shouldApply: () => !lifecycle.disposed,
    })

    const clearPoll = () => {
      window.clearTimeout(lifecycle.pollTimer)
      lifecycle.pollTimer = null
    }

    const poll = async () => {
      if (lifecycle.disposed || lifecycle.source?.readyState === EventSource.OPEN) return
      await fetchCurrentSnapshot({ silent: true })
      if (!lifecycle.disposed && lifecycle.source?.readyState !== EventSource.OPEN) {
        lifecycle.pollTimer = window.setTimeout(poll, FALLBACK_POLL_MS)
      }
    }

    const startPolling = () => {
      if (!lifecycle.pollTimer) lifecycle.pollTimer = window.setTimeout(poll, 0)
    }

    const applyEvent = (eventType, event) => {
      if (event.lastEventId && event.lastEventId !== '0') lastEventIdRef.current = event.lastEventId
      let value
      try {
        value = JSON.parse(event.data)
      } catch {
        return
      }
      if (eventType === 'location.updated') {
        setSnapshot((current) => ({ ...current, locations: upsertBy(current.locations, value) }))
      } else if (eventType === 'checkpoint.updated') {
        setSnapshot((current) => ({
          ...current,
          checkpoints: current.checkpoints.map((item) => item.id === value.checkpointId
            ? {
                ...item,
                progressStatus: value.progressStatus ?? item.progressStatus,
                arrivedAt: value.arrivedAt ?? value.recordedAt ?? item.arrivedAt,
                candidate: value.candidate ?? item.candidate,
                candidateAt: value.recordedAt ?? item.candidateAt,
              }
            : item),
        }))
      } else if (eventType === 'alert.updated') {
        setSnapshot((current) => ({
          ...current,
          activeAlerts: ['RESOLVED', 'SUPPRESSED'].includes(value.status)
            ? current.activeAlerts.filter((item) => item.id !== value.id)
            : upsertBy(current.activeAlerts, value, 'id'),
        }))
      }
    }

    const connect = async () => {
      if (lifecycle.disposed) return
      setConnectionState(reconnectAttemptRef.current ? 'RECONNECTING' : 'CONNECTING')
      try {
        const ticket = unwrap(await trackingApi.createRealtimeTicket(operationPlanId))
        if (lifecycle.disposed) return
        const source = new EventSource(streamUrl(ticket.ticket, lastEventIdRef.current), { withCredentials: true })
        lifecycle.source = source

        source.addEventListener('stream.ready', () => {
          reconnectAttemptRef.current = 0
          clearPoll()
          setConnectionState('LIVE')
          setError(null)
        })
        for (const type of ['location.updated', 'device.state.changed', 'checkpoint.updated', 'alert.updated']) {
          source.addEventListener(type, (event) => applyEvent(type, event))
        }
        source.addEventListener('stream.reset', () => fetchCurrentSnapshot({ silent: true }))
        source.onerror = () => {
          source.close()
          if (lifecycle.source === source) lifecycle.source = null
          if (lifecycle.disposed) return
          setConnectionState('POLLING')
          startPolling()
          const delay = Math.min(MAX_RECONNECT_MS, 1_000 * (2 ** reconnectAttemptRef.current))
          reconnectAttemptRef.current += 1
          window.clearTimeout(lifecycle.reconnectTimer)
          lifecycle.reconnectTimer = window.setTimeout(connect, delay)
        }
      } catch (reason) {
        if (lifecycle.disposed) return
        setConnectionState('POLLING')
        setError(reason?.message || 'Kết nối realtime đang gián đoạn. Hệ thống đã chuyển sang polling.')
        startPolling()
        const delay = Math.min(MAX_RECONNECT_MS, 1_000 * (2 ** reconnectAttemptRef.current))
        reconnectAttemptRef.current += 1
        lifecycle.reconnectTimer = window.setTimeout(connect, delay)
      }
    }

    lifecycle.bootstrapTimer = window.setTimeout(() => {
      if (lifecycle.disposed) return
      setSnapshot({ locations: [], checkpoints: [], activeAlerts: [], generatedAt: null, operationStatus: null })
      if (!operationPlanId) {
        setConnectionState('IDLE')
        return
      }
      fetchCurrentSnapshot().finally(connect)
    }, 0)

    return () => {
      lifecycle.disposed = true
      lifecycle.source?.close()
      window.clearTimeout(lifecycle.pollTimer)
      window.clearTimeout(lifecycle.reconnectTimer)
      window.clearTimeout(lifecycle.bootstrapTimer)
    }
  }, [fetchSnapshot, operationPlanId])

  const refresh = useCallback(() => fetchSnapshot(), [fetchSnapshot])

  return { ...snapshot, loading, error, connectionState, refresh }
}
