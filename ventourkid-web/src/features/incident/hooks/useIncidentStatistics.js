import { useQuery } from '@tanstack/react-query'
import { getIncidentStatistics } from '../api/incidentApi'

/**
 * useIncidentStatistics — Fetch aggregated incident statistics.
 *
 * Used by W-INC-03: Incident Statistics Page (UC-INC-06).
 *
 * @param {string|null} tourId - Optional filter to a specific tour
 */
export function useIncidentStatistics(tourId = null) {
  return useQuery({
    queryKey: ['incidents', 'statistics', tourId],
    queryFn: () => getIncidentStatistics(tourId),
    staleTime: 60_000,      // Stats don't need real-time updates
    placeholderData: {
      totalIncidents: 0,
      countByStatus: {},
      countBySeverity: {},
      countByType: {},
      avgResolutionMinutes: 0,
    },
  })
}
