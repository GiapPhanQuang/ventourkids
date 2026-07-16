import { useEffect, useMemo, useRef, useState } from 'react'
import {
  Alert,
  Box,
  Button,
  Chip,
  Dialog,
  DialogActions,
  DialogContent,
  DialogTitle,
  LinearProgress,
  Stack,
  Typography,
} from '@mui/material'
import CameraAltOutlinedIcon from '@mui/icons-material/CameraAltOutlined'
import CheckCircleOutlinedIcon from '@mui/icons-material/CheckCircleOutlined'
import CloseOutlinedIcon from '@mui/icons-material/CloseOutlined'
import DeleteOutlineOutlinedIcon from '@mui/icons-material/DeleteOutlineOutlined'
import ReplayOutlinedIcon from '@mui/icons-material/ReplayOutlined'
import SaveOutlinedIcon from '@mui/icons-material/SaveOutlined'
import UploadFileOutlinedIcon from '@mui/icons-material/UploadFileOutlined'

import {
  enrollChildFaceMultiAngle,
  updateChildFaceMultiAngle,
} from '../../api/parentDashboardApi'

const POSES = [
  { key: 'center', label: 'Chính giữa', hint: 'Nhìn thẳng vào camera' },
  { key: 'right', label: 'Phải', hint: 'Quay mặt nhẹ sang phải' },
  { key: 'left', label: 'Trái', hint: 'Quay mặt nhẹ sang trái' },
  { key: 'up', label: 'Lên', hint: 'Ngẩng mặt nhẹ lên' },
  { key: 'down', label: 'Xuống', hint: 'Cúi mặt nhẹ xuống' },
]

const sleep = (ms) => new Promise((resolve) => {
  window.setTimeout(resolve, ms)
})

