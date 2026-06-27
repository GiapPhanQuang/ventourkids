import { Box, Stack, Typography, keyframes } from '@mui/material'
import VideocamOutlinedIcon from '@mui/icons-material/VideocamOutlined'
import LiveBadge from './LiveBadge'
import StreamDuration from './StreamDuration'
import ViewerCountBadge from './ViewerCountBadge'

const scanline = keyframes`
  0%   { background-position: 0 0; }
  100% { background-position: 0 100%; }
`

const shimmer = keyframes`
  0%   { opacity: 0.4; }
  50%  { opacity: 0.7; }
  100% { opacity: 0.4; }
`

/**
 * VideoPlayer — LiveKit video placeholder / embed container
 * Khi LiveKit SDK được install, thay thế nội dung bên trong bằng <LiveKitRoom />.
 * Spec: KTBMS-MEDIA-UI-001 §6.2 W-LS-02
 *
 * @param {'connecting'|'live'|'ended'|'no_consent'|'error'} status
 * @param {string}  guideName     - Tên hướng dẫn viên
 * @param {string}  tourName
 * @param {string}  startedAt     - ISO datetime
 * @param {number}  viewerCount
 * @param {boolean} muted
 * @param {Function} onToggleMute
 */
export default function VideoPlayer({
  status = 'live',
  guideName = 'Hướng dẫn viên',
  tourName = '',
  startedAt = null,
  viewerCount = 0,
  muted = false,
  onToggleMute,
}) {
  return (
    <Box
      aria-label="Video livestream"
      sx={{
        aspectRatio: '16/9',
        bgcolor: '#0A0E1A',
        borderRadius: 2,
        overflow: 'hidden',
        position: 'relative',
        width: '100%',
        // Subtle scanline texture
        '&::before': {
          background: 'repeating-linear-gradient(0deg, rgba(255,255,255,0.02) 0px, rgba(255,255,255,0.02) 1px, transparent 1px, transparent 4px)',
          content: '""',
          inset: 0,
          pointerEvents: 'none',
          position: 'absolute',
          zIndex: 1,
        },
      }}
    >
      {/* ---- Nội dung theo từng trạng thái ---- */}
      {status === 'live' && (
        <Box
          sx={{
            alignItems: 'center',
            animation: `${shimmer} 3s ease-in-out infinite`,
            background: 'radial-gradient(ellipse at 30% 40%, #1a2a4a 0%, #0A0E1A 70%)',
            display: 'flex',
            flexDirection: 'column',
            height: '100%',
            justifyContent: 'center',
            width: '100%',
          }}
        >
          <VideocamOutlinedIcon sx={{ color: 'rgba(255,255,255,0.15)', fontSize: 64, mb: 1.5 }} />
          <Typography sx={{ color: 'rgba(255,255,255,0.4)', fontSize: 13 }}>
            Đang kết nối LiveKit stream...
          </Typography>
          <Typography sx={{ color: 'rgba(255,255,255,0.25)', fontSize: 11, mt: 0.5 }}>
            Gắn <code>@livekit/components-react</code> để hiển thị video thật
          </Typography>
        </Box>
      )}

      {status === 'connecting' && (
        <Box
          sx={{
            alignItems: 'center',
            display: 'flex',
            flexDirection: 'column',
            height: '100%',
            justifyContent: 'center',
            width: '100%',
          }}
        >
          <Box
            sx={{
              animation: `${shimmer} 1s ease-in-out infinite`,
              borderRadius: '50%',
              border: '3px solid rgba(66,153,225,0.6)',
              borderTopColor: '#4299E1',
              height: 48,
              mb: 2,
              width: 48,
              '@keyframes spin': { to: { transform: 'rotate(360deg)' } },
              animationName: 'spin',
              animationTimingFunction: 'linear',
              animationDuration: '0.8s',
            }}
          />
          <Typography sx={{ color: 'rgba(255,255,255,0.6)', fontSize: 14 }}>
            Đang kết nối…
          </Typography>
        </Box>
      )}

      {status === 'ended' && (
        <Box
          sx={{
            alignItems: 'center',
            display: 'flex',
            flexDirection: 'column',
            gap: 1,
            height: '100%',
            justifyContent: 'center',
            width: '100%',
          }}
        >
          <Typography sx={{ color: 'rgba(255,255,255,0.7)', fontSize: 18, fontWeight: 700 }}>
            Stream đã kết thúc
          </Typography>
          <Typography sx={{ color: 'rgba(255,255,255,0.45)', fontSize: 13 }}>
            Video ghi hình sẽ sớm được lưu vào mục Media của Tour.
          </Typography>
        </Box>
      )}

      {status === 'error' && (
        <Box
          sx={{
            alignItems: 'center',
            display: 'flex',
            flexDirection: 'column',
            gap: 1,
            height: '100%',
            justifyContent: 'center',
            width: '100%',
          }}
        >
          <Typography sx={{ color: '#FC8181', fontSize: 18, fontWeight: 700 }}>
            ⚠ Không thể kết nối stream
          </Typography>
          <Typography sx={{ color: 'rgba(255,255,255,0.45)', fontSize: 13 }}>
            Máy chủ stream không phản hồi. Vui lòng thử lại.
          </Typography>
        </Box>
      )}

      {/* ---- Top overlay: LIVE badge + duration + viewer count ---- */}
      {status === 'live' && (
        <Box
          sx={{
            alignItems: 'center',
            background: 'linear-gradient(180deg, rgba(0,0,0,0.55) 0%, transparent 100%)',
            display: 'flex',
            gap: 1.5,
            left: 0,
            p: 1.5,
            position: 'absolute',
            right: 0,
            top: 0,
            zIndex: 2,
          }}
        >
          <LiveBadge size="sm" />
          <StreamDuration startedAt={startedAt} variant="light" fontSize="13px" />
          <Box sx={{ flex: 1 }} />
          <ViewerCountBadge count={viewerCount} variant="light" />
        </Box>
      )}

      {/* ---- Bottom-left: Guide name overlay ---- */}
      {(status === 'live' || status === 'connecting') && guideName && (
        <Stack
          direction="row"
          spacing={0.75}
          sx={{
            alignItems: 'center',
            background: 'linear-gradient(0deg, rgba(0,0,0,0.55) 0%, transparent 100%)',
            bottom: 0,
            left: 0,
            p: 1.5,
            position: 'absolute',
            right: 0,
            zIndex: 2,
          }}
        >
          <VideocamOutlinedIcon sx={{ color: 'rgba(255,255,255,0.8)', fontSize: 14 }} />
          <Typography sx={{ color: 'rgba(255,255,255,0.85)', fontSize: 12, fontWeight: 600 }}>
            {guideName}
          </Typography>
          {tourName && (
            <Typography sx={{ color: 'rgba(255,255,255,0.5)', fontSize: 12 }}>
              — {tourName}
            </Typography>
          )}
        </Stack>
      )}

      {/* ---- Privacy notice ---- */}
      {status === 'live' && (
        <Box
          sx={{
            background: 'rgba(0,0,0,0.35)',
            bottom: 36,
            left: 0,
            px: 1.5,
            py: 0.5,
            position: 'absolute',
            right: 0,
            zIndex: 2,
          }}
        >
          <Typography sx={{ color: 'rgba(255,255,255,0.55)', fontSize: 10, textAlign: 'center' }}>
            🔒 Stream này chỉ dành cho người dùng được ủy quyền — PDPA/GDPR
          </Typography>
        </Box>
      )}
    </Box>
  )
}
