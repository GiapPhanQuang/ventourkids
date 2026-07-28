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
  { key: 'center', label: 'Chinh giua', hint: 'Nhin thang vao camera' },
  { key: 'right', label: 'Phai', hint: 'Quay mat nhe sang phai' },
  { key: 'left', label: 'Trai', hint: 'Quay mat nhe sang trai' },
  { key: 'up', label: 'Len', hint: 'Ngang mat nhe len' },
  { key: 'down', label: 'Xuong', hint: 'Cui mat nhe xuong' },
]

const CENTER_POSE_KEY = 'center'
const FACE_STABLE_MS = 900
const FACE_SCAN_INTERVAL_MS = 250
const FACE_SCAN_TIMEOUT_MS = 12_000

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

const getFaceMetrics = (face, video) => {
  const box = face?.boundingBox || face || {}
  const width = Number(box.width || 0)
  const height = Number(box.height || 0)
  const left = Number(box.x ?? box.left ?? 0)
  const top = Number(box.y ?? box.top ?? 0)
  const faceCenterX = left + width / 2
  const faceCenterY = top + height / 2
  return {
    width,
    height,
    faceCenterX,
    faceCenterY,
    widthRatio: width / video.videoWidth,
    heightRatio: height / video.videoHeight,
    centerOffsetX: Math.abs(faceCenterX - video.videoWidth / 2) / video.videoWidth,
    centerOffsetY: Math.abs(faceCenterY - video.videoHeight / 2) / video.videoHeight,
  }
}

const assessFacePose = (faces, video, poseKey = CENTER_POSE_KEY) => {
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
  const metrics = getFaceMetrics(face, video)
  if (metrics.widthRatio < 0.18 || metrics.heightRatio < 0.22) {
    return { ready: false, message: 'Tien mat gan camera hon' }
  }
  if (metrics.widthRatio > 0.72 || metrics.heightRatio > 0.86) {
    return { ready: false, message: 'Lui mat xa camera mot chut' }
  }
  if (metrics.centerOffsetX > 0.14 || metrics.centerOffsetY > 0.16) {
    return { ready: false, message: 'Can mat vao giua khung' }
  }

  const leftEye = getLandmarkCenter(face, ['left eye', 'left_eye'])
  const rightEye = getLandmarkCenter(face, ['right eye', 'right_eye'])
  const nose = getLandmarkCenter(face, ['nose'])
  const mouth = getLandmarkCenter(face, ['mouth', 'lip'])

  if (!leftEye || !rightEye || !nose) {
    return { ready: true, message: 'Da phat hien mot khuon mat trong khung' }
  }

  const eyeDistance = Math.abs(rightEye.x - leftEye.x)
  const eyeTilt = eyeDistance === 0 ? 1 : Math.abs(rightEye.y - leftEye.y) / eyeDistance
  if (eyeTilt > 0.08) {
    return { ready: false, message: 'Giu dau thang, khong nghieng' }
  }

  const yawOffset = (nose.x - metrics.faceCenterX) / metrics.width
  const pitchOffset = (nose.y - metrics.faceCenterY) / metrics.height

  if (poseKey === CENTER_POSE_KEY) {
    if (Math.abs(yawOffset) > 0.11) {
      return { ready: false, message: 'Nhin thang vao camera' }
    }
    if (mouth) {
      const mouthOffset = Math.abs(mouth.x - metrics.faceCenterX) / metrics.width
      if (mouthOffset > 0.14 || mouth.y <= Math.min(leftEye.y, rightEye.y)) {
        return { ready: false, message: 'Giu mat thang va tu nhien' }
      }
    }
  }
  if (poseKey === 'right' && yawOffset > -0.06) {
    return { ready: false, message: 'Quay mat nhe sang phai' }
  }
  if (poseKey === 'left' && yawOffset < 0.06) {
    return { ready: false, message: 'Quay mat nhe sang trai' }
  }
  if (poseKey === 'up' && pitchOffset > 0.01) {
    return { ready: false, message: 'Ngang mat nhe len' }
  }
  if (poseKey === 'down' && pitchOffset < 0.05) {
    return { ready: false, message: 'Cui mat nhe xuong' }
  }

  return { ready: true, message: `${POSES.find((pose) => pose.key === poseKey)?.label || 'Goc mat'} da on dinh` }
}

