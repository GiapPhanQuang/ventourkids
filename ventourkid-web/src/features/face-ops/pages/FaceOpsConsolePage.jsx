/*
 * ⚠️ DEV/TEST LEFTOVER — NOT a production business feature; NOT modeled as a use case.
 * This web "Face-Ops console" was an early prototype for testing face-assisted attendance
 * on the web BEFORE that flow moved to the mobile app. In the real business, running
 * attendance during a trip (and face enrollment) is done by the Tour Guide / Teacher
 * (mobile) and Parent (enrollment) — it was never a Tour Operator Staff task.
 * Evidence it is a leftover: it is not linked anywhere in the web navigation (reachable only
 * by typing /face-ops), it reuses the FIELD permission ATTENDANCE_OPERATE ("Run face-assisted
 * attendance sessions in the field"), and it largely duplicates existing screens
 * (attendance history = AttendanceHistoryPage, media gallery = StaffTourMediaPage).
 * The corresponding use case (formerly UC-059) has been removed from the use-case catalogue.
 * TODO: delete this console (page + /face-ops route) once confirmed unused.
 */
import { useEffect, useMemo, useRef, useState } from 'react'
import { Link as RouterLink } from 'react-router-dom'
import {
  Alert,
  Box,
  Button,
  Chip,
  Dialog,
  DialogActions,
  DialogContent,
  DialogTitle,
  Divider,
  Grid,
  MenuItem,
  Paper,
  Stack,
  Tab,
  Tabs,
  TextField,
  Typography,
} from '@mui/material'
import CameraAltOutlinedIcon from '@mui/icons-material/CameraAltOutlined'
import CheckCircleOutlineOutlinedIcon from '@mui/icons-material/CheckCircleOutlineOutlined'
import CloseOutlinedIcon from '@mui/icons-material/CloseOutlined'
import CollectionsOutlinedIcon from '@mui/icons-material/CollectionsOutlined'
import FactCheckOutlinedIcon from '@mui/icons-material/FactCheckOutlined'
import HistoryOutlinedIcon from '@mui/icons-material/HistoryOutlined'
import ImageSearchOutlinedIcon from '@mui/icons-material/ImageSearchOutlined'
import PersonSearchOutlinedIcon from '@mui/icons-material/PersonSearchOutlined'
import PlaylistAddCheckOutlinedIcon from '@mui/icons-material/PlaylistAddCheckOutlined'
import SaveOutlinedIcon from '@mui/icons-material/SaveOutlined'
import SearchOutlinedIcon from '@mui/icons-material/SearchOutlined'
import SyncOutlinedIcon from '@mui/icons-material/SyncOutlined'
import UploadFileOutlinedIcon from '@mui/icons-material/UploadFileOutlined'
import VisibilityOutlinedIcon from '@mui/icons-material/VisibilityOutlined'

import AppPageHeader from '../../../shared/components/AppPageHeader'
import AppTextField from '../../../shared/components/AppTextField'
import { viewableMediaUrl } from '../../../shared/utils/mediaUrl'
import ApiResultPanel from '../components/ApiResultPanel'
import FormSection from '../components/FormSection'
import {
  captureFaceAttendanceImage,
  closeAttendanceSession,
  getAttendanceResults,
  getMediaReviewQueue,
  getTripMedia,
  listTripMedia,
  listActiveAttendanceTourCheckpoints,
  listActiveAttendanceTourSessions,
  listActiveAttendanceTourStudents,
  listActiveAttendanceTours,
  moderateTripMedia,
  overrideAttendanceRecord,
  retryTripMediaFaceProcessing,
  searchMedia,
  searchStudentImages,
  startAttendanceSession,
  syncOfflineAttendance,
  uploadTripMedia,
} from '../api/faceOpsApi'
import { parseJsonArray, prettyJson } from '../utils/json'
import { displayPersonName } from '../../roster/constants'

const defaultEmbedding = Array.from({ length: 512 }, () => 0)
const FRONTAL_STABLE_MS = 900
const FRONTAL_SCAN_INTERVAL_MS = 250
const FRONTAL_SCAN_TIMEOUT_MS = 15_000
const mockAttendanceCheckpoints = [
  {
    id: '00000000-0000-4000-8000-00000000c001',
    name: 'Cong truong',
  },
  {
    id: '00000000-0000-4000-8000-00000000c002',
    name: 'Len xe',
  },
  {
    id: '00000000-0000-4000-8000-00000000c003',
    name: 'Diem tham quan',
  },
]
const mockTripMediaTourContexts = [
  {
    tourId: '00000000-0000-4000-8000-00000000b001',
    tourName: 'MUSEUM DISCOVERY TOUR',
    status: 'ACTIVE',
    schoolId: '00000000-0000-4000-8000-00000000f001',
    schoolName: 'Mock School',
    rosterCount: 10,
    activities: [
      {
        id: '00000000-0000-4000-8000-00000000ac01',
        name: 'Museum welcome and orientation',
      },
      {
        id: '00000000-0000-4000-8000-00000000ac02',
        name: 'Ancient artifacts gallery',
      },
      {
        id: '00000000-0000-4000-8000-00000000ac03',
        name: 'Hands-on discovery lab',
      },
    ],
    checkpoints: [
      {
        id: '10000000-0000-4000-8000-00000000c001',
        activityId: '00000000-0000-4000-8000-00000000ac01',
        name: 'Museum entrance',
      },
      {
        id: '10000000-0000-4000-8000-00000000c002',
        activityId: '00000000-0000-4000-8000-00000000ac02',
        name: 'Gallery A checkpoint',
      },
      {
        id: '10000000-0000-4000-8000-00000000c003',
        activityId: '00000000-0000-4000-8000-00000000ac03',
        name: 'Discovery lab station',
      },
      {
        id: '00000000-0000-4000-8000-00000000c001',
        activityId: '',
        name: 'Active tour checkpoint',
      },
    ],
    groups: [
      {
        id: '00000000-0000-4000-8000-00000000c001',
        name: 'Group A - Bus 1',
      },
      {
        id: '00000000-0000-4000-8000-00000000c002',
        name: 'Group B - Bus 2',
      },
    ],
  },
]
const MOCK_TRIP_MEDIA_TOUR_IDS = new Set(mockTripMediaTourContexts.map((tour) => tour.tourId))

function resolveTripMediaTourContext(tourId, activeTours = []) {
  const directContext = mockTripMediaTourContexts.find((tour) => tour.tourId === tourId)
  if (directContext && !activeTours.some((tour) => tour.tourId === tourId)) return directContext
  return null
}

function compactParams(params) {
  return Object.fromEntries(Object.entries(params).filter(([, value]) => value !== undefined && value !== ''))
}

function errorPayload(error) {
  const details = error?.details || error?.response?.data || error?.originalError?.response?.data
  return {
    status: error?.status || error?.response?.status || error?.originalError?.response?.status,
    code: details?.code,
    message: details?.message || error?.message,
    data: details,
  }
}

function makeFormError(message, fields = []) {
  const error = new Error(message)
  error.status = 'FORM'
  error.details = {
    success: false,
    code: 'FORM_VALIDATION',
    message,
    fields,
  }
  return error
}

function formatFileSize(file) {
  if (!file?.size) return ''
  if (file.size < 1024 * 1024) return `${Math.round(file.size / 1024)} KB`
  return `${(file.size / (1024 * 1024)).toFixed(1)} MB`
}

function faceStatusColor(status) {
  if (status === 'COMPLETED') return 'success'
  if (status === 'FAILED') return 'error'
  if (status === 'PROCESSING') return 'warning'
  return 'default'
}

function faceStatusLabel(status) {
  if (status === 'COMPLETED') return 'Đã xử lý'
  if (status === 'FAILED') return 'Xử lý lỗi'
  if (status === 'PROCESSING') return 'Đang xử lý'
  if (status === 'NOT_REQUIRED') return 'Không cần xử lý'
  if (status === 'NOT_STARTED') return 'Chưa xử lý'
  return 'Chưa xử lý'
}

const TOUR_STATUS_LABELS = {
  PENDING_PLANNING: 'Chờ lên kế hoạch',
  PLANNING: 'Đang lên kế hoạch',
  IN_REVIEW: 'Chờ duyệt',
  APPROVED: 'Đã duyệt',
  READY: 'Sẵn sàng',
  IN_PROGRESS: 'Đang diễn ra',
  COMPLETED: 'Hoàn tất',
  CANCELLED: 'Đã huỷ',
  OPEN: 'Đang mở',
  CLOSED: 'Đã đóng',
}

const CHECKPOINT_KIND_LABELS = {
  NORMAL: 'Điểm dừng',
  PICKUP: 'Đón học sinh',
  DROPOFF: 'Trả học sinh',
  MEAL: 'Ăn uống',
}

const FACE_ENROLLMENT_LABELS = {
  ACTIVE: 'Đã đăng ký',
  ENROLLING: 'Đang xử lý',
  NEEDS_RECAPTURE: 'Cần chụp lại',
  NOT_ENROLLED: 'Chưa đăng ký',
  FAILED: 'Thất bại',
}

const MEDIA_TYPE_LABELS = {
  IMAGE: 'Ảnh',
  VIDEO: 'Video',
}

const MEDIA_STATUS_LABELS = {
  PENDING_REVIEW: 'Chờ duyệt',
  APPROVED: 'Đã duyệt',
  REJECTED: 'Đã từ chối',
  HIDDEN: 'Đã ẩn',
  DELETED: 'Đã xóa',
  UNKNOWN: 'Chưa rõ',
}

const UPLOADER_ROLE_LABELS = {
  ADMIN: 'Quản trị viên',
  PARENT: 'Phụ huynh',
  TEACHER: 'Giáo viên',
  TOUR_GUIDE: 'Hướng dẫn viên',
  TOUR_MANAGER: 'Quản lý tour',
  TOUR_OPERATOR_STAFF: 'Vận hành tour',
}

function labeled(map, value, fallback) {
  if (!value) return fallback
  return map[value] || fallback
}

function matchLabel(match) {
  const name = displayPersonName(match.studentDisplayName, null, match.studentId || 'Học sinh')
  const confidence = match.confidence == null ? null : `${Math.round(Number(match.confidence) * 100)}%`
  return confidence ? `${name} (${confidence})` : name
}

const FACE_MATCH_STATUS_ORDER = {
  MATCHED: 0,
  LOW_CONFIDENCE: 1,
  UNKNOWN: 2,
}

function sortedFaceMatches(matches = []) {
  return [...matches].sort((a, b) => {
    const statusA = FACE_MATCH_STATUS_ORDER[a.matchStatus] ?? 9
    const statusB = FACE_MATCH_STATUS_ORDER[b.matchStatus] ?? 9
    if (statusA !== statusB) return statusA - statusB
    return Number(b.confidence || 0) - Number(a.confidence || 0)
  })
}

function attendanceStatusColor(status) {
  const normalized = normalizeAttendanceStatus(status)
  if (normalized === 'PRESENT') return 'success'
  if (normalized === 'ABSENT') return 'error'
  return 'default'
}

function normalizeAttendanceStatus(status) {
  return status === 'LATE' ? 'ABSENT' : status
}

function attendanceStatusLabel(status) {
  const normalized = normalizeAttendanceStatus(status)
  if (normalized === 'PRESENT') return '\u0110\u00e3 \u0111i\u1ec3m danh'
  if (normalized === 'ABSENT') return 'V\u1eafng'
  return 'Ch\u01b0a \u0111i\u1ec3m danh'
}

function attendanceMethodLabel(method) {
  if (method === 'FACE') return 'Face'
  if (method === 'MANUAL') return 'Th\u1ee7 c\u00f4ng'
  if (method === 'OFFLINE') return 'Offline'
  return method || '-'
}

function formatConfidence(value) {
  if (value == null || value === '') return ''
  return `${Math.round(Number(value) * 100)}%`
}

function studentImageUrl(student) {
  return viewableMediaUrl(
    student?.primaryFaceImageUrl,
    student?.profileImageUrl,
    student?.imageUrl,
    student?.primary_face_image_url,
    student?.profile_image_url,
    student?.image_url,
  )
}

const mockMediaImageUrls = {
  '00000000-0000-4000-8000-00000000d201': 'https://images.unsplash.com/photo-1529156069898-49953e39b3ac?auto=format&fit=crop&w=900&q=80',
  's3://ventourkids-mock/media/mock-tour-photo-001.jpg': 'https://images.unsplash.com/photo-1529156069898-49953e39b3ac?auto=format&fit=crop&w=900&q=80',
}

function mediaSearchImageUrl(item) {
  return mockMediaImageUrls[item?.mediaId] || viewableMediaUrl(
    item?.thumbnailUrl,
    item?.fileUrl,
    item?.thumbnail_url,
    item?.file_url,
    item?.imageUrl,
    item?.image_url,
  ) || mockMediaImageUrls[item?.thumbnailUrl]
    || mockMediaImageUrls[item?.fileUrl]
    || mockMediaImageUrls[item?.thumbnail_url]
    || mockMediaImageUrls[item?.file_url]
}

function SearchResultImage({ alt, fallback, url }) {
  const [failed, setFailed] = useState(false)
  if (!url || failed) return fallback
  return (
    <Box
      alt={alt}
      component="img"
      src={url}
      sx={{ height: '100%', objectFit: 'cover', width: '100%' }}
      onError={() => setFailed(true)}
    />
  )
}

function requireValue(value, label) {
  if (!String(value || '').trim()) {
    throw makeFormError(`${label} is required`, [label])
  }
}

function requireFields(values, fields) {
  const missing = fields
    .filter(([key]) => !String(values[key] || '').trim())
    .map(([, label]) => label)
  if (missing.length > 0) {
    throw makeFormError(`Missing required fields: ${missing.join(', ')}`, missing)
  }
}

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
    return { ready: false, message: 'Camera frame is not ready' }
  }
  if (!faces?.length) {
    return { ready: false, message: 'Move face into frame' }
  }
  if (faces.length > 1) {
    return { ready: false, message: 'Keep only one face in frame' }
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
    return { ready: false, message: 'Move closer to camera' }
  }
  if (widthRatio > 0.72 || heightRatio > 0.86) {
    return { ready: false, message: 'Move back a little' }
  }
  if (centerOffsetX > 0.14 || centerOffsetY > 0.16) {
    return { ready: false, message: 'Center face in the oval' }
  }

  const leftEye = getLandmarkCenter(face, ['left eye', 'left_eye'])
  const rightEye = getLandmarkCenter(face, ['right eye', 'right_eye'])
  if (leftEye && rightEye) {
    const eyeDistance = Math.abs(rightEye.x - leftEye.x)
    const eyeTilt = eyeDistance === 0 ? 1 : Math.abs(rightEye.y - leftEye.y) / eyeDistance
    if (eyeTilt > 0.08) {
      return { ready: false, message: 'Keep head straight' }
    }

    const nose = getLandmarkCenter(face, ['nose'])
    if (nose && Math.abs(nose.x - faceCenterX) / width > 0.11) {
      return { ready: false, message: 'Look straight at camera' }
    }
  }

  return { ready: true, message: 'Frontal face is stable' }
}

