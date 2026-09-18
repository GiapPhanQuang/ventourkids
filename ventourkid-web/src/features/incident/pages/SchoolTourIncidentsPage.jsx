import { useEffect, useMemo, useState } from 'react'
import { Link, useParams, useSearchParams } from 'react-router-dom'
import {
  Alert,
  Box,
  Chip,
  CircularProgress,
  FormControl,
  Grid,
  InputLabel,
  MenuItem,
  Paper,
  Select,
  Stack,
  Typography,
} from '@mui/material'
import AssignmentOutlinedIcon from '@mui/icons-material/AssignmentOutlined'
import NotificationsNoneOutlinedIcon from '@mui/icons-material/NotificationsNoneOutlined'
import TrendingUpOutlinedIcon from '@mui/icons-material/TrendingUpOutlined'
import WarningAmberOutlinedIcon from '@mui/icons-material/WarningAmberOutlined'
import { toast } from 'sonner'

import PageHeader from '../../../shared/components/ui/PageHeader'
import { trackingApi } from '../../tracking/api/trackingApi'
import {
  incidentLinkFromNotification,
  isIncidentNotification,
} from '../../notification/utils/incidentNotificationPayload'
import { getManagementIncidents } from '../api/incidentApi'
import { useIncidentDetail } from '../hooks/useIncidentDetail'
import { IncidentTable } from '../components/IncidentTable'
import { IncidentDetailPanel } from '../components/IncidentDetailPanel'
import { IncidentStatus, IncidentSeverity, INCIDENT_STATUS_LABELS } from '../types/incident.types'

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

/**
 * School-rep read-only incidents: pick a school tour first (same pattern as media).
 * Route: /school-rep/incidents
 */
