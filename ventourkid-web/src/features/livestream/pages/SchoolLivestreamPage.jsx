import { useEffect, useMemo, useState } from 'react'
import { Link as RouterLink, useNavigate, useParams, useSearchParams } from 'react-router-dom'
import {
  Alert,
  Box,
  Button,
  Chip,
  CircularProgress,
  FormControl,
  InputLabel,
  MenuItem,
  Paper,
  Select,
  Stack,
  Typography,
} from '@mui/material'
import HistoryOutlinedIcon from '@mui/icons-material/HistoryOutlined'
import LiveTvOutlinedIcon from '@mui/icons-material/LiveTvOutlined'
import { toast } from 'sonner'

import PageHeader from '../../../shared/components/ui/PageHeader'
import { trackingApi } from '../../tracking/api/trackingApi'
import { getActiveLivestreamSessions } from '../api/livestreamApi'

function unwrap(response) {
  return response?.data?.data ?? response?.data ?? null
}

function formatDate(value) {
  if (!value) return 'Chưa xếp lịch'
  return new Intl.DateTimeFormat('vi-VN', {
    day: '2-digit',
    month: '2-digit',
    year: 'numeric',
  }).format(new Date(`${value}T00:00:00`))
}

function operationLabel(operation) {
  const school = operation.schoolName || 'Tour trường'
  const tour = operation.tourName || 'Hoạt động trải nghiệm'
  return `${tour} · ${school} · ${formatDate(operation.tourDate)}`
}

function statusLabel(status) {
  return ({
    DRAFT: 'Bản nháp',
    PLANNING: 'Đang lập kế hoạch',
    APPROVED: 'Đã duyệt',
    READY: 'Sẵn sàng',
    IN_PROGRESS: 'Đang diễn ra',
    COMPLETED: 'Đã hoàn thành',
    CANCELLED: 'Đã hủy',
  })[status] || status || '—'
}

/**
 * School livestream entry: pick a school tour, then open Live or Replay history.
 * Route: /school-rep/livestream
 */