function FaceOpsConsolePage() {
  const videoRef = useRef(null)
  const canvasRef = useRef(null)
  const cameraStreamRef = useRef(null)
  const previewUrlRef = useRef('')
  const faceDetectorRef = useRef(null)
  const autoScanRunRef = useRef(0)
  const captureSequenceRef = useRef(0)
  const [tab, setTab] = useState('attendance')
  const [loadingAction, setLoadingAction] = useState('')
  const [result, setResult] = useState(null)
  const [error, setError] = useState(null)
  const [cameraActive, setCameraActive] = useState(false)
  const [cameraError, setCameraError] = useState('')
  const [faceDetectorSupported, setFaceDetectorSupported] = useState(false)
  const [autoScanActive, setAutoScanActive] = useState(false)
  const [autoScanStatus, setAutoScanStatus] = useState('')
  const [cameraPreviewUrl, setCameraPreviewUrl] = useState('')
  const [capturedFaceFile, setCapturedFaceFile] = useState(null)
  const [activeTours, setActiveTours] = useState([])
  const [activeToursError, setActiveToursError] = useState('')
  const [loadingActiveTours, setLoadingActiveTours] = useState(false)
  const [activeTourStudents, setActiveTourStudents] = useState([])
  const [activeTourStudentsError, setActiveTourStudentsError] = useState('')
  const [loadingActiveTourStudents, setLoadingActiveTourStudents] = useState(false)
  const [activeTourCheckpoints, setActiveTourCheckpoints] = useState([])
  const [activeTourCheckpointsError, setActiveTourCheckpointsError] = useState('')
  const [loadingActiveTourCheckpoints, setLoadingActiveTourCheckpoints] = useState(false)
  const [attendanceTourSessions, setAttendanceTourSessions] = useState([])
  const [attendanceTourSessionsError, setAttendanceTourSessionsError] = useState('')
  const [loadingAttendanceTourSessions, setLoadingAttendanceTourSessions] = useState(false)
  const [attendanceSessionResults, setAttendanceSessionResults] = useState(null)
  const [attendanceSessionDetailOpen, setAttendanceSessionDetailOpen] = useState(false)

  const [sessionForm, setSessionForm] = useState({
    tourId: '',
    checkpointId: '',
    sessionName: '',
    sessionType: 'FACE',
  })
  const [sessionId, setSessionId] = useState('')
  const [captureForm, setCaptureForm] = useState({
    tourId: '',
    schoolId: '',
    groupId: '',
    checkpointId: '',
    attendanceSessionId: '',
    inputImageUrl: 's3://ventourkids-local/faces/capture.jpg',
    matchThreshold: '0.72',
    topK: '5',
    embedding: prettyJson(defaultEmbedding),
  })
  const [overrideForm, setOverrideForm] = useState({
    sessionId: '',
    studentId: '',
    checkpointId: '',
    finalStatus: 'PRESENT',
    reason: 'Confirmed directly at checkpoint',
  })
  const [offlineRecords, setOfflineRecords] = useState(prettyJson([
    {
      attendanceSessionId: '',
      studentId: '',
      finalStatus: 'PRESENT',
      reason: 'Offline field sync',
    },
  ]))
  const [studentSearch, setStudentSearch] = useState({
    name: '',
    schoolId: '',
    classId: '',
    tourId: '',
    enrolled: 'true',
    page: '0',
    size: '20',
  })
  const [mediaSearchForm, setMediaSearchForm] = useState({
    studentId: '',
    studentName: '',
    tourId: '',
    schoolId: '',
    approved: 'false',
    matchThreshold: '0.72',
    page: '0',
    size: '20',
  })
  const [tripMediaFile, setTripMediaFile] = useState(null)
  const [tripMediaUploadForm, setTripMediaUploadForm] = useState({
    tourId: '',
    activityId: '',
    checkpointId: '',
    groupId: '',
    caption: '',
  })
  const [tripMediaTimelineForm, setTripMediaTimelineForm] = useState({
    tourId: '',
    filter: 'ALL',
    studentId: '',
    studentName: '',
    page: '0',
    size: '12',
  })
  const [tripMediaReviewForm, setTripMediaReviewForm] = useState({
    tourId: '',
    mediaId: '',
    rejectReason: 'Privacy or policy issue',
    page: '0',
    size: '20',
  })
  const [tripMediaItems, setTripMediaItems] = useState([])
  const [tripMediaPage, setTripMediaPage] = useState(null)
  const [tripMediaReviewItems, setTripMediaReviewItems] = useState([])
  const [tripMediaReviewPage, setTripMediaReviewPage] = useState(null)
  const [selectedTripMedia, setSelectedTripMedia] = useState(null)
  const [studentSearchResults, setStudentSearchResults] = useState([])
  const [selectedSearchStudent, setSelectedSearchStudent] = useState(null)
  const [studentSearchLoading, setStudentSearchLoading] = useState(false)
  const [studentSearchError, setStudentSearchError] = useState('')
  const [mediaSearchResults, setMediaSearchResults] = useState([])

  const activeTitle = useMemo(() => {
    if (tab === 'search') return 'Search and Elasticsearch'
    if (tab === 'media') return 'Trip Media'
    return 'Face Attendance'
  }, [tab])
  const canUploadTripMedia = Boolean(tripMediaUploadForm.tourId.trim() && tripMediaFile)
  const canLoadTripMedia = Boolean(tripMediaTimelineForm.tourId.trim())
  const canActOnReviewMedia = Boolean(tripMediaReviewForm.mediaId.trim())
  const hasSessionId = Boolean(sessionId.trim())
  const canSearchSelectedStudentMedia = Boolean(mediaSearchForm.studentId.trim())
  const tripMediaTourOptions = useMemo(() => {
    const byId = new Map()
    activeTours.forEach((tour) => {
      byId.set(tour.tourId, tour)
    })
    return Array.from(byId.values())
  }, [activeTours])
  const selectedTripMediaTourContext = useMemo(
    () => resolveTripMediaTourContext(tripMediaUploadForm.tourId, activeTours),
    [activeTours, tripMediaUploadForm.tourId],
  )
  const tripMediaActivityOptions = selectedTripMediaTourContext?.activities || []
  const tripMediaCheckpointOptions = useMemo(() => {
    const checkpoints = selectedTripMediaTourContext?.checkpoints || []
    if (!tripMediaUploadForm.activityId) return checkpoints
    return checkpoints.filter((checkpoint) => (
      !checkpoint.activityId || checkpoint.activityId === tripMediaUploadForm.activityId
    ))
  }, [selectedTripMediaTourContext, tripMediaUploadForm.activityId])
  const tripMediaGroupOptions = selectedTripMediaTourContext?.groups || []
  const selectedTour = useMemo(
    () => activeTours.find((tour) => tour.tourId === sessionForm.tourId),
    [activeTours, sessionForm.tourId],
  )
  const attendanceCheckpointOptions = activeTourCheckpoints.length > 0
    ? activeTourCheckpoints
    : mockAttendanceCheckpoints.map((checkpoint, index) => ({
      checkpointId: checkpoint.id,
      id: checkpoint.id,
      name: checkpoint.name,
      sortOrder: index + 1,
      kind: 'MOCK',
    }))
  const selectedCheckpoint = useMemo(
    () => attendanceCheckpointOptions.find((checkpoint) => String(checkpoint.checkpointId || checkpoint.id) === String(sessionForm.checkpointId)),
    [attendanceCheckpointOptions, sessionForm.checkpointId],
  )
  const selectedCheckpointSessions = useMemo(
    () => attendanceTourSessions.filter((item) => String(item.checkpointId || '') === String(sessionForm.checkpointId || '')),
    [attendanceTourSessions, sessionForm.checkpointId],
  )
  const latestAttendanceCapture = result?.data?.capture
  const selectedAttendanceCheckpointId = String(captureForm.checkpointId || sessionForm.checkpointId || '').trim()
  const detectedAttendanceStudent = useMemo(() => {
    if (!latestAttendanceCapture) return null
    const ids = [
      latestAttendanceCapture.matchedRosterStudentId,
      latestAttendanceCapture.detectedRosterStudentId,
      latestAttendanceCapture.candidates?.[0]?.rosterStudentId,
      latestAttendanceCapture.candidates?.[0]?.studentId,
    ].filter(Boolean).map(String)

    return activeTourStudents.find((student) => ids.includes(String(student.rosterStudentId || student.studentId)))
      || null
  }, [activeTourStudents, latestAttendanceCapture])
  const detectedAttendanceStudentId = latestAttendanceCapture?.matchedRosterStudentId
    || latestAttendanceCapture?.detectedRosterStudentId
    || latestAttendanceCapture?.candidates?.[0]?.rosterStudentId
    || latestAttendanceCapture?.candidates?.[0]?.studentId
    || ''
  const attendanceRecordByStudentId = useMemo(() => {
    const records = attendanceSessionResults?.records || []
    const checkpointRecords = selectedAttendanceCheckpointId
      ? records.filter((record) => String(record?.checkpointId || '') === selectedAttendanceCheckpointId)
      : records
    return new Map(checkpointRecords
      .filter((record) => record?.rosterStudentId)
      .map((record) => [String(record.rosterStudentId), record]))
  }, [attendanceSessionResults, selectedAttendanceCheckpointId])
  const attendanceStatusCounts = useMemo(() => {
    const counts = { PRESENT: 0, ABSENT: 0, PENDING: 0 }
    activeTourStudents.forEach((student) => {
      const studentId = String(student.rosterStudentId || student.studentId || '')
      const status = normalizeAttendanceStatus(attendanceRecordByStudentId.get(studentId)?.status || 'PENDING')
      counts[status] = (counts[status] || 0) + 1
    })
    return counts
  }, [activeTourStudents, attendanceRecordByStudentId])

  const loadActiveTours = async () => {
    setLoadingActiveTours(true)
    setActiveToursError('')
    try {
      const data = await listActiveAttendanceTours()
      setActiveTours(Array.isArray(data) ? data : [])
    } catch (err) {
      setActiveToursError(errorPayload(err).message || 'Cannot load active tours')
    } finally {
      setLoadingActiveTours(false)
    }
  }

  const loadActiveTourStudents = async (tourId) => {
    if (!tourId) {
      setActiveTourStudents([])
      setActiveTourStudentsError('')
      return
    }
    setLoadingActiveTourStudents(true)
    setActiveTourStudentsError('')
    try {
      const data = await listActiveAttendanceTourStudents(tourId)
      setActiveTourStudents(Array.isArray(data) ? data : [])
    } catch (err) {
      setActiveTourStudents([])
      setActiveTourStudentsError(errorPayload(err).message || 'Cannot load tour students')
    } finally {
      setLoadingActiveTourStudents(false)
    }
  }

  const loadActiveTourCheckpoints = async (tourId) => {
    if (!tourId) {
      setActiveTourCheckpoints([])
      setActiveTourCheckpointsError('')
      return []
    }
    setLoadingActiveTourCheckpoints(true)
    setActiveTourCheckpointsError('')
    try {
      const data = await listActiveAttendanceTourCheckpoints(tourId)
      const checkpoints = Array.isArray(data) ? data : []
      setActiveTourCheckpoints(checkpoints)
      return checkpoints
    } catch (err) {
      setActiveTourCheckpoints([])
      setActiveTourCheckpointsError(errorPayload(err).message || 'Cannot load tour checkpoints')
      return []
    } finally {
      setLoadingActiveTourCheckpoints(false)
    }
  }

  const loadAttendanceTourSessions = async (tourId) => {
    if (!tourId) {
      setAttendanceTourSessions([])
      setAttendanceTourSessionsError('')
      return []
    }
    setLoadingAttendanceTourSessions(true)
    setAttendanceTourSessionsError('')
    try {
      const data = await listActiveAttendanceTourSessions(tourId)
      const sessions = Array.isArray(data) ? data : []
      setAttendanceTourSessions(sessions)
      return sessions
    } catch (err) {
      setAttendanceTourSessions([])
      setAttendanceTourSessionsError(errorPayload(err).message || 'Cannot load attendance sessions')
      return []
    } finally {
      setLoadingAttendanceTourSessions(false)
    }
  }

  useEffect(() => {
    if (tab === 'attendance' || tab === 'media') {
       
      loadActiveTours()
    }
  }, [tab])

  useEffect(() => {
    if (tab !== 'search') return undefined
    const query = studentSearch.name.trim()
    let canceled = false

    if (query.length < 2) {
      const clearId = window.setTimeout(() => {
        if (canceled) return
        setStudentSearchResults([])
        setStudentSearchError('')
        setStudentSearchLoading(false)
      }, 0)
      return () => {
        canceled = true
        window.clearTimeout(clearId)
      }
    }

    const timeoutId = window.setTimeout(async () => {
      setStudentSearchLoading(true)
      setStudentSearchError('')
      try {
        const data = await searchStudentImages(compactParams({
          ...studentSearch,
          page: '0',
          size: studentSearch.size || '10',
        }))
        if (!canceled) {
          setStudentSearchResults(Array.isArray(data?.hits) ? data.hits : [])
        }
      } catch (err) {
        if (!canceled) {
          setStudentSearchResults([])
          setStudentSearchError(errorPayload(err).message || 'Student search failed')
        }
      } finally {
        if (!canceled) {
          setStudentSearchLoading(false)
        }
      }
    }, 400)

    return () => {
      canceled = true
      window.clearTimeout(timeoutId)
    }
  }, [tab, studentSearch])

  useEffect(() => () => {
    autoScanRunRef.current += 1
    cameraStreamRef.current?.getTracks().forEach((track) => track.stop())
    if (previewUrlRef.current) {
      URL.revokeObjectURL(previewUrlRef.current)
    }
  }, [])

  const stopAttendanceCamera = () => {
    autoScanRunRef.current += 1
    cameraStreamRef.current?.getTracks().forEach((track) => track.stop())
    cameraStreamRef.current = null
    faceDetectorRef.current = null
    if (videoRef.current) {
      videoRef.current.srcObject = null
    }
    setAutoScanActive(false)
    setAutoScanStatus('')
    setCameraActive(false)
    setFaceDetectorSupported(false)
  }

  const startAttendanceCamera = async () => {
    setCameraError('')
    setAutoScanStatus('')
    if (!navigator.mediaDevices?.getUserMedia) {
      setCameraError('Camera is not available in this browser.')
      return
    }
    try {
      stopAttendanceCamera()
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
          height: { ideal: 720 },
          width: { ideal: 1280 },
        },
      })
      cameraStreamRef.current = stream
      if (videoRef.current) {
        videoRef.current.srcObject = stream
        await videoRef.current.play()
      }
      setCameraActive(true)
    } catch (err) {
      faceDetectorRef.current = null
      setFaceDetectorSupported(false)
      setCameraError(err?.message || 'Cannot open camera.')
      setCameraActive(false)
    }
  }

  const setCapturedFacePreview = (file) => {
    if (previewUrlRef.current) {
      URL.revokeObjectURL(previewUrlRef.current)
    }
    const previewUrl = URL.createObjectURL(file)
    previewUrlRef.current = previewUrl
    setCameraPreviewUrl(previewUrl)
    setCapturedFaceFile(file)
  }

  const captureAttendanceFrame = async () => {
    const video = videoRef.current
    const canvas = canvasRef.current
    if (!video || !canvas || !cameraActive || video.readyState < 2) {
      throw makeFormError('Camera frame is not ready', ['Camera'])
    }
    const width = video.videoWidth || 1280
    const height = video.videoHeight || 720
    canvas.width = width
    canvas.height = height
    const context = canvas.getContext('2d')
    context.drawImage(video, 0, 0, width, height)
    const blob = await new Promise((resolve) => canvas.toBlob(resolve, 'image/jpeg', 0.9))
    if (!blob) {
      throw makeFormError('Cannot capture camera image', ['Camera'])
    }
    captureSequenceRef.current += 1
    const file = new File([blob], `attendance-scan-${captureSequenceRef.current}.jpg`, { type: 'image/jpeg' })
    setCapturedFacePreview(file)
    return file
  }

  const rememberAttendanceSession = (nextSessionId) => {
    if (!nextSessionId) return
    setSessionId(nextSessionId)
    setCaptureForm((prev) => ({
      ...prev,
      attendanceSessionId: nextSessionId,
    }))
    setOverrideForm((prev) => ({ ...prev, sessionId: nextSessionId }))
  }

  const runRequest = async (label, fn) => {
    setLoadingAction(label)
    setError(null)
    try {
      const data = await fn()
      setResult({ action: label, receivedAt: new Date().toISOString(), data })
      if (data?.sessionId) {
        rememberAttendanceSession(data.sessionId)
      }
      if (data?.checkpointId) {
        const checkpointId = String(data.checkpointId)
        setSessionForm((prev) => ({ ...prev, checkpointId }))
        setCaptureForm((prev) => ({ ...prev, checkpointId }))
        setOverrideForm((prev) => ({ ...prev, checkpointId }))
      }
      if (data?.attendanceResults) {
        setAttendanceSessionResults(data.attendanceResults)
      } else if (data?.sessionId && Array.isArray(data?.records)) {
        setAttendanceSessionResults(data)
      }
    } catch (err) {
      setError(errorPayload(err))
      setResult({ action: label, receivedAt: new Date().toISOString() })
    } finally {
      setLoadingAction('')
    }
  }

  const isLoading = (label) => loadingAction === label

  const setAttendanceCheckpoint = (checkpointId) => {
    setSessionForm((prev) => ({ ...prev, checkpointId }))
    setCaptureForm((prev) => ({ ...prev, checkpointId }))
    setOverrideForm((prev) => ({ ...prev, checkpointId }))
  }

  const selectAttendanceSession = (attendanceSession) => runRequest('Get attendance results', async () => {
    const nextSessionId = attendanceSession?.sessionId
    requireValue(nextSessionId, 'Session ID')
    rememberAttendanceSession(nextSessionId)
    if (attendanceSession?.checkpointId) {
      setAttendanceCheckpoint(String(attendanceSession.checkpointId))
    }
    return refreshAttendanceResults(nextSessionId)
  })

  const selectAttendanceTour = async (tourId) => {
    const tour = activeTours.find((item) => item.tourId === tourId)
    const checkpoints = await loadActiveTourCheckpoints(tourId)
    const firstCheckpointId = checkpoints[0]?.checkpointId || mockAttendanceCheckpoints[0].id
    const checkpointId = checkpoints.some((checkpoint) => String(checkpoint.checkpointId) === String(sessionForm.checkpointId))
      ? sessionForm.checkpointId
      : firstCheckpointId
    setSessionForm((prev) => ({ ...prev, tourId, checkpointId }))
    setSessionId('')
    setAttendanceSessionResults(null)
    setAttendanceSessionDetailOpen(false)
    setCaptureForm((prev) => ({
      ...prev,
      tourId,
      schoolId: tour?.schoolId || prev.schoolId,
      checkpointId,
      attendanceSessionId: '',
    }))
    setOverrideForm((prev) => ({ ...prev, sessionId: '', checkpointId }))
    loadActiveTourStudents(tourId)
    loadAttendanceTourSessions(tourId)
  }

  const startSession = () => runRequest('Start attendance session', async () => {
    requireValue(sessionForm.tourId, 'Active tour')
    requireValue(sessionForm.checkpointId, 'Checkpoint ID')
    const payload = {
      tourId: sessionForm.tourId,
      checkpointId: sessionForm.checkpointId,
      sessionName: sessionForm.sessionName.trim(),
      sessionType: sessionForm.sessionType,
      groupIds: [],
    }
    const started = await startAttendanceSession(payload)
    const nextSessionId = started?.sessionId
    if (!nextSessionId) {
      return started
    }
    const attendanceResults = await getAttendanceResults(nextSessionId)
    setAttendanceSessionResults(attendanceResults)
    setAttendanceTourSessions((prev) => [
      {
        sessionId: nextSessionId,
        checkpointId: started.checkpointId || sessionForm.checkpointId,
        sessionType: sessionForm.sessionType,
        sessionName: sessionForm.sessionName.trim(),
        status: started.status || 'OPEN',
        startedAt: new Date().toISOString(),
        summary: attendanceResults?.summary || { PENDING: started.studentCount || 0 },
      },
      ...prev.filter((item) => item.sessionId !== nextSessionId),
    ])
    return { ...started, attendanceResults }
  })

  const refreshAttendanceResults = async (targetSessionId = sessionId) => {
    requireValue(targetSessionId, 'Session ID')
    const data = await getAttendanceResults(targetSessionId)
    setAttendanceSessionResults(data)
    return data
  }

  const showAttendanceSessionDetails = () => {
    setAttendanceSessionDetailOpen(true)
    return runRequest('Get attendance results', () => refreshAttendanceResults())
  }

  const markStudentAttendance = (student, finalStatus) => {
    const studentId = String(student?.rosterStudentId || student?.studentId || '').trim()
    const label = finalStatus === 'ABSENT'
      ? 'Mark student absent'
      : 'Mark student present'
    return runRequest(label, async () => {
      requireValue(sessionId, 'Session ID')
      requireValue(selectedAttendanceCheckpointId, 'Checkpoint ID')
      requireValue(studentId, 'Roster Student ID')
      const override = await overrideAttendanceRecord(sessionId, studentId, {
        finalStatus,
        reason: finalStatus === 'ABSENT'
          ? 'Manual absent from Face Ops roster'
          : 'Manual present from Face Ops roster',
        checkpointId: selectedAttendanceCheckpointId,
      })
      const attendanceResults = await refreshAttendanceResults(sessionId)
      return { override, attendanceResults }
    })
  }

  const ensureAttendanceSessionForScan = async () => {
    const currentSessionId = String(captureForm.attendanceSessionId || sessionId || '').trim()
    if (currentSessionId) {
      return currentSessionId
    }

    const tourId = String(sessionForm.tourId || captureForm.tourId || '').trim()
    const checkpointId = String(captureForm.checkpointId || sessionForm.checkpointId || '').trim()
    requireValue(tourId, 'Active tour')
    requireValue(checkpointId, 'Checkpoint ID')
    setAutoScanStatus('Starting attendance session...')
    const started = await startAttendanceSession({
      tourId,
      checkpointId,
      sessionName: sessionForm.sessionName.trim(),
      sessionType: sessionForm.sessionType,
      groupIds: [],
    })
    const nextSessionId = started?.sessionId
    if (!nextSessionId) {
      throw makeFormError('Cannot start attendance session before scan', ['Attendance Session ID'])
    }
    rememberAttendanceSession(nextSessionId)
    return nextSessionId
  }

  const scanFaceAttendanceFile = async (file, attendanceSessionId) => {
    requireFields(captureForm, [
      ['tourId', 'Tour ID'],
      ['checkpointId', 'Checkpoint ID'],
    ])
    if (!file) {
      throw makeFormError('Capture or upload a face image first', ['Face image'])
    }
    const scanSessionId = attendanceSessionId || await ensureAttendanceSessionForScan()
    const payload = compactParams({
      tourId: captureForm.tourId,
      schoolId: captureForm.schoolId,
      groupId: captureForm.groupId,
      checkpointId: captureForm.checkpointId,
      attendanceSessionId: scanSessionId,
      matchThreshold: Number(captureForm.matchThreshold),
      topK: Number(captureForm.topK),
    })
    const capture = await captureFaceAttendanceImage(payload, file)
    let attendanceResults = null
    if (scanSessionId) {
      attendanceResults = await getAttendanceResults(scanSessionId)
      setAttendanceSessionResults(attendanceResults)
    }
    return { capture, attendanceResults }
  }

  const captureFaceImage = () => runRequest('Capture attendance image', async () => {
    const file = await captureAttendanceFrame()
    setAutoScanStatus('Đã chụp ảnh. Bấm Gửi lưu điểm danh để lưu kết quả.')
    return {
      fileName: file.name,
      fileSize: file.size,
      nextStep: 'submit-attendance-capture',
    }
  })

  const submitFaceScan = () => runRequest('Submit attendance capture', async () => {
    const file = capturedFaceFile
    return scanFaceAttendanceFile(file)
  })

  const closeCurrentAttendanceSession = () => runRequest('Close attendance session', async () => {
    requireValue(sessionId, 'Session ID')
    const closed = await closeAttendanceSession(sessionId)
    const attendanceResults = await refreshAttendanceResults(sessionId)
    if (sessionForm.tourId) {
      await loadAttendanceTourSessions(sessionForm.tourId)
    }
    setAutoScanStatus('Đã kết thúc session. Học sinh chưa điểm danh được tự động đánh vắng.')
    return { ...closed, attendanceResults }
  })

  const latestDetectedStudentMessage = (scanResult) => {
    const capture = scanResult?.capture
    if (capture?.result !== 'MATCHED') {
      return 'Chưa nhận diện được học sinh, tiếp tục quét.'
    }
    const ids = [
      capture.matchedRosterStudentId,
      capture.detectedRosterStudentId,
      capture.candidates?.[0]?.rosterStudentId,
      capture.candidates?.[0]?.studentId,
    ].filter(Boolean).map(String)
    const student = activeTourStudents.find((item) => ids.includes(String(item.rosterStudentId || item.studentId)))
    const confidence = capture.confidence == null ? '' : ` (${Math.round(Number(capture.confidence) * 100)}%)`
    if (!student) return `Đã điểm danh thành công${confidence}.`
    return `Đã điểm danh ${displayPersonName(student.fullName, student.fullNameMasked, 'Học sinh')}${student.className ? ` - lớp ${student.className}` : ''}${confidence}.`
  }

  const cancelAutoScan = () => {
    autoScanRunRef.current += 1
    setAutoScanActive(false)
    setAutoScanStatus('')
  }

  const autoCaptureFaceAttendance = () => runRequest('Auto capture attendance image', async () => {
    requireFields(captureForm, [
      ['tourId', 'Tour ID'],
      ['checkpointId', 'Checkpoint ID'],
    ])
    if (!cameraActive) {
      throw makeFormError('Open camera before auto capture', ['Camera'])
    }

    if (!faceDetectorRef.current) {
      setAutoScanActive(true)
      try {
        setAutoScanStatus('Browser cannot detect face automatically. Capturing after countdown...')
        await new Promise((resolve) => {
          window.setTimeout(resolve, 1500)
        })
        const file = await captureAttendanceFrame()
        setAutoScanStatus('Đã chụp ảnh. Đang gửi điểm danh...')
        const scanResult = await scanFaceAttendanceFile(file)
        setAutoScanStatus(scanResult.capture?.result === 'MATCHED'
          ? 'Đã nhận diện và lưu điểm danh.'
          : 'Đã chụp ảnh và hiển thị kết quả cần kiểm tra.')
        return {
          fileName: file.name,
          fileSize: file.size,
          mode: 'countdown',
          ...scanResult,
        }
      } finally {
        setAutoScanActive(false)
      }
    }

    const runId = autoScanRunRef.current + 1
    autoScanRunRef.current = runId
    setAutoScanActive(true)
    let stableElapsed = 0
    const maxAttempts = Math.ceil(FRONTAL_SCAN_TIMEOUT_MS / FRONTAL_SCAN_INTERVAL_MS)

    try {
      setAutoScanStatus('Waiting for frontal face...')
      for (let attempt = 0; autoScanRunRef.current === runId && attempt < maxAttempts; attempt += 1) {
        const faces = await faceDetectorRef.current.detect(videoRef.current)
        const assessment = assessFrontalFace(faces, videoRef.current)
        setAutoScanStatus(assessment.message)

        if (assessment.ready) {
          stableElapsed += FRONTAL_SCAN_INTERVAL_MS
          if (stableElapsed >= FRONTAL_STABLE_MS) {
            setAutoScanStatus('Face detected. Capturing and sending attendance...')
            const file = await captureAttendanceFrame()
            const scanResult = await scanFaceAttendanceFile(file)
            setAutoScanStatus(scanResult.capture?.result === 'MATCHED'
              ? 'Đã nhận diện và lưu điểm danh.'
              : 'Đã chụp ảnh và hiển thị kết quả cần kiểm tra.')
            return {
              fileName: file.name,
              fileSize: file.size,
              mode: 'face-detector',
              ...scanResult,
            }
          }
        } else {
          stableElapsed = 0
        }

        await new Promise((resolve) => {
          window.setTimeout(resolve, FRONTAL_SCAN_INTERVAL_MS)
        })
      }

      if (autoScanRunRef.current !== runId) {
        throw makeFormError('Auto capture canceled', ['Face'])
      }
      throw makeFormError('No stable frontal face detected. Center the face and look straight at the camera.', ['Face'])
    } finally {
      if (autoScanRunRef.current === runId) {
        setAutoScanActive(false)
      }
    }
  })

  const startContinuousFaceAttendance = () => runRequest('Continuous face attendance', async () => {
    requireFields(captureForm, [
      ['tourId', 'Tour ID'],
      ['checkpointId', 'Checkpoint ID'],
    ])
    if (sessionForm.sessionType !== 'FACE') {
      throw makeFormError('Continuous scan is available for face attendance sessions only', ['Session mode'])
    }
    if (!cameraActive) {
      throw makeFormError('Open camera before continuous scan', ['Camera'])
    }

    const scanSessionId = await ensureAttendanceSessionForScan()
    const runId = autoScanRunRef.current + 1
    autoScanRunRef.current = runId
    setAutoScanActive(true)

    const pause = (ms) => new Promise((resolve) => {
      window.setTimeout(resolve, ms)
    })
    let scans = 0
    try {
      setAutoScanStatus('Đang sẵn sàng quét học sinh đầu tiên...')
      while (autoScanRunRef.current === runId) {
        if (faceDetectorRef.current) {
          let stableElapsed = 0
          const maxAttempts = Math.ceil(FRONTAL_SCAN_TIMEOUT_MS / FRONTAL_SCAN_INTERVAL_MS)
          for (let attempt = 0; autoScanRunRef.current === runId && attempt < maxAttempts; attempt += 1) {
            const faces = await faceDetectorRef.current.detect(videoRef.current)
            const assessment = assessFrontalFace(faces, videoRef.current)
            setAutoScanStatus(assessment.ready ? 'Giữ khuôn mặt ổn định...' : assessment.message)
            if (assessment.ready) {
              stableElapsed += FRONTAL_SCAN_INTERVAL_MS
              if (stableElapsed >= FRONTAL_STABLE_MS) break
            } else {
              stableElapsed = 0
            }
            await pause(FRONTAL_SCAN_INTERVAL_MS)
          }
          if (autoScanRunRef.current !== runId) break
        } else {
          setAutoScanStatus('Trình duyệt không hỗ trợ FaceDetector, tự chụp sau 1.5 giây...')
          await pause(1500)
        }

        setAutoScanStatus('Đã thấy khuôn mặt. Đang gửi điểm danh...')
        const file = await captureAttendanceFrame()
        const scanResult = await scanFaceAttendanceFile(file, scanSessionId)
        scans += 1
        const message = latestDetectedStudentMessage(scanResult)
        setAutoScanStatus(`${message} Mời học sinh tiếp theo vào khung hình.`)
        setResult({
          action: 'Continuous face attendance',
          receivedAt: new Date().toISOString(),
          data: {
            fileName: file.name,
            fileSize: file.size,
            scanNumber: scans,
            mode: faceDetectorRef.current ? 'face-detector-loop' : 'countdown-loop',
            ...scanResult,
          },
        })
        await pause(1400)
      }

      return {
        attendanceSessionId: scanSessionId,
        scans,
        status: 'STOPPED',
      }
    } finally {
      if (autoScanRunRef.current === runId) {
        setAutoScanActive(false)
      }
    }
  })

  const updateStudentMediaSearch = (field, value) => {
    setSelectedSearchStudent(null)
    setMediaSearchResults([])
    setStudentSearch((prev) => ({ ...prev, [field]: value, page: '0' }))
    if (field === 'name') {
      setMediaSearchForm((prev) => ({ ...prev, studentId: '', studentName: value, page: '0' }))
    }
    if (field === 'tourId' || field === 'schoolId') {
      setMediaSearchForm((prev) => ({ ...prev, [field]: value, page: '0' }))
    }
  }

  const mediaParamsForStudent = (student = selectedSearchStudent, overrides = {}) => compactParams({
    studentId: student?.studentId || mediaSearchForm.studentId,
    studentName: (student || mediaSearchForm.studentId) ? '' : mediaSearchForm.studentName || studentSearch.name,
    tourId: student?.tourId || mediaSearchForm.tourId || studentSearch.tourId,
    schoolId: student?.schoolId || mediaSearchForm.schoolId || studentSearch.schoolId,
    approved: mediaSearchForm.approved || 'false',
    matchThreshold: mediaSearchForm.matchThreshold || '0.72',
    page: mediaSearchForm.page || '0',
    size: mediaSearchForm.size || '20',
    ...overrides,
  })

  const loadMediaForSearchStudent = async (student = selectedSearchStudent, overrides = {}) => {
    const params = mediaParamsForStudent(student, overrides)
    requireValue(params.studentId, 'Selected Student ID')
    const data = await searchMedia(params)
    setMediaSearchResults(Array.isArray(data?.hits) ? data.hits : [])
    return data
  }

  const searchStudentImagesWithMedia = () => runRequest('Search students and media', async () => {
    requireValue(studentSearch.name, 'Name')
    setMediaSearchResults([])
    const studentData = await searchStudentImages(compactParams({ ...studentSearch, page: '0' }))
    const hits = Array.isArray(studentData?.hits) ? studentData.hits : []
    setStudentSearchResults(hits)
    const selected = selectedSearchStudent && hits.some((student) => student.studentId === selectedSearchStudent.studentId)
      ? selectedSearchStudent
      : null
    const mediaData = selected ? await loadMediaForSearchStudent(selected, { page: '0' }) : null
    return {
      students: studentData,
      matchedMedia: mediaData,
    }
  })

  const searchDetectedStudentMedia = () => runRequest('Search media', async () => {
    requireValue(mediaSearchForm.studentId, 'Selected Student ID')
    return loadMediaForSearchStudent()
  })

  const selectSearchStudent = (student) => {
    const studentName = displayPersonName(student?.fullName, student?.fullNameMasked, studentSearch.name || 'Học sinh')
    setSelectedSearchStudent(student)
    setStudentSearch((prev) => ({
      ...prev,
      name: studentName,
      schoolId: student?.schoolId || prev.schoolId,
      classId: student?.classId || prev.classId,
      tourId: student?.tourId || prev.tourId,
      page: '0',
    }))
    setMediaSearchForm((prev) => ({
      ...prev,
      studentId: student?.studentId || '',
      studentName,
      tourId: student?.tourId || prev.tourId,
      schoolId: student?.schoolId || prev.schoolId,
      page: '0',
    }))
    return runRequest('Search selected student media', () => loadMediaForSearchStudent(student, { page: '0' }))
  }

  const selectTripMediaTour = (tourId) => {
    const context = resolveTripMediaTourContext(tourId, activeTours)
    const activityId = context?.activities?.[0]?.id || ''
    const checkpointId = context?.checkpoints?.find((checkpoint) => checkpoint.activityId === activityId)?.id
      || context?.checkpoints?.[0]?.id
      || ''
    const groupId = context?.groups?.[0]?.id || ''
    setTripMediaUploadForm((prev) => ({
      ...prev,
      tourId,
      activityId,
      checkpointId,
      groupId,
    }))
    setTripMediaTimelineForm((prev) => ({ ...prev, tourId }))
    setTripMediaReviewForm((prev) => ({ ...prev, tourId }))
  }

  const selectTripMediaActivity = (activityId) => {
    const checkpointId = selectedTripMediaTourContext?.checkpoints?.find((checkpoint) => checkpoint.activityId === activityId)?.id
      || selectedTripMediaTourContext?.checkpoints?.find((checkpoint) => !checkpoint.activityId)?.id
      || ''
    setTripMediaUploadForm((prev) => ({
      ...prev,
      activityId,
      checkpointId,
    }))
  }

  const submitTripMediaUpload = () => runRequest('Upload trip media', async () => {
    requireValue(tripMediaUploadForm.tourId, 'Tour ID')
    if (MOCK_TRIP_MEDIA_TOUR_IDS.has(tripMediaUploadForm.tourId.trim())) {
      throw makeFormError(
        'Tour ID này chỉ là dữ liệu demo trên UI và không tồn tại trong operation_plans. Hãy chọn active tour thật từ danh sách.',
        ['Tour ID'],
      )
    }
    if (!tripMediaFile) {
      throw makeFormError('Trip image or video file is required', ['Trip media file'])
    }
    const payload = compactParams({
      tourId: tripMediaUploadForm.tourId,
      activityId: tripMediaUploadForm.activityId,
      checkpointId: tripMediaUploadForm.checkpointId,
      groupId: tripMediaUploadForm.groupId,
      caption: tripMediaUploadForm.caption,
    })
    const data = await uploadTripMedia(payload, tripMediaFile)
    setTripMediaTimelineForm((prev) => ({ ...prev, tourId: tripMediaUploadForm.tourId }))
    setTripMediaReviewForm((prev) => ({
      ...prev,
      tourId: tripMediaUploadForm.tourId,
      mediaId: data?.mediaId ? String(data.mediaId) : prev.mediaId,
    }))
    return data
  })

  const loadTripMediaTimeline = () => runRequest('Load trip media posts', async () => {
    requireValue(tripMediaTimelineForm.tourId, 'Tour ID')
    const params = compactParams({
      filter: tripMediaTimelineForm.filter,
      studentId: tripMediaTimelineForm.studentId,
      studentName: tripMediaTimelineForm.studentName,
      page: tripMediaTimelineForm.page,
      size: tripMediaTimelineForm.size,
      sort: 'createdAt,desc',
    })
    const data = await listTripMedia(tripMediaTimelineForm.tourId, params)
    setTripMediaItems(Array.isArray(data?.content) ? data.content : [])
    setTripMediaPage(data || null)
    setSelectedTripMedia(null)
    return data
  })

  const viewTripMediaPost = (mediaId) => runRequest('View trip media post', async () => {
    requireValue(mediaId, 'Media ID')
    const data = await getTripMedia(mediaId)
    setSelectedTripMedia(data)
    return data
  })

  const loadTripMediaReviewQueue = () => runRequest('Load media review queue', async () => {
    const params = compactParams({
      tourId: tripMediaReviewForm.tourId,
      page: tripMediaReviewForm.page,
      size: tripMediaReviewForm.size,
      sort: 'createdAt,desc',
    })
    const data = await getMediaReviewQueue(params)
    const items = Array.isArray(data?.content) ? data.content : []
    setTripMediaReviewItems(items)
    setTripMediaReviewPage(data || null)
    const selectedItem = items.find((item) => item.id === tripMediaReviewForm.mediaId)
    if (selectedItem) {
      setSelectedTripMedia(selectedItem)
    }
    return data
  })

  const selectTripMediaReviewItem = (item) => {
    setTripMediaReviewForm((prev) => ({
      ...prev,
      tourId: item.tourId || prev.tourId,
      mediaId: item.id || prev.mediaId,
    }))
    setSelectedTripMedia(item)
  }

  const retryTripMediaFace = (mediaId = tripMediaReviewForm.mediaId) => runRequest('Retry trip media face processing', async () => {
    requireValue(mediaId, 'Media ID')
    const data = await retryTripMediaFaceProcessing(mediaId)
    setSelectedTripMedia(data)
    setTripMediaReviewForm((prev) => ({
      ...prev,
      tourId: data?.tourId || prev.tourId,
      mediaId: data?.id || mediaId,
    }))
    setTripMediaReviewItems((prev) => prev.map((item) => (item.id === data?.id ? data : item)))
    return data
  })

  const moderateTripMediaReview = (decision, mediaId = tripMediaReviewForm.mediaId) => runRequest(
    decision === 'APPROVE' ? 'Approve trip media' : 'Reject trip media',
    async () => {
      requireValue(mediaId, 'Media ID')
      if (decision === 'REJECT') {
        requireValue(tripMediaReviewForm.rejectReason, 'Reject reason')
      }
      const data = await moderateTripMedia(mediaId, compactParams({
        decision,
        reason: decision === 'REJECT' ? tripMediaReviewForm.rejectReason : '',
      }))
      setSelectedTripMedia(data)
      setTripMediaReviewItems((prev) => prev.filter((item) => item.id !== mediaId))
      setTripMediaTimelineForm((prev) => ({ ...prev, tourId: data?.tourId || prev.tourId }))
      return data
    },
  )

  const attendancePanel = (
    <Stack spacing={2.5}>
      <FormSection
        title="Attendance Check"
        action={(
          <Stack direction="row" spacing={1} useFlexGap sx={{ flexWrap: 'wrap' }}>
            <Button disabled={loadingActiveTours} loading={loadingActiveTours} onClick={loadActiveTours} startIcon={<SearchOutlinedIcon />} variant="outlined">Refresh</Button>
            <Button disabled={!sessionForm.tourId} loading={isLoading('Start attendance session')} onClick={startSession} startIcon={<FactCheckOutlinedIcon />} variant="contained">Start</Button>
            <Button disabled={!hasSessionId} loading={isLoading('Get attendance results')} onClick={showAttendanceSessionDetails} startIcon={<PlaylistAddCheckOutlinedIcon />} variant="outlined">{'Chi ti\u1ebft session'}</Button>
            <Button color="error" disabled={!hasSessionId} loading={isLoading('Close attendance session')} onClick={() => runRequest('Close attendance session', () => closeAttendanceSession(sessionId))} startIcon={<CloseOutlinedIcon />} variant="outlined">Close</Button>
          </Stack>
        )}
      >
        <Grid container spacing={2}>
          <Grid size={{ xs: 12 }}>
            <TextField
              select
              fullWidth
              helperText={selectedTour ? `${selectedTour.schoolName || 'Unknown school'} | ${selectedTour.rosterCount} students | ${selectedTour.status}` : 'Choose an active tour to view its student roster'}
              label="Active tour"
              size="small"
              value={sessionForm.tourId}
              onChange={(e) => selectAttendanceTour(e.target.value)}
            >
              {activeTours.length === 0 ? (
                <MenuItem disabled value="">
                  {loadingActiveTours ? 'Loading active tours...' : 'No active tours'}
                </MenuItem>
              ) : activeTours.map((tour) => (
                <MenuItem key={tour.tourId} value={tour.tourId}>
                  {tour.tourName} | {tour.schoolName || 'Unknown school'} | {tour.tourDate}
                </MenuItem>
              ))}
            </TextField>
          </Grid>
          <Grid size={{ xs: 12, md: 7 }}>
            <TextField
              select
              fullWidth
              helperText={sessionForm.checkpointId ? `ID: ${sessionForm.checkpointId}` : 'Chon checkpoint mock de luu diem danh theo tung diem'}
              label="Checkpoint ID"
              size="small"
              value={sessionForm.checkpointId}
              onChange={(event) => {
                setAttendanceCheckpoint(event.target.value)
              }}
            >
              {mockAttendanceCheckpoints.map((checkpoint) => (
                <MenuItem key={checkpoint.id} value={checkpoint.id}>
                  {checkpoint.name} | {checkpoint.id}
                </MenuItem>
              ))}
            </TextField>
          </Grid>
          <Grid size={{ xs: 12, md: 5 }}>
            <Stack direction="row" spacing={1} useFlexGap sx={{ flexWrap: 'wrap' }}>
              {mockAttendanceCheckpoints.map((checkpoint) => (
                <Chip
                  key={checkpoint.id}
                  color={sessionForm.checkpointId === checkpoint.id ? 'primary' : 'default'}
                  label={checkpoint.name}
                  onClick={() => setAttendanceCheckpoint(checkpoint.id)}
                  size="small"
                  variant={sessionForm.checkpointId === checkpoint.id ? 'filled' : 'outlined'}
                />
              ))}
            </Stack>
          </Grid>
          <Grid size={{ xs: 12 }}>
            <Stack
              direction="row"
              spacing={1}
              sx={{
                flexWrap: 'wrap',
                minWidth: 0,
                width: '100%',
                '& .MuiChip-root': {
                  maxWidth: '100%',
                },
                '& .MuiChip-label': {
                  overflow: 'hidden',
                  textOverflow: 'ellipsis',
                },
              }}
              useFlexGap
            >
              <Chip label={labeled(TOUR_STATUS_LABELS, selectedTour?.status, 'Chưa chọn tour')} size="small" />
              <Chip label={`${activeTourStudents.length || selectedTour?.rosterCount || 0} students`} size="small" />
              <Chip color="success" label={`\u0110\u00e3 \u0111i\u1ec3m danh ${attendanceStatusCounts.PRESENT || 0}`} size="small" />
              <Chip color="error" label={`V\u1eafng ${attendanceStatusCounts.ABSENT || 0}`} size="small" />
              <Chip label={`Ch\u01b0a \u0111i\u1ec3m danh ${attendanceStatusCounts.PENDING || 0}`} size="small" />
              {selectedTour?.schoolName ? <Chip label={selectedTour.schoolName} size="small" /> : null}
            </Stack>
          </Grid>
          <Grid size={{ xs: 12 }}>
            {activeToursError ? <Alert severity="warning">{activeToursError}</Alert> : null}
            {activeTourStudentsError ? <Alert severity="warning">{activeTourStudentsError}</Alert> : null}
            {!sessionForm.tourId ? (
              <Alert severity="info">Select an active tour to load the student roster for attendance.</Alert>
            ) : loadingActiveTourStudents ? (
              <Alert severity="info">Loading student roster...</Alert>
            ) : activeTourStudents.length === 0 ? (
              <Alert severity="warning">This active tour has no students in its roster.</Alert>
            ) : (
              <Stack
                spacing={0}
                sx={{
                  border: '1px solid',
                  borderColor: 'divider',
                  borderRadius: 1,
                  overflow: 'hidden',
                }}
              >
                <Box
                  sx={{
                    bgcolor: 'action.hover',
                    display: { xs: 'none', md: 'flex' },
                    fontSize: 12,
                    fontWeight: 800,
                    gap: 2,
                    px: 1.5,
                    py: 1,
                  }}
                >
                  <Box sx={{ flex: '1 1 320px' }}>Student</Box>
                  <Box sx={{ flex: '0 0 220px' }}>Status</Box>
                  <Box sx={{ flex: '0 0 250px' }}>Manual</Box>
                </Box>
                {activeTourStudents.map((student) => {
                  const studentId = String(student.rosterStudentId || student.studentId || '')
                  const record = attendanceRecordByStudentId.get(studentId)
                  const status = record?.status || 'PENDING'
                  const recordDetails = [
                    record?.method ? attendanceMethodLabel(record.method) : null,
                    formatConfidence(record?.confidence),
                  ].filter(Boolean).join(' | ')
                  const manualLoading = isLoading('Mark student present') || isLoading('Mark student absent')

                  return (
                    <Box
                      key={studentId}
                      sx={{
                        alignItems: { xs: 'stretch', md: 'center' },
                        borderTop: '1px solid',
                        borderColor: 'divider',
                        display: 'flex',
                        flexDirection: { xs: 'column', md: 'row' },
                        gap: { xs: 1, md: 2 },
                        px: 1.5,
                        py: 1,
                      }}
                    >
                      <Stack spacing={0.25} sx={{ flex: '1 1 320px', minWidth: 0 }}>
                        <Typography variant="body2" sx={{ fontWeight: 700 }}>{displayPersonName(student.fullName, student.fullNameMasked, 'Học sinh')}</Typography>
                        <Typography color="text.secondary" sx={{ overflowWrap: 'anywhere' }} variant="caption">
                          {[student.studentCode, student.className, student.dateOfBirth].filter(Boolean).join(' | ') || '-'}
                        </Typography>
                      </Stack>
                      <Stack spacing={0.5} sx={{ alignItems: 'flex-start', flex: '0 0 220px' }}>
                        <Chip color={attendanceStatusColor(status)} label={attendanceStatusLabel(status)} size="small" />
                        {recordDetails ? (
                          <Typography color="text.secondary" variant="caption">{recordDetails}</Typography>
                        ) : null}
                      </Stack>
                      <Stack direction="row" spacing={1} sx={{ flexWrap: 'wrap', flex: '0 0 250px' }} useFlexGap>
                        <Button
                          disabled={!hasSessionId || manualLoading}
                          loading={isLoading('Mark student present')}
                          onClick={() => markStudentAttendance(student, 'PRESENT')}
                          size="small"
                          startIcon={<CheckCircleOutlineOutlinedIcon />}
                          variant="outlined"
                        >
                          {'\u0110i\u1ec3m danh'}
                        </Button>
                        <Button
                          color="error"
                          disabled={!hasSessionId || manualLoading}
                          loading={isLoading('Mark student absent')}
                          onClick={() => markStudentAttendance(student, 'ABSENT')}
                          size="small"
                          startIcon={<CloseOutlinedIcon />}
                          variant="outlined"
                        >
                          {'V\u1eafng'}
                        </Button>
                      </Stack>
                    </Box>
                  )
                })}
              </Stack>
            )}
          </Grid>
        </Grid>
      </FormSection>


      <FormSection
        title="Capture"
        action={(
          <Stack direction="row" spacing={1} useFlexGap sx={{ flexWrap: 'wrap' }}>
            <Button
              disabled={!cameraActive || autoScanActive}
              loading={isLoading('Capture attendance image')}
              onClick={captureFaceImage}
              startIcon={<CameraAltOutlinedIcon />}
              variant="outlined"
            >
              Chụp ảnh
            </Button>
            <Button
              disabled={!cameraActive || autoScanActive}
              loading={isLoading('Auto capture attendance image')}
              onClick={autoCaptureFaceAttendance}
              startIcon={<CameraAltOutlinedIcon />}
              variant="outlined"
            >
              Tu quet va diem danh
            </Button>
            <Button
              disabled={!capturedFaceFile || autoScanActive}
              loading={isLoading('Submit attendance capture')}
              onClick={submitFaceScan}
              startIcon={<SaveOutlinedIcon />}
              variant="contained"
            >
              Gửi lưu điểm danh
            </Button>
            <Button color="inherit" disabled={!autoScanActive} onClick={cancelAutoScan} startIcon={<CloseOutlinedIcon />} variant="outlined">Hủy tự chụp</Button>
          </Stack>
        )}
      >
        <Grid container spacing={2}>
          <Grid size={{ xs: 12, md: 7 }}>
            <Box
              sx={{
                alignItems: 'center',
                aspectRatio: '16 / 9',
                bgcolor: 'common.black',
                borderRadius: 1,
                display: 'flex',
                justifyContent: 'center',
                overflow: 'hidden',
                position: 'relative',
                width: '100%',
              }}
            >
              <Box
                ref={videoRef}
                component="video"
                autoPlay
                muted
                playsInline
                sx={{
                  display: cameraActive ? 'block' : 'none',
                  height: '100%',
                  objectFit: 'cover',
                  width: '100%',
                }}
              />
              {!cameraActive ? (
                <Stack spacing={1} sx={{ alignItems: 'center' }}>
                  <CameraAltOutlinedIcon sx={{ color: 'grey.500', fontSize: 48 }} />
                  <Typography color="grey.400" variant="body2" sx={{ fontWeight: 700 }}>
                    Camera
                  </Typography>
                </Stack>
              ) : null}
              {cameraActive ? (
                <Box
                  sx={{
                    border: '2px solid rgba(255,255,255,0.76)',
                    borderRadius: '50%',
                    inset: '12% 28%',
                    pointerEvents: 'none',
                    position: 'absolute',
                  }}
                />
              ) : null}
              {autoScanActive ? (
                <Box
                  sx={{
                    alignItems: 'center',
                    bgcolor: 'rgba(0,0,0,0.34)',
                    color: 'common.white',
                    display: 'flex',
                    inset: 0,
                    justifyContent: 'center',
                    p: 2,
                    position: 'absolute',
                    textAlign: 'center',
                  }}
                >
                  <Typography variant="h6" sx={{ fontWeight: 900 }}>
                    {autoScanStatus || 'Waiting for frontal face...'}
                  </Typography>
                </Box>
              ) : null}
              <Box ref={canvasRef} component="canvas" sx={{ display: 'none' }} />
            </Box>
          </Grid>
          <Grid size={{ xs: 12, md: 5 }}>
            <Stack spacing={1.5}>
              <Stack direction="row" spacing={1} useFlexGap sx={{ flexWrap: 'wrap' }}>
                <Button onClick={startAttendanceCamera} startIcon={<CameraAltOutlinedIcon />} variant="outlined">
                  {cameraActive ? 'Restart Camera' : 'Open Camera'}
                </Button>
                <Button color="inherit" disabled={!cameraActive} onClick={stopAttendanceCamera} startIcon={<CloseOutlinedIcon />} variant="outlined">
                  Stop
                </Button>
                <Button component="label" disabled={autoScanActive} startIcon={<UploadFileOutlinedIcon />} variant="outlined">
                  Upload
                  <input
                    accept="image/jpeg,image/png,image/webp"
                    hidden
                    type="file"
                    onChange={(event) => {
                      const file = event.target.files?.[0]
                      if (file) {
                        setCapturedFacePreview(file)
                      }
                    }}
                  />
                </Button>
              </Stack>
              {cameraError ? <Alert severity="warning">{cameraError}</Alert> : null}
              {cameraActive && !faceDetectorSupported ? (
                <Alert severity="info">Browser FaceDetector is unavailable. The auto scan button will capture after a short countdown and submit attendance.</Alert>
              ) : null}
              {autoScanStatus ? <Alert severity={autoScanActive ? 'info' : 'success'}>{autoScanStatus}</Alert> : null}
              <Paper
                variant="outlined"
                sx={{
                  alignItems: 'center',
                  aspectRatio: '16 / 9',
                  bgcolor: 'action.hover',
                  borderRadius: 1,
                  display: 'flex',
                  justifyContent: 'center',
                  overflow: 'hidden',
                }}
              >
                {cameraPreviewUrl ? (
                  <Box component="img" src={cameraPreviewUrl} alt="Captured face" sx={{ height: '100%', objectFit: 'cover', width: '100%' }} />
                ) : (
                  <Typography color="text.secondary" variant="body2" sx={{ fontWeight: 700 }}>
                    Captured image
                  </Typography>
                )}
              </Paper>
              {capturedFaceFile ? (
                <Typography color="text.secondary" sx={{ wordBreak: 'break-all' }} variant="caption">
                  Anh da chup: {capturedFaceFile.name} ({formatFileSize(capturedFaceFile)})
                </Typography>
              ) : null}
              {latestAttendanceCapture ? (
                <Alert severity={latestAttendanceCapture.result === 'MATCHED' ? 'success' : 'warning'}>
                  <Stack spacing={0.5}>
                    <Typography variant="body2" sx={{ fontWeight: 900 }}>
                      {latestAttendanceCapture.result} {latestAttendanceCapture.confidence == null ? '' : `- ${Math.round(Number(latestAttendanceCapture.confidence) * 100)}%`}
                    </Typography>
                    <Typography variant="body2" sx={{ fontWeight: 800 }}>
                      Học sinh phát hiện: {displayPersonName(detectedAttendanceStudent?.fullName, detectedAttendanceStudent?.fullNameMasked, 'Chưa xác định tên trong roster')}
                    </Typography>
                    <Typography color="text.secondary" variant="caption">
                      {[
                        detectedAttendanceStudent?.studentCode ? `Mã: ${detectedAttendanceStudent.studentCode}` : null,
                        detectedAttendanceStudent?.className ? `Lớp: ${detectedAttendanceStudent.className}` : null,
                        detectedAttendanceStudentId ? `ID: ${detectedAttendanceStudentId}` : null,
                      ].filter(Boolean).join(' | ')}
                    </Typography>
                  </Stack>
                </Alert>
              ) : null}
            </Stack>
          </Grid>
          <Grid size={{ xs: 12 }}>
            <Alert severity={captureForm.tourId ? 'success' : 'info'}>
              {captureForm.tourId
                ? 'Selected tour is ready. Open camera, then use Tu quet va diem danh to auto capture and show the attendance result.'
                : 'Select an active tour above before capturing attendance.'}
            </Alert>
          </Grid>
        </Grid>
      </FormSection>

      <FormSection
        title="Override and Offline Sync"
        action={(
          <Stack direction="row" spacing={1}>
            <Button loading={isLoading('Override attendance record')} onClick={() => runRequest('Override attendance record', () => {
              requireFields(overrideForm, [['sessionId', 'Session ID'], ['studentId', 'Student ID'], ['checkpointId', 'Checkpoint ID'], ['reason', 'Reason']])
              return overrideAttendanceRecord(overrideForm.sessionId, overrideForm.studentId, { finalStatus: overrideForm.finalStatus, reason: overrideForm.reason, checkpointId: overrideForm.checkpointId })
            })} startIcon={<CheckCircleOutlineOutlinedIcon />} variant="contained">Override</Button>
            <Button loading={isLoading('Sync offline attendance')} onClick={() => runRequest('Sync offline attendance', () => syncOfflineAttendance({ records: parseJsonArray(offlineRecords) }))} startIcon={<SyncOutlinedIcon />} variant="outlined">Sync</Button>
          </Stack>
        )}
      >
        <Grid container spacing={2}>
          <Grid size={{ xs: 12, md: 6 }}><AppTextField label="Session ID" value={overrideForm.sessionId} onChange={(e) => setOverrideForm({ ...overrideForm, sessionId: e.target.value })} /></Grid>
          <Grid size={{ xs: 12, md: 6 }}><AppTextField label="Student ID" value={overrideForm.studentId} onChange={(e) => setOverrideForm({ ...overrideForm, studentId: e.target.value })} /></Grid>
          <Grid size={{ xs: 12, md: 6 }}><AppTextField label="Checkpoint ID" value={overrideForm.checkpointId} onChange={(e) => setOverrideForm({ ...overrideForm, checkpointId: e.target.value })} /></Grid>
          <Grid size={{ xs: 12, md: 4 }}>
            <TextField select fullWidth label="Final status" size="small" value={overrideForm.finalStatus} onChange={(e) => setOverrideForm({ ...overrideForm, finalStatus: e.target.value })}>
              <MenuItem value="PRESENT">Có mặt</MenuItem>
              <MenuItem value="ABSENT">Vắng</MenuItem>
            </TextField>
          </Grid>
          <Grid size={{ xs: 12, md: 8 }}><AppTextField label="Reason" value={overrideForm.reason} onChange={(e) => setOverrideForm({ ...overrideForm, reason: e.target.value })} /></Grid>
          <Grid size={{ xs: 12 }}>
            <TextField fullWidth label="Offline records JSON array" minRows={4} multiline size="small" value={offlineRecords} onChange={(e) => setOfflineRecords(e.target.value)} />
          </Grid>
        </Grid>
      </FormSection>

      <Dialog
        fullWidth
        maxWidth="md"
        open={attendanceSessionDetailOpen}
        onClose={() => setAttendanceSessionDetailOpen(false)}
      >
        <DialogTitle>{'Chi ti\u1ebft session \u0111i\u1ec3m danh'}</DialogTitle>
        <DialogContent dividers>
          <Stack spacing={2}>
            <Stack direction="row" spacing={1} useFlexGap sx={{ flexWrap: 'wrap' }}>
              <Chip label={`Session: ${attendanceSessionResults?.sessionId || sessionId || '-'}`} size="small" />
              <Chip color={attendanceSessionResults?.status === 'OPEN' ? 'success' : 'default'} label={labeled(TOUR_STATUS_LABELS, attendanceSessionResults?.status, 'Chưa có kết quả')} size="small" />
              {Object.entries(attendanceSessionResults?.summary || {}).map(([key, value]) => (
                <Chip key={key} color={attendanceStatusColor(key)} label={`${attendanceStatusLabel(key)}: ${value}`} size="small" />
              ))}
            </Stack>

            {!attendanceSessionResults ? (
              <Alert severity="info">{'Ch\u01b0a c\u00f3 d\u1eef li\u1ec7u session. B\u1ea5m Refresh \u0111\u1ec3 t\u1ea3i l\u1ea1i.'}</Alert>
            ) : (attendanceSessionResults.records || []).length === 0 ? (
              <Alert severity="warning">{'Session n\u00e0y ch\u01b0a c\u00f3 record \u0111i\u1ec3m danh.'}</Alert>
            ) : (
              <Stack
                spacing={0}
                sx={{
                  border: '1px solid',
                  borderColor: 'divider',
                  borderRadius: 1,
                  overflow: 'hidden',
                }}
              >
                <Box
                  sx={{
                    bgcolor: 'action.hover',
                    display: { xs: 'none', md: 'grid' },
                    fontSize: 12,
                    fontWeight: 800,
                    gap: 1,
                    gridTemplateColumns: '1.3fr 1fr 1fr 0.8fr 0.8fr',
                    px: 1.5,
                    py: 1,
                  }}
                >
                  <span>Student</span>
                  <span>Checkpoint</span>
                  <span>Status</span>
                  <span>Method</span>
                  <span>Confidence</span>
                </Box>
                {(attendanceSessionResults.records || []).map((record) => (
                  <Box
                    key={`${record.checkpointId || 'checkpoint'}-${record.rosterStudentId}`}
                    sx={{
                      alignItems: { xs: 'stretch', md: 'center' },
                      borderTop: '1px solid',
                      borderColor: 'divider',
                      display: 'grid',
                      gap: 1,
                      gridTemplateColumns: { xs: '1fr', md: '1.3fr 1fr 1fr 0.8fr 0.8fr' },
                      px: 1.5,
                      py: 1,
                    }}
                  >
                    <Stack spacing={0.25}>
                      <Typography variant="body2" sx={{ fontWeight: 800 }}>{displayPersonName(record.studentName, null, '-')}</Typography>
                      <Typography color="text.secondary" sx={{ wordBreak: 'break-all' }} variant="caption">{record.rosterStudentId}</Typography>
                    </Stack>
                    <Typography color="text.secondary" sx={{ wordBreak: 'break-all' }} variant="body2">{record.checkpointId || '-'}</Typography>
                    <Box>
                      <Chip color={attendanceStatusColor(record.status)} label={attendanceStatusLabel(record.status)} size="small" />
                    </Box>
                    <Typography color="text.secondary" variant="body2">{attendanceMethodLabel(record.method)}</Typography>
                    <Typography color="text.secondary" variant="body2">{formatConfidence(record.confidence) || '-'}</Typography>
                  </Box>
                ))}
              </Stack>
            )}
          </Stack>
        </DialogContent>
        <DialogActions>
          <Button disabled={!hasSessionId} loading={isLoading('Get attendance results')} onClick={() => runRequest('Get attendance results', () => refreshAttendanceResults())} startIcon={<SyncOutlinedIcon />}>Refresh</Button>
          <Button onClick={() => setAttendanceSessionDetailOpen(false)}>{'\u0110\u00f3ng'}</Button>
        </DialogActions>
      </Dialog>
    </Stack>
  )

  const attendanceWorkflowPanel = (
    <Stack spacing={2.5}>
      <FormSection
        title="Luồng điểm danh"
        action={(
          <Stack direction="row" spacing={1} useFlexGap sx={{ flexWrap: 'wrap' }}>
            <Button disabled={loadingActiveTours} loading={loadingActiveTours} onClick={loadActiveTours} startIcon={<SearchOutlinedIcon />} variant="outlined">Tải tour</Button>
            <Button disabled={!sessionForm.tourId || !sessionForm.checkpointId} loading={isLoading('Start attendance session')} onClick={startSession} startIcon={<FactCheckOutlinedIcon />} variant="contained">Tạo session</Button>
            <Button disabled={!hasSessionId} loading={isLoading('Get attendance results')} onClick={showAttendanceSessionDetails} startIcon={<PlaylistAddCheckOutlinedIcon />} variant="outlined">Chi tiết</Button>
            <Button
              component={RouterLink}
              disabled={!sessionForm.tourId}
              startIcon={<HistoryOutlinedIcon />}
              to={sessionForm.tourId ? `/attendance/history/${sessionForm.tourId}` : '/attendance/history'}
              variant="outlined"
            >
              Lịch sử
            </Button>
            <Button color="error" disabled={!hasSessionId || autoScanActive} loading={isLoading('Close attendance session')} onClick={closeCurrentAttendanceSession} startIcon={<CloseOutlinedIcon />} variant="outlined">Kết thúc session</Button>
          </Stack>
        )}
      >
        <Grid container spacing={2}>
          <Grid size={{ xs: 12 }}>
            <TextField
              select
              fullWidth
              helperText={selectedTour ? `${selectedTour.schoolName || 'Chưa rõ trường'} | ${selectedTour.rosterCount} học sinh | ${selectedTour.status}` : 'Chọn tour trước, sau đó chọn checkpoint để tạo session điểm danh'}
              label="1. Chọn tour"
              size="small"
              value={sessionForm.tourId}
              onChange={(e) => selectAttendanceTour(e.target.value)}
            >
              {activeTours.length === 0 ? (
                <MenuItem disabled value="">
                  {loadingActiveTours ? 'Đang tải tour...' : 'Không có tour đang hoạt động'}
                </MenuItem>
              ) : activeTours.map((tour) => (
                <MenuItem key={tour.tourId} value={tour.tourId}>
                  {tour.tourName} | {tour.schoolName || 'Chưa rõ trường'} | {tour.tourDate}
                </MenuItem>
              ))}
            </TextField>
          </Grid>

          <Grid size={{ xs: 12 }}>
            <Stack spacing={1.25}>
              <Stack direction="row" spacing={1} useFlexGap sx={{ alignItems: 'center', flexWrap: 'wrap' }}>
                <Typography sx={{ fontWeight: 900 }} variant="subtitle2">2. Chọn checkpoint</Typography>
                {loadingActiveTourCheckpoints ? <Chip label="Đang tải checkpoint" size="small" /> : null}
                {activeTourCheckpointsError ? <Chip color="warning" label={activeTourCheckpointsError} size="small" /> : null}
              </Stack>
              <Grid container spacing={1.25}>
                {attendanceCheckpointOptions.map((checkpoint) => {
                  const checkpointId = String(checkpoint.checkpointId || checkpoint.id)
                  const isSelected = checkpointId === String(sessionForm.checkpointId)
                  const sessions = attendanceTourSessions.filter((item) => String(item.checkpointId || '') === checkpointId)
                  return (
                    <Grid key={checkpointId} size={{ xs: 12, md: 6 }}>
                      <Paper
                        onClick={() => setAttendanceCheckpoint(checkpointId)}
                        variant="outlined"
                        sx={{
                          borderColor: isSelected ? 'primary.main' : 'divider',
                          borderRadius: 1,
                          cursor: 'pointer',
                          p: 1.5,
                        }}
                      >
                        <Stack spacing={1}>
                          <Stack direction="row" spacing={1} useFlexGap sx={{ alignItems: 'center', flexWrap: 'wrap' }}>
                            <Chip color={isSelected ? 'primary' : 'default'} label={`CP ${checkpoint.sortOrder || '-'}`} size="small" />
                            <Chip label={labeled(CHECKPOINT_KIND_LABELS, checkpoint.kind, 'Điểm dừng')} size="small" variant="outlined" />
                            <Chip label={`${sessions.length} session`} size="small" variant="outlined" />
                          </Stack>
                          <Box sx={{ minWidth: 0 }}>
                            <Typography noWrap sx={{ fontWeight: 900 }}>{checkpoint.name}</Typography>
                            <Typography color="text.secondary" sx={{ wordBreak: 'break-all' }} variant="caption">{checkpointId}</Typography>
                          </Box>
                          {isSelected ? (
                            <Stack spacing={0.75}>
                              {sessions.length === 0 ? (
                                <Alert severity="info" variant="outlined">Checkpoint này chưa có session điểm danh.</Alert>
                              ) : sessions.slice(0, 4).map((item) => (
                                <Button
                                  key={item.sessionId}
                                  onClick={(event) => {
                                    event.stopPropagation()
                                    selectAttendanceSession(item)
                                  }}
                                  size="small"
                                  startIcon={<PlaylistAddCheckOutlinedIcon />}
                                  variant={sessionId === item.sessionId ? 'contained' : 'outlined'}
                                  sx={{ justifyContent: 'flex-start' }}
                                >
                                  {item.sessionName || `${attendanceMethodLabel(item.sessionType)} - ${item.status}`}
                                </Button>
                              ))}
                            </Stack>
                          ) : null}
                        </Stack>
                      </Paper>
                    </Grid>
                  )
                })}
              </Grid>
            </Stack>
          </Grid>

          <Grid size={{ xs: 12, md: 7 }}>
            <AppTextField
              label="3. Tên session"
              value={sessionForm.sessionName}
              onChange={(e) => setSessionForm({ ...sessionForm, sessionName: e.target.value })}
            />
          </Grid>
          <Grid size={{ xs: 12, md: 5 }}>
            <TextField
              select
              fullWidth
              label="Hình thức điểm danh"
              size="small"
              value={sessionForm.sessionType}
              onChange={(e) => setSessionForm({ ...sessionForm, sessionType: e.target.value })}
            >
              <MenuItem value="FACE">Bằng khuôn mặt</MenuItem>
              <MenuItem value="MANUAL">Thủ công</MenuItem>
            </TextField>
          </Grid>

          <Grid size={{ xs: 12 }}>
            <Stack direction="row" spacing={1} useFlexGap sx={{ flexWrap: 'wrap' }}>
              <Chip label={labeled(TOUR_STATUS_LABELS, selectedTour?.status, 'Chưa chọn tour')} size="small" />
              <Chip label={selectedCheckpoint?.name || 'Chưa chọn checkpoint'} size="small" />
              <Chip label={`${selectedCheckpointSessions.length} session tại checkpoint`} size="small" variant="outlined" />
              <Chip label={`${activeTourStudents.length || selectedTour?.rosterCount || 0} học sinh`} size="small" />
              <Chip color="success" label={`Có mặt ${attendanceStatusCounts.PRESENT || 0}`} size="small" />
              <Chip color="error" label={`Vắng ${attendanceStatusCounts.ABSENT || 0}`} size="small" />
              <Chip label={`Chưa điểm danh ${attendanceStatusCounts.PENDING || 0}`} size="small" />
              {hasSessionId ? <Chip color="primary" label={`Session ${sessionId.slice(0, 8)}`} size="small" variant="outlined" /> : null}
            </Stack>
          </Grid>
          <Grid size={{ xs: 12 }}>
            {activeToursError ? <Alert severity="warning">{activeToursError}</Alert> : null}
            {activeTourStudentsError ? <Alert severity="warning">{activeTourStudentsError}</Alert> : null}
            {attendanceTourSessionsError ? <Alert severity="warning">{attendanceTourSessionsError}</Alert> : null}
            {loadingAttendanceTourSessions ? <Alert severity="info">Đang tải session điểm danh...</Alert> : null}
          </Grid>
        </Grid>
      </FormSection>

      {sessionForm.sessionType === 'FACE' ? (
        <FormSection
          title="Quét khuôn mặt"
          action={(
            <Stack direction="row" spacing={1} useFlexGap sx={{ flexWrap: 'wrap' }}>
              <Button disabled={!cameraActive || autoScanActive} loading={isLoading('Continuous face attendance')} onClick={startContinuousFaceAttendance} startIcon={<CameraAltOutlinedIcon />} variant="contained">Bắt đầu quét liên tục</Button>
              <Button disabled={!cameraActive || autoScanActive} loading={isLoading('Auto capture attendance image')} onClick={autoCaptureFaceAttendance} startIcon={<CameraAltOutlinedIcon />} variant="outlined">Quét một lượt</Button>
              <Button color="inherit" disabled={!autoScanActive} onClick={cancelAutoScan} startIcon={<CloseOutlinedIcon />} variant="outlined">Dừng quét</Button>
            </Stack>
          )}
        >
          <Grid container spacing={2}>
            <Grid size={{ xs: 12, md: 7 }}>
              <Box
                sx={{
                  alignItems: 'center',
                  aspectRatio: '16 / 9',
                  bgcolor: 'common.black',
                  borderRadius: 1,
                  display: 'flex',
                  justifyContent: 'center',
                  overflow: 'hidden',
                  position: 'relative',
                  width: '100%',
                }}
              >
                <Box
                  ref={videoRef}
                  component="video"
                  autoPlay
                  muted
                  playsInline
                  sx={{
                    display: cameraActive ? 'block' : 'none',
                    height: '100%',
                    objectFit: 'cover',
                    width: '100%',
                  }}
                />
                {!cameraActive ? (
                  <Stack spacing={1} sx={{ alignItems: 'center' }}>
                    <CameraAltOutlinedIcon sx={{ color: 'grey.500', fontSize: 48 }} />
                    <Typography color="grey.400" variant="body2" sx={{ fontWeight: 700 }}>Camera</Typography>
                  </Stack>
                ) : null}
                {cameraActive ? (
                  <Box
                    sx={{
                      border: '2px solid rgba(255,255,255,0.76)',
                      borderRadius: '50%',
                      inset: '12% 28%',
                      pointerEvents: 'none',
                      position: 'absolute',
                    }}
                  />
                ) : null}
                {autoScanActive ? (
                  <Box
                    sx={{
                      alignItems: 'center',
                      bgcolor: 'rgba(0,0,0,0.38)',
                      color: 'common.white',
                      display: 'flex',
                      inset: 0,
                      justifyContent: 'center',
                      p: 2,
                      position: 'absolute',
                      textAlign: 'center',
                    }}
                  >
                    <Typography variant="h6" sx={{ fontWeight: 900 }}>
                      {autoScanStatus || 'Đang chờ khuôn mặt...'}
                    </Typography>
                  </Box>
                ) : null}
                <Box ref={canvasRef} component="canvas" sx={{ display: 'none' }} />
              </Box>
            </Grid>
            <Grid size={{ xs: 12, md: 5 }}>
              <Stack spacing={1.5}>
                <Stack direction="row" spacing={1} useFlexGap sx={{ flexWrap: 'wrap' }}>
                  <Button onClick={startAttendanceCamera} startIcon={<CameraAltOutlinedIcon />} variant="outlined">
                    {cameraActive ? 'Mở lại camera' : 'Mở camera'}
                  </Button>
                  <Button color="inherit" disabled={!cameraActive} onClick={stopAttendanceCamera} startIcon={<CloseOutlinedIcon />} variant="outlined">Tắt</Button>
                  <Button component="label" disabled={autoScanActive} startIcon={<UploadFileOutlinedIcon />} variant="outlined">
                    Upload
                    <input
                      accept="image/jpeg,image/png,image/webp"
                      hidden
                      type="file"
                      onChange={(event) => {
                        const file = event.target.files?.[0]
                        if (file) setCapturedFacePreview(file)
                      }}
                    />
                  </Button>
                  <Button disabled={!capturedFaceFile || autoScanActive} loading={isLoading('Submit attendance capture')} onClick={submitFaceScan} startIcon={<SaveOutlinedIcon />} variant="outlined">Gửi ảnh</Button>
                </Stack>
                {cameraError ? <Alert severity="warning">{cameraError}</Alert> : null}
                {cameraActive && !faceDetectorSupported ? (
                  <Alert severity="info">Trình duyệt không hỗ trợ FaceDetector, hệ thống sẽ tự chụp theo nhịp đếm ngắn.</Alert>
                ) : null}
                {autoScanStatus ? <Alert severity={autoScanActive ? 'info' : 'success'}>{autoScanStatus}</Alert> : null}
                {latestAttendanceCapture ? (
                  <Alert severity={latestAttendanceCapture.result === 'MATCHED' ? 'success' : 'warning'}>
                    <Stack spacing={0.5}>
                      <Typography variant="body2" sx={{ fontWeight: 900 }}>
                        {latestAttendanceCapture.result} {latestAttendanceCapture.confidence == null ? '' : `- ${Math.round(Number(latestAttendanceCapture.confidence) * 100)}%`}
                      </Typography>
                      <Typography variant="body2" sx={{ fontWeight: 800 }}>
                        Học sinh: {displayPersonName(detectedAttendanceStudent?.fullName, detectedAttendanceStudent?.fullNameMasked, 'Chưa xác định trong roster')}
                      </Typography>
                      <Typography color="text.secondary" variant="caption">
                        {[
                          detectedAttendanceStudent?.studentCode ? `Mã: ${detectedAttendanceStudent.studentCode}` : null,
                          detectedAttendanceStudent?.className ? `Lớp: ${detectedAttendanceStudent.className}` : null,
                          detectedAttendanceStudentId ? `ID: ${detectedAttendanceStudentId}` : null,
                        ].filter(Boolean).join(' | ')}
                      </Typography>
                    </Stack>
                  </Alert>
                ) : null}
                <Paper variant="outlined" sx={{ alignItems: 'center', aspectRatio: '16 / 9', bgcolor: 'action.hover', borderRadius: 1, display: 'flex', justifyContent: 'center', overflow: 'hidden' }}>
                  {cameraPreviewUrl ? (
                    <Box component="img" src={cameraPreviewUrl} alt="Captured face" sx={{ height: '100%', objectFit: 'cover', width: '100%' }} />
                  ) : (
                    <Typography color="text.secondary" variant="body2" sx={{ fontWeight: 700 }}>Ảnh vừa quét</Typography>
                  )}
                </Paper>
              </Stack>
            </Grid>
          </Grid>
        </FormSection>
      ) : (
        <Alert severity="info" variant="outlined">Session đang ở chế độ thủ công. Chọn học sinh trong danh sách bên dưới để đánh có mặt hoặc vắng.</Alert>
      )}

      <FormSection title="Trạng thái học sinh trong session">
        <Grid container spacing={2}>
          <Grid size={{ xs: 12 }}>
            {!sessionForm.tourId ? (
              <Alert severity="info">Chọn tour để tải danh sách học sinh.</Alert>
            ) : loadingActiveTourStudents ? (
              <Alert severity="info">Đang tải danh sách học sinh...</Alert>
            ) : activeTourStudents.length === 0 ? (
              <Alert severity="warning">Tour này chưa có học sinh trong roster.</Alert>
            ) : (
              <Stack spacing={0} sx={{ border: '1px solid', borderColor: 'divider', borderRadius: 1, overflow: 'hidden' }}>
                <Box sx={{ bgcolor: 'action.hover', display: { xs: 'none', md: 'flex' }, fontSize: 12, fontWeight: 800, gap: 2, px: 1.5, py: 1 }}>
                  <Box sx={{ flex: '1 1 320px' }}>Học sinh</Box>
                  <Box sx={{ flex: '0 0 220px' }}>Trạng thái trong session</Box>
                  <Box sx={{ flex: '0 0 320px' }}>Điểm danh thủ công</Box>
                </Box>
                {activeTourStudents.map((student) => {
                  const studentId = String(student.rosterStudentId || student.studentId || '')
                  const record = attendanceRecordByStudentId.get(studentId)
                  const status = record?.status || 'PENDING'
                  const recordDetails = [
                    record?.method ? attendanceMethodLabel(record.method) : null,
                    formatConfidence(record?.confidence),
                  ].filter(Boolean).join(' | ')
                  const manualLoading = isLoading('Mark student present') || isLoading('Mark student absent')

                  return (
                    <Box
                      key={studentId}
                      sx={{
                        alignItems: { xs: 'stretch', md: 'center' },
                        borderTop: '1px solid',
                        borderColor: 'divider',
                        display: 'flex',
                        flexDirection: { xs: 'column', md: 'row' },
                        gap: { xs: 1, md: 2 },
                        px: 1.5,
                        py: 1,
                      }}
                    >
                      <Stack spacing={0.25} sx={{ flex: '1 1 320px', minWidth: 0 }}>
                        <Typography variant="body2" sx={{ fontWeight: 700 }}>{displayPersonName(student.fullName, student.fullNameMasked, 'Học sinh')}</Typography>
                        <Typography color="text.secondary" sx={{ overflowWrap: 'anywhere' }} variant="caption">
                          {[student.studentCode, student.className, student.dateOfBirth].filter(Boolean).join(' | ') || '-'}
                        </Typography>
                      </Stack>
                      <Stack spacing={0.5} sx={{ alignItems: 'flex-start', flex: '0 0 220px' }}>
                        <Chip color={attendanceStatusColor(status)} label={attendanceStatusLabel(status)} size="small" />
                        {recordDetails ? <Typography color="text.secondary" variant="caption">{recordDetails}</Typography> : null}
                      </Stack>
                      <Stack direction="row" spacing={1} sx={{ flexWrap: 'wrap', flex: '0 0 320px' }} useFlexGap>
                        <Button disabled={!hasSessionId || manualLoading || autoScanActive} loading={isLoading('Mark student present')} onClick={() => markStudentAttendance(student, 'PRESENT')} size="small" startIcon={<CheckCircleOutlineOutlinedIcon />} variant="outlined">Có mặt</Button>
                        <Button color="error" disabled={!hasSessionId || manualLoading || autoScanActive} loading={isLoading('Mark student absent')} onClick={() => markStudentAttendance(student, 'ABSENT')} size="small" startIcon={<CloseOutlinedIcon />} variant="outlined">Vắng</Button>
                      </Stack>
                    </Box>
                  )
                })}
              </Stack>
            )}
          </Grid>
          <Grid size={{ xs: 12 }}>
            <Alert severity="info" variant="outlined">
              Khi kết thúc session, các học sinh còn trạng thái "Chưa điểm danh" sẽ được tự động chuyển thành "Vắng" trong session này.
            </Alert>
          </Grid>
        </Grid>
      </FormSection>
    </Stack>
  )
  const effectiveAttendancePanel = attendanceWorkflowPanel ?? attendancePanel

  const searchPanel = (
    <Stack spacing={2.5}>
      <FormSection
        title="Student media search"
        action={(
          <Stack direction="row" spacing={1} useFlexGap sx={{ flexWrap: 'wrap' }}>
            <Button loading={isLoading('Search students and media')} onClick={searchStudentImagesWithMedia} startIcon={<PersonSearchOutlinedIcon />} variant="outlined">Search students</Button>
            <Button disabled={!canSearchSelectedStudentMedia} loading={isLoading('Search media')} onClick={searchDetectedStudentMedia} startIcon={<ImageSearchOutlinedIcon />} variant="contained">Search selected media</Button>
          </Stack>
        )}
      >
        <Grid container spacing={2}>
          <Grid size={{ xs: 12, md: 6 }}><AppTextField label="Student name" value={studentSearch.name} onChange={(e) => updateStudentMediaSearch('name', e.target.value)} /></Grid>
          <Grid size={{ xs: 12, md: 6 }}><AppTextField label="Selected Student ID" value={mediaSearchForm.studentId} onChange={(e) => {
            setSelectedSearchStudent(null)
            setMediaSearchResults([])
            setMediaSearchForm({ ...mediaSearchForm, studentId: e.target.value, page: '0' })
          }} /></Grid>
          <Grid size={{ xs: 12, md: 4 }}><AppTextField label="School ID" value={studentSearch.schoolId} onChange={(e) => updateStudentMediaSearch('schoolId', e.target.value)} /></Grid>
          <Grid size={{ xs: 12, md: 4 }}><AppTextField label="Class ID" value={studentSearch.classId} onChange={(e) => updateStudentMediaSearch('classId', e.target.value)} /></Grid>
          <Grid size={{ xs: 12, md: 4 }}><AppTextField label="Tour ID" value={studentSearch.tourId} onChange={(e) => updateStudentMediaSearch('tourId', e.target.value)} /></Grid>
          <Grid size={{ xs: 12, md: 3 }}>
            <TextField select fullWidth label="Status scope" size="small" value={mediaSearchForm.approved} onChange={(e) => setMediaSearchForm({ ...mediaSearchForm, approved: e.target.value })}>
              <MenuItem value="false">All matched media</MenuItem>
              <MenuItem value="true">Approved only</MenuItem>
            </TextField>
          </Grid>
          <Grid size={{ xs: 6, md: 3 }}><AppTextField label="Match threshold" value={mediaSearchForm.matchThreshold} onChange={(e) => setMediaSearchForm({ ...mediaSearchForm, matchThreshold: e.target.value, page: '0' })} /></Grid>
          <Grid size={{ xs: 6, md: 3 }}><AppTextField label="Page" value={mediaSearchForm.page} onChange={(e) => setMediaSearchForm({ ...mediaSearchForm, page: e.target.value })} /></Grid>
          <Grid size={{ xs: 6, md: 3 }}><AppTextField label="Size" value={mediaSearchForm.size} onChange={(e) => setMediaSearchForm({ ...mediaSearchForm, size: e.target.value })} /></Grid>

          <Grid size={{ xs: 12 }}>
            <Stack spacing={1}>
              {studentSearchLoading ? <Alert severity="info" variant="outlined">Searching students...</Alert> : null}
              {studentSearchError ? <Alert severity="error" variant="outlined">{studentSearchError}</Alert> : null}
              {studentSearchResults.length > 0 ? (
                <Box
                  sx={{
                    display: 'grid',
                    gap: 1,
                    gridTemplateColumns: { xs: '1fr', md: 'repeat(2, minmax(0, 1fr))' },
                  }}
                >
                  {studentSearchResults.map((student) => {
                    const selected = selectedSearchStudent?.studentId === student.studentId || mediaSearchForm.studentId === student.studentId
                    const photoUrl = studentImageUrl(student)
                    return (
                      <Paper
                        key={student.studentId}
                        onClick={() => selectSearchStudent(student)}
                        role="button"
                        tabIndex={0}
                        variant="outlined"
                        sx={{
                          borderColor: selected ? 'primary.main' : 'divider',
                          borderRadius: 1,
                          cursor: 'pointer',
                          p: 1.25,
                        }}
                      >
                        <Stack direction="row" spacing={1.25}>
                          <Box
                            sx={{
                              alignItems: 'center',
                              bgcolor: 'action.hover',
                              borderRadius: 1,
                              display: 'flex',
                              flex: '0 0 58px',
                              height: 58,
                              justifyContent: 'center',
                              overflow: 'hidden',
                              width: 58,
                            }}
                          >
                            <SearchResultImage
                              alt={displayPersonName(student.fullName, student.fullNameMasked, student.studentId || 'Học sinh')}
                              fallback={<PersonSearchOutlinedIcon color="action" />}
                              url={photoUrl}
                            />
                          </Box>
                          <Box sx={{ minWidth: 0 }}>
                            <Typography noWrap sx={{ fontWeight: 800 }}>{displayPersonName(student.fullName, student.fullNameMasked, 'Học sinh')}</Typography>
                            <Stack direction="row" sx={{ flexWrap: 'wrap', gap: 0.5, my: 0.5 }}>
                              <Chip color={student.faceEnrollmentStatus === 'ACTIVE' ? 'success' : 'default'} label={labeled(FACE_ENROLLMENT_LABELS, student.faceEnrollmentStatus, 'Chưa đăng ký')} size="small" variant="outlined" />
                              {student.grade ? <Chip label={student.grade} size="small" /> : null}
                              {selected ? <Chip color="primary" label="Selected" size="small" /> : null}
                            </Stack>
                            <Typography color="text.secondary" sx={{ wordBreak: 'break-all' }} variant="caption">Student ID: {student.studentId}</Typography>
                            <Typography color="text.secondary" sx={{ display: 'block', wordBreak: 'break-all' }} variant="caption">Tour ID: {student.tourId || '-'}</Typography>
                          </Box>
                        </Stack>
                      </Paper>
                    )
                  })}
                </Box>
              ) : studentSearch.name.trim().length >= 2 && !studentSearchLoading ? (
                <Alert severity="info" variant="outlined">No student found.</Alert>
              ) : null}
            </Stack>
          </Grid>

          <Grid size={{ xs: 12 }}>
            {(result?.action === 'Search media' || result?.action === 'Search selected student media') && mediaSearchResults.length === 0 ? (
              <Alert severity="info">No media matched this selected student at the current threshold.</Alert>
            ) : mediaSearchResults.length > 0 ? (
              <Box
                sx={{
                  display: 'grid',
                  gap: 1.5,
                  gridTemplateColumns: { xs: '1fr', sm: 'repeat(2, minmax(0, 1fr))', lg: 'repeat(3, minmax(0, 1fr))' },
                }}
              >
                {mediaSearchResults.map((item) => {
                  const imageUrl = mediaSearchImageUrl(item)
                  return (
                    <Paper key={item.mediaId} variant="outlined" sx={{ borderRadius: 1, overflow: 'hidden' }}>
                      <Box
                        sx={{
                          alignItems: 'center',
                          aspectRatio: '16 / 10',
                          bgcolor: 'action.hover',
                          display: 'flex',
                          justifyContent: 'center',
                          overflow: 'hidden',
                        }}
                      >
                        <SearchResultImage
                          alt={(item.taggedStudentNames || []).join(', ') || item.mediaId}
                          fallback={<Typography color="text.secondary" variant="body2">Image URL unavailable</Typography>}
                          url={imageUrl}
                        />
                      </Box>
                      <Stack spacing={0.75} sx={{ p: 1.25 }}>
                        <Stack direction="row" spacing={0.5} useFlexGap sx={{ flexWrap: 'wrap' }}>
                          {(item.taggedStudentNames || []).map((name) => (
                            <Chip key={name} label={name} size="small" />
                          ))}
                        </Stack>
                        <Typography color="text.secondary" sx={{ wordBreak: 'break-all' }} variant="caption">
                          Media ID: {item.mediaId}
                        </Typography>
                        <Stack direction="row" spacing={1} sx={{ justifyContent: 'space-between' }}>
                          <Chip label={labeled(MEDIA_STATUS_LABELS, item.moderationStatus, 'Chưa rõ')} size="small" variant="outlined" />
                          {item.score == null ? null : <Chip label={`${Math.round(Number(item.score) * 100)}%`} size="small" color="success" />}
                        </Stack>
                      </Stack>
                    </Paper>
                  )
                })}
              </Box>
            ) : (
              <Alert severity="info">Select a student result to load exact InsightFace media matches.</Alert>
            )}
          </Grid>
        </Grid>
      </FormSection>
    </Stack>
  )

  const showTripMediaReviewSections = false

  const mediaPanel = (
    <Stack spacing={2.5}>
      <FormSection
        title="Upload Trip Media"
        action={(
          <Button
            disabled={!canUploadTripMedia}
            loading={isLoading('Upload trip media')}
            onClick={submitTripMediaUpload}
            startIcon={<UploadFileOutlinedIcon />}
            variant="contained"
          >
            Upload
          </Button>
        )}
      >
        <Grid container spacing={2}>
          <Grid size={{ xs: 12, md: 6 }}>
            <TextField
              fullWidth
              label="Active tour"
              onChange={(e) => selectTripMediaTour(e.target.value)}
              select
              size="small"
              value={tripMediaUploadForm.tourId}
            >
              <MenuItem value="">Manual Tour ID</MenuItem>
              {tripMediaTourOptions.map((tour) => (
                <MenuItem key={tour.tourId} value={tour.tourId}>
                  {tour.tourName} - {tour.schoolName || 'Unknown school'} - {tour.status}
                </MenuItem>
              ))}
            </TextField>
          </Grid>
          <Grid size={{ xs: 12, md: 6 }}>
            <AppTextField
              label="Tour ID"
              value={tripMediaUploadForm.tourId}
              onChange={(e) => {
                setTripMediaUploadForm({
                  ...tripMediaUploadForm,
                  tourId: e.target.value,
                  activityId: '',
                  checkpointId: '',
                  groupId: '',
                })
                setTripMediaTimelineForm((prev) => ({ ...prev, tourId: e.target.value }))
                setTripMediaReviewForm((prev) => ({ ...prev, tourId: e.target.value }))
              }}
            />
          </Grid>
          {selectedTripMediaTourContext ? (
            <>
              <Grid size={{ xs: 12, md: 4 }}>
                <TextField
                  fullWidth
                  label="Activity"
                  onChange={(e) => selectTripMediaActivity(e.target.value)}
                  select
                  size="small"
                  value={tripMediaUploadForm.activityId}
                >
                  <MenuItem value="">No activity</MenuItem>
                  {tripMediaActivityOptions.map((activity) => (
                    <MenuItem key={activity.id} value={activity.id}>{activity.name}</MenuItem>
                  ))}
                </TextField>
              </Grid>
              <Grid size={{ xs: 12, md: 4 }}>
                <TextField
                  fullWidth
                  label="Checkpoint"
                  onChange={(e) => setTripMediaUploadForm({ ...tripMediaUploadForm, checkpointId: e.target.value })}
                  select
                  size="small"
                  value={tripMediaUploadForm.checkpointId}
                >
                  <MenuItem value="">No checkpoint</MenuItem>
                  {tripMediaCheckpointOptions.map((checkpoint) => (
                    <MenuItem key={checkpoint.id} value={checkpoint.id}>{checkpoint.name}</MenuItem>
                  ))}
                </TextField>
              </Grid>
              <Grid size={{ xs: 12, md: 4 }}>
                <TextField
                  fullWidth
                  label="Group"
                  onChange={(e) => setTripMediaUploadForm({ ...tripMediaUploadForm, groupId: e.target.value })}
                  select
                  size="small"
                  value={tripMediaUploadForm.groupId}
                >
                  <MenuItem value="">No group</MenuItem>
                  {tripMediaGroupOptions.map((group) => (
                    <MenuItem key={group.id} value={group.id}>{group.name}</MenuItem>
                  ))}
                </TextField>
              </Grid>
            </>
          ) : (
            <>
              <Grid size={{ xs: 12, md: 4 }}><AppTextField label="Activity ID" value={tripMediaUploadForm.activityId} onChange={(e) => setTripMediaUploadForm({ ...tripMediaUploadForm, activityId: e.target.value })} /></Grid>
              <Grid size={{ xs: 12, md: 4 }}><AppTextField label="Checkpoint ID" value={tripMediaUploadForm.checkpointId} onChange={(e) => setTripMediaUploadForm({ ...tripMediaUploadForm, checkpointId: e.target.value })} /></Grid>
              <Grid size={{ xs: 12, md: 4 }}><AppTextField label="Group ID" value={tripMediaUploadForm.groupId} onChange={(e) => setTripMediaUploadForm({ ...tripMediaUploadForm, groupId: e.target.value })} /></Grid>
            </>
          )}
          <Grid size={{ xs: 12 }}><AppTextField label="Caption" value={tripMediaUploadForm.caption} onChange={(e) => setTripMediaUploadForm({ ...tripMediaUploadForm, caption: e.target.value })} /></Grid>
          <Grid size={{ xs: 12 }}>
            <Stack direction={{ xs: 'column', sm: 'row' }} spacing={1.5} sx={{ alignItems: 'center' }}>
              <Button component="label" startIcon={<UploadFileOutlinedIcon />} variant="outlined">
                Choose photo/video
                <input
                  accept="image/jpeg,image/png,image/webp,video/mp4,video/quicktime,video/webm"
                  hidden
                  type="file"
                  onChange={(event) => setTripMediaFile(event.target.files?.[0] || null)}
                />
              </Button>
              <Typography color="text.secondary" sx={{ wordBreak: 'break-all' }} variant="body2">
                {tripMediaFile ? `${tripMediaFile.name} (${formatFileSize(tripMediaFile)})` : 'No file selected'}
              </Typography>
            </Stack>
          </Grid>
        </Grid>
      </FormSection>

      {showTripMediaReviewSections ? (
        <>
      <FormSection
        title="AI Processing / Review Queue"
        action={(
          <Stack direction="row" spacing={1} useFlexGap sx={{ flexWrap: 'wrap' }}>
            <Button
              loading={isLoading('Load media review queue')}
              onClick={loadTripMediaReviewQueue}
              startIcon={<SearchOutlinedIcon />}
              variant="outlined"
            >
              Load queue
            </Button>
            <Button
              disabled={!canActOnReviewMedia}
              loading={isLoading('Retry trip media face processing')}
              onClick={() => retryTripMediaFace()}
              startIcon={<SyncOutlinedIcon />}
              variant="outlined"
            >
              Retry AI
            </Button>
            <Button
              disabled={!canActOnReviewMedia}
              loading={isLoading('Approve trip media')}
              onClick={() => moderateTripMediaReview('APPROVE')}
              startIcon={<CheckCircleOutlineOutlinedIcon />}
              variant="contained"
            >
              Approve
            </Button>
            <Button
              color="error"
              disabled={!canActOnReviewMedia}
              loading={isLoading('Reject trip media')}
              onClick={() => moderateTripMediaReview('REJECT')}
              startIcon={<CloseOutlinedIcon />}
              variant="outlined"
            >
              Reject
            </Button>
          </Stack>
        )}
      >
        <Grid container spacing={2}>
          <Grid size={{ xs: 12, md: 5 }}><AppTextField label="Tour ID" value={tripMediaReviewForm.tourId} onChange={(e) => setTripMediaReviewForm({ ...tripMediaReviewForm, tourId: e.target.value })} /></Grid>
          <Grid size={{ xs: 12, md: 7 }}><AppTextField label="Media ID" value={tripMediaReviewForm.mediaId} onChange={(e) => setTripMediaReviewForm({ ...tripMediaReviewForm, mediaId: e.target.value })} /></Grid>
          <Grid size={{ xs: 6, md: 2 }}><AppTextField label="Page" value={tripMediaReviewForm.page} onChange={(e) => setTripMediaReviewForm({ ...tripMediaReviewForm, page: e.target.value })} /></Grid>
          <Grid size={{ xs: 6, md: 2 }}><AppTextField label="Size" value={tripMediaReviewForm.size} onChange={(e) => setTripMediaReviewForm({ ...tripMediaReviewForm, size: e.target.value })} /></Grid>
          <Grid size={{ xs: 12, md: 8 }}><AppTextField label="Reject reason" value={tripMediaReviewForm.rejectReason} onChange={(e) => setTripMediaReviewForm({ ...tripMediaReviewForm, rejectReason: e.target.value })} /></Grid>

          <Grid size={{ xs: 12 }}>
            <Stack spacing={1.25}>
              {tripMediaReviewPage ? (
                <Typography color="text.secondary" variant="body2">
                  {tripMediaReviewPage.totalElements || 0} pending media items - page {(tripMediaReviewPage.number || 0) + 1}
                </Typography>
              ) : null}
              {tripMediaReviewItems.length === 0 ? (
                <Alert severity="info" variant="outlined">No media review queue loaded.</Alert>
              ) : tripMediaReviewItems.map((item) => (
                <Box
                  key={item.id}
                  sx={{
                    alignItems: { xs: 'stretch', md: 'center' },
                    border: '1px solid',
                    borderColor: tripMediaReviewForm.mediaId === item.id ? 'primary.main' : 'divider',
                    borderRadius: 1,
                    display: 'grid',
                    gap: 1.5,
                    gridTemplateColumns: { xs: '1fr', md: '112px minmax(0, 1fr) minmax(220px, 0.8fr) auto' },
                    p: 1.25,
                  }}
                >
                  <Box
                    sx={{
                      alignItems: 'center',
                      bgcolor: 'action.hover',
                      borderRadius: 1,
                      display: 'flex',
                      height: 84,
                      justifyContent: 'center',
                      overflow: 'hidden',
                      width: { xs: '100%', md: 112 },
                    }}
                  >
                    {item.mediaType === 'IMAGE' && viewableMediaUrl(item.fileUrl) ? (
                      <Box component="img" src={viewableMediaUrl(item.fileUrl)} alt={item.caption || item.id} sx={{ height: '100%', objectFit: 'cover', width: '100%' }} />
                    ) : item.mediaType === 'VIDEO' && viewableMediaUrl(item.fileUrl) ? (
                      <Box component="video" controls src={viewableMediaUrl(item.fileUrl)} sx={{ height: '100%', width: '100%' }} />
                    ) : (
                      <CollectionsOutlinedIcon color="action" />
                    )}
                  </Box>

                  <Box sx={{ minWidth: 0 }}>
                    <Stack direction="row" sx={{ flexWrap: 'wrap', gap: 1, mb: 0.5 }}>
                      <Chip label={labeled(MEDIA_TYPE_LABELS, item.mediaType, 'Tư liệu')} size="small" />
                      <Chip color="warning" label={labeled(MEDIA_STATUS_LABELS, item.status, 'Chờ duyệt')} size="small" variant="outlined" />
                      <Chip label={labeled(UPLOADER_ROLE_LABELS, item.uploaderRole, 'Người tải lên')} size="small" variant="outlined" />
                    </Stack>
                    <Typography noWrap sx={{ fontWeight: 800 }}>{item.caption || 'Untitled media'}</Typography>
                    <Typography color="text.secondary" sx={{ wordBreak: 'break-all' }} variant="caption">Media ID: {item.id}</Typography>
                    <Typography color="text.secondary" sx={{ display: 'block', wordBreak: 'break-all' }} variant="caption">Tour ID: {item.tourId}</Typography>
                    <Typography color="text.secondary" variant="body2">{item.createdAt ? new Date(item.createdAt).toLocaleString() : '-'}</Typography>
                  </Box>

                  <Stack spacing={0.75} sx={{ minWidth: 0 }}>
                    <Chip
                      color={faceStatusColor(item.faceProcessingStatus)}
                      label={faceStatusLabel(item.faceProcessingStatus)}
                      size="small"
                      variant="outlined"
                    />
                    {item.faceProcessingError ? (
                      <Typography color="error" sx={{ wordBreak: 'break-word' }} variant="caption">{item.faceProcessingError}</Typography>
                    ) : null}
                    {item.faceMatches?.length ? (
                      <Stack direction="row" sx={{ flexWrap: 'wrap', gap: 0.5 }}>
                        {sortedFaceMatches(item.faceMatches).slice(0, 4).map((match) => (
                          <Chip key={match.id || `${match.studentId}-${match.confidence}`} label={matchLabel(match)} size="small" />
                        ))}
                        {item.faceMatches.length > 4 ? <Chip label={`+${item.faceMatches.length - 4}`} size="small" /> : null}
                      </Stack>
                    ) : (
                      <Typography color="text.secondary" variant="caption">No matched students yet.</Typography>
                    )}
                  </Stack>

                  <Stack spacing={1} sx={{ alignItems: { xs: 'stretch', md: 'flex-end' } }}>
                    <Button onClick={() => selectTripMediaReviewItem(item)} size="small" startIcon={<VisibilityOutlinedIcon />} variant="outlined">
                      Select
                    </Button>
                    <Button
                      disabled={item.mediaType !== 'IMAGE'}
                      loading={isLoading('Retry trip media face processing')}
                      onClick={() => retryTripMediaFace(item.id)}
                      size="small"
                      startIcon={<SyncOutlinedIcon />}
                      variant="outlined"
                    >
                      Retry
                    </Button>
                    <Button
                      loading={isLoading('Approve trip media')}
                      onClick={() => moderateTripMediaReview('APPROVE', item.id)}
                      size="small"
                      startIcon={<CheckCircleOutlineOutlinedIcon />}
                      variant="contained"
                    >
                      Approve
                    </Button>
                    <Button
                      color="error"
                      loading={isLoading('Reject trip media')}
                      onClick={() => {
                        selectTripMediaReviewItem(item)
                        moderateTripMediaReview('REJECT', item.id)
                      }}
                      size="small"
                      startIcon={<CloseOutlinedIcon />}
                      variant="outlined"
                    >
                      Reject
                    </Button>
                  </Stack>
                </Box>
              ))}
            </Stack>
          </Grid>
        </Grid>
      </FormSection>

      <FormSection
        title="Trip Media Posts"
        action={(
          <Button
            disabled={!canLoadTripMedia}
            loading={isLoading('Load trip media posts')}
            onClick={loadTripMediaTimeline}
            startIcon={<CollectionsOutlinedIcon />}
            variant="contained"
          >
            Load
          </Button>
        )}
      >
        <Grid container spacing={2}>
          <Grid size={{ xs: 12, md: 5 }}><AppTextField label="Tour ID" value={tripMediaTimelineForm.tourId} onChange={(e) => {
            setTripMediaTimelineForm({ ...tripMediaTimelineForm, tourId: e.target.value })
            setTripMediaReviewForm((prev) => ({ ...prev, tourId: e.target.value }))
          }} /></Grid>
          <Grid size={{ xs: 12, md: 3 }}>
            <TextField fullWidth label="Filter" onChange={(e) => setTripMediaTimelineForm({ ...tripMediaTimelineForm, filter: e.target.value })} select size="small" value={tripMediaTimelineForm.filter}>
              <MenuItem value="ALL">ALL</MenuItem>
              <MenuItem value="PHOTOS">PHOTOS</MenuItem>
              <MenuItem value="VIDEOS">VIDEOS</MenuItem>
              <MenuItem value="MY_CHILD">MY_CHILD</MenuItem>
            </TextField>
          </Grid>
          <Grid size={{ xs: 6, md: 2 }}><AppTextField label="Page" value={tripMediaTimelineForm.page} onChange={(e) => setTripMediaTimelineForm({ ...tripMediaTimelineForm, page: e.target.value })} /></Grid>
          <Grid size={{ xs: 6, md: 2 }}><AppTextField label="Size" value={tripMediaTimelineForm.size} onChange={(e) => setTripMediaTimelineForm({ ...tripMediaTimelineForm, size: e.target.value })} /></Grid>
          <Grid size={{ xs: 12, md: 6 }}><AppTextField label="Student ID" value={tripMediaTimelineForm.studentId} onChange={(e) => setTripMediaTimelineForm({ ...tripMediaTimelineForm, studentId: e.target.value })} /></Grid>
          <Grid size={{ xs: 12, md: 6 }}><AppTextField label="Student name" value={tripMediaTimelineForm.studentName} onChange={(e) => setTripMediaTimelineForm({ ...tripMediaTimelineForm, studentName: e.target.value })} /></Grid>

          <Grid size={{ xs: 12 }}>
            <Stack spacing={1.25}>
              {tripMediaPage ? (
                <Typography color="text.secondary" variant="body2">
                  {tripMediaPage.totalElements || 0} approved posts - page {(tripMediaPage.number || 0) + 1}
                </Typography>
              ) : null}
              {tripMediaItems.length === 0 ? (
                <Alert severity="info" variant="outlined">No approved media posts loaded.</Alert>
              ) : tripMediaItems.map((item) => (
                <Box
                  key={item.id}
                  sx={{
                    alignItems: { xs: 'stretch', md: 'center' },
                    border: '1px solid',
                    borderColor: selectedTripMedia?.id === item.id ? 'primary.main' : 'divider',
                    borderRadius: 1,
                    display: 'grid',
                    gap: 1.5,
                    gridTemplateColumns: { xs: '1fr', md: '96px 1fr auto' },
                    p: 1.25,
                  }}
                >
                  <Box
                    sx={{
                      alignItems: 'center',
                      bgcolor: 'action.hover',
                      borderRadius: 1,
                      display: 'flex',
                      height: 72,
                      justifyContent: 'center',
                      overflow: 'hidden',
                      width: { xs: '100%', md: 96 },
                    }}
                  >
                    {item.mediaType === 'IMAGE' && viewableMediaUrl(item.fileUrl) ? (
                      <Box component="img" src={viewableMediaUrl(item.fileUrl)} alt={item.caption || item.id} sx={{ height: '100%', objectFit: 'cover', width: '100%' }} />
                    ) : (
                      <CollectionsOutlinedIcon color="action" />
                    )}
                  </Box>
                  <Box sx={{ minWidth: 0 }}>
                    <Stack direction="row" sx={{ flexWrap: 'wrap', gap: 1, mb: 0.5 }}>
                      <Chip label={labeled(MEDIA_TYPE_LABELS, item.mediaType, 'Tư liệu')} size="small" />
                      <Chip color="success" label={labeled(MEDIA_STATUS_LABELS, item.status, 'Đã duyệt')} size="small" variant="outlined" />
                      <Chip label={faceStatusLabel(item.faceProcessingStatus)} size="small" variant="outlined" />
                    </Stack>
                    <Typography noWrap sx={{ fontWeight: 800 }}>{item.caption || 'Untitled post'}</Typography>
                    <Typography color="text.secondary" sx={{ wordBreak: 'break-all' }} variant="caption">{item.id}</Typography>
                    <Typography color="text.secondary" variant="body2">{item.createdAt ? new Date(item.createdAt).toLocaleString() : '-'}</Typography>
                  </Box>
                  <Button loading={isLoading('View trip media post')} onClick={() => viewTripMediaPost(item.id)} startIcon={<VisibilityOutlinedIcon />} variant="outlined">
                    View
                  </Button>
                </Box>
              ))}
            </Stack>
          </Grid>
        </Grid>
      </FormSection>

      <FormSection title="Selected Media">
        {selectedTripMedia ? (
          <Stack spacing={1.5}>
            {selectedTripMedia.mediaType === 'IMAGE' && viewableMediaUrl(selectedTripMedia.fileUrl) ? (
              <Box
                component="img"
                src={viewableMediaUrl(selectedTripMedia.fileUrl)}
                alt={selectedTripMedia.caption || selectedTripMedia.id}
                sx={{
                  bgcolor: 'action.hover',
                  border: '1px solid',
                  borderColor: 'divider',
                  borderRadius: 1,
                  maxHeight: 360,
                  objectFit: 'contain',
                  width: '100%',
                }}
              />
            ) : null}
            {selectedTripMedia.mediaType === 'VIDEO' && viewableMediaUrl(selectedTripMedia.fileUrl) ? (
              <Box
                component="video"
                controls
                src={viewableMediaUrl(selectedTripMedia.fileUrl)}
                sx={{
                  bgcolor: 'common.black',
                  borderRadius: 1,
                  maxHeight: 360,
                  width: '100%',
                }}
              />
            ) : null}
            <Typography sx={{ fontWeight: 800 }}>{selectedTripMedia.caption || 'Untitled post'}</Typography>
            <Stack direction="row" sx={{ flexWrap: 'wrap', gap: 1 }}>
              <Chip label={labeled(MEDIA_TYPE_LABELS, selectedTripMedia.mediaType, 'Tư liệu')} size="small" />
              <Chip label={labeled(MEDIA_STATUS_LABELS, selectedTripMedia.status, 'Chưa rõ')} size="small" variant="outlined" />
              <Chip
                color={faceStatusColor(selectedTripMedia.faceProcessingStatus)}
                label={faceStatusLabel(selectedTripMedia.faceProcessingStatus)}
                size="small"
                variant="outlined"
              />
            </Stack>
            <Grid container spacing={1.5}>
              <Grid size={{ xs: 12, md: 6 }}><Typography color="text.secondary" variant="body2">Media ID: {selectedTripMedia.id}</Typography></Grid>
              <Grid size={{ xs: 12, md: 6 }}><Typography color="text.secondary" variant="body2">Tour ID: {selectedTripMedia.tourId}</Typography></Grid>
              <Grid size={{ xs: 12, md: 6 }}><Typography color="text.secondary" variant="body2">Group ID: {selectedTripMedia.groupId || '-'}</Typography></Grid>
              <Grid size={{ xs: 12, md: 6 }}><Typography color="text.secondary" variant="body2">Type: {selectedTripMedia.mediaType}</Typography></Grid>
              <Grid size={{ xs: 12, md: 6 }}><Typography color="text.secondary" variant="body2">Created: {selectedTripMedia.createdAt ? new Date(selectedTripMedia.createdAt).toLocaleString() : '-'}</Typography></Grid>
              <Grid size={{ xs: 12, md: 6 }}><Typography color="text.secondary" sx={{ wordBreak: 'break-word' }} variant="body2">Face error: {selectedTripMedia.faceProcessingError || '-'}</Typography></Grid>
              <Grid size={{ xs: 12 }}><Typography color="text.secondary" sx={{ wordBreak: 'break-word' }} variant="body2">Rejection reason: {selectedTripMedia.rejectionReason || '-'}</Typography></Grid>
              <Grid size={{ xs: 12 }}><Typography color="text.secondary" sx={{ wordBreak: 'break-all' }} variant="body2">File URL: {selectedTripMedia.fileUrl || '-'}</Typography></Grid>
            </Grid>
            {selectedTripMedia.faceMatches?.length ? (
              <Stack direction="row" sx={{ flexWrap: 'wrap', gap: 0.75 }}>
                {sortedFaceMatches(selectedTripMedia.faceMatches).map((match) => (
                  <Chip
                    key={match.id || `${match.studentId}-${match.confidence}`}
                    label={`${matchLabel(match)}${match.matchStatus ? ` - ${match.matchStatus}` : ''}`}
                    size="small"
                  />
                ))}
              </Stack>
            ) : (
              <Alert severity="info" variant="outlined">No face matches are attached to this media item.</Alert>
            )}
          </Stack>
        ) : (
          <Alert severity="info" variant="outlined">Select media from the review queue or approved timeline to view it here.</Alert>
        )}
      </FormSection>
        </>
      ) : null}
    </Stack>
  )

  return (
    <Box>
      <AppPageHeader
        title="Face Ops Test Console"
        description="Quick web surface for face attendance, trip media, and Elasticsearch search APIs."
        action={<Chip color="primary" icon={<SearchOutlinedIcon />} label={activeTitle} variant="outlined" />}
      />

      <Paper variant="outlined" sx={{ borderRadius: 1, mb: 2.5 }}>
        <Tabs
          allowScrollButtonsMobile
          onChange={(_, value) => setTab(value)}
          scrollButtons="auto"
          value={tab}
          variant="scrollable"
        >
          <Tab icon={<FactCheckOutlinedIcon />} iconPosition="start" label="Attendance" value="attendance" />
          <Tab icon={<CollectionsOutlinedIcon />} iconPosition="start" label="Trip Media" value="media" />
          <Tab icon={<ImageSearchOutlinedIcon />} iconPosition="start" label="Search" value="search" />
        </Tabs>
      </Paper>

      <Grid container spacing={2.5}>
        <Grid size={{ xs: 12, lg: 7 }}>
          {tab === 'attendance' ? effectiveAttendancePanel : null}
          {tab === 'media' ? mediaPanel : null}
          {tab === 'search' ? searchPanel : null}
        </Grid>
        <Grid size={{ xs: 12, lg: 5 }}>
          <Stack spacing={2}>
            <Alert severity="info" variant="outlined">
              Use real UUIDs from the database. Empty optional fields are omitted before sending.
            </Alert>
            <ApiResultPanel error={error} result={result} />
          </Stack>
        </Grid>
      </Grid>
      <Divider sx={{ my: 3 }} />
      <Typography color="text.secondary" variant="caption">
        Base URL uses the configured web API proxy. The page is intentionally dense so QA can run the flow without changing screens.
      </Typography>
    </Box>
  )
}

export default FaceOpsConsolePage
