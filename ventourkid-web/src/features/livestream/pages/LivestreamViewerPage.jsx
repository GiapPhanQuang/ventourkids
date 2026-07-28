import { Box, Breadcrumbs, Button, CircularProgress, Grid, Link, Stack, Typography, Paper } from '@mui/material'
import { useParams, useNavigate, useSearchParams, Link as RouterLink } from 'react-router-dom'
import ArrowBackOutlinedIcon from '@mui/icons-material/ArrowBackOutlined'
import VolumeOffOutlinedIcon from '@mui/icons-material/VolumeOffOutlined'
import VolumeUpOutlinedIcon from '@mui/icons-material/VolumeUpOutlined'
import { useState, useRef } from 'react'
import { toast } from 'sonner'

import { useLivestreamViewer } from '../hooks/useLivestreamViewer'
import { useAuthStore } from '../../auth/store/authStore'
import { getUserRole, hasAnyPermission, PERMISSIONS } from '../../auth/accessControl'
import VideoPlayer from '../components/VideoPlayer'
import ChatPanel from '../components/ChatPanel'
import SessionInfoCard from '../components/SessionInfoCard'
import NoConsentPlaceholder from '../components/NoConsentPlaceholder'
import { useQuery } from '@tanstack/react-query'
import { getLivestreamSession } from '../api/livestreamApi'
import PlayArrowOutlinedIcon from '@mui/icons-material/PlayArrowOutlined'
import PauseOutlinedIcon from '@mui/icons-material/PauseOutlined'

// ─── Mock session data ──────────────────────────────────────────────────────
const MOCK_SESSION = {
  tourName: 'Science Museum Discovery',
  guideName: 'Trần Văn B',
  startedAt: new Date(Date.now() - 12 * 60 * 1000).toISOString(),
  viewerCount: 42,
  status: 'LIVE',
}

/**
 * LivestreamViewerPage — W-LS-02
 * Trang xem Livestream đầy đủ cho Admin, Tour Manager, Parent (có consent)
 * Route: /tours/:tourId/livestream
 * Spec: KTBMS-MEDIA-UI-001 §6.2
 */
