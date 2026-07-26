import { useQuery } from '@tanstack/react-query'
import { getParentActiveLivestreams } from '../api/livestreamApi'

/**
 * Danh sách livestream đang LIVE mà parent hiện tại được phép xem.
 */
export function useParentActiveLivestreams({ enabled = true } = {}) {
  return useQuery({
    queryKey: ['livestream', 'parent', 'active'],
    queryFn: () => getParentActiveLivestreams(),
    enabled,
    staleTime: 15 * 1000,
    refetchInterval: 30 * 1000,
    retry: 1,
  })
}
