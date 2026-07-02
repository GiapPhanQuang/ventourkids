import { useQuery } from '@tanstack/react-query'
import { getActiveLivestreamSessions } from '../api/livestreamApi'

/**
 * useLivestreamSessions — Query danh sách livestream đang LIVE
 * Dùng cho W-LS-01: Live Operations Panel
 * Auto-refetch mỗi 15 giây để cập nhật real-time
 */
export function useLivestreamSessions() {
  return useQuery({
    queryKey: ['livestream', 'active'],
    queryFn: getActiveLivestreamSessions,
    refetchInterval: 15_000,    // poll mỗi 15 giây
    staleTime: 10_000,
    // Fallback data khi chưa có API
    placeholderData: [],
  })
}
