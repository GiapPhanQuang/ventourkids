import { useQuery } from '@tanstack/react-query'
import { getReplaySessions } from '../api/livestreamApi'

/**
 * useReplaySessions — Hook lấy danh sách phiên livestream đã kết thúc (VOD)
 *
 * Dùng cho W-LS-03: ReplayHistoryPage
 *
 * @param {string} tourId - UUID của tour
 */
export function useReplaySessions(tourId) {
  return useQuery({
    queryKey: ['livestream', 'replays', tourId],
    queryFn: () => getReplaySessions(tourId),
    enabled: !!tourId,
    staleTime: 60_000, // 1 phút — danh sách ít thay đổi
    select: (data) => Array.isArray(data) ? data : [],
  })
}
