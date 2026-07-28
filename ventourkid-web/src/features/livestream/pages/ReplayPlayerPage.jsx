import {
  Box,
  Breadcrumbs,
  Button,
  Chip,
  CircularProgress,
  Link,
  Paper,
  Slider,
  Stack,
  Typography,
} from '@mui/material'
import { useParams, useNavigate, Link as RouterLink } from 'react-router-dom'
import { useRef, useState, useEffect, useCallback } from 'react'
import ArrowBackOutlinedIcon from '@mui/icons-material/ArrowBackOutlined'
import PlayArrowOutlinedIcon from '@mui/icons-material/PlayArrowOutlined'
import PauseOutlinedIcon from '@mui/icons-material/PauseOutlined'
import VolumeUpOutlinedIcon from '@mui/icons-material/VolumeUpOutlined'
import VolumeOffOutlinedIcon from '@mui/icons-material/VolumeOffOutlined'
import FullscreenOutlinedIcon from '@mui/icons-material/FullscreenOutlined'
import FullscreenExitOutlinedIcon from '@mui/icons-material/FullscreenExitOutlined'
import ErrorOutlineOutlinedIcon from '@mui/icons-material/ErrorOutlineOutlined'
import ReplayOutlinedIcon from '@mui/icons-material/ReplayOutlined'
import dayjs from 'dayjs'
import 'dayjs/locale/vi'
import { useReplayPlayer } from '../hooks/useReplayPlayer'

dayjs.locale('vi')

/** Định dạng giây → "mm:ss" hoặc "h:mm:ss" */
function formatTime(sec) {
  if (!isFinite(sec) || sec < 0) return '0:00'
  const h = Math.floor(sec / 3600)
  const m = Math.floor((sec % 3600) / 60)
  const s = Math.floor(sec % 60)
  if (h > 0) return `${h}:${m.toString().padStart(2, '0')}:${s.toString().padStart(2, '0')}`
  return `${m}:${s.toString().padStart(2, '0')}`
}

const SPEED_OPTIONS = [0.5, 0.75, 1, 1.25, 1.5, 2]

/**
 * ReplayPlayerPage — W-LS-04
 * Trang xem lại video ghi hình của một phiên livestream
 * Route: /tours/:tourId/livestream/sessions/:sessionId/replay
 */
