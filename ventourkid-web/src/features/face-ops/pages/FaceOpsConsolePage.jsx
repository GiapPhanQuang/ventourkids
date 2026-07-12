import { useEffect, useMemo, useState } from 'react'
import {
  Alert,
  Box,
  Button,
  Chip,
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
import FamilyRestroomOutlinedIcon from '@mui/icons-material/FamilyRestroomOutlined'
import ImageSearchOutlinedIcon from '@mui/icons-material/ImageSearchOutlined'
import LinkOutlinedIcon from '@mui/icons-material/LinkOutlined'
import PersonSearchOutlinedIcon from '@mui/icons-material/PersonSearchOutlined'
import PlaylistAddCheckOutlinedIcon from '@mui/icons-material/PlaylistAddCheckOutlined'
import SaveOutlinedIcon from '@mui/icons-material/SaveOutlined'
import SearchOutlinedIcon from '@mui/icons-material/SearchOutlined'
import SyncOutlinedIcon from '@mui/icons-material/SyncOutlined'
import UploadFileOutlinedIcon from '@mui/icons-material/UploadFileOutlined'
import VisibilityOutlinedIcon from '@mui/icons-material/VisibilityOutlined'

import AppPageHeader from '../../../shared/components/AppPageHeader'
import AppTextField from '../../../shared/components/AppTextField'
import ApiResultPanel from '../components/ApiResultPanel'
import EmbeddingField from '../components/EmbeddingField'
import FormSection from '../components/FormSection'
import {
  captureFaceAttendance,
  closeAttendanceSession,
  enrollFace,
  enrollFaceWithImage,
  getAttendanceResults,
  getChildCurrentTour,
  getChildMedia,
  getChildProfile,
  getChildTourHistory,
  getTripMedia,
  listTripMedia,
  linkChild,
  linkChildByStudentId,
  linkChildByFace,
  listActiveAttendanceTourStudents,
  listActiveAttendanceTours,
  overrideAttendanceRecord,
  revokeFaceConsent,
  searchMedia,
  searchParentChildren,
  searchStudentImages,
  startAttendanceSession,
  submitParentFaceSample,
  syncOfflineAttendance,
  uploadFaceEnrollmentImage,
  uploadParentFaceSample,
  uploadTripMedia,
} from '../api/faceOpsApi'
import { asOptional, csvToArray, parseJsonArray, prettyJson } from '../utils/json'

const emptyUuid = ''
const defaultEmbedding = Array.from({ length: 512 }, () => 0)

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

function FaceOpsConsolePage() {
  const [tab, setTab] = useState('attendance')
  const [loadingAction, setLoadingAction] = useState('')
  const [result, setResult] = useState(null)
  const [error, setError] = useState(null)
  const [activeTours, setActiveTours] = useState([])
  const [activeToursError, setActiveToursError] = useState('')
  const [loadingActiveTours, setLoadingActiveTours] = useState(false)
  const [activeTourStudents, setActiveTourStudents] = useState([])
  const [activeTourStudentsError, setActiveTourStudentsError] = useState('')
  const [loadingActiveTourStudents, setLoadingActiveTourStudents] = useState(false)

  const [sessionForm, setSessionForm] = useState({
    tourId: emptyUuid,
    checkpointId: emptyUuid,
    sessionType: 'FACE',
    groupIds: '',
  })
  const [sessionId, setSessionId] = useState('')
  const [captureForm, setCaptureForm] = useState({
    tourId: '',
    schoolId: '',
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
  const [enrollForm, setEnrollForm] = useState({
    studentId: '',
    schoolId: '',
    imageUrl: '',
    storageProvider: 'LOCAL',
    modelName: 'InsightFace',
    modelVersion: 'buffalo_l',
    qualityScore: '0.92',
    blurScore: '0.05',
    brightnessScore: '0.87',
    pose: 'FRONTAL',
    accepted: true,
    primaryEmbedding: true,
    embedding: '',
  })
  const [enrollImageFile, setEnrollImageFile] = useState(null)

  const [linkForm, setLinkForm] = useState({
    studentCode: '',
    fullName: '',
    dateOfBirth: '',
    schoolCode: '',
  })
  const [faceLinkForm, setFaceLinkForm] = useState({
    schoolCode: '',
    inputImageUrl: 's3://ventourkids-local/faces/parent-link-scan.jpg',
    matchThreshold: '0.80',
    topK: '5',
    embedding: prettyJson(defaultEmbedding),
  })
  const [parentStudentId, setParentStudentId] = useState('')
  const [consentReason, setConsentReason] = useState('Khong muon dung nhan dien khuon mat')
  const [sampleUrl, setSampleUrl] = useState('s3://ventourkids-local/faces/parent-submission.jpg')
  const [parentSearchQuery, setParentSearchQuery] = useState('')
  const [parentSearchResults, setParentSearchResults] = useState([])
  const [parentFaceSampleFile, setParentFaceSampleFile] = useState(null)
  const [linkUpdateForm, setLinkUpdateForm] = useState({
    guardianName: '',
    relationship: 'Parent',
    phone: '',
    note: '',
  })
  const [mediaTourId, setMediaTourId] = useState('')
  const [historyYear, setHistoryYear] = useState(new Date().getFullYear().toString())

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
    studentName: '',
    tourId: '',
    schoolId: '',
    approved: 'true',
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
  const [tripMediaItems, setTripMediaItems] = useState([])
  const [tripMediaPage, setTripMediaPage] = useState(null)
  const [selectedTripMedia, setSelectedTripMedia] = useState(null)

  const activeTitle = useMemo(() => {
    if (tab === 'parent') return 'Parent and Consent'
    if (tab === 'search') return 'Search and Elasticsearch'
    if (tab === 'media') return 'Trip Media'
    return 'Face Attendance'
  }, [tab])
  const canLinkChild = Object.values(linkForm).every((value) => String(value || '').trim())
  const canSearchChild = Boolean(parentSearchQuery.trim())
  const canLinkChildByFace = Boolean(faceLinkForm.schoolCode.trim() && faceLinkForm.embedding.trim())
  const hasParentStudentId = Boolean(parentStudentId.trim())
  const canSubmitLinkUpdate = Boolean(parentStudentId.trim() && linkUpdateForm.guardianName.trim() && linkUpdateForm.relationship.trim() && linkUpdateForm.phone.trim())
  const canUploadTripMedia = Boolean(tripMediaUploadForm.tourId.trim() && tripMediaFile)
  const canLoadTripMedia = Boolean(tripMediaTimelineForm.tourId.trim())
  const hasSessionId = Boolean(sessionId.trim())
  const selectedTour = useMemo(
    () => activeTours.find((tour) => tour.tourId === sessionForm.tourId),
    [activeTours, sessionForm.tourId],
  )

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

  useEffect(() => {
    if (tab === 'attendance' || tab === 'media') {
      loadActiveTours()
    }
  }, [tab])

  const runRequest = async (label, fn) => {
    setLoadingAction(label)
    setError(null)
    try {
      const data = await fn()
      setResult({ action: label, receivedAt: new Date().toISOString(), data })
      if (data?.sessionId) {
        setSessionId(data.sessionId)
        setCaptureForm((prev) => ({ ...prev, attendanceSessionId: data.sessionId }))
        setOverrideForm((prev) => ({ ...prev, sessionId: data.sessionId }))
      }
      if (data?.studentId) {
        setParentStudentId(String(data.studentId))
      }
    } catch (err) {
      setError(errorPayload(err))
      setResult({ action: label, receivedAt: new Date().toISOString() })
    } finally {
      setLoadingAction('')
    }
  }

  const isLoading = (label) => loadingAction === label

  const selectAttendanceTour = (tourId) => {
    const tour = activeTours.find((item) => item.tourId === tourId)
    setSessionForm((prev) => ({ ...prev, tourId }))
    setCaptureForm((prev) => ({
      ...prev,
      tourId,
      schoolId: tour?.schoolId || prev.schoolId,
    }))
    loadActiveTourStudents(tourId)
  }

  const startSession = () => runRequest('Start attendance session', async () => {
    requireValue(sessionForm.tourId, 'Active tour')
    const payload = {
      tourId: sessionForm.tourId,
      checkpointId: asOptional(sessionForm.checkpointId),
      sessionType: sessionForm.sessionType,
      groupIds: csvToArray(sessionForm.groupIds),
    }
    return startAttendanceSession(payload)
  })

  const submitCapture = () => runRequest('Capture face attendance', async () => {
    requireFields(captureForm, [
      ['tourId', 'Tour ID'],
      ['schoolId', 'School ID'],
      ['embedding', 'Embedding JSON array'],
    ])
    const payload = {
      tourId: captureForm.tourId,
      schoolId: captureForm.schoolId,
      checkpointId: asOptional(captureForm.checkpointId),
      attendanceSessionId: asOptional(captureForm.attendanceSessionId),
      inputImageUrl: asOptional(captureForm.inputImageUrl),
      embedding: parseJsonArray(captureForm.embedding),
      matchThreshold: Number(captureForm.matchThreshold),
      topK: Number(captureForm.topK),
    }
    return captureFaceAttendance(payload)
  })

  const submitEnrollment = () => runRequest('Enroll face sample', async () => {
    requireFields(enrollForm, [
      ['studentId', 'Student ID'],
      ['schoolId', 'School ID'],
    ])
    const embedding = enrollForm.embedding.trim() ? parseJsonArray(enrollForm.embedding) : undefined
    if (enrollImageFile) {
      const payload = {
        studentId: enrollForm.studentId,
        schoolId: enrollForm.schoolId,
        modelName: enrollForm.modelName,
        modelVersion: enrollForm.modelVersion,
        qualityScore: Number(enrollForm.qualityScore),
        blurScore: Number(enrollForm.blurScore),
        brightnessScore: Number(enrollForm.brightnessScore),
        pose: enrollForm.pose,
        accepted: enrollForm.accepted,
        primaryEmbedding: enrollForm.primaryEmbedding,
        embedding,
        capturedAt: new Date().toISOString(),
      }
      return enrollFaceWithImage(payload, enrollImageFile)
    }
    requireFields(enrollForm, [
      ['imageUrl', 'Image URL'],
      ['embedding', 'Embedding JSON array'],
    ])
    const payload = {
      studentId: enrollForm.studentId,
      schoolId: enrollForm.schoolId,
      imageUrl: enrollForm.imageUrl,
      storageProvider: enrollForm.storageProvider,
      modelName: enrollForm.modelName,
      modelVersion: enrollForm.modelVersion,
      qualityScore: Number(enrollForm.qualityScore),
      blurScore: Number(enrollForm.blurScore),
      brightnessScore: Number(enrollForm.brightnessScore),
      pose: enrollForm.pose,
      accepted: enrollForm.accepted,
      primaryEmbedding: enrollForm.primaryEmbedding,
      embedding: parseJsonArray(enrollForm.embedding),
      capturedAt: new Date().toISOString(),
    }
    return enrollFace(payload)
  })

  const uploadEnrollmentImage = () => runRequest('Upload enrollment image', async () => {
    requireFields(enrollForm, [
      ['studentId', 'Student ID'],
    ])
    if (!enrollImageFile) {
      throw makeFormError('Face image file is required', ['Face image'])
    }
    const data = await uploadFaceEnrollmentImage(enrollForm.studentId, enrollImageFile)
    setEnrollForm((prev) => ({
      ...prev,
      imageUrl: data.imageUrl || prev.imageUrl,
      storageProvider: data.storageProvider || prev.storageProvider,
      embedding: data.embedding?.length ? prettyJson(data.embedding) : prev.embedding,
    }))
    return data
  })

  const searchChildForLink = () => runRequest('Search child for link', async () => {
    requireValue(parentSearchQuery, 'Student ID, student code, or name')
    const data = await searchParentChildren({ query: parentSearchQuery, size: 10 })
    setParentSearchResults(Array.isArray(data) ? data : [])
    return data
  })

  const selectParentSearchResult = (student) => {
    setParentStudentId(student.studentId || '')
    setParentSearchQuery(student.fullName || parentSearchQuery)
    setLinkForm((prev) => ({
      ...prev,
      studentCode: student.studentCode || prev.studentCode,
      fullName: student.fullName || prev.fullName,
      dateOfBirth: student.dateOfBirth || prev.dateOfBirth,
      schoolCode: student.schoolId || prev.schoolCode,
    }))
    setEnrollForm((prev) => ({
      ...prev,
      studentId: student.studentId || prev.studentId,
      schoolId: student.schoolId || prev.schoolId,
    }))
  }

  const submitLinkUpdateWithFace = () => runRequest('Link child and upload face', async () => {
    requireValue(parentStudentId, 'Student ID')
    requireFields(linkUpdateForm, [
      ['guardianName', 'Parent or guardian name'],
      ['relationship', 'Relationship'],
      ['phone', 'Phone'],
    ])
    const link = await linkChildByStudentId(parentStudentId, {
      guardianName: linkUpdateForm.guardianName,
      relationship: linkUpdateForm.relationship,
      phone: linkUpdateForm.phone,
      note: linkUpdateForm.note,
    })
    let faceSample = null
    if (parentFaceSampleFile) {
      faceSample = await uploadParentFaceSample(parentStudentId, parentFaceSampleFile)
      if (faceSample?.imageUrl) {
        setSampleUrl(faceSample.imageUrl)
      }
    }
    return {
      link,
      linkUpdate: {
        studentId: parentStudentId,
        guardianName: linkUpdateForm.guardianName,
        relationship: linkUpdateForm.relationship,
        phone: linkUpdateForm.phone,
        note: linkUpdateForm.note,
      },
      faceSample,
    }
  })

  const linkSelectedChild = (student) => runRequest('Link child by selected ID', async () => {
    requireValue(student.studentId, 'Student ID')
    const data = await linkChildByStudentId(student.studentId)
    selectParentSearchResult(student)
    return data
  })

  const uploadParentSample = () => runRequest('Upload parent face sample', async () => {
    requireValue(parentStudentId, 'Student ID')
    if (!parentFaceSampleFile) {
      throw makeFormError('Face image file is required', ['Face image'])
    }
    return uploadParentFaceSample(parentStudentId, parentFaceSampleFile)
  })

  const submitTripMediaUpload = () => runRequest('Upload trip media', async () => {
    requireValue(tripMediaUploadForm.tourId, 'Tour ID')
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

  const attendancePanel = (
    <Stack spacing={2.5}>
      <FormSection
        title="Attendance Check"
        action={(
          <Stack direction="row" flexWrap="wrap" spacing={1} useFlexGap>
            <Button disabled={loadingActiveTours} loading={loadingActiveTours} onClick={loadActiveTours} startIcon={<SearchOutlinedIcon />} variant="outlined">Refresh</Button>
            <Button disabled={!sessionForm.tourId} loading={isLoading('Start attendance session')} onClick={startSession} startIcon={<FactCheckOutlinedIcon />} variant="contained">Start</Button>
            <Button disabled={!hasSessionId} loading={isLoading('Get attendance results')} onClick={() => runRequest('Get attendance results', () => getAttendanceResults(sessionId))} startIcon={<PlaylistAddCheckOutlinedIcon />} variant="outlined">Results</Button>
            <Button color="error" disabled={!hasSessionId} loading={isLoading('Close attendance session')} onClick={() => runRequest('Close attendance session', () => closeAttendanceSession(sessionId))} startIcon={<CloseOutlinedIcon />} variant="outlined">Close</Button>
          </Stack>
        )}
      >
        <Grid container spacing={2}>
          <Grid size={{ xs: 12, md: 7 }}>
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
          <Grid size={{ xs: 12, md: 5 }}>
            <Stack direction="row" flexWrap="wrap" spacing={1} useFlexGap>
              <Chip label={selectedTour?.status || 'No tour selected'} size="small" />
              <Chip label={`${activeTourStudents.length || selectedTour?.rosterCount || 0} students`} size="small" />
              {selectedTour?.schoolName ? <Chip label={selectedTour.schoolName} size="small" /> : null}
            </Stack>
          </Grid>
          <Grid size={{ xs: 12 }}>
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
                    display: 'grid',
                    fontSize: 12,
                    fontWeight: 800,
                    gap: 1,
                    gridTemplateColumns: { xs: '1fr', md: '1.4fr 1fr 1fr 1fr' },
                    px: 1.5,
                    py: 1,
                  }}
                >
                  <span>Student</span>
                  <span>Code</span>
                  <span>Class</span>
                  <span>Date of birth</span>
                </Box>
                {activeTourStudents.map((student) => (
                  <Box
                    key={student.studentId}
                    sx={{
                      borderTop: '1px solid',
                      borderColor: 'divider',
                      display: 'grid',
                      gap: 1,
                      gridTemplateColumns: { xs: '1fr', md: '1.4fr 1fr 1fr 1fr' },
                      px: 1.5,
                      py: 1,
                    }}
                  >
                    <Typography fontWeight={700} variant="body2">{student.fullName}</Typography>
                    <Typography color="text.secondary" variant="body2">{student.studentCode || '-'}</Typography>
                    <Typography color="text.secondary" variant="body2">{student.className || '-'}</Typography>
                    <Typography color="text.secondary" variant="body2">{student.dateOfBirth || '-'}</Typography>
                  </Box>
                ))}
              </Stack>
            )}
          </Grid>
        </Grid>
      </FormSection>

      <FormSection
        title="Enrollment"
        action={(
          <Stack direction="row" spacing={1}>
            <Button
              disabled={!enrollImageFile}
              loading={isLoading('Upload enrollment image')}
              onClick={uploadEnrollmentImage}
              startIcon={<UploadFileOutlinedIcon />}
              variant="outlined"
            >
              Upload
            </Button>
            <Button
              loading={isLoading('Enroll face sample')}
              onClick={submitEnrollment}
              startIcon={<SaveOutlinedIcon />}
              variant="contained"
            >
              Save
            </Button>
          </Stack>
        )}
      >
        <Grid container spacing={2}>
          <Grid size={{ xs: 12, md: 6 }}><AppTextField label="Student ID" value={enrollForm.studentId} onChange={(e) => setEnrollForm({ ...enrollForm, studentId: e.target.value })} /></Grid>
          <Grid size={{ xs: 12, md: 6 }}><AppTextField label="School ID" value={enrollForm.schoolId} onChange={(e) => setEnrollForm({ ...enrollForm, schoolId: e.target.value })} /></Grid>
          <Grid size={{ xs: 12 }}>
            <Stack alignItems="center" direction={{ xs: 'column', sm: 'row' }} spacing={1.5}>
              <Button component="label" startIcon={<UploadFileOutlinedIcon />} variant="outlined">
                Choose image
                <input
                  accept="image/jpeg,image/png,image/webp"
                  hidden
                  type="file"
                  onChange={(event) => setEnrollImageFile(event.target.files?.[0] || null)}
                />
              </Button>
              <Typography color="text.secondary" sx={{ wordBreak: 'break-all' }} variant="body2">
                {enrollImageFile ? `${enrollImageFile.name} (${Math.round(enrollImageFile.size / 1024)} KB)` : 'No file selected'}
              </Typography>
            </Stack>
          </Grid>
          <Grid size={{ xs: 12 }}><AppTextField label="Image URL" value={enrollForm.imageUrl} onChange={(e) => setEnrollForm({ ...enrollForm, imageUrl: e.target.value })} /></Grid>
          <Grid size={{ xs: 12, md: 4 }}><AppTextField label="Quality" value={enrollForm.qualityScore} onChange={(e) => setEnrollForm({ ...enrollForm, qualityScore: e.target.value })} /></Grid>
          <Grid size={{ xs: 12, md: 4 }}><AppTextField label="Blur" value={enrollForm.blurScore} onChange={(e) => setEnrollForm({ ...enrollForm, blurScore: e.target.value })} /></Grid>
          <Grid size={{ xs: 12, md: 4 }}><AppTextField label="Brightness" value={enrollForm.brightnessScore} onChange={(e) => setEnrollForm({ ...enrollForm, brightnessScore: e.target.value })} /></Grid>
          <Grid size={{ xs: 12 }}>
            <EmbeddingField
              value={enrollForm.embedding}
              onChange={(e) => setEnrollForm({ ...enrollForm, embedding: e.target.value })}
            />
          </Grid>
        </Grid>
      </FormSection>

      <FormSection
        title="Session Settings"
      >
        <Grid container spacing={2}>
          {activeToursError ? (
            <Grid size={{ xs: 12 }}>
              <Alert severity="warning">{activeToursError}</Alert>
            </Grid>
          ) : null}
          <Grid size={{ xs: 12, md: 6 }}>
            <TextField
              select
              fullWidth
              helperText={selectedTour ? `${selectedTour.schoolName || 'Unknown school'} · ${selectedTour.rosterCount} students · ${selectedTour.status}` : 'Choose an active tour before starting attendance'}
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
                  {tour.tourName} · {tour.schoolName || 'Unknown school'} · {tour.tourDate}
                </MenuItem>
              ))}
            </TextField>
          </Grid>
          <Grid size={{ xs: 12, md: 6 }}><AppTextField label="Checkpoint ID" value={sessionForm.checkpointId} onChange={(e) => setSessionForm({ ...sessionForm, checkpointId: e.target.value })} /></Grid>
          <Grid size={{ xs: 12, md: 4 }}>
            <TextField select fullWidth label="Session type" size="small" value={sessionForm.sessionType} onChange={(e) => setSessionForm({ ...sessionForm, sessionType: e.target.value })}>
              <MenuItem value="FACE">FACE</MenuItem>
              <MenuItem value="MANUAL">MANUAL</MenuItem>
              <MenuItem value="MIXED">MIXED</MenuItem>
            </TextField>
          </Grid>
          <Grid size={{ xs: 12, md: 8 }}><AppTextField label="Group/Class IDs CSV" value={sessionForm.groupIds} onChange={(e) => setSessionForm({ ...sessionForm, groupIds: e.target.value })} /></Grid>
          <Grid size={{ xs: 12 }}><AppTextField label="Session ID" value={sessionId} onChange={(e) => setSessionId(e.target.value)} /></Grid>
        </Grid>
      </FormSection>

      <FormSection
        title="Capture"
        action={<Button loading={isLoading('Capture face attendance')} onClick={submitCapture} startIcon={<CameraAltOutlinedIcon />} variant="contained">Capture</Button>}
      >
        <Grid container spacing={2}>
          <Grid size={{ xs: 12, md: 6 }}><AppTextField label="Tour ID" value={captureForm.tourId} onChange={(e) => setCaptureForm({ ...captureForm, tourId: e.target.value })} /></Grid>
          <Grid size={{ xs: 12, md: 6 }}><AppTextField label="School ID" value={captureForm.schoolId} onChange={(e) => setCaptureForm({ ...captureForm, schoolId: e.target.value })} /></Grid>
          <Grid size={{ xs: 12, md: 6 }}><AppTextField label="Attendance Session ID" value={captureForm.attendanceSessionId} onChange={(e) => setCaptureForm({ ...captureForm, attendanceSessionId: e.target.value })} /></Grid>
          <Grid size={{ xs: 12, md: 6 }}><AppTextField label="Input Image URL" value={captureForm.inputImageUrl} onChange={(e) => setCaptureForm({ ...captureForm, inputImageUrl: e.target.value })} /></Grid>
          <Grid size={{ xs: 12, md: 6 }}><AppTextField label="Threshold" value={captureForm.matchThreshold} onChange={(e) => setCaptureForm({ ...captureForm, matchThreshold: e.target.value })} /></Grid>
          <Grid size={{ xs: 12, md: 6 }}><AppTextField label="Top K" value={captureForm.topK} onChange={(e) => setCaptureForm({ ...captureForm, topK: e.target.value })} /></Grid>
          <Grid size={{ xs: 12 }}>
            <EmbeddingField
              value={captureForm.embedding}
              onChange={(e) => setCaptureForm({ ...captureForm, embedding: e.target.value })}
            />
          </Grid>
        </Grid>
      </FormSection>

      <FormSection
        title="Override and Offline Sync"
        action={(
          <Stack direction="row" spacing={1}>
            <Button loading={isLoading('Override attendance record')} onClick={() => runRequest('Override attendance record', () => {
              requireFields(overrideForm, [['sessionId', 'Session ID'], ['studentId', 'Student ID'], ['reason', 'Reason']])
              return overrideAttendanceRecord(overrideForm.sessionId, overrideForm.studentId, { finalStatus: overrideForm.finalStatus, reason: overrideForm.reason })
            })} startIcon={<CheckCircleOutlineOutlinedIcon />} variant="contained">Override</Button>
            <Button loading={isLoading('Sync offline attendance')} onClick={() => runRequest('Sync offline attendance', () => syncOfflineAttendance({ records: parseJsonArray(offlineRecords) }))} startIcon={<SyncOutlinedIcon />} variant="outlined">Sync</Button>
          </Stack>
        )}
      >
        <Grid container spacing={2}>
          <Grid size={{ xs: 12, md: 6 }}><AppTextField label="Session ID" value={overrideForm.sessionId} onChange={(e) => setOverrideForm({ ...overrideForm, sessionId: e.target.value })} /></Grid>
          <Grid size={{ xs: 12, md: 6 }}><AppTextField label="Student ID" value={overrideForm.studentId} onChange={(e) => setOverrideForm({ ...overrideForm, studentId: e.target.value })} /></Grid>
          <Grid size={{ xs: 12, md: 4 }}>
            <TextField select fullWidth label="Final status" size="small" value={overrideForm.finalStatus} onChange={(e) => setOverrideForm({ ...overrideForm, finalStatus: e.target.value })}>
              <MenuItem value="PRESENT">PRESENT</MenuItem>
              <MenuItem value="ABSENT">ABSENT</MenuItem>
              <MenuItem value="LATE">LATE</MenuItem>
            </TextField>
          </Grid>
          <Grid size={{ xs: 12, md: 8 }}><AppTextField label="Reason" value={overrideForm.reason} onChange={(e) => setOverrideForm({ ...overrideForm, reason: e.target.value })} /></Grid>
          <Grid size={{ xs: 12 }}>
            <TextField fullWidth label="Offline records JSON array" minRows={4} multiline size="small" value={offlineRecords} onChange={(e) => setOfflineRecords(e.target.value)} />
          </Grid>
        </Grid>
      </FormSection>
    </Stack>
  )

  const parentPanel = (
    <Stack spacing={2.5}>
      <FormSection
        title="Find Child"
        action={<Button disabled={!canSearchChild} loading={isLoading('Search child for link')} onClick={searchChildForLink} startIcon={<PersonSearchOutlinedIcon />} variant="contained">Search</Button>}
      >
        <Grid container spacing={2}>
          <Grid size={{ xs: 12 }}>
            <AppTextField
              label="Student ID, student code, or child name"
              value={parentSearchQuery}
              onChange={(e) => setParentSearchQuery(e.target.value)}
            />
          </Grid>
          {parentSearchResults.length > 0 ? (
            <Grid size={{ xs: 12 }}>
              <Stack
                spacing={0}
                sx={{
                  border: '1px solid',
                  borderColor: 'divider',
                  borderRadius: 1,
                  overflow: 'hidden',
                }}
              >
                {parentSearchResults.map((student) => (
                  <Box
                    key={student.studentId}
                    sx={{
                      alignItems: { xs: 'stretch', md: 'center' },
                      borderTop: '1px solid',
                      borderColor: 'divider',
                      display: 'grid',
                      gap: 1,
                      gridTemplateColumns: { xs: '1fr', md: '1.7fr 1fr auto' },
                      px: 1.5,
                      py: 1,
                      '&:first-of-type': { borderTop: 0 },
                    }}
                  >
                    <Box>
                      <Typography fontWeight={800} variant="body2">{student.fullName}</Typography>
                      <Typography color="text.secondary" sx={{ wordBreak: 'break-all' }} variant="caption">
                        {student.studentId}
                      </Typography>
                    </Box>
                    <Box>
                      <Typography color="text.secondary" variant="body2">{student.schoolName || '-'}</Typography>
                      <Typography color="text.secondary" variant="caption">{student.className || student.studentCode || '-'}</Typography>
                    </Box>
                    <Stack direction="row" spacing={1}>
                      <Button onClick={() => selectParentSearchResult(student)} size="small" variant="outlined">Select</Button>
                      <Button disabled={student.linked} loading={isLoading('Link child by selected ID')} onClick={() => linkSelectedChild(student)} size="small" variant="contained">
                        {student.linked ? 'Linked' : 'Link'}
                      </Button>
                    </Stack>
                  </Box>
                ))}
              </Stack>
            </Grid>
          ) : null}
        </Grid>
      </FormSection>

      <FormSection
        title="Link Details and Face Image"
        action={(
          <Stack direction="row" flexWrap="wrap" gap={1}>
            <Button
              disabled={!canSubmitLinkUpdate}
              loading={isLoading('Link child and upload face')}
              onClick={submitLinkUpdateWithFace}
              startIcon={<SaveOutlinedIcon />}
              variant="contained"
            >
              Link & Upload
            </Button>
            <Button
              disabled={!hasParentStudentId || !parentFaceSampleFile}
              loading={isLoading('Upload parent face sample')}
              onClick={uploadParentSample}
              startIcon={<UploadFileOutlinedIcon />}
              variant="outlined"
            >
              Upload Only
            </Button>
          </Stack>
        )}
      >
        <Grid container spacing={2}>
          <Grid size={{ xs: 12 }}>
            <AppTextField
              label="Selected student ID"
              value={parentStudentId}
              onChange={(e) => setParentStudentId(e.target.value)}
            />
          </Grid>
          <Grid size={{ xs: 12, md: 4 }}>
            <AppTextField
              label="Parent or guardian name"
              value={linkUpdateForm.guardianName}
              onChange={(e) => setLinkUpdateForm({ ...linkUpdateForm, guardianName: e.target.value })}
            />
          </Grid>
          <Grid size={{ xs: 12, md: 4 }}>
            <TextField
              fullWidth
              label="Relationship"
              onChange={(e) => setLinkUpdateForm({ ...linkUpdateForm, relationship: e.target.value })}
              select
              size="small"
              value={linkUpdateForm.relationship}
            >
              <MenuItem value="Parent">Parent</MenuItem>
              <MenuItem value="Mother">Mother</MenuItem>
              <MenuItem value="Father">Father</MenuItem>
              <MenuItem value="Guardian">Guardian</MenuItem>
            </TextField>
          </Grid>
          <Grid size={{ xs: 12, md: 4 }}>
            <AppTextField
              label="Phone"
              value={linkUpdateForm.phone}
              onChange={(e) => setLinkUpdateForm({ ...linkUpdateForm, phone: e.target.value })}
            />
          </Grid>
          <Grid size={{ xs: 12 }}>
            <AppTextField
              label="Note"
              value={linkUpdateForm.note}
              onChange={(e) => setLinkUpdateForm({ ...linkUpdateForm, note: e.target.value })}
            />
          </Grid>
          <Grid size={{ xs: 12 }}>
            <Stack alignItems="center" direction={{ xs: 'column', sm: 'row' }} spacing={1.5}>
              <Button component="label" startIcon={<UploadFileOutlinedIcon />} variant="outlined">
                Choose face image
                <input
                  accept="image/jpeg,image/png,image/webp"
                  hidden
                  type="file"
                  onChange={(event) => setParentFaceSampleFile(event.target.files?.[0] || null)}
                />
              </Button>
              <Typography color="text.secondary" sx={{ wordBreak: 'break-all' }} variant="body2">
                {parentFaceSampleFile ? `${parentFaceSampleFile.name} (${Math.round(parentFaceSampleFile.size / 1024)} KB)` : 'No file selected'}
              </Typography>
            </Stack>
          </Grid>
        </Grid>
      </FormSection>

      <FormSection
        title="Link Child"
        action={<Button disabled={!canLinkChild} loading={isLoading('Link child')} onClick={() => runRequest('Link child', () => {
          requireFields(linkForm, [
            ['studentCode', 'Student code'],
            ['fullName', 'Full name'],
            ['dateOfBirth', 'Date of birth'],
            ['schoolCode', 'School code'],
          ])
          return linkChild(linkForm)
        })} startIcon={<LinkOutlinedIcon />} variant="contained">Link</Button>}
      >
        <Grid container spacing={2}>
          <Grid size={{ xs: 12, md: 6 }}><AppTextField label="Student code" value={linkForm.studentCode} onChange={(e) => setLinkForm({ ...linkForm, studentCode: e.target.value })} /></Grid>
          <Grid size={{ xs: 12, md: 6 }}><AppTextField label="Full name" value={linkForm.fullName} onChange={(e) => setLinkForm({ ...linkForm, fullName: e.target.value })} /></Grid>
          <Grid size={{ xs: 12, md: 6 }}><AppTextField label="Date of birth" placeholder="2018-05-15" value={linkForm.dateOfBirth} onChange={(e) => setLinkForm({ ...linkForm, dateOfBirth: e.target.value })} /></Grid>
          <Grid size={{ xs: 12, md: 6 }}><AppTextField label="School code / School ID / School name" value={linkForm.schoolCode} onChange={(e) => setLinkForm({ ...linkForm, schoolCode: e.target.value })} /></Grid>
        </Grid>
      </FormSection>

      <FormSection
        title="Link Child by Face Scan"
        action={<Button disabled={!canLinkChildByFace} loading={isLoading('Link child by face')} onClick={() => runRequest('Link child by face', () => {
          requireFields(faceLinkForm, [
            ['schoolCode', 'School code'],
            ['embedding', 'Embedding JSON array'],
          ])
          return linkChildByFace({
            schoolCode: faceLinkForm.schoolCode,
            inputImageUrl: asOptional(faceLinkForm.inputImageUrl),
            matchThreshold: Number(faceLinkForm.matchThreshold),
            topK: Number(faceLinkForm.topK),
            embedding: parseJsonArray(faceLinkForm.embedding),
          })
        })} startIcon={<CameraAltOutlinedIcon />} variant="contained">Scan Link</Button>}
      >
        <Grid container spacing={2}>
          <Grid size={{ xs: 12, md: 6 }}><AppTextField label="School code / School ID / School name" value={faceLinkForm.schoolCode} onChange={(e) => setFaceLinkForm({ ...faceLinkForm, schoolCode: e.target.value })} /></Grid>
          <Grid size={{ xs: 12, md: 6 }}><AppTextField label="Input image URL" value={faceLinkForm.inputImageUrl} onChange={(e) => setFaceLinkForm({ ...faceLinkForm, inputImageUrl: e.target.value })} /></Grid>
          <Grid size={{ xs: 12, md: 6 }}><AppTextField label="Match threshold" value={faceLinkForm.matchThreshold} onChange={(e) => setFaceLinkForm({ ...faceLinkForm, matchThreshold: e.target.value })} /></Grid>
          <Grid size={{ xs: 12, md: 6 }}><AppTextField label="Top K" value={faceLinkForm.topK} onChange={(e) => setFaceLinkForm({ ...faceLinkForm, topK: e.target.value })} /></Grid>
          <Grid size={{ xs: 12 }}>
            <EmbeddingField
              label="Scan embedding JSON array"
              value={faceLinkForm.embedding}
              onChange={(e) => setFaceLinkForm({ ...faceLinkForm, embedding: e.target.value })}
            />
          </Grid>
        </Grid>
      </FormSection>

      <FormSection
        title="Child Portal APIs"
        action={(
          <Stack direction="row" flexWrap="wrap" gap={1}>
            <Button disabled={!hasParentStudentId} loading={isLoading('Get child profile')} onClick={() => runRequest('Get child profile', () => getChildProfile(parentStudentId))} startIcon={<FamilyRestroomOutlinedIcon />} variant="contained">Profile</Button>
            <Button disabled={!hasParentStudentId} loading={isLoading('Get current tour')} onClick={() => runRequest('Get current tour', () => getChildCurrentTour(parentStudentId))} variant="outlined">Current Tour</Button>
            <Button disabled={!hasParentStudentId} loading={isLoading('Get tour history')} onClick={() => runRequest('Get tour history', () => getChildTourHistory(parentStudentId, compactParams({ year: historyYear }))) } variant="outlined">History</Button>
            <Button disabled={!hasParentStudentId} loading={isLoading('Get child media')} onClick={() => runRequest('Get child media', () => getChildMedia(parentStudentId, compactParams({ tourId: mediaTourId, page: 0, size: 20 }))) } variant="outlined">Media</Button>
          </Stack>
        )}
      >
        <Grid container spacing={2}>
          <Grid size={{ xs: 12 }}><AppTextField label="Student ID" value={parentStudentId} onChange={(e) => setParentStudentId(e.target.value)} /></Grid>
          <Grid size={{ xs: 12, md: 6 }}><AppTextField label="History year" value={historyYear} onChange={(e) => setHistoryYear(e.target.value)} /></Grid>
          <Grid size={{ xs: 12, md: 6 }}><AppTextField label="Media tour ID" value={mediaTourId} onChange={(e) => setMediaTourId(e.target.value)} /></Grid>
        </Grid>
      </FormSection>

      <FormSection
        title="Consent and Parent Face Sample"
        action={(
          <Stack direction="row" spacing={1}>
            <Button color="error" disabled={!hasParentStudentId} loading={isLoading('Revoke face consent')} onClick={() => runRequest('Revoke face consent', () => {
              requireValue(consentReason, 'Revoke reason')
              return revokeFaceConsent(parentStudentId, { action: 'REVOKE', reason: consentReason })
            })} variant="contained">Revoke</Button>
            <Button disabled={!hasParentStudentId || !parentFaceSampleFile} loading={isLoading('Upload parent face sample')} onClick={uploadParentSample} startIcon={<UploadFileOutlinedIcon />} variant="contained">Upload Sample</Button>
            <Button disabled={!hasParentStudentId} loading={isLoading('Submit parent face sample')} onClick={() => runRequest('Submit parent face sample', () => {
              requireValue(sampleUrl, 'Sample image URL')
              return submitParentFaceSample(parentStudentId, { imageUrl: sampleUrl, capturedAt: new Date().toISOString() })
            })} variant="outlined">Submit Sample</Button>
          </Stack>
        )}
      >
        <Grid container spacing={2}>
          <Grid size={{ xs: 12 }}><AppTextField label="Revoke reason" value={consentReason} onChange={(e) => setConsentReason(e.target.value)} /></Grid>
          <Grid size={{ xs: 12 }}>
            <Stack alignItems="center" direction={{ xs: 'column', sm: 'row' }} spacing={1.5}>
              <Button component="label" startIcon={<UploadFileOutlinedIcon />} variant="outlined">
                Choose face image
                <input
                  accept="image/jpeg,image/png,image/webp"
                  hidden
                  type="file"
                  onChange={(event) => setParentFaceSampleFile(event.target.files?.[0] || null)}
                />
              </Button>
              <Typography color="text.secondary" sx={{ wordBreak: 'break-all' }} variant="body2">
                {parentFaceSampleFile ? `${parentFaceSampleFile.name} (${Math.round(parentFaceSampleFile.size / 1024)} KB)` : 'No file selected'}
              </Typography>
            </Stack>
          </Grid>
          <Grid size={{ xs: 12 }}><AppTextField label="Sample image URL" value={sampleUrl} onChange={(e) => setSampleUrl(e.target.value)} /></Grid>
        </Grid>
      </FormSection>
    </Stack>
  )

  const searchPanel = (
    <Stack spacing={2.5}>
      <FormSection
        title="Student Image Search"
        action={<Button loading={isLoading('Search student images')} onClick={() => runRequest('Search student images', () => searchStudentImages(compactParams(studentSearch)))} startIcon={<PersonSearchOutlinedIcon />} variant="contained">Search</Button>}
      >
        <Grid container spacing={2}>
          <Grid size={{ xs: 12, md: 6 }}><AppTextField label="Name" value={studentSearch.name} onChange={(e) => setStudentSearch({ ...studentSearch, name: e.target.value })} /></Grid>
          <Grid size={{ xs: 12, md: 6 }}><AppTextField label="School ID" value={studentSearch.schoolId} onChange={(e) => setStudentSearch({ ...studentSearch, schoolId: e.target.value })} /></Grid>
          <Grid size={{ xs: 12, md: 4 }}><AppTextField label="Class ID" value={studentSearch.classId} onChange={(e) => setStudentSearch({ ...studentSearch, classId: e.target.value })} /></Grid>
          <Grid size={{ xs: 12, md: 4 }}><AppTextField label="Tour ID" value={studentSearch.tourId} onChange={(e) => setStudentSearch({ ...studentSearch, tourId: e.target.value })} /></Grid>
          <Grid size={{ xs: 6, md: 2 }}><AppTextField label="Page" value={studentSearch.page} onChange={(e) => setStudentSearch({ ...studentSearch, page: e.target.value })} /></Grid>
          <Grid size={{ xs: 6, md: 2 }}><AppTextField label="Size" value={studentSearch.size} onChange={(e) => setStudentSearch({ ...studentSearch, size: e.target.value })} /></Grid>
        </Grid>
      </FormSection>

      <FormSection
        title="Approved Media Search"
        action={<Button loading={isLoading('Search media')} onClick={() => runRequest('Search media', () => searchMedia(compactParams(mediaSearchForm)))} startIcon={<ImageSearchOutlinedIcon />} variant="contained">Search</Button>}
      >
        <Grid container spacing={2}>
          <Grid size={{ xs: 12, md: 6 }}><AppTextField label="Student name" value={mediaSearchForm.studentName} onChange={(e) => setMediaSearchForm({ ...mediaSearchForm, studentName: e.target.value })} /></Grid>
          <Grid size={{ xs: 12, md: 6 }}><AppTextField label="Tour ID" value={mediaSearchForm.tourId} onChange={(e) => setMediaSearchForm({ ...mediaSearchForm, tourId: e.target.value })} /></Grid>
          <Grid size={{ xs: 12, md: 6 }}><AppTextField label="School ID" value={mediaSearchForm.schoolId} onChange={(e) => setMediaSearchForm({ ...mediaSearchForm, schoolId: e.target.value })} /></Grid>
          <Grid size={{ xs: 6, md: 3 }}><AppTextField label="Page" value={mediaSearchForm.page} onChange={(e) => setMediaSearchForm({ ...mediaSearchForm, page: e.target.value })} /></Grid>
          <Grid size={{ xs: 6, md: 3 }}><AppTextField label="Size" value={mediaSearchForm.size} onChange={(e) => setMediaSearchForm({ ...mediaSearchForm, size: e.target.value })} /></Grid>
        </Grid>
      </FormSection>
    </Stack>
  )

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
              onChange={(e) => {
                setTripMediaUploadForm({ ...tripMediaUploadForm, tourId: e.target.value })
                setTripMediaTimelineForm((prev) => ({ ...prev, tourId: e.target.value }))
              }}
              select
              size="small"
              value={tripMediaUploadForm.tourId}
            >
              <MenuItem value="">Manual Tour ID</MenuItem>
              {activeTours.map((tour) => (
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
                setTripMediaUploadForm({ ...tripMediaUploadForm, tourId: e.target.value })
                setTripMediaTimelineForm((prev) => ({ ...prev, tourId: e.target.value }))
              }}
            />
          </Grid>
          <Grid size={{ xs: 12, md: 4 }}><AppTextField label="Activity ID" value={tripMediaUploadForm.activityId} onChange={(e) => setTripMediaUploadForm({ ...tripMediaUploadForm, activityId: e.target.value })} /></Grid>
          <Grid size={{ xs: 12, md: 4 }}><AppTextField label="Checkpoint ID" value={tripMediaUploadForm.checkpointId} onChange={(e) => setTripMediaUploadForm({ ...tripMediaUploadForm, checkpointId: e.target.value })} /></Grid>
          <Grid size={{ xs: 12, md: 4 }}><AppTextField label="Group ID" value={tripMediaUploadForm.groupId} onChange={(e) => setTripMediaUploadForm({ ...tripMediaUploadForm, groupId: e.target.value })} /></Grid>
          <Grid size={{ xs: 12 }}><AppTextField label="Caption" value={tripMediaUploadForm.caption} onChange={(e) => setTripMediaUploadForm({ ...tripMediaUploadForm, caption: e.target.value })} /></Grid>
          <Grid size={{ xs: 12 }}>
            <Stack alignItems="center" direction={{ xs: 'column', sm: 'row' }} spacing={1.5}>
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
          <Grid size={{ xs: 12, md: 5 }}><AppTextField label="Tour ID" value={tripMediaTimelineForm.tourId} onChange={(e) => setTripMediaTimelineForm({ ...tripMediaTimelineForm, tourId: e.target.value })} /></Grid>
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
                    {item.mediaType === 'IMAGE' && item.fileUrl ? (
                      <Box component="img" src={item.fileUrl} alt={item.caption || item.id} sx={{ height: '100%', objectFit: 'cover', width: '100%' }} />
                    ) : (
                      <CollectionsOutlinedIcon color="action" />
                    )}
                  </Box>
                  <Box sx={{ minWidth: 0 }}>
                    <Stack direction="row" flexWrap="wrap" gap={1} sx={{ mb: 0.5 }}>
                      <Chip label={item.mediaType || 'MEDIA'} size="small" />
                      <Chip color="success" label={item.status || 'APPROVED'} size="small" variant="outlined" />
                      <Chip label={item.faceProcessingStatus || 'FACE'} size="small" variant="outlined" />
                    </Stack>
                    <Typography fontWeight={800} noWrap>{item.caption || 'Untitled post'}</Typography>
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

      <FormSection title="Selected Post">
        {selectedTripMedia ? (
          <Stack spacing={1.5}>
            {selectedTripMedia.mediaType === 'IMAGE' && selectedTripMedia.fileUrl ? (
              <Box
                component="img"
                src={selectedTripMedia.fileUrl}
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
            {selectedTripMedia.mediaType === 'VIDEO' && selectedTripMedia.fileUrl ? (
              <Box
                component="video"
                controls
                src={selectedTripMedia.fileUrl}
                sx={{
                  bgcolor: 'common.black',
                  borderRadius: 1,
                  maxHeight: 360,
                  width: '100%',
                }}
              />
            ) : null}
            <Typography fontWeight={800}>{selectedTripMedia.caption || 'Untitled post'}</Typography>
            <Grid container spacing={1.5}>
              <Grid size={{ xs: 12, md: 6 }}><Typography color="text.secondary" variant="body2">Media ID: {selectedTripMedia.id}</Typography></Grid>
              <Grid size={{ xs: 12, md: 6 }}><Typography color="text.secondary" variant="body2">Tour ID: {selectedTripMedia.tourId}</Typography></Grid>
              <Grid size={{ xs: 12, md: 6 }}><Typography color="text.secondary" variant="body2">Type: {selectedTripMedia.mediaType}</Typography></Grid>
              <Grid size={{ xs: 12, md: 6 }}><Typography color="text.secondary" variant="body2">Created: {selectedTripMedia.createdAt ? new Date(selectedTripMedia.createdAt).toLocaleString() : '-'}</Typography></Grid>
              <Grid size={{ xs: 12 }}><Typography color="text.secondary" sx={{ wordBreak: 'break-all' }} variant="body2">File URL: {selectedTripMedia.fileUrl || '-'}</Typography></Grid>
            </Grid>
          </Stack>
        ) : (
          <Alert severity="info" variant="outlined">Select a post from the timeline to view it here.</Alert>
        )}
      </FormSection>
    </Stack>
  )

  return (
    <Box>
      <AppPageHeader
        title="Face Ops Test Console"
        description="Quick web surface for face attendance, parent-child consent, and Elasticsearch search APIs."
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
          <Tab icon={<FamilyRestroomOutlinedIcon />} iconPosition="start" label="Parent" value="parent" />
          <Tab icon={<CollectionsOutlinedIcon />} iconPosition="start" label="Trip Media" value="media" />
          <Tab icon={<ImageSearchOutlinedIcon />} iconPosition="start" label="Search" value="search" />
        </Tabs>
      </Paper>

      <Grid container spacing={2.5}>
        <Grid size={{ xs: 12, lg: 7 }}>
          {tab === 'attendance' ? attendancePanel : null}
          {tab === 'parent' ? parentPanel : null}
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
