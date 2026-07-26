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

const CENTER_POSE_KEY = 'center'
const FRONTAL_STABLE_MS = 900
const FRONTAL_SCAN_INTERVAL_MS = 250
const FRONTAL_SCAN_TIMEOUT_MS = 12_000

const sleep = (ms) => new Promise((resolve) => {
  window.setTimeout(resolve, ms)
})

const getPoint = (value) => {
  if (!value) return null
  const point = Array.isArray(value) ? value[0] : value
  if (point?.x == null || point?.y == null) return null
  return { x: Number(point.x), y: Number(point.y) }
}

const getLandmarkCenter = (face, nameParts) => {
  const landmark = face?.landmarks?.find((item) => {
    const type = String(item?.type || '').toLowerCase()
    return nameParts.some((part) => type.includes(part))
  })
  const points = landmark?.locations || landmark?.points
  if (!points?.length) return null
  const normalized = points.map(getPoint).filter(Boolean)
  if (!normalized.length) return null
  return normalized.reduce((acc, point) => ({
    x: acc.x + point.x / normalized.length,
    y: acc.y + point.y / normalized.length,
  }), { x: 0, y: 0 })
}

const assessFrontalFace = (faces, video) => {
  if (!video?.videoWidth || !video?.videoHeight) {
    return { ready: false, message: 'Camera chua san sang' }
  }
  if (!faces?.length) {
    return { ready: false, message: 'Dua mat vao khung hinh' }
  }
  if (faces.length > 1) {
    return { ready: false, message: 'Chi giu mot khuon mat trong khung' }
  }

  const face = faces[0]
  const box = face.boundingBox || face
  const width = Number(box.width || 0)
  const height = Number(box.height || 0)
  const left = Number(box.x ?? box.left ?? 0)
  const top = Number(box.y ?? box.top ?? 0)
  const faceCenterX = left + width / 2
  const faceCenterY = top + height / 2
  const videoCenterX = video.videoWidth / 2
  const videoCenterY = video.videoHeight / 2
  const widthRatio = width / video.videoWidth
  const heightRatio = height / video.videoHeight
  const centerOffsetX = Math.abs(faceCenterX - videoCenterX) / video.videoWidth
  const centerOffsetY = Math.abs(faceCenterY - videoCenterY) / video.videoHeight

  if (widthRatio < 0.18 || heightRatio < 0.22) {
    return { ready: false, message: 'Tien mat gan camera hon' }
  }
  if (widthRatio > 0.72 || heightRatio > 0.86) {
    return { ready: false, message: 'Lui mat xa camera mot chut' }
  }
  if (centerOffsetX > 0.14 || centerOffsetY > 0.16) {
    return { ready: false, message: 'Can mat vao giua khung' }
  }

  const leftEye = getLandmarkCenter(face, ['left eye', 'left_eye'])
  const rightEye = getLandmarkCenter(face, ['right eye', 'right_eye'])
  if (leftEye && rightEye) {
    const eyeDistance = Math.abs(rightEye.x - leftEye.x)
    const eyeTilt = eyeDistance === 0 ? 1 : Math.abs(rightEye.y - leftEye.y) / eyeDistance
    if (eyeTilt > 0.08) {
      return { ready: false, message: 'Giu dau thang, khong nghieng' }
    }

    const nose = getLandmarkCenter(face, ['nose'])
    if (nose && Math.abs(nose.x - faceCenterX) / width > 0.11) {
      return { ready: false, message: 'Nhin thang vao camera' }
    }

    const mouth = getLandmarkCenter(face, ['mouth', 'lip'])
    if (mouth) {
      const mouthOffset = Math.abs(mouth.x - faceCenterX) / width
      if (mouthOffset > 0.14 || mouth.y <= Math.min(leftEye.y, rightEye.y)) {
        return { ready: false, message: 'Giu mat thang va tu nhien' }
      }
    }
  }

  return { ready: true, message: 'Mat thang da on dinh' }
}