export default function SchoolTourIncidentsPage() {
  const { tourId: routeTourId } = useParams()
  const [searchParams, setSearchParams] = useSearchParams()
  const [operations, setOperations] = useState([])
  const [loadingOps, setLoadingOps] = useState(true)
  const [selectedTourId, setSelectedTourId] = useState(routeTourId || searchParams.get('tourId') || '')
  const [statusFilter, setStatusFilter] = useState(null)
  const [incidents, setIncidents] = useState([])
  const [loadingIncidents, setLoadingIncidents] = useState(false)
  const [loadError, setLoadError] = useState(false)
  const [selectedIncident, setSelectedIncident] = useState(null)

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
          if (onlyId) {
            const id = String(onlyId)
            setSelectedTourId(id)
            setSearchParams({ tourId: id })
          }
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
      setIncidents([])
      setLoadError(false)
      setSelectedIncident(null)
      return
    }
    let cancelled = false
    setLoadingIncidents(true)
    setLoadError(false)
    getManagementIncidents({ tourId: selectedTourId, status: statusFilter })
      .then((data) => {
        if (cancelled) return
        setIncidents(Array.isArray(data) ? data : [])
      })
      .catch(() => {
        if (!cancelled) {
          setIncidents([])
          setLoadError(true)
        }
      })
      .finally(() => {
        if (!cancelled) setLoadingIncidents(false)
      })

    const timer = setInterval(() => {
      getManagementIncidents({ tourId: selectedTourId, status: statusFilter })
        .then((data) => {
          if (!cancelled) setIncidents(Array.isArray(data) ? data : [])
        })
        .catch(() => {})
    }, 30_000)

    return () => {
      cancelled = true
      clearInterval(timer)
    }
  }, [selectedTourId, statusFilter])

  // Live list: SSE fan-out from the header, not only after clicking the bell.
  useEffect(() => {
    const onCreated = (event) => {
      if (!isIncidentNotification(event.detail)) return
      const { incidentId, tourId } = incidentLinkFromNotification(event.detail)
      if (!incidentId && !tourId) return

      if (tourId && String(tourId) !== String(selectedTourId)) {
        setSelectedTourId(String(tourId))
        const next = { tourId: String(tourId) }
        if (incidentId) next.incidentId = String(incidentId)
        setSearchParams(next)
        return
      }

      if (incidentId) {
        setSearchParams((prev) => {
          const next = new URLSearchParams(prev)
          if (selectedTourId) next.set('tourId', String(selectedTourId))
          else if (tourId) next.set('tourId', String(tourId))
          next.set('incidentId', String(incidentId))
          return next
        })
      }

      const tourToLoad = selectedTourId || tourId
      if (!tourToLoad) return
      getManagementIncidents({ tourId: tourToLoad, status: statusFilter })
        .then((data) => setIncidents(Array.isArray(data) ? data : []))
        .catch(() => {})
    }
    window.addEventListener('notifications-created', onCreated)
    return () => window.removeEventListener('notifications-created', onCreated)
  }, [selectedTourId, statusFilter, setSearchParams])

  const deepLinkIncidentId = searchParams.get('incidentId')
  useEffect(() => {
    if (!deepLinkIncidentId || incidents.length === 0) return
    const match = incidents.find((item) => String(item.id) === String(deepLinkIncidentId))
    if (match) setSelectedIncident(match)
  }, [deepLinkIncidentId, incidents])

  const { data: incidentDetail, isLoading: isLoadingDetail } = useIncidentDetail(
    selectedIncident?.id ?? null,
  )

  const selectedOperation = useMemo(
    () => operations.find((op) => String(op.operationPlanId || op.id) === String(selectedTourId)),
    [operations, selectedTourId],
  )

  const selectTour = (next) => {
    setSelectedTourId(next)
    setSearchParams(next ? { tourId: next } : {})
    setSelectedIncident(null)
  }

  const openCount = incidents.filter((i) => i.status === IncidentStatus.OPEN).length
  const criticalCount = incidents.filter((i) => i.severity === IncidentSeverity.CRITICAL).length
  const escalatedCount = incidents.filter((i) => i.status === IncidentStatus.ESCALATED).length

  const metrics = [
    {
      label: 'Tổng sự cố',
      value: selectedTourId ? incidents.length : '—',
      helper: selectedTourId ? 'Theo tour đã chọn' : 'Chọn tour để xem',
      color: '#7C3AED',
      tint: '#F5F3FF',
      icon: AssignmentOutlinedIcon,
    },
    {
      label: 'Chưa tiếp nhận',
      value: selectedTourId ? openCount : '—',
      helper: openCount > 0 ? 'Đội vận hành đang xử lý' : 'Không có sự cố mới',
      color: '#2563EB',
      tint: '#EFF6FF',
      icon: NotificationsNoneOutlinedIcon,
      highlight: openCount > 0,
    },
    {
      label: 'Đã leo thang',
      value: selectedTourId ? escalatedCount : '—',
      helper: escalatedCount > 0 ? 'Đang theo dõi sát' : 'Chưa có leo thang',
      color: '#DC2626',
      tint: '#FEF2F2',
      icon: TrendingUpOutlinedIcon,
      highlight: escalatedCount > 0,
    },
    {
      label: 'Khẩn cấp',
      value: selectedTourId ? criticalCount : '—',
      helper: criticalCount > 0 ? 'Ưu tiên cao nhất' : 'Không có sự cố khẩn',
      color: '#9333EA',
      tint: '#FAF5FF',
      icon: WarningAmberOutlinedIcon,
      highlight: criticalCount > 0,
    },
  ]

  return (
    <Box>
      <PageHeader
        eyebrow="Giám sát tour"
        title="Sự cố tour của trường"
        description="Chọn chuyến đi của trường để theo dõi sự cố (chỉ xem — không tiếp nhận hay giải quyết)."
      />

      <Stack spacing={2} sx={{ mb: 3, maxWidth: 720 }}>
        {loadingOps ? (
          <CircularProgress size={24} />
        ) : operations.length === 0 ? (
          <Alert severity="info">Trường bạn chưa có tour nào để xem sự cố.</Alert>
        ) : (
          <FormControl fullWidth size="small">
            <InputLabel id="school-incident-tour-label">Chọn tour</InputLabel>
            <Select
              labelId="school-incident-tour-label"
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

        {selectedTourId ? (
          <Typography variant="body2" color="text.secondary">
            {selectedOperation ? `${selectedOperation.tourName || 'Tour'} · ` : null}
            <Link to={`/tracking?operationPlanId=${selectedTourId}`}>Theo dõi HDV</Link>
            {' · '}
            <Link to={`/school-rep/tours/${selectedTourId}/media`}>Ảnh tour</Link>
            {' · '}
            <Link to={`/attendance/history/${selectedTourId}`}>Điểm danh</Link>
          </Typography>
        ) : null}
      </Stack>

      {!selectedTourId ? null : (
        <>
          <Grid container spacing={2} sx={{ mb: 3 }}>
            {metrics.map((metric) => (
              <Grid key={metric.label} size={{ xs: 12, sm: 6, lg: 3 }}>
                <Paper
                  elevation={0}
                  sx={{
                    p: 2,
                    borderRadius: 2,
                    border: '1px solid',
                    borderColor: metric.highlight ? metric.color : 'divider',
                    bgcolor: metric.tint,
                  }}
                >
                  <Stack direction="row" spacing={1.5} alignItems="center">
                    <Box
                      sx={{
                        width: 40,
                        height: 40,
                        borderRadius: 2,
                        display: 'grid',
                        placeItems: 'center',
                        bgcolor: '#fff',
                        color: metric.color,
                      }}
                    >
                      <metric.icon fontSize="small" />
                    </Box>
                    <Box>
                      <Typography variant="caption" color="text.secondary" sx={{ fontWeight: 600 }}>
                        {metric.label}
                      </Typography>
                      <Typography variant="h5" sx={{ fontWeight: 800, lineHeight: 1.2 }}>
                        {metric.value}
                      </Typography>
                      <Typography variant="caption" color="text.secondary">
                        {metric.helper}
                      </Typography>
                    </Box>
                  </Stack>
                </Paper>
              </Grid>
            ))}
          </Grid>

          <Stack direction="row" spacing={1} alignItems="center" flexWrap="wrap" useFlexGap sx={{ mb: 2 }}>
            <Typography variant="body2" color="text.secondary" sx={{ fontWeight: 600, mr: 0.5 }}>
              Lọc theo trạng thái:
            </Typography>
            <Chip
              size="small"
              label="Tất cả"
              color={!statusFilter ? 'primary' : 'default'}
              variant={!statusFilter ? 'filled' : 'outlined'}
              onClick={() => setStatusFilter(null)}
            />
            {Object.values(IncidentStatus).map((s) => (
              <Chip
                key={s}
                size="small"
                label={INCIDENT_STATUS_LABELS[s]}
                color={statusFilter === s ? 'primary' : 'default'}
                variant={statusFilter === s ? 'filled' : 'outlined'}
                onClick={() => setStatusFilter(s)}
              />
            ))}
            {loadingIncidents ? <CircularProgress size={16} /> : null}
          </Stack>

          <Paper
            elevation={0}
            sx={{
              display: 'flex',
              border: '1px solid',
              borderColor: 'divider',
              borderRadius: 3,
              overflow: 'hidden',
              minHeight: 420,
            }}
          >
            <Box sx={{ flex: 1, overflow: 'auto' }}>
              {loadError ? (
                <Box sx={{ p: 3, textAlign: 'center', color: 'error.main' }}>
                  Không thể tải danh sách sự cố. Vui lòng thử lại (cần quyền INCIDENT_VIEW — đăng nhập lại sau khi cấp quyền).
                </Box>
              ) : loadingIncidents && incidents.length === 0 ? (
                <Box sx={{ p: 3, textAlign: 'center', color: 'text.secondary' }}>
                  Đang tải dữ liệu...
                </Box>
              ) : (
                <IncidentTable
                  incidents={incidents}
                  onSelectIncident={setSelectedIncident}
                />
              )}
            </Box>

            {selectedIncident && (
              <IncidentDetailPanel
                incident={incidentDetail ?? selectedIncident}
                isLoading={isLoadingDetail}
                onClose={() => setSelectedIncident(null)}
                readOnly
              />
            )}
          </Paper>
        </>
      )}
    </Box>
  )
}
