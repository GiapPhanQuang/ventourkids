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
export function useLivestreamViewer(tourId) {
  const queryClient = useQueryClient()

  // Lấy subscriber token để connect LiveKit
  const tokenQuery = useQuery({
    queryKey: ['livestream', 'viewerToken', tourId],
    queryFn: () => getViewerToken(tourId),
    enabled: !!tourId,
    retry: 1,
    staleTime: 5 * 60_000,  // token valid 5 phút
  })

  // Poll interactions mỗi 3 giây per spec §9 API Binding Map
  const interactionsQuery = useQuery({
    queryKey: ['livestream', 'interactions', tourId],
    queryFn: async () => {
      const data = await getLivestreamInteractions(tourId)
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
    enabled: !!tourId,
    refetchInterval: 3_000,
    staleTime: 2_000,
    placeholderData: [],
  })

  const sendChatMutation = useMutation({
    mutationFn: (text) => sendInteraction(tourId, 'CHAT', text),
    onSuccess: () => {
      queryClient.invalidateQueries({ queryKey: ['livestream', 'interactions', tourId] })
    },
  })

  const sendReactionMutation = useMutation({
    mutationFn: (reactionKey) => sendInteraction(tourId, 'REACTION', reactionKey),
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