function FaceEnrollmentDialog({ open, child, onClose, onCompleted }) {
  const videoRef = useRef(null)
  const canvasRef = useRef(null)
  const fileInputRef = useRef(null)
  const streamRef = useRef(null)
  const urlsRef = useRef({})
  const faceDetectorRef = useRef(null)
  const autoRunRef = useRef(0)
  const [cameraReady, setCameraReady] = useState(false)
  const [cameraError, setCameraError] = useState('')
  const [faceDetectorSupported, setFaceDetectorSupported] = useState(false)
  const [autoCaptureActive, setAutoCaptureActive] = useState(false)
  const [autoStatus, setAutoStatus] = useState('')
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
  const actionLabel = isUpdateMode ? 'Cap nhat khuon mat' : 'Dang ky khuon mat'

  useEffect(() => {
    if (!open) return undefined
    let cancelled = false

    async function startCamera() {
      setCameraError('')
      setCameraReady(false)
      setAutoCaptureActive(false)
      setAutoStatus('')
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
        setCameraError(cameraException?.message || 'Khong mo duoc camera')
      }
    }

    startCamera()

    return () => {
      cancelled = true
      autoRunRef.current += 1
      streamRef.current?.getTracks().forEach((track) => track.stop())
      streamRef.current = null
      setCameraReady(false)
      setAutoCaptureActive(false)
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
    setAutoStatus('')
    setAutoCaptureActive(false)
    autoRunRef.current += 1
  }

  const captureFrame = async (poseKey) => {
    const video = videoRef.current
    const canvas = canvasRef.current
    if (!video || !canvas || !video.videoWidth || !video.videoHeight) {
      throw new Error('Camera chua san sang')
    }

    canvas.width = video.videoWidth
    canvas.height = video.videoHeight
    const context = canvas.getContext('2d')
    context.drawImage(video, 0, 0, canvas.width, canvas.height)

    const blob = await new Promise((resolve) => {
      canvas.toBlob(resolve, 'image/jpeg', 0.9)
    })
    if (!blob) {
      throw new Error('Khong tao duoc anh tu camera')
    }

    const oldUrl = urlsRef.current[poseKey]
    if (oldUrl) URL.revokeObjectURL(oldUrl)
    const nextUrl = URL.createObjectURL(blob)
    urlsRef.current[poseKey] = nextUrl
    setCaptures((current) => ({ ...current, [poseKey]: blob }))
    setPreviewUrls((current) => ({ ...current, [poseKey]: nextUrl }))
    return blob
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
    if (!cameraReady || capturing || saving || autoCaptureActive) return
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
      setError(captureException?.message || 'Khong the chup lai anh')
    } finally {
      setCapturing(false)
      setCountdown(0)
      setActivePose('')
    }
  }

  const waitForPoseDetection = async (poseKey, runId) => {
    if (!faceDetectorRef.current) {
      throw new Error('Trinh duyet chua ho tro FaceDetector. Hay chup theo dem nguoc hoac tai anh len.')
    }

    let stableElapsed = 0
    const maxAttempts = Math.ceil(FACE_SCAN_TIMEOUT_MS / FACE_SCAN_INTERVAL_MS)
    for (let attempt = 0; autoRunRef.current === runId && attempt < maxAttempts; attempt += 1) {
      const video = videoRef.current
      const faces = await faceDetectorRef.current.detect(video)
      const assessment = assessFacePose(faces, video, poseKey)
      setAutoStatus(assessment.message)

      if (assessment.ready) {
        stableElapsed += FACE_SCAN_INTERVAL_MS
        if (stableElapsed >= FACE_STABLE_MS) {
          return true
        }
      } else {
        stableElapsed = 0
      }

      await sleep(FACE_SCAN_INTERVAL_MS)
    }

    if (autoRunRef.current === runId) {
      throw new Error(`Chua phat hien on dinh goc ${POSES.find((pose) => pose.key === poseKey)?.label || poseKey}.`)
    }
    return false
  }

  const captureFrontalCenter = async ({ showSuccess = true } = {}) => {
    const runId = autoRunRef.current + 1
    autoRunRef.current = runId
    setAutoStatus('Dang tim mat thang...')
    setAutoCaptureActive(true)
    setActivePose(CENTER_POSE_KEY)

    try {
      await waitForPoseDetection(CENTER_POSE_KEY, runId)
      setCountdown(1)
      await sleep(250)
      setCountdown(0)
      setCapturing(true)
      await captureFrame(CENTER_POSE_KEY)
      if (showSuccess) {
        setSuccess('Da tu chup anh mat thang')
      }
      return true
    } finally {
      if (autoRunRef.current === runId) {
        setAutoCaptureActive(false)
        setAutoStatus('')
        setCapturing(false)
        setCountdown(0)
        setActivePose('')
      }
    }
  }

  const handleAutoFrontalCapture = async () => {
    if (!cameraReady || capturing || saving || autoCaptureActive) return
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
      setError('Chi ho tro anh JPEG, PNG hoac WebP')
      return
    }
    const emptyPoses = POSES.filter((pose) => !captures[pose.key])
    if (files.length > emptyPoses.length) {
      setError(`Chi co the them ${emptyPoses.length} anh nua`)
      return
    }
    files.forEach((file, index) => {
      setPoseFile(emptyPoses[index].key, file)
    })
  }

  const saveCaptures = async (capturesToSave = captures) => {
    const saveCount = Object.values(capturesToSave).filter(Boolean).length
    if (!targetStudentId || saveCount < POSES.length || saving) {
      if (!targetStudentId) {
        setError('Khong tim thay ID hoc sinh de luu khuon mat')
      } else if (saveCount < POSES.length) {
        setError('Can chup du 5 goc mat truoc khi luu')
      }
      return
    }
    setSaving(true)
    setError('')
    setSuccess('')
    try {
      const saveFaceProfile = isUpdateMode ? updateChildFaceMultiAngle : enrollChildFaceMultiAngle
      const response = await saveFaceProfile(targetStudentId, capturesToSave)
      const savedCount = response.capturedImageCount ?? saveCount
      const embeddingDimension = response.embeddingDimension ?? 0
      const needsRecapture = ['NEEDS_RECAPTURE', 'FAILED'].includes(response.enrollmentStatus)
      const vectorMessage = embeddingDimension > 0
        ? `va tao vector ${embeddingDimension} chieu`
        : 'va dang cho InsightFace tao vector'
      const displayedVectorMessage = needsRecapture
        ? 'nhung InsightFace chua tao duoc vector, vui long chup lai anh ro mat'
        : vectorMessage
      setSuccess(`${isUpdateMode ? 'Da cap nhat' : 'Da luu'} ${savedCount} anh ${displayedVectorMessage}`)
      await onCompleted?.(response)
    } catch (saveException) {
      const message = saveException?.details?.message
        || saveException?.message
        || (isUpdateMode ? 'Khong the cap nhat khuon mat' : 'Khong the luu dang ky khuon mat')
      setError(message)
    } finally {
      setSaving(false)
    }
  }

  const handleAutoCapture = async () => {
    if (!cameraReady || capturing || saving || autoCaptureActive) return
    resetCaptures()
    const nextCaptures = {}
    const runId = autoRunRef.current + 1
    autoRunRef.current = runId
    setError('')
    setSuccess('')

    try {
      setCapturing(true)
      setAutoCaptureActive(Boolean(faceDetectorRef.current))
      for (const pose of POSES) {
        setActivePose(pose.key)
        setAutoStatus(faceDetectorRef.current ? `Dang nhan dien goc ${pose.label}...` : pose.hint)
        if (faceDetectorRef.current) {
          await waitForPoseDetection(pose.key, runId)
          setCountdown(1)
          await sleep(250)
        } else {
          for (let value = 3; value >= 1; value -= 1) {
            setCountdown(value)
            await sleep(700)
          }
        }
        setCountdown(0)
        nextCaptures[pose.key] = await captureFrame(pose.key)
        await sleep(450)
      }
      setSuccess('Da tu chup du 5 goc. Dang luu khuon mat...')
      await saveCaptures(nextCaptures)
    } catch (captureException) {
      setError(captureException?.message || 'Khong the chup du 5 goc mat')
    } finally {
      setCapturing(false)
      setCountdown(0)
      setAutoCaptureActive(false)
      setAutoStatus('')
      setActivePose('')
    }
  }

  const handleSave = () => saveCaptures(captures)

  const handleClose = () => {
    if (capturing || saving || autoCaptureActive) return
    resetCaptures()
    onClose?.()
  }

  return (
    <Dialog open={open} onClose={handleClose} maxWidth="md" fullWidth>
      <DialogTitle sx={{ pb: 1 }}>
        <Stack direction="row" spacing={2} sx={{ alignItems: 'center', justifyContent: 'space-between' }}>
          <Box>
            <Typography variant="h6" sx={{ fontWeight: 900 }}>
              {actionLabel} hoc sinh
            </Typography>
            <Typography variant="body2" color="text.secondary">
              {child?.fullName || child?.displayName || 'Hoc sinh'}
            </Typography>
          </Box>
          <Button
            onClick={handleClose}
            disabled={capturing || saving || autoCaptureActive}
            startIcon={<CloseOutlinedIcon />}
            color="inherit"
          >
            Dong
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
              Trinh duyet chua ho tro tu detect tu dong. Van co the chup theo dem nguoc hoac tai anh len.
            </Alert>
          )}
          {autoStatus && <Alert severity="info">{autoStatus}</Alert>}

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
            {(capturing || autoCaptureActive || countdown > 0) && (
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
                    {autoCaptureActive ? (autoStatus || 'Dang detect khuon mat') : activePoseInfo.hint}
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
            Da chup {capturedCount}/5 anh. Can du 5 goc mat de luu cho diem danh.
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
                      disabled={!cameraReady || capturing || saving || autoCaptureActive}
                      sx={{ alignSelf: 'flex-start', px: 0, minWidth: 0, fontSize: '0.7rem' }}
                    >
                      {previewUrl ? 'Chup lai' : 'Chup'}
                    </Button>
                    {previewUrl && (
                      <Button
                        size="small"
                        color="error"
                        variant="text"
                        startIcon={<DeleteOutlineOutlinedIcon />}
                        onClick={() => clearPose(pose.key)}
                        disabled={capturing || saving || autoCaptureActive}
                        sx={{ alignSelf: 'flex-start', px: 0, minWidth: 0, fontSize: '0.7rem' }}
                      >
                        Xoa anh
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
          disabled={capturing || saving || autoCaptureActive || capturedCount === 0}
        >
          Chup lai
        </Button>
        <Button
          variant="outlined"
          startIcon={<CameraAltOutlinedIcon />}
          onClick={handleAutoFrontalCapture}
          disabled={!cameraReady || !faceDetectorSupported || capturing || saving || autoCaptureActive}
        >
          {autoCaptureActive ? 'Dang detect...' : 'Auto mat thang'}
        </Button>
        <Button
          variant="outlined"
          startIcon={<CameraAltOutlinedIcon />}
          onClick={handleAutoCapture}
          disabled={!cameraReady || capturing || saving || autoCaptureActive}
        >
          {capturing ? 'Dang chup...' : 'Tu chup va luu 5 goc'}
        </Button>
        <Button
          variant="outlined"
          startIcon={<UploadFileOutlinedIcon />}
          onClick={() => fileInputRef.current?.click()}
          disabled={capturing || saving || autoCaptureActive}
        >
          Tai 5 anh
        </Button>
        <Button
          variant="contained"
          startIcon={<SaveOutlinedIcon />}
          onClick={handleSave}
          disabled={!targetStudentId || capturedCount < POSES.length || capturing || saving || autoCaptureActive}
        >
          {saving ? 'Dang luu...' : isUpdateMode ? 'Luu cap nhat' : 'Luu dang ky'}
        </Button>
      </DialogActions>
    </Dialog>
  )
}

export default FaceEnrollmentDialog
