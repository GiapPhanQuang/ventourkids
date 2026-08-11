import { Box, Paper, Stack, Typography } from '@mui/material'
import { useNavigate } from 'react-router-dom'
import OndemandVideoOutlinedIcon from '@mui/icons-material/OndemandVideoOutlined'
import PlayCircleOutlineOutlinedIcon from '@mui/icons-material/PlayCircleOutlineOutlined'
import AccessTimeOutlinedIcon from '@mui/icons-material/AccessTimeOutlined'
import dayjs from 'dayjs'
import relativeTime from 'dayjs/plugin/relativeTime'
import 'dayjs/locale/vi'

dayjs.extend(relativeTime)
dayjs.locale('vi')

function formatDuration(seconds) {
  if (!seconds || seconds < 0) return '00:00'
  const h = Math.floor(seconds / 3600)
  const m = Math.floor((seconds % 3600) / 60)
  const s = seconds % 60
  if (h > 0) {
    return `${h}:${m.toString().padStart(2, '0')}:${s.toString().padStart(2, '0')}`
  }
  return `${m.toString().padStart(2, '0')}:${s.toString().padStart(2, '0')}`
}

export default function ReplayCard({ session, tourId }) {
  const navigate = useNavigate()

  const formattedDate = session.endedAt
    ? dayjs(session.endedAt).format('DD/MM/YYYY HH:mm')
    : '--'

  const relativeDate = session.endedAt ? dayjs(session.endedAt).fromNow() : ''

  const canWatch = session.hasRecording || session.recordingStatus === 'READY'
  const isProcessing = !canWatch && session.recordingStatus !== 'UNAVAILABLE'

  return (
    <Paper
      elevation={0}
      onClick={() => {
        if (canWatch) {
          navigate(`/tours/${tourId || session.tourId}/livestream/sessions/${session.id}/replay`)
        }
      }}
      sx={{
        border: '1px solid',
        borderColor: 'divider',
        borderRadius: 2,
        cursor: canWatch ? 'pointer' : 'default',
        display: 'flex',
        flexDirection: 'column',
        overflow: 'hidden',
        transition: 'all 0.2s ease',
        '&:hover': canWatch
          ? {
              borderColor: '#4299E1',
              boxShadow: '0 4px 20px rgba(66,153,225,0.15)',
              transform: 'translateY(-2px)',
            }
          : {},
      }}
    >
      {/* Thumbnail area */}
      <Box
        sx={{
          aspectRatio: '16/9',
          bgcolor: '#0A0E1A',
          display: 'flex',
          alignItems: 'center',
          justifyContent: 'center',
          position: 'relative',
          overflow: 'hidden',
        }}
      >
        {session.thumbnailUrl ? (
          <Box
            component="img"
            src={`data:image/jpeg;base64,${session.thumbnailUrl}`}
            alt="Thumbnail"
            sx={{
              width: '100%',
              height: '100%',
              objectFit: 'cover',
              filter: canWatch ? 'brightness(0.65)' : 'brightness(0.3) grayscale(0.6)',
            }}
          />
        ) : (
          <Box
            sx={{
              width: '100%',
              height: '100%',
              background: 'linear-gradient(135deg, #0A0E1A 0%, #1A2236 50%, #0D1B2A 100%)',
              display: 'flex',
              alignItems: 'center',
              justifyContent: 'center',
            }}
          >
            <OndemandVideoOutlinedIcon sx={{ color: 'rgba(255,255,255,0.15)', fontSize: 48 }} />
          </Box>
        )}

        {/* Play overlay */}
        {canWatch && (
          <Box
            sx={{
              position: 'absolute',
              inset: 0,
              display: 'flex',
              alignItems: 'center',
              justifyContent: 'center',
            }}
          >
            <Box
              sx={{
                bgcolor: 'rgba(66,153,225,0.85)',
                borderRadius: '50%',
                p: 1.5,
                transition: 'transform 0.2s ease',
                '&:hover': { transform: 'scale(1.1)' },
              }}
            >
              <PlayCircleOutlineOutlinedIcon sx={{ color: '#fff', fontSize: 32 }} />
            </Box>
          </Box>
        )}

        {/* Duration badge */}
        {session.durationSeconds > 0 && (
          <Box
            sx={{
              position: 'absolute',
              bottom: 8,
              right: 8,
              bgcolor: 'rgba(0,0,0,0.75)',
              borderRadius: 1,
              px: 1,
              py: 0.25,
            }}
          >
            <Typography sx={{ color: '#fff', fontSize: 11, fontWeight: 700, fontFamily: 'monospace' }}>
              {formatDuration(session.durationSeconds)}
            </Typography>
          </Box>
        )}

        {/* Recording not ready badge */}
        {!canWatch && (
          <Box
            sx={{
              position: 'absolute',
              top: 8,
              left: 8,
              bgcolor: 'rgba(0,0,0,0.75)',
              borderRadius: 1,
              px: 1,
              py: 0.25,
            }}
          >
            <Typography sx={{ color: 'rgba(255,255,255,0.6)', fontSize: 11, fontWeight: 600 }}>
              {isProcessing ? 'Đang xử lý…' : 'Không có bản ghi'}
            </Typography>
          </Box>
        )}
      </Box>

      {/* Card body */}
      <Box sx={{ p: 2, flex: 1 }}>
        <Typography
          sx={{
            color: canWatch ? 'text.primary' : 'text.disabled',
            fontSize: 14,
            fontWeight: 700,
            mb: 0.5,
            lineHeight: 1.3,
            overflow: 'hidden',
            display: '-webkit-box',
            WebkitLineClamp: 2,
            WebkitBoxOrient: 'vertical',
          }}
        >
          {session.title || 'Phiên phát sóng không có tiêu đề'}
        </Typography>

        {session.description && (
          <Typography
            color="text.secondary"
            sx={{
              fontSize: 12,
              mb: 1,
              overflow: 'hidden',
              display: '-webkit-box',
              WebkitLineClamp: 2,
              WebkitBoxOrient: 'vertical',
            }}
          >
            {session.description}
          </Typography>
        )}

        <Stack direction="row" spacing={0.5} sx={{ alignItems: 'center', mt: 'auto' }}>
          <AccessTimeOutlinedIcon sx={{ color: 'text.disabled', fontSize: 13 }} />
          <Typography sx={{ color: 'text.disabled', fontSize: 12 }}>
            {formattedDate}
          </Typography>
          {relativeDate && (
            <Typography sx={{ color: 'text.disabled', fontSize: 11 }}>
              ({relativeDate})
            </Typography>
          )}
        </Stack>
      </Box>
    </Paper>
  )
}
