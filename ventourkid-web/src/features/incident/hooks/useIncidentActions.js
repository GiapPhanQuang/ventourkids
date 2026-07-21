import { useMutation, useQueryClient } from '@tanstack/react-query'
import {
  acknowledgeIncident,
  escalateIncident,
  resolveIncident,
} from '../api/incidentApi'

/**
 * useIncidentActions — Mutations for Tour Manager incident management.
 *
 * - acknowledge  → UC-INC-03
 * - escalate     → UC-INC-04
 * - resolve      → UC-INC-05
 *
 * After each mutation succeeds, both the list and the detail cache are
 * invalidated so they refetch automatically.
 */
export function useIncidentActions() {
  const queryClient = useQueryClient()

  const invalidate = (incidentId) => {
    queryClient.invalidateQueries({ queryKey: ['incidents', 'management'] })
    queryClient.invalidateQueries({
      queryKey: ['incidents', 'detail', incidentId],
    })
  }

  const acknowledge = useMutation({
    mutationFn: (incidentId) => acknowledgeIncident(incidentId),
    onSuccess: (_, incidentId) => invalidate(incidentId),
  })

  const escalate = useMutation({
    mutationFn: ({ incidentId, payload }) =>
      escalateIncident(incidentId, payload),
    onSuccess: (_, { incidentId }) => invalidate(incidentId),
  })

  const resolve = useMutation({
    mutationFn: ({ incidentId, payload }) =>
      resolveIncident(incidentId, payload),
    onSuccess: (_, { incidentId }) => invalidate(incidentId),
  })

  return { acknowledge, escalate, resolve }
}
