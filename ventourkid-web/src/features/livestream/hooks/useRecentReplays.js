import { useQuery } from '@tanstack/react-query'
import { getRecentReplays } from '../api/livestreamApi'

export function useRecentReplays(limit = 10) {
  return useQuery({
    queryKey: ['livestreams', 'replays', 'recent', limit],
    queryFn: () => getRecentReplays(limit),
    staleTime: 60 * 1000 * 5, // 5 minutes
    retry: 1,
  })
}
