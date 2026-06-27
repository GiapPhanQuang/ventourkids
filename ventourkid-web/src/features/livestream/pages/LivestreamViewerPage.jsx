import { Box, Breadcrumbs, Button, CircularProgress, Grid, Link, Stack, Typography } from '@mui/material'
import { useParams, useNavigate, Link as RouterLink } from 'react-router-dom'
import ArrowBackOutlinedIcon from '@mui/icons-material/ArrowBackOutlined'
import VolumeOffOutlinedIcon from '@mui/icons-material/VolumeOffOutlined'
import VolumeUpOutlinedIcon from '@mui/icons-material/VolumeUpOutlined'
import { useState } from 'react'
import { toast } from 'sonner'

import { useLivestreamViewer } from '../hooks/useLivestreamViewer'
import { useAuthStore } from '../../auth/store/authStore'
import { getUserRole, USER_ROLES } from '../../auth/accessControl'
import VideoPlayer from '../components/VideoPlayer'
import ChatPanel from '../components/ChatPanel'
import SessionInfoCard from '../components/SessionInfoCard'
import NoConsentPlaceholder from '../components/NoConsentPlaceholder'

// ─── Mock session data ──────────────────────────────────────────────────────
const MOCK_SESSION = {
  tourName: 'Science Museum Discovery',
  guideName: 'Trần Văn B',
  startedAt: new Date(Date.now() - 12 * 60 * 1000).toISOString(),
  viewerCount: 42,
  status: 'LIVE',
}

const MOCK_MESSAGES = [
  {
    id: '1',
    senderName: 'Phụ huynh Nguyễn',
    senderRole: 'PARENT',
    payload: 'Lịch về mấy giờ vậy ạ?',
    type: 'CHAT',
    timeLabel: '14:30',
  },
  {
    id: '2',
    senderName: 'Trần Văn B',
    senderRole: 'TOUR_GUIDE',
    payload: 'Dạ 16:30 ạ, xe sẽ đón các bạn đúng giờ.',
    type: 'CHAT',
    timeLabel: '14:31',
  },
  {
    id: '3',
    senderName: 'Phụ huynh Trần',
    senderRole: 'PARENT',
    payload: 'Cảm ơn anh! Các bạn trông vui quá 😄',
    type: 'CHAT',
    timeLabel: '14:32',
  },
  {
    id: '4',
    senderName: 'Phụ huynh Lê',
    senderRole: 'PARENT',
    payload: 'Con tôi đang ở đâu không anh?',
    type: 'CHAT',
    timeLabel: '14:33',
  },
  {
    id: '5',
    senderName: 'Trần Văn B',
    senderRole: 'TOUR_GUIDE',
    payload: 'Nhóm Alpha đang ở khu triển lãm tầng 2 ạ!',
    type: 'CHAT',
    timeLabel: '14:34',
  },
]

/**
 * LivestreamViewerPage — W-LS-02
 * Trang xem Livestream đầy đủ cho Admin, Tour Manager, Parent (có consent)
 * Route: /tours/:tourId/livestream
 * Spec: KTBMS-MEDIA-UI-001 §6.2
 */
export default function LivestreamViewerPage() {
  const { tourId } = useParams()
  const navigate = useNavigate()
  const user = useAuthStore((state) => state.user)
  const role = getUserRole(user)

  const [muted, setMuted] = useState(false)
  const [localMessages, setLocalMessages] = useState(MOCK_MESSAGES)

  const {
    tokenQuery,
    interactionsQuery,
    sendChatMutation,
    sendReactionMutation,
    stopStreamMutation,
  } = useLivestreamViewer(tourId)

  // Role-based access
  const canStop = [USER_ROLES.ADMIN, USER_ROLES.TOUR_MANAGER].includes(role)
  const isNoConsent = tokenQuery.error?.response?.status === 403

  // Determine video player status
  const videoStatus = tokenQuery.isLoading
    ? 'connecting'
    : tokenQuery.isError && isNoConsent
    ? 'no_consent'
    : tokenQuery.isError
    ? 'error'
    : 'live'

  // Messages: ưu tiên API, fallback mock
  const messages =
    interactionsQuery.data?.length > 0
      ? interactionsQuery.data
      : localMessages

  // Session info: ưu tiên data thật, fallback mock
  const session = MOCK_SESSION

  // ── Handlers ───────────────────────────────────────────────────────────────
  function handleSendChat(text) {
    if (!tourId) return
    sendChatMutation.mutate(text, {
      onError: () => toast.error('Không thể gửi tin nhắn. Vui lòng thử lại.'),
    })
    // Optimistic update với mock
    setLocalMessages((prev) => [
      ...prev,
      {
        id: `local-${Date.now()}`,
        senderName: user?.name ?? 'Bạn',
        senderRole: role,
        payload: text,
        type: 'CHAT',
        timeLabel: new Date().toLocaleTimeString('vi-VN', { hour: '2-digit', minute: '2-digit' }),
      },
    ])
  }

  function handleSendReaction(reactionKey) {
    if (!tourId) return
    sendReactionMutation.mutate(reactionKey)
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
          <Link component={RouterLink} to="/tours" underline="hover" sx={{ fontSize: 13 }}>Tours</Link>
          <Typography sx={{ fontSize: 13 }}>Livestream</Typography>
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
          <Link component={RouterLink} to="/tours" underline="hover" sx={{ fontSize: 13 }}>
            Tours
          </Link>
          <Typography color="text.primary" sx={{ fontSize: 13, fontWeight: 600 }}>
            {session.tourName} — Livestream
          </Typography>
        </Breadcrumbs>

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
              onToggleMute={() => setMuted((m) => !m)}
              startedAt={session.startedAt}
              status={videoStatus}
              tourName={session.tourName}
              viewerCount={session.viewerCount}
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
          <Box sx={{ flex: 1, minHeight: 300, overflow: 'hidden', borderRadius: 2, border: '1px solid', borderColor: 'divider' }}>
            <ChatPanel
              canSend
              messages={messages}
              onSendChat={handleSendChat}
              onSendReaction={handleSendReaction}
              showReactions
            />
          </Box>
        </Grid>
      </Grid>
    </Box>
  )
}
