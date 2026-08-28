import { useEffect } from 'react'
import { useQuery, useQueryClient } from '@tanstack/react-query'
import { isIncidentNotification } from '../../notification/utils/incidentNotificationPayload'
import { getManagementIncidents } from '../api/incidentApi'

/**
 * useIncidents — Fetch management incident list with optional filters.
 *
 * Used by W-INC-01: Incident List Page (UC-INC-03, UC-INC-04, UC-INC-05)
 * Auto-refetch every 30 seconds, and immediately when an incident SSE arrives.
 *
 * @param {Object} filters - { tourId, status }
 */
export function useIncidents(filters = {}) {
  const queryClient = useQueryClient()

  useEffect(() => {
    const onCreated = (event) => {
      if (!isIncidentNotification(event.detail)) return
      void queryClient.invalidateQueries({ queryKey: ['incidents'] })
    }
    window.addEventListener('notifications-created', onCreated)
    return () => window.removeEventListener('notifications-created', onCreated)
  }, [queryClient])

  return useQuery({
    queryKey: ['incidents', 'management', filters],
    queryFn: () => getManagementIncidents(filters),
    refetchInterval: 30_000,
    staleTime: 15_000,
    placeholderData: [],
  })
}
