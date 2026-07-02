import { useCallback, useEffect, useRef, useState } from 'react'
import { trackingApi } from '../api/trackingApi'

const POLL_INTERVAL_MS = 10_000 // 10 seconds as per ADR-011

function unwrap(response) {
  return response?.data?.data ?? response?.data ?? null
}

export function useTracking(operationPlanId) {
  const [locations, setLocations] = useState([])
  const [loading, setLoading] = useState(false)
  const [error, setError] = useState(null)
  const intervalRef = useRef(null)

  const fetchLocations = useCallback(async () => {
    if (!operationPlanId) return
    try {
      const response = await trackingApi.getVehicleLocation(operationPlanId)
      const data = unwrap(response)
      setLocations(Array.isArray(data) ? data : [])
      setError(null)
    } catch (err) {
      setError(err?.response?.data?.error?.message || err?.message || 'Failed to load locations')
    }
  }, [operationPlanId])

  const startPolling = useCallback(() => {
    setLoading(true)
    setError(null)
    fetchLocations().finally(() => setLoading(false))
    intervalRef.current = setInterval(fetchLocations, POLL_INTERVAL_MS)
  }, [fetchLocations])

  const stopPolling = useCallback(() => {
    if (intervalRef.current) {
      clearInterval(intervalRef.current)
      intervalRef.current = null
    }
  }, [])

  useEffect(() => {
    if (!operationPlanId) {
      stopPolling()
      setLocations([])
      return
    }
    startPolling()
    return stopPolling
  }, [operationPlanId, startPolling, stopPolling])

  const refresh = useCallback(() => {
    fetchLocations()
  }, [fetchLocations])

  return { locations, loading, error, refresh }
}
