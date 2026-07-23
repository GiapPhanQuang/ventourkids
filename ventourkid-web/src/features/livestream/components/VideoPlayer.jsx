import { useState, useEffect } from 'react'
import { Box, Button, Stack, Typography, keyframes } from '@mui/material'
import VideocamOutlinedIcon from '@mui/icons-material/VideocamOutlined'
import LiveBadge from './LiveBadge'
import StreamDuration from './StreamDuration'
import ViewerCountBadge from './ViewerCountBadge'

import '@livekit/components-styles'
import { LiveKitRoom, RoomAudioRenderer, VideoTrack, useTracks, useDataChannel } from '@livekit/components-react'
import { Track } from 'livekit-client'

function LivestreamTracks({ muted = false, isPaused = false }) {
  const tracks = useTracks([
    { source: Track.Source.Camera, withPlaceholder: false },
    { source: Track.Source.ScreenShare, withPlaceholder: false },
  ])
  
  if (tracks.length === 0) {
    return (
      <Box sx={{ display: 'flex', height: '100%', alignItems: 'center', justifyContent: 'center' }}>
        <Typography sx={{ color: 'rgba(255,255,255,0.4)', fontSize: 13 }}>
          Đang chờ video từ Hướng dẫn viên...
        </Typography>
      </Box>
    )
  }

  return (
    <>
      {/* BUG FIX: Dùng visibility:hidden thay vì display:none khi pause.
          display:none làm video element bị unmount khỏi DOM, khiến LiveKit
          re-negotiate track với server → stream bên streamer (mobile) bị đứng/giật. */}
      <Box sx={{ width: '100%', height: '100%', visibility: isPaused ? 'hidden' : 'visible', position: 'relative' }}>
        <VideoTrack trackRef={tracks[0]} style={{ width: '100%', height: '100%', objectFit: 'cover' }} />
      </Box>
      {isPaused && (
        <Box sx={{
          position: 'absolute', top: 0, left: 0, right: 0, bottom: 0,
          display: 'flex', alignItems: 'center', justifyContent: 'center',
          zIndex: 3,
        }}>
          <Typography sx={{ color: 'rgba(255,255,255,0.7)', fontSize: 13 }}>
            ⏸ Video đã tạm dừng
          </Typography>
        </Box>
      )}
      <RoomAudioRenderer volume={muted ? 0 : 1} />
    </>
  )
}

function DataChannelManager({ onReceiveData, sendDataRef }) {
  const { send } = useDataChannel('chat', (msg) => {
    if (onReceiveData) {
      onReceiveData(msg)
    }
  })

  useEffect(() => {
    if (sendDataRef) {
      sendDataRef.current = send
    }
  }, [send, sendDataRef])

  return null
}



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
  isPaused = false,
  token,
  wsUrl,
  thumbnailUrl,
  onReceiveData,
  sendDataRef,
  onViewReplay,
}) {
  const [isLocalEnded, setIsLocalEnded] = useState(false)
  const currentStatus = isLocalEnded ? 'ended' : status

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
      {/* Background Thumbnail (if available) */}
      {(currentStatus === 'connecting' || (currentStatus === 'live' && (!token || !wsUrl))) && thumbnailUrl && (
        <Box
          sx={{
            position: 'absolute',
            top: 0, left: 0, right: 0, bottom: 0,
            backgroundImage: `url(data:image/jpeg;base64,${thumbnailUrl})`,
            backgroundSize: 'cover',
            backgroundPosition: 'center',
            filter: 'blur(4px) brightness(0.5)',
            zIndex: 0,
          }}
        />
      )}

      {/* ---- Nội dung theo từng trạng thái ---- */}
      {currentStatus === 'live' && token && wsUrl && (
        <Box sx={{ height: '100%', width: '100%' }}>
          <LiveKitRoom
            token={token}
            serverUrl={wsUrl}
            connect={true}
            onDisconnected={() => setIsLocalEnded(true)}
            options={{
              // BUG FIX: Tắt adaptiveStream và dynacast để viewer
              // LUÔN subscribe full track của streamer, không bị tự động
              // ngắt/giảm chất lượng khi tab không focus hoặc video bị ẩn.
              adaptiveStream: false,
              dynacast: false,
              // autoSubscribe mặc định là true trong LiveKit nhưng khai báo
              // tường minh để đảm bảo viewer tự join và subscribe track ngay lập tức.
              publishDefaults: { dtx: false },
            }}
            style={{ height: '100%', width: '100%', '--lk-bg': 'transparent' }}
          >
            <LivestreamTracks muted={muted} isPaused={isPaused} />
            <DataChannelManager onReceiveData={onReceiveData} sendDataRef={sendDataRef} />
          </LiveKitRoom>
        </Box>
      )}

      {currentStatus === 'live' && (!token || !wsUrl) && (
        <Box
          sx={{
            alignItems: 'center',
            display: 'flex',
            flexDirection: 'column',
            height: '100%',
            justifyContent: 'center',
            width: '100%',
            position: 'relative',
            zIndex: 2,
          }}
        >
          <Typography sx={{ color: 'rgba(255,255,255,0.4)', fontSize: 13 }}>
            Đang tải dữ liệu stream...
          </Typography>
        </Box>
      )}

      {currentStatus === 'connecting' && (
        <Box
          sx={{
            alignItems: 'center',
            display: 'flex',
            flexDirection: 'column',
            height: '100%',
            justifyContent: 'center',
            width: '100%',
            position: 'relative',
            zIndex: 2,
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

      {currentStatus === 'ended' && (
        <Box
          sx={{
            alignItems: 'center',
            display: 'flex',
            flexDirection: 'column',
            gap: 1.5,
            height: '100%',
            justifyContent: 'center',
            width: '100%',
          }}
        >
          <Typography sx={{ color: 'rgba(255,255,255,0.7)', fontSize: 18, fontWeight: 700 }}>
            Video trực tiếp đã kết thúc
          </Typography>
          <Typography sx={{ color: 'rgba(255,255,255,0.45)', fontSize: 13 }}>
            Video ghi hình sẽ sớm được lưu vào mục Media của Tour.
          </Typography>
          {onViewReplay && (
            <Button
              aria-label="Xem lại video"
              onClick={(e) => { e.stopPropagation(); onViewReplay() }}
              variant="contained"
              size="small"
              sx={{
                mt: 0.5,
                bgcolor: '#4299E1',
                '&:hover': { bgcolor: '#2B6CB0' },
                fontWeight: 700,
                fontSize: 13,
                borderRadius: 2,
                px: 2.5,
              }}
            >
              📼 Xem lại video
            </Button>
          )}
        </Box>
      )}

      {currentStatus === 'error' && (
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
      {currentStatus === 'live' && (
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
      {(currentStatus === 'live' || currentStatus === 'ended') && guideName && (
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

    </Box>
  )
}