export default function LivestreamViewerPage() {
  const { tourId } = useParams()
  const [searchParams] = useSearchParams()
  const sessionId = searchParams.get('sessionId') || undefined
  const navigate = useNavigate()
  const user = useAuthStore((state) => state.user)
  const role = getUserRole(user)

  const [muted, setMuted] = useState(false)
  const [isPaused, setIsPaused] = useState(false)
  const [localMessages, setLocalMessages] = useState([])

  const {
    tokenQuery,
    interactionsQuery,
    sendChatMutation,
    sendReactionMutation,
    stopStreamMutation,
  } = useLivestreamViewer(tourId, user, role, sessionId)

  // Role-based access
  const canStop = hasAnyPermission(user, [PERMISSIONS.LIVESTREAM_MANAGE])
  // Fetch session info thật từ API
  const sessionQuery = useQuery({
    queryKey: ['livestream', 'session', tourId],
    queryFn: () => getLivestreamSession(tourId),
    enabled: !!tourId,
    staleTime: 0,
    gcTime: 0,
    retry: 1,
  })

  // Session info: ưu tiên data thật từ API, fallback mock
  const session = sessionQuery.data?.data ?? MOCK_SESSION

  const isNoConsent = tokenQuery.error?.response?.status === 403
  const isEnded = session?.status === 'ENDED'

  // Determine video player status
  const videoStatus = tokenQuery.isLoading
    ? 'connecting'
    : isEnded
    ? 'ended'
    : tokenQuery.isError && isNoConsent
    ? 'no_consent'
    : tokenQuery.isError
    ? 'error'
    : 'live'

  const canSendChat = videoStatus === 'live'



  // Messages: API (DESC) + local (DESC), deduplicated
  const apiMessages = (interactionsQuery.data ?? []).map(m => ({
    ...m,
    senderName: m.senderRole === 'TOUR_GUIDE' && session?.guideName ? session.guideName : m.senderName,
    isMine: m.senderName === (user?.fullName || user?.name || 'Khán giả'), // Fallback check if needed
  }))
  const mergedMessages = [...localMessages, ...apiMessages]
  const messages = Array.from(new Map(mergedMessages.map((m) => [m.id, m])).values())

  const chatPanelRef = useRef(null)
  const sendDataRef = useRef(null)

  function handleReceiveData(msg) {
    const payloadStr = new TextDecoder().decode(msg.payload)
    try {
      const data = JSON.parse(payloadStr)
      if (data.type === 'CHAT') {
        const enrichedData = {
          ...data,
          id: data.id || `remote-${Date.now()}-${Math.random()}`,
          timeLabel: data.timeLabel || new Date(data.timestamp || Date.now()).toLocaleTimeString('vi-VN', { hour: '2-digit', minute: '2-digit' }),
          // Nếu người gửi là Guide, đồng nhất tên theo thông tin session (nếu có)
          senderName: data.senderRole === 'TOUR_GUIDE' && session.guideName ? session.guideName : data.senderName,
          isMine: false,
        }
        setLocalMessages((prev) => {
          if (prev.some(m => m.id === enrichedData.id)) return prev
          return [enrichedData, ...prev]
        })
      } else if (data.type === 'REACTION') {
        chatPanelRef.current?.triggerReaction(data.payload)
      }
    } catch (e) {
      console.error('Lỗi parse data channel:', e)
    }
  }



  // ── Handlers ───────────────────────────────────────────────────────────────
  function handleSendChat(text) {
    if (!tourId) return
    sendChatMutation.mutate(text, {
      onError: () => toast.error('Không thể gửi tin nhắn. Vui lòng thử lại.'),
    })

    const messageObj = {
      id: `local-${Date.now()}`,
      senderName: user?.fullName || user?.name || 'Khán giả',
      senderRole: role,
      payload: text,
      type: 'CHAT',
      timeLabel: new Date().toLocaleTimeString('vi-VN', { hour: '2-digit', minute: '2-digit' }),
      isMine: true,
    }

    if (sendDataRef.current) {
      sendDataRef.current(new TextEncoder().encode(JSON.stringify(messageObj)), { reliable: true })
    }

    // Optimistic update
    setLocalMessages((prev) => [messageObj, ...prev])
  }

  function handleSendReaction(reactionKey) {
    if (!tourId) return
    sendReactionMutation.mutate(reactionKey)
    
    // Find emoji
    const emojiMap = {
      heart: '❤️', wow: '😮', clap: '👏', smile: '😄', thumbup: '👍'
    }
    const emoji = emojiMap[reactionKey] || '👍'

    chatPanelRef.current?.triggerReaction(emoji)

    const messageObj = {
      id: `local-${Date.now()}`,
      senderName: user?.fullName || user?.name || 'Khán giả',
      senderRole: role,
      payload: emoji,
      type: 'REACTION',
      timeLabel: new Date().toLocaleTimeString('vi-VN', { hour: '2-digit', minute: '2-digit' }),
    }

    if (sendDataRef.current) {
      sendDataRef.current(new TextEncoder().encode(JSON.stringify(messageObj)), { reliable: true })
    }
  }

  function handleStop() {
    stopStreamMutation.mutate(undefined, {
      onSuccess: () => {
        toast.success('Đã dừng livestream thành công.')
        navigate('/operations/live')
      },
      onError: () => toast.error('Không thể dừng stream. Vui lòng thử lại.'),
    })
  }

  // ── No Consent Screen ──────────────────────────────────────────────────────
  if (isNoConsent) {
    return (
      <Box>
        <Breadcrumbs sx={{ mb: 3 }}>
          <Link component={RouterLink} to="/dashboard" underline="hover" sx={{ fontSize: 13 }}>Dashboard</Link>
          <Link component={RouterLink} to="/operations/live" underline="hover" sx={{ fontSize: 13 }}>Livestream</Link>
          <Typography sx={{ fontSize: 13 }}>Phiên phát</Typography>
        </Breadcrumbs>
        <NoConsentPlaceholder />
      </Box>
    )
  }

  // ── Main Layout ────────────────────────────────────────────────────────────
  return (
    <Box>
      {/* ── Breadcrumb ──────────────────────────────────────────────────────── */}
      <Stack direction="row" sx={{ alignItems: 'center', gap: 1, mb: 2 }}>
        <Button
          aria-label="Quay lại"
          onClick={() => navigate(-1)}
          size="small"
          startIcon={<ArrowBackOutlinedIcon />}
          sx={{ color: 'text.secondary', minWidth: 0, px: 1 }}
        >
          Quay lại
        </Button>
        <Breadcrumbs sx={{ flex: 1 }}>
          <Link component={RouterLink} to="/dashboard" underline="hover" sx={{ fontSize: 13 }}>
            Dashboard
          </Link>
          <Link component={RouterLink} to="/operations/live" underline="hover" sx={{ fontSize: 13 }}>
            Livestream
          </Link>
          <Typography color="text.primary" sx={{ fontSize: 13, fontWeight: 600 }}>
            {session.tourName} — Livestream
          </Typography>
        </Breadcrumbs>

        <Button
          aria-label={isPaused ? 'Tiếp tục xem' : 'Tạm dừng'}
          onClick={() => setIsPaused((p) => !p)}
          size="small"
          startIcon={isPaused ? <PlayArrowOutlinedIcon /> : <PauseOutlinedIcon />}
          variant="outlined"
          sx={{ flexShrink: 0, fontSize: 12 }}
        >
          {isPaused ? 'Tiếp tục' : 'Tạm dừng'}
        </Button>

        {/* Mute toggle */}
        <Button
          aria-label={muted ? 'Bật âm thanh' : 'Tắt âm thanh'}
          onClick={() => setMuted((m) => !m)}
          size="small"
          startIcon={muted ? <VolumeOffOutlinedIcon /> : <VolumeUpOutlinedIcon />}
          variant="outlined"
          sx={{ flexShrink: 0, fontSize: 12 }}
        >
          {muted ? 'Đã tắt tiếng' : 'Bật tiếng'}
        </Button>
      </Stack>

      {/* ── Main Grid: Video | Session Info + Chat ───────────────────────────── */}
      <Grid container spacing={2.5} sx={{ height: { lg: 'calc(100vh - 200px)' } }}>
        {/* Left: Video (max 900px 16:9) */}
        <Grid
          size={{ xs: 12, lg: 8 }}
          sx={{ display: 'flex', flexDirection: 'column', gap: 2 }}
        >
          {/* Loading overlay */}
          {tokenQuery.isLoading && (
            <Box
              sx={{
                alignItems: 'center',
                aspectRatio: '16/9',
                bgcolor: '#0A0E1A',
                borderRadius: 2,
                display: 'flex',
                flexDirection: 'column',
                gap: 1.5,
                justifyContent: 'center',
              }}
            >
              <CircularProgress sx={{ color: '#4299E1' }} />
              <Typography sx={{ color: 'rgba(255,255,255,0.6)', fontSize: 13 }}>
                Đang xác thực quyền xem…
              </Typography>
            </Box>
          )}

          {!tokenQuery.isLoading && (
            <VideoPlayer
              guideName={session.guideName}
              muted={muted}
              isPaused={isPaused}
              onToggleMute={() => setMuted((m) => !m)}
              startedAt={session.startedAt}
              status={videoStatus}
              token={tokenQuery.data?.token}
              wsUrl={tokenQuery.data?.wsUrl}
              tourName={session.tourName}
              thumbnailUrl={session.thumbnailUrl}
              viewerCount={session.viewerCount}
              onReceiveData={handleReceiveData}
              sendDataRef={sendDataRef}
              onViewReplay={() => navigate(`/tours/${tourId}/livestream/history`)}
            />
          )}
        </Grid>

        {/* Right: Session Info + Chat */}
        <Grid
          size={{ xs: 12, lg: 4 }}
          sx={{
            display: 'flex',
            flexDirection: 'column',
            gap: 2,
            height: { lg: '100%' },
            minHeight: { xs: 500, lg: 0 },
          }}
        >
          {/* Session Info Card */}
          <Box sx={{ flexShrink: 0 }}>
            <SessionInfoCard
              canStop={canStop}
              onStop={handleStop}
              session={session}
              stopping={stopStreamMutation.isPending}
            />
          </Box>

          {/* Chat Panel — chiếm phần còn lại */}
          <Paper
            elevation={0}
            sx={{ border: '1px solid', borderColor: 'divider', borderRadius: 2, flex: 1, minHeight: 0, overflow: 'hidden' }}
          >
            <ChatPanel
              ref={chatPanelRef}
              canSend={canSendChat}
              messages={messages}
              onSendChat={handleSendChat}
              onSendReaction={handleSendReaction}
            />
          </Paper>
        </Grid>
      </Grid>
    </Box>
  )
}