export default function ReplayPlayerPage() {
  const { tourId, sessionId } = useParams()
  const navigate = useNavigate()
  const { data, isLoading, isError, error, refetch } = useReplayPlayer(sessionId)

  const videoRef = useRef(null)
  const containerRef = useRef(null)
  const controlsTimeout = useRef(null)

  const [isPlaying, setIsPlaying] = useState(false)
  const [currentTime, setCurrentTime] = useState(0)
  const [duration, setDuration] = useState(0)
  const [volume, setVolume] = useState(1)
  const [muted, setMuted] = useState(false)
  const [playbackRate, setPlaybackRate] = useState(1)
  const [isFullscreen, setIsFullscreen] = useState(false)
  const [showControls, setShowControls] = useState(true)
  const [isEnded, setIsEnded] = useState(false)
  const [buffering, setBuffering] = useState(false)

  // ── Video event handlers ──────────────────────────────────────────────────
  useEffect(() => {
    const video = videoRef.current
    if (!video) return

    const onPlay = () => { setIsPlaying(true); setIsEnded(false) }
    const onPause = () => setIsPlaying(false)
    const onEnded = () => { setIsPlaying(false); setIsEnded(true) }
    const onTimeUpdate = () => setCurrentTime(video.currentTime)
    const onDurationChange = () => setDuration(video.duration || 0)
    const onWaiting = () => setBuffering(true)
    const onCanPlay = () => setBuffering(false)
    const onFullscreenChange = () => setIsFullscreen(!!document.fullscreenElement)

    video.addEventListener('play', onPlay)
    video.addEventListener('pause', onPause)
    video.addEventListener('ended', onEnded)
    video.addEventListener('timeupdate', onTimeUpdate)
    video.addEventListener('durationchange', onDurationChange)
    video.addEventListener('waiting', onWaiting)
    video.addEventListener('canplay', onCanPlay)
    document.addEventListener('fullscreenchange', onFullscreenChange)

    return () => {
      video.removeEventListener('play', onPlay)
      video.removeEventListener('pause', onPause)
      video.removeEventListener('ended', onEnded)
      video.removeEventListener('timeupdate', onTimeUpdate)
      video.removeEventListener('durationchange', onDurationChange)
      video.removeEventListener('waiting', onWaiting)
      video.removeEventListener('canplay', onCanPlay)
      document.removeEventListener('fullscreenchange', onFullscreenChange)
    }
  }, [data?.presignedUrl])

  // ── Control auto-hide ─────────────────────────────────────────────────────
  const showControlsTemporarily = useCallback(() => {
    setShowControls(true)
    clearTimeout(controlsTimeout.current)
    controlsTimeout.current = setTimeout(() => {
      if (isPlaying) setShowControls(false)
    }, 3000)
  }, [isPlaying])

  useEffect(() => () => clearTimeout(controlsTimeout.current), [])

  // ── Handlers ──────────────────────────────────────────────────────────────
  function togglePlay() {
    const video = videoRef.current
    if (!video) return
    if (isEnded) {
      video.currentTime = 0
      video.play()
    } else if (video.paused) {
      video.play()
    } else {
      video.pause()
    }
  }

  function handleSeek(_, value) {
    const video = videoRef.current
    if (!video) return
    video.currentTime = value
    setCurrentTime(value)
  }

  function handleVolume(_, value) {
    const video = videoRef.current
    if (!video) return
    video.volume = value
    setVolume(value)
    setMuted(value === 0)
  }

  function toggleMute() {
    const video = videoRef.current
    if (!video) return
    video.muted = !video.muted
    setMuted(video.muted)
  }

  function toggleFullscreen() {
    if (!document.fullscreenElement) {
      containerRef.current?.requestFullscreen()
    } else {
      document.exitFullscreen()
    }
  }

  function changeSpeed(rate) {
    const video = videoRef.current
    if (!video) return
    video.playbackRate = rate
    setPlaybackRate(rate)
  }

  const isRecordingError = isError && error?.response?.status === 404

  return (
    <Box>
      {/* ── Breadcrumb ────────────────────────────────────────────────────── */}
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
          <Link
            component={RouterLink}
            to={`/tours/${tourId}/livestream`}
            underline="hover"
            sx={{ fontSize: 13 }}
          >
            Phiên phát
          </Link>
          <Link
            component={RouterLink}
            to={`/tours/${tourId}/livestream/history`}
            underline="hover"
            sx={{ fontSize: 13 }}
          >
            Lịch sử
          </Link>
          <Typography color="text.primary" sx={{ fontSize: 13, fontWeight: 600 }}>
            {data?.title || 'Xem lại'}
          </Typography>
        </Breadcrumbs>
      </Stack>

      {/* ── Loading ───────────────────────────────────────────────────────── */}
      {isLoading && (
        <Box
          sx={{
            aspectRatio: '16/9',
            bgcolor: '#0A0E1A',
            borderRadius: 2,
            display: 'flex',
            flexDirection: 'column',
            alignItems: 'center',
            justifyContent: 'center',
            gap: 2,
          }}
        >
          <CircularProgress sx={{ color: '#4299E1' }} />
          <Typography sx={{ color: 'rgba(255,255,255,0.5)', fontSize: 13 }}>
            Đang tải video…
          </Typography>
        </Box>
      )}

      {/* ── Error ─────────────────────────────────────────────────────────── */}
      {isError && !isLoading && (
        <Box
          sx={{
            aspectRatio: '16/9',
            bgcolor: '#0A0E1A',
            borderRadius: 2,
            display: 'flex',
            flexDirection: 'column',
            alignItems: 'center',
            justifyContent: 'center',
            gap: 2,
            p: 4,
          }}
        >
          <ErrorOutlineOutlinedIcon sx={{ color: '#FC8181', fontSize: 48 }} />
          <Typography sx={{ color: '#FC8181', fontSize: 16, fontWeight: 700 }}>
            {isRecordingError
              ? 'Video chưa sẵn sàng. Vui lòng thử lại sau.'
              : 'Không thể tải video. Vui lòng thử lại.'}
          </Typography>
          <Button
            onClick={() => refetch()}
            startIcon={<ReplayOutlinedIcon />}
            variant="outlined"
            sx={{ color: '#4299E1', borderColor: '#4299E1' }}
          >
            Thử lại
          </Button>
        </Box>
      )}

      {/* ── Video Player ──────────────────────────────────────────────────── */}
      {data?.presignedUrl && !isLoading && (
        <Box sx={{ display: 'flex', flexDirection: 'column', gap: 2 }}>
          {/* Player container */}
          <Box
            ref={containerRef}
            onMouseMove={showControlsTemporarily}
            onMouseEnter={() => setShowControls(true)}
            onMouseLeave={() => isPlaying && setShowControls(false)}
            onClick={togglePlay}
            sx={{
              aspectRatio: '16/9',
              bgcolor: '#000',
              borderRadius: 2,
              overflow: 'hidden',
              position: 'relative',
              cursor: 'pointer',
              userSelect: 'none',
            }}
          >
            {/* Video element */}
            <Box
              component="video"
              ref={videoRef}
              src={data.presignedUrl}
              preload="metadata"
              playsInline
              sx={{ width: '100%', height: '100%', display: 'block' }}
            />

            {/* Buffering spinner */}
            {buffering && (
              <Box
                sx={{
                  position: 'absolute',
                  inset: 0,
                  display: 'flex',
                  alignItems: 'center',
                  justifyContent: 'center',
                  bgcolor: 'rgba(0,0,0,0.4)',
                  pointerEvents: 'none',
                }}
              >
                <CircularProgress sx={{ color: 'rgba(255,255,255,0.7)' }} size={40} />
              </Box>
            )}

            {/* Controls overlay */}
            <Box
              onClick={(e) => e.stopPropagation()}
              sx={{
                position: 'absolute',
                bottom: 0,
                left: 0,
                right: 0,
                background: 'linear-gradient(0deg, rgba(0,0,0,0.85) 0%, transparent 100%)',
                p: 2,
                pt: 4,
                transition: 'opacity 0.3s ease',
                opacity: showControls ? 1 : 0,
                pointerEvents: showControls ? 'auto' : 'none',
              }}
            >
              {/* Seek bar */}
              <Slider
                aria-label="Thời gian phát"
                value={currentTime}
                min={0}
                max={duration || 100}
                onChange={handleSeek}
                size="small"
                sx={{
                  color: '#4299E1',
                  '& .MuiSlider-thumb': { width: 12, height: 12 },
                  '& .MuiSlider-rail': { opacity: 0.4 },
                  mb: 0.5,
                  py: 0.5,
                }}
              />

              <Stack direction="row" spacing={1} sx={{ alignItems: 'center' }}>
                {/* Play/Pause */}
                <Box
                  component="button"
                  onClick={togglePlay}
                  aria-label={isPlaying ? 'Tạm dừng' : (isEnded ? 'Xem lại' : 'Phát')}
                  sx={{
                    background: 'none',
                    border: 'none',
                    color: '#fff',
                    cursor: 'pointer',
                    p: 0.5,
                    display: 'flex',
                    alignItems: 'center',
                    '&:hover': { color: '#4299E1' },
                  }}
                >
                  {isEnded ? (
                    <ReplayOutlinedIcon sx={{ fontSize: 22 }} />
                  ) : isPlaying ? (
                    <PauseOutlinedIcon sx={{ fontSize: 22 }} />
                  ) : (
                    <PlayArrowOutlinedIcon sx={{ fontSize: 22 }} />
                  )}
                </Box>

                {/* Time */}
                <Typography sx={{ color: 'rgba(255,255,255,0.85)', fontSize: 12, fontFamily: 'monospace', minWidth: 80 }}>
                  {formatTime(currentTime)} / {formatTime(duration)}
                </Typography>

                <Box sx={{ flex: 1 }} />

                {/* Volume */}
                <Box
                  component="button"
                  onClick={toggleMute}
                  aria-label={muted ? 'Bật âm thanh' : 'Tắt âm thanh'}
                  sx={{
                    background: 'none',
                    border: 'none',
                    color: '#fff',
                    cursor: 'pointer',
                    p: 0.5,
                    display: 'flex',
                    alignItems: 'center',
                    '&:hover': { color: '#4299E1' },
                  }}
                >
                  {muted || volume === 0 ? (
                    <VolumeOffOutlinedIcon sx={{ fontSize: 20 }} />
                  ) : (
                    <VolumeUpOutlinedIcon sx={{ fontSize: 20 }} />
                  )}
                </Box>
                <Box sx={{ width: 80 }}>
                  <Slider
                    aria-label="Âm lượng"
                    value={muted ? 0 : volume}
                    min={0}
                    max={1}
                    step={0.05}
                    onChange={handleVolume}
                    size="small"
                    sx={{ color: '#4299E1', '& .MuiSlider-thumb': { width: 10, height: 10 } }}
                  />
                </Box>

                {/* Playback speed */}
                <Stack direction="row" spacing={0.5}>
                  {SPEED_OPTIONS.map((rate) => (
                    <Box
                      key={rate}
                      component="button"
                      onClick={() => changeSpeed(rate)}
                      aria-label={`Tốc độ ${rate}x`}
                      sx={{
                        background: rate === playbackRate ? 'rgba(66,153,225,0.3)' : 'none',
                        border: rate === playbackRate ? '1px solid #4299E1' : '1px solid rgba(255,255,255,0.2)',
                        borderRadius: 0.5,
                        color: rate === playbackRate ? '#4299E1' : 'rgba(255,255,255,0.7)',
                        cursor: 'pointer',
                        fontSize: 10,
                        fontWeight: 700,
                        px: 0.5,
                        py: 0.25,
                        transition: 'all 0.15s ease',
                        '&:hover': { borderColor: '#4299E1', color: '#4299E1' },
                      }}
                    >
                      {rate}x
                    </Box>
                  ))}
                </Stack>

                {/* Fullscreen */}
                <Box
                  component="button"
                  onClick={toggleFullscreen}
                  aria-label={isFullscreen ? 'Thoát toàn màn hình' : 'Toàn màn hình'}
                  sx={{
                    background: 'none',
                    border: 'none',
                    color: '#fff',
                    cursor: 'pointer',
                    p: 0.5,
                    display: 'flex',
                    alignItems: 'center',
                    '&:hover': { color: '#4299E1' },
                  }}
                >
                  {isFullscreen ? (
                    <FullscreenExitOutlinedIcon sx={{ fontSize: 20 }} />
                  ) : (
                    <FullscreenOutlinedIcon sx={{ fontSize: 20 }} />
                  )}
                </Box>
              </Stack>
            </Box>

            {/* Big play button when paused */}
            {!isPlaying && !buffering && (
              <Box
                sx={{
                  position: 'absolute',
                  inset: 0,
                  display: 'flex',
                  alignItems: 'center',
                  justifyContent: 'center',
                  pointerEvents: 'none',
                  opacity: showControls ? 1 : 0,
                  transition: 'opacity 0.3s ease',
                }}
              >
                <Box
                  sx={{
                    bgcolor: 'rgba(66,153,225,0.85)',
                    borderRadius: '50%',
                    p: 2,
                  }}
                >
                  {isEnded ? (
                    <ReplayOutlinedIcon sx={{ color: '#fff', fontSize: 40 }} />
                  ) : (
                    <PlayArrowOutlinedIcon sx={{ color: '#fff', fontSize: 40 }} />
                  )}
                </Box>
              </Box>
            )}
          </Box>

          {/* ── Session Metadata ─────────────────────────────────────────── */}
          <Paper
            elevation={0}
            sx={{ border: '1px solid', borderColor: 'divider', borderRadius: 2, p: 2.5 }}
          >
            <Stack direction={{ xs: 'column', sm: 'row' }} spacing={2} sx={{ alignItems: 'flex-start' }}>
              <Box sx={{ flex: 1 }}>
                <Typography sx={{ fontSize: 17, fontWeight: 700, mb: 0.5 }}>
                  {data.title || 'Phiên phát sóng không có tiêu đề'}
                </Typography>
                <Stack direction="row" spacing={2} useFlexGap sx={{ flexWrap: 'wrap' }}>
                  {data.startedAt && (
                    <Typography color="text.secondary" sx={{ fontSize: 12 }}>
                      📅 {dayjs(data.startedAt).format('DD/MM/YYYY HH:mm')}
                    </Typography>
                  )}
                  {data.durationSeconds > 0 && (
                    <Typography color="text.secondary" sx={{ fontSize: 12 }}>
                      ⏱ Thời lượng: {formatTime(data.durationSeconds)}
                    </Typography>
                  )}
                </Stack>
              </Box>

              {data.expiresAt && (
                <Chip
                  label={`Link hết hạn lúc ${dayjs(data.expiresAt).format('HH:mm')}`}
                  size="small"
                  sx={{ bgcolor: '#FFFBEB', color: '#92400E', fontSize: 11, fontWeight: 600 }}
                />
              )}
            </Stack>
          </Paper>
        </Box>
      )}
    </Box>
  )
}