function FaceEnrollmentDialog({ open, child, onClose, onCompleted }) {
  const videoRef = useRef(null)
  const canvasRef = useRef(null)
  const fileInputRef = useRef(null)
  const streamRef = useRef(null)
  const urlsRef = useRef({})
  const [cameraReady, setCameraReady] = useState(false)
  const [cameraError, setCameraError] = useState('')
  const [capturing, setCapturing] = useState(false)
  const [saving, setSaving] = useState(false)
  const [activePose, setActivePose] = useState('')
  const [countdown, setCountdown] = useState(0)
  const [captures, setCaptures] = useState({})
  const [previewUrls, setPreviewUrls] = useState({})
  const [error, setError] = useState('')
  const [success, setSuccess] = useState('')

  const capturedCount = Object.keys(captures).length
  const progress = useMemo(() => (capturedCount / POSES.length) * 100, [capturedCount])
  const activePoseInfo = POSES.find((pose) => pose.key === activePose) || POSES[0]
  const isUpdateMode = ['ENROLLED', 'ACTIVE'].includes(child?.faceEnrollment?.status)
  const actionLabel = isUpdateMode ? 'Cập nhật khuôn mặt' : 'Đăng ký khuôn mặt'

  useEffect(() => {
    if (!open) return undefined
    let cancelled = false

    async function startCamera() {
      setCameraError('')
      setCameraReady(false)
      try {
        const stream = await navigator.mediaDevices.getUserMedia({
          audio: false,
          video: {
            facingMode: 'user',
            width: { ideal: 1280 },
            height: { ideal: 720 },
          },
        })
        if (cancelled) {
          stream.getTracks().forEach((track) => track.stop())
          return
        }
        streamRef.current = stream
        if (videoRef.current) {
          videoRef.current.srcObject = stream
          await videoRef.current.play()
        }
        setCameraReady(true)
      } catch (cameraException) {
        setCameraError(cameraException?.message || 'Không mở được camera')
      }
    }

    startCamera()

    return () => {
      cancelled = true
      streamRef.current?.getTracks().forEach((track) => track.stop())
      streamRef.current = null
      setCameraReady(false)
    }
  }, [open])

  useEffect(() => () => {
    Object.values(urlsRef.current).forEach((url) => URL.revokeObjectURL(url))
    urlsRef.current = {}
  }, [])

  const resetCaptures = () => {
    Object.values(urlsRef.current).forEach((url) => URL.revokeObjectURL(url))
    urlsRef.current = {}
    setCaptures({})
    setPreviewUrls({})
    setSuccess('')
    setError('')
    setCountdown(0)
    setActivePose('')
  }

  const captureFrame = async (poseKey) => {
    const video = videoRef.current
    const canvas = canvasRef.current
    if (!video || !canvas || !video.videoWidth || !video.videoHeight) {
      throw new Error('Camera chưa sẵn sàng')
    }

    canvas.width = video.videoWidth
    canvas.height = video.videoHeight
    const context = canvas.getContext('2d')
    context.drawImage(video, 0, 0, canvas.width, canvas.height)

    const blob = await new Promise((resolve) => {
      canvas.toBlob(resolve, 'image/jpeg', 0.9)
    })
    if (!blob) {
      throw new Error('Không tạo được ảnh từ camera')
    }

    const oldUrl = urlsRef.current[poseKey]
    if (oldUrl) URL.revokeObjectURL(oldUrl)
    const nextUrl = URL.createObjectURL(blob)
    urlsRef.current[poseKey] = nextUrl
    setCaptures((current) => ({ ...current, [poseKey]: blob }))
    setPreviewUrls((current) => ({ ...current, [poseKey]: nextUrl }))
  }

  const setPoseFile = (poseKey, file) => {
    const oldUrl = urlsRef.current[poseKey]
    if (oldUrl) URL.revokeObjectURL(oldUrl)
    const nextUrl = URL.createObjectURL(file)
    urlsRef.current[poseKey] = nextUrl
    setCaptures((current) => ({ ...current, [poseKey]: file }))
    setPreviewUrls((current) => ({ ...current, [poseKey]: nextUrl }))
  }

  const clearPose = (poseKey) => {
    const oldUrl = urlsRef.current[poseKey]
    if (oldUrl) URL.revokeObjectURL(oldUrl)
    delete urlsRef.current[poseKey]
    setCaptures((current) => {
      const next = { ...current }
      delete next[poseKey]
      return next
    })
    setPreviewUrls((current) => {
      const next = { ...current }
      delete next[poseKey]
      return next
    })
    setSuccess('')
    setError('')
  }

  const handleCapturePose = async (poseKey) => {
    if (!cameraReady || capturing || saving) return
    setError('')
    setSuccess('')
    setCapturing(true)
    setActivePose(poseKey)
    try {
      for (let value = 2; value >= 1; value -= 1) {
        setCountdown(value)
        await sleep(650)
      }
      setCountdown(0)
      await captureFrame(poseKey)
    } catch (captureException) {
      setError(captureException?.message || 'Không thể chụp lại ảnh')
    } finally {
      setCapturing(false)
      setCountdown(0)
      setActivePose('')
    }
  }

  const handleUploadFiles = (event) => {
    const files = Array.from(event.target.files || [])
    event.target.value = ''
    if (files.length === 0) return
    setError('')
    setSuccess('')
    const invalidFile = files.find((file) => !['image/jpeg', 'image/png', 'image/webp'].includes(file.type))
    if (invalidFile) {
      setError('Chỉ hỗ trợ ảnh JPEG, PNG hoặc WebP')
      return
    }
    const emptyPoses = POSES.filter((pose) => !captures[pose.key])
    if (files.length > emptyPoses.length) {
      setError(`Chỉ có thể thêm ${emptyPoses.length} ảnh nữa`)
      return
    }
    files.forEach((file, index) => {
      setPoseFile(emptyPoses[index].key, file)
    })
  }

  const handleAutoCapture = async () => {
    if (!cameraReady || capturing || saving) return
    resetCaptures()
    setCapturing(true)
    try {
      for (const pose of POSES) {
        setActivePose(pose.key)
        for (let value = 3; value >= 1; value -= 1) {
          setCountdown(value)
          await sleep(700)
        }
        setCountdown(0)
        await captureFrame(pose.key)
        await sleep(450)
      }
      setActivePose('')
    } catch (captureException) {
      setError(captureException?.message || 'Không thể chụp đủ 5 góc mặt')
    } finally {
      setCapturing(false)
      setCountdown(0)
    }
  }

  const handleSave = async () => {
    if (!child?.rosterStudentId || capturedCount < 1 || saving) return
    setSaving(true)
    setError('')
    setSuccess('')
    try {
      const saveFaceProfile = isUpdateMode ? updateChildFaceMultiAngle : enrollChildFaceMultiAngle
      const response = await saveFaceProfile(child.rosterStudentId, captures)
      setSuccess(`${isUpdateMode ? 'Đã cập nhật' : 'Đã lưu'} ${response.capturedImageCount || POSES.length} ảnh và tạo vector ${response.embeddingDimension || 512} chiều`)
      await onCompleted?.(response)
    } catch (saveException) {
      const message = saveException?.details?.message
        || saveException?.message
        || (isUpdateMode ? 'Không thể cập nhật khuôn mặt' : 'Không thể lưu đăng ký khuôn mặt')
      setError(message)
    } finally {
      setSaving(false)
    }
  }

  const handleClose = () => {
    if (capturing || saving) return
    resetCaptures()
    onClose?.()
  }

  return (
    <Dialog open={open} onClose={handleClose} maxWidth="md" fullWidth>
      <DialogTitle sx={{ pb: 1 }}>
        <Stack direction="row" alignItems="center" justifyContent="space-between" spacing={2}>
          <Box>
            <Typography variant="h6" fontWeight={900}>
              {actionLabel} học sinh
            </Typography>
            <Typography variant="body2" color="text.secondary">
              {child?.fullName || child?.displayName || 'Học sinh'}
            </Typography>
          </Box>
          <Button
            onClick={handleClose}
            disabled={capturing || saving}
            startIcon={<CloseOutlinedIcon />}
            color="inherit"
          >
            Đóng
          </Button>
        </Stack>
      </DialogTitle>

      <DialogContent>
        <Stack spacing={2.5}>
          {cameraError && <Alert severity="error">{cameraError}</Alert>}
          {error && <Alert severity="error">{error}</Alert>}
          {success && <Alert severity="success">{success}</Alert>}

          <Box
            sx={{
              position: 'relative',
              overflow: 'hidden',
              borderRadius: 2,
              bgcolor: '#101820',
              minHeight: { xs: 280, sm: 420 },
            }}
          >
            <video
              ref={videoRef}
              muted
              playsInline
              style={{
                width: '100%',
                height: '100%',
                minHeight: 280,
                objectFit: 'cover',
                transform: 'scaleX(-1)',
                display: 'block',
              }}
            />
            <Box
              sx={{
                position: 'absolute',
                inset: 20,
                border: '2px solid rgba(255,255,255,0.75)',
                borderRadius: '50%',
                pointerEvents: 'none',
              }}
            />
            {(capturing || countdown > 0) && (
              <Box
                sx={{
                  position: 'absolute',
                  inset: 0,
                  display: 'flex',
                  alignItems: 'center',
                  justifyContent: 'center',
                  color: 'common.white',
                  bgcolor: 'rgba(0,0,0,0.25)',
                }}
              >
                <Stack spacing={1} alignItems="center">
                  <Typography variant="h2" fontWeight={900}>
                    {countdown || ''}
                  </Typography>
                  <Typography variant="h6" fontWeight={800}>
                    {activePoseInfo.label}
                  </Typography>
                  <Typography variant="body2">{activePoseInfo.hint}</Typography>
                </Stack>
              </Box>
            )}
          </Box>

          <LinearProgress variant="determinate" value={progress} sx={{ height: 8, borderRadius: 4 }} />

          <Stack direction="row" spacing={1} flexWrap="wrap" useFlexGap>
            {POSES.map((pose) => {
              const done = Boolean(captures[pose.key])
              return (
                <Chip
                  key={pose.key}
                  icon={done ? <CheckCircleOutlinedIcon /> : <CameraAltOutlinedIcon />}
                  label={pose.label}
                  color={done ? 'success' : activePose === pose.key ? 'primary' : 'default'}
                  variant={done ? 'filled' : 'outlined'}
                />
              )
            })}
          </Stack>

          <Typography variant="caption" color="text.secondary" fontWeight={700}>
            Đã chọn {capturedCount}/5 ảnh. Có thể lưu từ 1 đến 5 ảnh.
          </Typography>

          <Box
            sx={{
              display: 'grid',
              gridTemplateColumns: { xs: 'repeat(2, 1fr)', sm: 'repeat(5, 1fr)' },
              gap: 1,
            }}
          >
            {POSES.map((pose) => {
              const previewUrl = previewUrls[pose.key]
              return (
                <Box key={pose.key} sx={{ minWidth: 0 }}>
                  <Box
                    sx={{
                      width: '100%',
                      aspectRatio: '4 / 3',
                      borderRadius: 1.5,
                      bgcolor: 'grey.100',
                      overflow: 'hidden',
                      display: 'flex',
                      alignItems: 'center',
                      justifyContent: 'center',
                    }}
                  >
                    {previewUrl ? (
                      <Box
                        component="img"
                        src={previewUrl}
                        alt={pose.label}
                        sx={{ width: '100%', height: '100%', objectFit: 'cover' }}
                      />
                    ) : (
                      <CameraAltOutlinedIcon sx={{ color: 'text.disabled' }} />
                    )}
                  </Box>
                  <Stack spacing={0.5} sx={{ mt: 0.75 }}>
                    <Typography variant="caption" fontWeight={700}>
                      {pose.label}
                    </Typography>
                    <Button
                      size="small"
                      variant="text"
                      startIcon={<CameraAltOutlinedIcon />}
                      onClick={() => handleCapturePose(pose.key)}
                      disabled={!cameraReady || capturing || saving}
                      sx={{ alignSelf: 'flex-start', px: 0, minWidth: 0, fontSize: '0.7rem' }}
                    >
                      {previewUrl ? 'Chụp lại' : 'Chụp'}
                    </Button>
                    {previewUrl && (
                      <Button
                        size="small"
                        color="error"
                        variant="text"
                        startIcon={<DeleteOutlineOutlinedIcon />}
                        onClick={() => clearPose(pose.key)}
                        disabled={capturing || saving}
                        sx={{ alignSelf: 'flex-start', px: 0, minWidth: 0, fontSize: '0.7rem' }}
                      >
                        Xóa ảnh
                      </Button>
                    )}
                  </Stack>
                </Box>
              )
            })}
          </Box>
        </Stack>
        <canvas ref={canvasRef} style={{ display: 'none' }} />
        <input
          ref={fileInputRef}
          type="file"
          accept="image/jpeg,image/png,image/webp"
          multiple
          onChange={handleUploadFiles}
          style={{ display: 'none' }}
        />
      </DialogContent>

      <DialogActions sx={{ px: 3, pb: 3, flexWrap: 'wrap', gap: 1 }}>
        <Button
          startIcon={<ReplayOutlinedIcon />}
          onClick={resetCaptures}
          disabled={capturing || saving || capturedCount === 0}
        >
          Chụp lại
        </Button>
        <Button
          variant="outlined"
          startIcon={<CameraAltOutlinedIcon />}
          onClick={handleAutoCapture}
          disabled={!cameraReady || capturing || saving}
        >
          {capturing ? 'Đang chụp...' : 'Tự chụp 5 góc'}
        </Button>
        <Button
          variant="outlined"
          startIcon={<UploadFileOutlinedIcon />}
          onClick={() => fileInputRef.current?.click()}
          disabled={capturing || saving}
        >
          Tải 1-5 ảnh
        </Button>
        <Button
          variant="contained"
          startIcon={<SaveOutlinedIcon />}
          onClick={handleSave}
          disabled={capturedCount < 1 || capturing || saving}
        >
          {saving ? 'Đang lưu...' : isUpdateMode ? 'Lưu cập nhật' : 'Lưu đăng ký'}
        </Button>
      </DialogActions>
    </Dialog>
  )
}

export default FaceEnrollmentDialog
