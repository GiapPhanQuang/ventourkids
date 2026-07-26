import { useQuery } from '@tanstack/react-query'
import { getReplayPresignedUrl } from '../api/livestreamApi'

/** Presigned URL có thời hạn 2 giờ — refresh trước 10 phút khi hết hạn */
const PRESIGNED_URL_TTL_MS = 90 * 60 * 1000 // 90 phút

/**
 * useReplayPlayer — Hook lấy presigned S3 URL để phát video replay
 *
 * Dùng cho W-LS-04: ReplayPlayerPage
 *
 * Trả về:
 * - data: { presignedUrl, expiresAt, title, startedAt, endedAt, durationSeconds }
 * - isLoading, isError, error
 * - refetch: hàm để thủ công lấy lại URL khi hết hạn
 *
 * @param {string} sessionId - UUID của phiên cần phát
 */
export function useReplayPlayer(sessionId) {
  return useQuery({
    queryKey: ['livestream', 'replayUrl', sessionId],
    queryFn: () => getReplayPresignedUrl(sessionId),
    enabled: !!sessionId,
    staleTime: PRESIGNED_URL_TTL_MS,
    gcTime: PRESIGNED_URL_TTL_MS + 5 * 60 * 1000, // keep 5 phút sau stale
    retry: 2,
  })
}
