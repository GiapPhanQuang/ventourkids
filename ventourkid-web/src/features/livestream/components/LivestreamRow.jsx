import { Box, Button, Paper, Stack, Typography } from '@mui/material'
import OpenInNewOutlinedIcon from '@mui/icons-material/OpenInNewOutlined'
import { useNavigate } from 'react-router-dom'
import dayjs from 'dayjs'
import LiveBadge from './LiveBadge'
import ViewerCountBadge from './ViewerCountBadge'
import StreamDuration from './StreamDuration'

/**
 * LivestreamRow — Một dòng trong bảng Active Livestreams (W-LS-01)
 * Spec: KTBMS-MEDIA-UI-001 §6.1 Livestream Row Component
 *
 * @param {object} session - { id, tourId, tourName, guideName, startedAt, viewerCount, status }
 */
export default function LivestreamRow({ session }) {
  const navigate = useNavigate()
  const { tourId, tourName, guideName, startedAt, viewerCount = 0, thumbnailUrl } = session

  return (
    <Paper
      elevation={0}
      sx={{
        border: '1px solid',
        borderColor: 'divider',
        borderRadius: 2,
        overflow: 'hidden',
        transition: 'box-shadow 0.2s ease, border-color 0.2s ease',
        '&:hover': {
          borderColor: '#4299E1',
          boxShadow: '0 0 0 3px rgba(66,153,225,0.12)',
        },
      }}
    >
      <Stack
        direction={{ xs: 'column', sm: 'row' }}
        sx={{ alignItems: { sm: 'center' }, p: 2, gap: 2 }}
      >
        {/* Left: Thumbnail + Badge + Info */}
        <Stack direction="row" spacing={2} sx={{ alignItems: 'center', flex: 1, minWidth: 0 }}>
          {thumbnailUrl ? (
            <Box
              sx={{
                width: 80,
                height: 50,
                borderRadius: 1,
                backgroundImage: `url(data:image/jpeg;base64,${thumbnailUrl})`,
                backgroundSize: 'cover',
                backgroundPosition: 'center',
                flexShrink: 0,
                position: 'relative',
              }}
            >
              <Box sx={{ position: 'absolute', top: 4, left: 4 }}>
                <LiveBadge size="sm" />
              </Box>
            </Box>
          ) : (
            <Box sx={{ width: 80, height: 50, borderRadius: 1, bgcolor: 'grey.200', display: 'flex', alignItems: 'center', justifyContent: 'center', position: 'relative' }}>
              <Box sx={{ position: 'absolute', top: 4, left: 4 }}>
                <LiveBadge size="sm" />
              </Box>
            </Box>
          )}
          <Box sx={{ minWidth: 0 }}>
            <Typography
              noWrap
              sx={{
                color: '#1A202C',
                cursor: 'pointer',
                fontSize: 14,
                fontWeight: 700,
                '&:hover': { color: '#2B6CB0', textDecoration: 'underline' },
              }}
              onClick={() => navigate(`/tours/${tourId}/livestream`)}
            >
              {tourName || session.title || 'Tour không xác định'}
            </Typography>
            <Typography color="text.secondary" noWrap sx={{ fontSize: 12, mt: 0.25 }}>
              Hướng dẫn viên: <strong>{guideName || '—'}</strong>
            </Typography>
          </Box>
        </Stack>

        {/* Center: Meta */}
        <Stack
          direction="row"
          spacing={2.5}
          sx={{
            alignItems: 'center',
            color: 'text.secondary',
            flexShrink: 0,
          }}
        >
          <ViewerCountBadge count={viewerCount} />
          <Stack direction="row" spacing={0.5} sx={{ alignItems: 'center' }}>
            <StreamDuration startedAt={startedAt} variant="dark" fontSize="13px" />
          </Stack>
          {startedAt && (
            <Typography sx={{ color: 'text.disabled', fontSize: 11 }}>
              Bắt đầu {dayjs(startedAt).format('HH:mm')}
            </Typography>
          )}
        </Stack>

        {/* Right: Action */}
        <Button
          aria-label={`Xem livestream ${tourName}`}
          endIcon={<OpenInNewOutlinedIcon sx={{ fontSize: '14px !important' }} />}
          onClick={() => navigate(`/tours/${tourId}/livestream`)}
          size="small"
          sx={{
            bgcolor: '#2B6CB0',
            color: '#FFFFFF',
            flexShrink: 0,
            fontSize: 12,
            fontWeight: 700,
            px: 1.75,
            '&:hover': { bgcolor: '#2558a0' },
          }}
          variant="contained"
        >
          Xem
        </Button>
      </Stack>
    </Paper>
  )
}
