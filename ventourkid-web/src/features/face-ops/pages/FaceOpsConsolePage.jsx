import { useMemo, useState } from 'react'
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

import AppPageHeader from '../../../shared/components/AppPageHeader'
import AppTextField from '../../../shared/components/AppTextField'
import ApiResultPanel from '../components/ApiResultPanel'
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
  linkChild,
  linkChildByFace,
  overrideAttendanceRecord,
  revokeFaceConsent,
  searchMedia,
  searchStudentImages,
  startAttendanceSession,
  submitParentFaceSample,
  syncOfflineAttendance,
  uploadFaceEnrollmentImage,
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

  const activeTitle = useMemo(() => {
    if (tab === 'parent') return 'Parent and Consent'
    if (tab === 'search') return 'Search and Elasticsearch'
    return 'Face Attendance'
  }, [tab])
  const canLinkChild = Object.values(linkForm).every((value) => String(value || '').trim())
  const canLinkChildByFace = Boolean(faceLinkForm.schoolCode.trim() && faceLinkForm.embedding.trim())
  const hasParentStudentId = Boolean(parentStudentId.trim())
  const hasSessionId = Boolean(sessionId.trim())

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

  const startSession = () => runRequest('Start attendance session', async () => {
    requireValue(sessionForm.tourId, 'Tour ID')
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

  const attendancePanel = (
    <Stack spacing={2.5}>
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
            <TextField
              fullWidth
              label="Embedding JSON array"
              minRows={4}
              multiline
              size="small"
              value={enrollForm.embedding}
              onChange={(e) => setEnrollForm({ ...enrollForm, embedding: e.target.value })}
            />
          </Grid>
        </Grid>
      </FormSection>

      <FormSection
        title="Session"
        action={(
          <Stack direction="row" spacing={1}>
            <Button loading={isLoading('Start attendance session')} onClick={startSession} startIcon={<FactCheckOutlinedIcon />} variant="contained">Start</Button>
            <Button disabled={!hasSessionId} loading={isLoading('Get attendance results')} onClick={() => runRequest('Get attendance results', () => getAttendanceResults(sessionId))} startIcon={<PlaylistAddCheckOutlinedIcon />} variant="outlined">Results</Button>
            <Button color="error" disabled={!hasSessionId} loading={isLoading('Close attendance session')} onClick={() => runRequest('Close attendance session', () => closeAttendanceSession(sessionId))} startIcon={<CloseOutlinedIcon />} variant="outlined">Close</Button>
          </Stack>
        )}
      >
        <Grid container spacing={2}>
          <Grid size={{ xs: 12, md: 6 }}><AppTextField label="Tour ID / Booking ID" value={sessionForm.tourId} onChange={(e) => setSessionForm({ ...sessionForm, tourId: e.target.value })} /></Grid>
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
            <TextField fullWidth label="Embedding JSON array" minRows={4} multiline size="small" value={captureForm.embedding} onChange={(e) => setCaptureForm({ ...captureForm, embedding: e.target.value })} />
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
            <TextField fullWidth label="Scan embedding JSON array" minRows={4} multiline size="small" value={faceLinkForm.embedding} onChange={(e) => setFaceLinkForm({ ...faceLinkForm, embedding: e.target.value })} />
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
            <Button disabled={!hasParentStudentId} loading={isLoading('Submit parent face sample')} onClick={() => runRequest('Submit parent face sample', () => {
              requireValue(sampleUrl, 'Sample image URL')
              return submitParentFaceSample(parentStudentId, { imageUrl: sampleUrl, capturedAt: new Date().toISOString() })
            })} variant="outlined">Submit Sample</Button>
          </Stack>
        )}
      >
        <Grid container spacing={2}>
          <Grid size={{ xs: 12 }}><AppTextField label="Revoke reason" value={consentReason} onChange={(e) => setConsentReason(e.target.value)} /></Grid>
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
          <Tab icon={<ImageSearchOutlinedIcon />} iconPosition="start" label="Search" value="search" />
        </Tabs>
      </Paper>

      <Grid container spacing={2.5}>
        <Grid size={{ xs: 12, lg: 7 }}>
          {tab === 'attendance' ? attendancePanel : null}
          {tab === 'parent' ? parentPanel : null}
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