function SchoolLivestreamPage() {
  const navigate = useNavigate()
  const { tourId: routeTourId } = useParams()
  const [searchParams, setSearchParams] = useSearchParams()
  const [operations, setOperations] = useState([])
  const [loadingOps, setLoadingOps] = useState(true)
  const [selectedTourId, setSelectedTourId] = useState(routeTourId || searchParams.get('tourId') || '')
  const [liveSessions, setLiveSessions] = useState([])
  const [loadingLive, setLoadingLive] = useState(false)

  useEffect(() => {
    let cancelled = false
    setLoadingOps(true)
    trackingApi
      .getOperations({ page: 0, size: 100 })
      .then((response) => {
        if (cancelled) return
        const payload = unwrap(response)
        const content = Array.isArray(payload?.content) ? payload.content : Array.isArray(payload) ? payload : []
        setOperations(content)
        if (!selectedTourId && content.length === 1) {
          const onlyId = content[0].operationPlanId || content[0].id
          if (onlyId) setSelectedTourId(String(onlyId))
        }
      })
      .catch((error) => {
        if (!cancelled) {
          setOperations([])
          toast.error(error?.message || 'Không tải được danh sách tour của trường.')
        }
      })
      .finally(() => {
        if (!cancelled) setLoadingOps(false)
      })
    return () => {
      cancelled = true
    }
    // eslint-disable-next-line react-hooks/exhaustive-deps -- load once on mount
  }, [])

  useEffect(() => {
    if (!selectedTourId) {
      setLiveSessions([])
      return
    }
    let cancelled = false
    setLoadingLive(true)
    getActiveLivestreamSessions()
      .then((data) => {
        if (cancelled) return
        const sessions = Array.isArray(data) ? data : Array.isArray(data?.data) ? data.data : []
        setLiveSessions(
          sessions.filter((session) => String(session.tourId || session.tour_id) === String(selectedTourId)),
        )
      })
      .catch(() => {
        if (!cancelled) setLiveSessions([])
      })
      .finally(() => {
        if (!cancelled) setLoadingLive(false)
      })
    return () => {
      cancelled = true
    }
  }, [selectedTourId])

  const selectedOperation = useMemo(
    () => operations.find((op) => String(op.operationPlanId || op.id) === String(selectedTourId)),
    [operations, selectedTourId],
  )

  const selectTour = (next) => {
    setSelectedTourId(next)
    setSearchParams(next ? { tourId: next } : {})
  }

  return (
    <Box>
      <PageHeader
        eyebrow="Livestream"
        title="Livestream tour của trường"
        description="Chọn chuyến đi của trường để xem trực tiếp hoặc xem lại lịch sử livestream."
      />

      <Stack spacing={2} sx={{ mb: 3, maxWidth: 720 }}>
        {loadingOps ? (
          <CircularProgress size={24} />
        ) : operations.length === 0 ? (
          <Alert severity="info">Trường bạn chưa có tour nào để xem livestream.</Alert>
        ) : (
          <FormControl fullWidth size="small">
            <InputLabel id="school-live-tour-label">Chọn tour</InputLabel>
            <Select
              labelId="school-live-tour-label"
              label="Chọn tour"
              value={selectedTourId || ''}
              onChange={(event) => selectTour(event.target.value)}
            >
              {operations.map((operation) => {
                const id = operation.operationPlanId || operation.id
                return (
                  <MenuItem key={id} value={String(id)}>
                    {operationLabel(operation)}
                  </MenuItem>
                )
              })}
            </Select>
          </FormControl>
        )}
      </Stack>

      {selectedTourId && selectedOperation ? (
        <Paper variant="outlined" sx={{ p: 2.5, borderRadius: 2, maxWidth: 720 }}>
          <Stack spacing={1.5}>
            <Stack direction="row" spacing={1} sx={{ alignItems: 'center', flexWrap: 'wrap' }}>
              <Typography variant="h6" sx={{ fontWeight: 800 }}>
                {selectedOperation.tourName || 'Tour trải nghiệm'}
              </Typography>
              <Chip size="small" label={statusLabel(selectedOperation.status)} />
              {loadingLive ? (
                <CircularProgress size={16} />
              ) : liveSessions.length > 0 ? (
                <Chip size="small" color="error" label={`${liveSessions.length} đang LIVE`} />
              ) : (
                <Chip size="small" variant="outlined" label="Không có phiên LIVE" />
              )}
            </Stack>

            <Typography variant="body2" color="text.secondary">
              Ngày tour: {formatDate(selectedOperation.tourDate)}
              {selectedOperation.schoolName ? ` · ${selectedOperation.schoolName}` : ''}
            </Typography>

            <Stack direction={{ xs: 'column', sm: 'row' }} spacing={1.25} sx={{ pt: 1 }}>
              <Button
                variant="contained"
                color="error"
                startIcon={<LiveTvOutlinedIcon />}
                onClick={() => navigate(`/tours/${selectedTourId}/livestream`)}
              >
                Xem trực tiếp
              </Button>
              <Button
                variant="outlined"
                startIcon={<HistoryOutlinedIcon />}
                onClick={() => navigate(`/tours/${selectedTourId}/livestream/history`)}
              >
                Lịch sử livestream
              </Button>
            </Stack>

            {liveSessions.length > 0 ? (
              <Box sx={{ pt: 1 }}>
                <Typography variant="subtitle2" sx={{ fontWeight: 700, mb: 1 }}>
                  Phiên đang phát
                </Typography>
                <Stack spacing={0.75}>
                  {liveSessions.map((session) => (
                    <Typography key={session.id} variant="body2" color="text.secondary">
                      • {session.title || session.checkpointName || 'Livestream'}
                      {' — '}
                      <RouterLink to={`/tours/${selectedTourId}/livestream?sessionId=${session.id}`}>
                        Mở phiên này
                      </RouterLink>
                    </Typography>
                  ))}
                </Stack>
              </Box>
            ) : null}

            <Typography variant="body2" color="text.secondary" sx={{ pt: 0.5 }}>
              <RouterLink to={`/tracking?operationPlanId=${selectedTourId}`}>Theo dõi GPS</RouterLink>
              {' · '}
              <RouterLink to={`/school-rep/tours/${selectedTourId}/media`}>Ảnh tour</RouterLink>
              {' · '}
              <RouterLink to={`/school-rep/incidents?tourId=${selectedTourId}`}>Sự cố</RouterLink>
              {' · '}
              <RouterLink to={`/attendance/history/${selectedTourId}`}>Điểm danh</RouterLink>
            </Typography>
          </Stack>
        </Paper>
      ) : selectedTourId ? (
        <Alert severity="info">Đang khớp tour đã chọn…</Alert>
      ) : null}
    </Box>
  )
}

export default SchoolLivestreamPage
