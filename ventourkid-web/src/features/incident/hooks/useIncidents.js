import { useQuery } from '@tanstack/react-query'
import { getManagementIncidents } from '../api/incidentApi'

/**
 * useIncidents — Fetch management incident list with optional filters.
 *
 * Used by W-INC-01: Incident List Page (UC-INC-03, UC-INC-04, UC-INC-05)
 * Auto-refetch every 30 seconds to catch new field reports in near real-time.
 *
 * @param {Object} filters - { tourId, status }
 */
export function useIncidents(filters = {}) {
  return useQuery({
    queryKey: ['incidents', 'management', filters],
    queryFn: () => getManagementIncidents(filters),
    refetchInterval: 30_000,
    staleTime: 15_000,
    placeholderData: [],
  })
}
