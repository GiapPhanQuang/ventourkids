import { useQuery } from '@tanstack/react-query'
import { getIncidentById } from '../api/incidentApi'

/**
 * useIncidentDetail — Fetch full detail of a single incident.
 *
 * Used by W-INC-02: Incident Detail Page.
 * Polls every 20 seconds while detail panel is open to reflect status changes
 * from field staff.
 *
 * @param {string|null} incidentId
 */
export function useIncidentDetail(incidentId) {
  return useQuery({
    queryKey: ['incidents', 'detail', incidentId],
    queryFn: () => getIncidentById(incidentId),
    enabled: !!incidentId,
    refetchInterval: 20_000,
    staleTime: 10_000,
  })
}