function FaceEnrollmentDialog({ open, child, onClose, onCompleted }) {
  const videoRef = useRef(null)
  const canvasRef = useRef(null)
  const fileInputRef = useRef(null)
  const streamRef = useRef(null)
  const urlsRef = useRef({})
  const faceDetectorRef = useRef(null)
  const autoFrontalRunRef = useRef(0)
  const [cameraReady, setCameraReady] = useState(false)
  const [cameraError, setCameraError] = useState('')
  const [faceDetectorSupported, setFaceDetectorSupported] = useState(false)
  const [frontalCaptureActive, setFrontalCaptureActive] = useState(false)
  const [frontalStatus, setFrontalStatus] = useState('')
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
  const isUpdateMode = ['ENROLLED', 'ACTIVE', 'ENROLLING', 'NEEDS_RECAPTURE', 'FAILED'].includes(child?.faceEnrollment?.status)
  const targetStudentId = child?.rosterStudentId || child?.studentId || child?.id || ''
  const actionLabel = isUpdateMode ? 'Cập nhật khuôn mặt' : 'Đăng ký khuôn mặt'

  useEffect(() => {
    if (!open) return undefined
    let cancelled = false

    async function startCamera() {
      setCameraError('')
      setCameraReady(false)
      setFrontalCaptureActive(false)
      setFrontalStatus('')
      faceDetectorRef.current = null
      setFaceDetectorSupported(false)
      try {
        if (typeof window !== 'undefined' && window.FaceDetector) {
          try {
            faceDetectorRef.current = new window.FaceDetector({ fastMode: true, maxDetectedFaces: 2 })
            setFaceDetectorSupported(true)
          } catch {
            faceDetectorRef.current = null
            setFaceDetectorSupported(false)
          }
        }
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
      autoFrontalRunRef.current += 1
      streamRef.current?.getTracks().forEach((track) => track.stop())
      streamRef.current = null
      setCameraReady(false)
      setFrontalCaptureActive(false)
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
    setFrontalStatus('')
    setFrontalCaptureActive(false)
    autoFrontalRunRef.current += 1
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
    if (!cameraReady || capturing || saving || frontalCaptureActive) return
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

  const captureFrontalCenter = async ({ showSuccess = true } = {}) => {
    if (!faceDetectorRef.current) {
      throw new Error('Trinh duyet chua ho tro FaceDetector. Hay chup mat thang thu cong.')
    }

    const runId = autoFrontalRunRef.current + 1
    autoFrontalRunRef.current = runId
    setFrontalStatus('Dang tim mat thang...')
    setFrontalCaptureActive(true)
    setActivePose(CENTER_POSE_KEY)

    let stableElapsed = 0
    const maxAttempts = Math.ceil(FRONTAL_SCAN_TIMEOUT_MS / FRONTAL_SCAN_INTERVAL_MS)
    try {
      for (let attempt = 0; autoFrontalRunRef.current === runId && attempt < maxAttempts; attempt += 1) {
        const video = videoRef.current
        const faces = await faceDetectorRef.current.detect(video)
        const assessment = assessFrontalFace(faces, video)
        setFrontalStatus(assessment.message)

        if (assessment.ready) {
          stableElapsed += FRONTAL_SCAN_INTERVAL_MS
          if (stableElapsed >= FRONTAL_STABLE_MS) {
            setCountdown(1)
            await sleep(250)
            setCountdown(0)
            setCapturing(true)
            await captureFrame(CENTER_POSE_KEY)
            if (showSuccess) {
              setSuccess('Da tu chup anh mat thang')
            }
            return true
          }
        } else {
          stableElapsed = 0
        }

        await sleep(FRONTAL_SCAN_INTERVAL_MS)
      }

      if (autoFrontalRunRef.current === runId) {
        throw new Error('Chua phat hien mat thang on dinh. Hay dua mat vao giua khung va nhin thang camera.')
      }
      return false
    } finally {
      if (autoFrontalRunRef.current === runId) {
        setFrontalCaptureActive(false)
        setFrontalStatus('')
        setCapturing(false)
        setCountdown(0)
        setActivePose('')
      }
    }
  }

  const handleAutoFrontalCapture = async () => {
    if (!cameraReady || capturing || saving || frontalCaptureActive) return
    setError('')
    setSuccess('')
    try {
      await captureFrontalCenter()
    } catch (captureException) {
      setError(captureException?.message || 'Khong the tu chup mat thang')
    }
  }

  const handleUploadFiles = (event) => {
    const files = Array.from(event.target.files || [])
    event.target.value = ''
    if (files.length === 0) return
    setError('')
    setSuccess('')
    const invalidFile = files.find((file) => !['image/jpeg', 'image/jpg', 'image/png', 'image/webp'].includes(file.type))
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
    if (!cameraReady || capturing || saving || frontalCaptureActive) return
    resetCaptures()
    let centerCaptured = false
    try {
      if (faceDetectorRef.current) {
        centerCaptured = await captureFrontalCenter({ showSuccess: false })
      }
      setCapturing(true)
      for (const pose of POSES) {
        if (pose.key === CENTER_POSE_KEY && centerCaptured) {
          continue
        }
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
    if (!targetStudentId || capturedCount < 1 || saving) {
      if (!targetStudentId) {
        setError('Khong tim thay ID hoc sinh de luu khuon mat')
      }
      return
    }
    setSaving(true)
    setError('')
    setSuccess('')
    try {
      const saveFaceProfile = isUpdateMode ? updateChildFaceMultiAngle : enrollChildFaceMultiAngle
      const response = await saveFaceProfile(targetStudentId, captures)
      const savedCount = response.capturedImageCount ?? capturedCount
      const embeddingDimension = response.embeddingDimension ?? 0
      const needsRecapture = ['NEEDS_RECAPTURE', 'FAILED'].includes(response.enrollmentStatus)
      const vectorMessage = embeddingDimension > 0
        ? `và tạo vector ${embeddingDimension} chiều`
        : 'và đang chờ InsightFace tạo vector'
      const displayedVectorMessage = needsRecapture
        ? 'nhưng InsightFace chưa tạo được vector, vui lòng chụp lại ảnh rõ mặt'
        : vectorMessage
      setSuccess(`${isUpdateMode ? 'Đã cập nhật' : 'Đã lưu'} ${savedCount} ảnh ${displayedVectorMessage}`)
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
    if (capturing || saving || frontalCaptureActive) return
    resetCaptures()
    onClose?.()
  }

  return (
    <Dialog open={open} onClose={handleClose} maxWidth="md" fullWidth>
      <DialogTitle sx={{ pb: 1 }}>
        <Stack direction="row" spacing={2} sx={{ alignItems: 'center', justifyContent: 'space-between' }}>
          <Box>
            <Typography variant="h6" sx={{ fontWeight: 900 }}>
              {actionLabel} học sinh
            </Typography>
            <Typography variant="body2" color="text.secondary">
              {child?.fullName || child?.displayName || 'Học sinh'}
            </Typography>
          </Box>
          <Button
            onClick={handleClose}
            disabled={capturing || saving || frontalCaptureActive}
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
          {!faceDetectorSupported && cameraReady && (
            <Alert severity="info">
              Trinh duyet chua ho tro tu detect mat thang. Van co the bam chup thu cong.
            </Alert>
          )}
          {frontalStatus && <Alert severity="info">{frontalStatus}</Alert>}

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
            {(capturing || frontalCaptureActive || countdown > 0) && (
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
                <Stack spacing={1} sx={{ alignItems: 'center' }}>
                  <Typography variant="h2" sx={{ fontWeight: 900 }}>
                    {countdown || ''}
                  </Typography>
                  <Typography variant="h6" sx={{ fontWeight: 800 }}>
                    {activePoseInfo.label}
                  </Typography>
                  <Typography variant="body2">
                    {frontalCaptureActive ? (frontalStatus || 'Dang detect mat thang') : activePoseInfo.hint}
                  </Typography>
                </Stack>
              </Box>
            )}
          </Box>

          <LinearProgress variant="determinate" value={progress} sx={{ height: 8, borderRadius: 4 }} />

          <Stack direction="row" spacing={1} useFlexGap sx={{ flexWrap: 'wrap' }}>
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

          <Typography variant="caption" color="text.secondary" sx={{ fontWeight: 700 }}>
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
                    <Typography variant="caption" sx={{ fontWeight: 700 }}>
                      {pose.label}
                    </Typography>
                    <Button
                      size="small"
                      variant="text"
                      startIcon={<CameraAltOutlinedIcon />}
                      onClick={() => (pose.key === CENTER_POSE_KEY && faceDetectorSupported ? handleAutoFrontalCapture() : handleCapturePose(pose.key))}
                      disabled={!cameraReady || capturing || saving || frontalCaptureActive}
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
                        disabled={capturing || saving || frontalCaptureActive}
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
          accept="image/jpeg,image/jpg,image/png,image/webp"
          multiple
          onChange={handleUploadFiles}
          style={{ display: 'none' }}
        />
      </DialogContent>

      <DialogActions sx={{ px: 3, pb: 3, flexWrap: 'wrap', gap: 1 }}>
        <Button
          startIcon={<ReplayOutlinedIcon />}
          onClick={resetCaptures}
          disabled={capturing || saving || frontalCaptureActive || capturedCount === 0}
        >
          Chụp lại
        </Button>
        <Button
          variant="outlined"
          startIcon={<CameraAltOutlinedIcon />}
          onClick={handleAutoFrontalCapture}
          disabled={!cameraReady || !faceDetectorSupported || capturing || saving || frontalCaptureActive}
        >
          {frontalCaptureActive ? 'Dang detect...' : 'Auto mat thang'}
        </Button>
        <Button
          variant="outlined"
          startIcon={<CameraAltOutlinedIcon />}
          onClick={handleAutoCapture}
          disabled={!cameraReady || capturing || saving || frontalCaptureActive}
        >
          {capturing ? 'Đang chụp...' : 'Tự chụp 5 góc'}
        </Button>
        <Button
          variant="outlined"
          startIcon={<UploadFileOutlinedIcon />}
          onClick={() => fileInputRef.current?.click()}
          disabled={capturing || saving || frontalCaptureActive}
        >
          Tải 1-5 ảnh
        </Button>
        <Button
          variant="contained"
          startIcon={<SaveOutlinedIcon />}
          onClick={handleSave}
          disabled={!targetStudentId || capturedCount < 1 || capturing || saving || frontalCaptureActive}
        >
          {saving ? 'Đang lưu...' : isUpdateMode ? 'Lưu cập nhật' : 'Lưu đăng ký'}
        </Button>
      </DialogActions>
    </Dialog>
  )
}

export default FaceEnrollmentDialog
