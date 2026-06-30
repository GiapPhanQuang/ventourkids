import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import dayjs from 'dayjs'
import {
  getViewerToken,
  getLivestreamInteractions,
  sendInteraction,
  stopLivestream,
} from '../api/livestreamApi'

/**
 * useLivestreamViewer — Hook cho W-LS-02: Viewer Watch Screen
 *
 * Trả về:
 * - tokenQuery: { data: { token }, isLoading, isError, error }
 * - interactionsQuery: { data: messages[], isLoading }
 * - sendChatMutation: gửi chat
 * - sendReactionMutation: gửi reaction
 * - stopStreamMutation: admin stop stream
 *
 * @param {string} tourId
 */
export function useLivestreamViewer(tourId, user, role) {
  const queryClient = useQueryClient()

  // Lấy subscriber token để connect LiveKit
  const tokenQuery = useQuery({
    queryKey: ['livestream', 'viewerToken', tourId],
    queryFn: () => getViewerToken(tourId),
    enabled: !!tourId,
    retry: 1,
    staleTime: 0,
    gcTime: 0,
  })

  // Extract sessionId from the resolved token data
  const sessionId = tokenQuery.data?.sessionId

  // Poll interactions mỗi 3 giây per spec §9 API Binding Map
  const interactionsQuery = useQuery({
    queryKey: ['livestream', 'interactions', sessionId],
    queryFn: async () => {
      const data = await getLivestreamInteractions(sessionId)
      // Map ra format dùng trong ChatPanel
      return (data ?? []).map((item) => ({
        id: item.id,
        senderName: item.senderName ?? 'Ẩn danh',
        senderRole: item.senderRole ?? 'PARENT',
        payload: item.payload,
        type: item.type,
        timeLabel: dayjs(item.createdAt).format('HH:mm'),
      }))
    },
    enabled: !!sessionId,
    refetchInterval: false,
    staleTime: Infinity,
    placeholderData: [],
  })

  const sendChatMutation = useMutation({
    mutationFn: (text) => {
      const senderName = user?.fullName || user?.name || 'Ẩn danh'
      const senderRole = role || 'PARENT'
      return sendInteraction(sessionId, 'CHAT', text, senderName, senderRole)
    },
    // Không cần invalidateQueries vì đã dùng DataChannel để update UI real-time
  })

  const sendReactionMutation = useMutation({
    mutationFn: (reactionKey) => sendInteraction(sessionId, 'REACTION', reactionKey),
  })

  const stopStreamMutation = useMutation({
    mutationFn: () => stopLivestream(tourId),
    onSuccess: () => {
      queryClient.invalidateQueries({ queryKey: ['livestream', 'active'] })
      queryClient.invalidateQueries({ queryKey: ['livestream', 'viewerToken', tourId] })
    },
  })

  return {
    tokenQuery,
    interactionsQuery,
    sendChatMutation,
    sendReactionMutation,
    stopStreamMutation,
  }
}
