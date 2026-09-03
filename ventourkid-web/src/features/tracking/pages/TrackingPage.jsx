import { useCallback, useEffect, useMemo, useRef, useState } from 'react'
import { useSearchParams } from 'react-router-dom'
import {
  Alert,
  Box,
  Button,
  Chip,
  CircularProgress,
  Dialog,
  DialogActions,
  DialogContent,
  DialogTitle,
  Divider,
  FormControl,
  IconButton,
  InputAdornment,
  InputLabel,
  List,
  ListItemButton,
  MenuItem,
  Paper,
  Select,
  Stack,
  TextField,
  Tooltip,
  Typography,
} from '@mui/material'
import BatteryAlertOutlinedIcon from '@mui/icons-material/BatteryAlertOutlined'
import CheckOutlinedIcon from '@mui/icons-material/CheckOutlined'
import DirectionsBusOutlinedIcon from '@mui/icons-material/DirectionsBusOutlined'
import GpsFixedOutlinedIcon from '@mui/icons-material/GpsFixedOutlined'
import LocationOnOutlinedIcon from '@mui/icons-material/LocationOnOutlined'
import AssignmentIndOutlinedIcon from '@mui/icons-material/AssignmentIndOutlined'
import RefreshOutlinedIcon from '@mui/icons-material/RefreshOutlined'
import SearchOutlinedIcon from '@mui/icons-material/SearchOutlined'
import SensorsOutlinedIcon from '@mui/icons-material/SensorsOutlined'
import SignalWifiOffOutlinedIcon from '@mui/icons-material/SignalWifiOffOutlined'
import WarningAmberOutlinedIcon from '@mui/icons-material/WarningAmberOutlined'
import { toast } from 'sonner'

import AppPageHeader from '../../../shared/components/AppPageHeader'
import { hasAnyPermission, PERMISSIONS } from '../../auth/accessControl'
import { useAuthStore } from '../../auth/store/authStore'
import { trackingApi } from '../api/trackingApi'
import Map4dMapPanel from '../components/Map4dMapPanel'
import { useTracking } from '../hooks/useTracking'
import { checkpointsForVehicle } from '../utils/checkpointProgress'
import { formatSinceLastFix, getStateMeta, isTrackingEndedStatus, locationKey, normalizeFreshness } from '../utils/trackerState'

const OPERATION_LIST_SIZE = 100

function unwrap(response) {
  return response?.data?.data ?? response?.data ?? null
}

function formatDate(value) {
  if (!value) return 'Chưa xếp lịch'
  return new Intl.DateTimeFormat('vi-VN', { day: '2-digit', month: '2-digit', year: 'numeric' })
    .format(new Date(`${value}T00:00:00`))
}

function formatTime(value, withDate = false) {
  if (!value) return '-'
  return new Intl.DateTimeFormat('vi-VN', {
    ...(withDate ? { day: '2-digit', month: '2-digit', year: 'numeric' } : {}),
    hour: '2-digit',
    minute: '2-digit',
  }).format(new Date(value))
}

function operationLabel(operation) {
  const school = operation.schoolName || 'Chuyến đi'
  const status = {
    DRAFT: 'Bản nháp',
    PLANNING: 'Đang lập kế hoạch',
    READY: 'Sẵn sàng',
    APPROVED: 'Đã duyệt',
    IN_PROGRESS: 'Đang diễn ra',
    COMPLETED: 'Đã hoàn thành',
    CANCELLED: 'Đã hủy',
  }[operation.status] || operation.status || 'Chưa xác định'
  return `${school} · ${formatDate(operation.tourDate)} · ${status}`
}

function connectionMeta(state) {
  if (state === 'LIVE') return { label: 'Trực tiếp', color: 'success', icon: <SensorsOutlinedIcon /> }
  if (state === 'POLLING') return { label: 'Polling dự phòng', color: 'warning', icon: <SignalWifiOffOutlinedIcon /> }
  if (state === 'RECONNECTING') return { label: 'Đang kết nối lại', color: 'warning', icon: <SensorsOutlinedIcon /> }
  if (state === 'CONNECTING') return { label: 'Đang kết nối', color: 'info', icon: <SensorsOutlinedIcon /> }
  return { label: 'Chưa kết nối', color: 'default', icon: <SignalWifiOffOutlinedIcon /> }
}

function TrackerRow({ location, selected, onSelect, operationStatus }) {
  const state = getStateMeta(location.freshness, operationStatus)
  const title = location.guideName || location.vehicleLabel || 'Hướng dẫn viên'
  return (
    <ListItemButton
      onClick={onSelect}
      selected={selected}
      sx={{
        alignItems: 'flex-start',
        border: '1px solid',
        borderColor: selected ? 'primary.main' : 'divider',
        borderRadius: 1,
        mb: 0.75,
        px: 1.25,
        py: 1,
      }}
    >
      <Box sx={{ width: 9, height: 9, borderRadius: '50%', bgcolor: state.color, mt: 0.75, mr: 1.25, flex: '0 0 auto' }} />
      <Box sx={{ minWidth: 0, flex: 1 }}>
        <Stack direction="row" spacing={1} sx={{ alignItems: 'center', justifyContent: 'space-between' }}>
          <Typography variant="body2" noWrap sx={{ fontWeight: 750 }}>
            {title}
          </Typography>
          <Typography variant="caption" sx={{ color: state.color, fontWeight: 700 }}>{state.label}</Typography>
        </Stack>
        <Typography variant="caption" color="text.secondary" noWrap sx={{ display: 'block' }}>
          {location.latitude == null || location.longitude == null
            ? 'Chưa nhận vị trí'
            : [location.vehicleLabel, formatTime(location.recordedAt)].filter(Boolean).join(' · ')}
        </Typography>
      </Box>
    </ListItemButton>
  )
}

function LocationDetails({ location, operationStatus }) {
  if (!location) {
    return <Typography variant="body2" color="text.secondary">Chọn một HDV để xem vị trí điện thoại gần nhất.</Typography>
  }
  const freshness = normalizeFreshness(location.freshness, operationStatus)
  const live = freshness === 'LIVE'
  const ended = freshness === 'ENDED'
  const since = formatSinceLastFix(location.lastSeenAgeSeconds)
  const signalLabel = live ? 'Cập nhật' : ended ? 'Kết thúc theo dõi' : 'Mất tín hiệu'
  const signalValue = live
    ? (since ? `${since} trước` : '-')
    : ended
      ? (since ? `Vị trí cuối · ${since} trước` : 'Đã dừng gửi GPS')
      : (since ? `${since} trước` : 'Chưa từng nhận GPS')
  const details = [
    ['Vị trí', location.latitude == null || location.longitude == null ? 'Chưa nhận dữ liệu GPS' : `${Number(location.latitude).toFixed(6)}, ${Number(location.longitude).toFixed(6)}`],
    ['Ghi nhận', formatTime(location.recordedAt, true)],
    [signalLabel, signalValue],
    ['Độ chính xác GPS', location.accuracyMeters == null ? '-' : `${Math.round(location.accuracyMeters)} m`],
  ]
  const recent = Array.isArray(location.recentPositions) && location.recentPositions.length
    ? location.recentPositions.slice(0, 5)
    : (location.latitude != null ? [{
        latitude: location.latitude,
        longitude: location.longitude,
        accuracyMeters: location.accuracyMeters,
        recordedAt: location.recordedAt,
      }] : [])
  return (
    <Stack>
      <Stack divider={<Divider flexItem />}>
        {details.map(([label, value]) => (
          <Stack key={label} direction="row" spacing={2} sx={{ justifyContent: 'space-between', py: 0.8 }}>
            <Typography variant="caption" color="text.secondary">{label}</Typography>
            <Typography variant="caption" sx={{ fontWeight: 700, textAlign: 'right' }}>{value}</Typography>
          </Stack>
        ))}
      </Stack>
      <Typography variant="caption" sx={{ fontWeight: 800, mt: 1.25, mb: 0.5 }}>5 vị trí mới nhất</Typography>
      {recent.length ? recent.map((point, index) => (
        <Stack key={`${point.recordedAt}-${index}`} direction="row" spacing={1} sx={{ justifyContent: 'space-between', py: 0.45 }}>
          <Typography variant="caption" color="text.secondary">#{index + 1} · {formatTime(point.recordedAt, true)}</Typography>
          <Typography variant="caption" sx={{ fontWeight: 700, textAlign: 'right' }}>
            {point.latitude == null || point.longitude == null
              ? '-'
              : `${Number(point.latitude).toFixed(6)}, ${Number(point.longitude).toFixed(6)}`}
          </Typography>
        </Stack>
      )) : (
        <Typography variant="caption" color="text.secondary">Chưa có lịch sử vị trí.</Typography>
      )}
    </Stack>
  )
}

function checkpointStatusLabel(checkpoint) {
  const status = String(checkpoint.progressStatus || '').toUpperCase()
  if (status === 'COMPLETED') return { label: 'Đã hoàn thành', color: 'success' }
  if (status === 'ARRIVED') return { label: 'HDV đã đến', color: 'warning' }
  if (status === 'CURRENT') return { label: 'Đang hướng tới', color: 'info' }
  if (checkpoint.candidate) return { label: `Chờ xác nhận ${checkpoint.candidate}`, color: 'warning' }
  return { label: 'Chưa đến', color: 'default' }
}

function checkpointKindCaption(checkpoint, index) {
  const kind = String(checkpoint.kind || checkpoint.checkpointType || '').toUpperCase()
  if (index === 0 || kind === 'PICKUP' || kind === 'SCHOOL') return 'Điểm xuất phát từ trường'
  if (kind === 'DROPOFF') return 'Điểm kết thúc / trả học sinh'
  return checkpoint.address || checkpoint.kind || ''
}

function checkpointTone(status) {
  if (status === 'COMPLETED') return { bg: 'success.main', fg: 'common.white' }
  if (status === 'ARRIVED') return { bg: 'warning.main', fg: 'common.white' }
  if (status === 'CURRENT') return { bg: 'info.main', fg: 'common.white' }
  return { bg: 'grey.200', fg: 'text.primary' }
}

function CheckpointList({ checkpoints }) {
  if (!checkpoints.length) return <Typography variant="body2" color="text.secondary">Chưa có điểm dừng.</Typography>
  return (
    <Stack spacing={0} divider={<Divider flexItem />}>
      {checkpoints.map((checkpoint, index) => {
        const status = checkpointStatusLabel(checkpoint)
        const progress = String(checkpoint.progressStatus || '').toUpperCase()
        const tone = checkpointTone(progress)
        return (
        <Stack key={checkpoint.id} direction="row" spacing={1.25} sx={{ py: 1 }}>
          <Box sx={{
            width: 24,
            height: 24,
            borderRadius: '50%',
            bgcolor: tone.bg,
            color: tone.fg,
            display: 'grid',
            placeItems: 'center',
            fontSize: 12,
            fontWeight: 800,
            flex: '0 0 auto',
          }}>
            {progress === 'COMPLETED' ? <CheckOutlinedIcon sx={{ fontSize: 16 }} /> : index + 1}
          </Box>
          <Box sx={{ minWidth: 0 }}>
            <Typography variant="body2" sx={{ fontWeight: 700 }}>{checkpoint.name}</Typography>
            <Typography variant="caption" color="text.secondary" sx={{ display: 'block' }}>
              {checkpointKindCaption(checkpoint, index)}
            </Typography>
            {status && (
              <Chip label={status.label} color={status.color} size="small" sx={{ mt: 0.5 }} />
            )}
            {checkpoint.arrivedAt && (
              <Typography variant="caption" color="text.secondary" sx={{ display: 'block', mt: 0.25 }}>
                GPS đến: {new Date(checkpoint.arrivedAt).toLocaleString('vi-VN')}
              </Typography>
            )}
            {checkpoint.completedAt && (
              <Typography variant="caption" color="text.secondary" sx={{ display: 'block', mt: 0.25 }}>
                Rời điểm: {new Date(checkpoint.completedAt).toLocaleString('vi-VN')}
              </Typography>
            )}
          </Box>
        </Stack>
        )
      })}
    </Stack>
  )
}

function AlertList({ alerts, canAcknowledge, canResolve, onAcknowledge, onResolve }) {
  if (!alerts.length) return <Typography variant="body2" color="text.secondary">Không có cảnh báo đang mở.</Typography>
  return (
    <Stack spacing={1}>
      {alerts.map((alert) => (
        <Box key={alert.id} sx={{ borderLeft: '3px solid', borderColor: alert.severity === 'CRITICAL' ? 'error.main' : alert.severity === 'WARNING' ? 'warning.main' : 'info.main', pl: 1.25, py: 0.5 }}>
          <Stack direction="row" spacing={1} sx={{ justifyContent: 'space-between' }}>
            <Typography variant="body2" sx={{ fontWeight: 750 }}>{alert.title}</Typography>
            <Chip size="small" label={alert.severity} color={alert.severity === 'CRITICAL' ? 'error' : alert.severity === 'WARNING' ? 'warning' : 'info'} />
          </Stack>
          <Typography variant="caption" color="text.secondary" sx={{ display: 'block', mt: 0.25 }}>{alert.message}</Typography>
          {(canAcknowledge || canResolve) && (
            <Stack direction="row" spacing={1} sx={{ mt: 0.75 }}>
              {canAcknowledge && alert.status === 'OPEN' && <Button size="small" onClick={() => onAcknowledge(alert)}>Xác nhận</Button>}
              {canResolve && <Button size="small" color="success" onClick={() => onResolve(alert)}>Giải quyết</Button>}
            </Stack>
          )}
        </Box>
      ))}
    </Stack>
  )
}

export default function TrackingPage() {
  const user = useAuthStore((state) => state.user)
  const [searchParams] = useSearchParams()
  const initialPlanId = searchParams.get('operationPlanId') || ''
  const [operationPage, setOperationPage] = useState({ content: [] })
  const [operationSearch, setOperationSearch] = useState('')
  const [operationKeyword, setOperationKeyword] = useState('')
  const [operationsLoading, setOperationsLoading] = useState(false)
  const [operationsError, setOperationsError] = useState('')
  const [operationPlanId, setOperationPlanId] = useState(initialPlanId)
  const operationPlanIdRef = useRef(initialPlanId)
  const [selectedLocationId, setSelectedLocationId] = useState('')
  const [locationFilter, setLocationFilter] = useState('')
  const [resolveAlert, setResolveAlert] = useState(null)
  const [resolutionNote, setResolutionNote] = useState('')
  const [alertBusy, setAlertBusy] = useState(false)
  const [claimBusy, setClaimBusy] = useState(false)

  const selectedOperation = (operationPage.content ?? [])
    .find((operation) => operation.operationPlanId === operationPlanId)
  const requiresManagerClaim = hasAnyPermission(user, [PERMISSIONS.OPERATIONPLAN_APPROVE, PERMISSIONS.TRACKING_STAFF_MANAGE])
    && Boolean(selectedOperation?.managerClaimable)
  const tracking = useTracking(requiresManagerClaim ? '' : operationPlanId)

  useEffect(() => {
    const timer = window.setTimeout(() => {
      setOperationKeyword(operationSearch.trim())
    }, 350)
    return () => window.clearTimeout(timer)
  }, [operationSearch])

  const loadOperations = useCallback(async () => {
    setOperationsLoading(true)
    try {
      const page = unwrap(await trackingApi.getOperations({
        page: 0,
        size: OPERATION_LIST_SIZE,
        keyword: operationKeyword || undefined,
        sort: 'tourDate,desc',
      }))
      setOperationPage(page || { content: [], number: 0, totalPages: 0 })
      setOperationsError('')
      const items = page?.content ?? []
      const preferred = operationPlanIdRef.current
      if (preferred && items.some((item) => item.operationPlanId === preferred)) {
        // keep deep-linked plan
      } else if (items.length && !items.some((item) => item.operationPlanId === preferred)) {
        operationPlanIdRef.current = items[0].operationPlanId
        setOperationPlanId(operationPlanIdRef.current)
        setSelectedLocationId('')
      } else if (!items.length) {
        if (!preferred) {
          operationPlanIdRef.current = ''
          setOperationPlanId('')
        }
      }
    } catch (reason) {
      setOperationsError(reason?.message || 'Không thể tải danh sách chuyến đi.')
    } finally {
      setOperationsLoading(false)
    }
  }, [operationKeyword])

  useEffect(() => {
    const timer = window.setTimeout(loadOperations, 0)
    return () => window.clearTimeout(timer)
  }, [loadOperations])

  const selectOperation = (nextOperationPlanId) => {
    operationPlanIdRef.current = nextOperationPlanId
    setOperationPlanId(nextOperationPlanId)
    setSelectedLocationId('')
  }

  const filteredLocations = useMemo(() => {
    const query = locationFilter.trim().toLowerCase()
    if (!query) return tracking.locations
    return tracking.locations.filter((item) => [
      item.guideName,
      item.vehicleLabel,
      item.driverName,
      item.freshness,
      locationKey(item),
    ].some((value) => value?.toLowerCase().includes(query)))
  }, [locationFilter, tracking.locations])

  const selectedLocation = tracking.locations.find((item) => locationKey(item) === selectedLocationId)
    || filteredLocations[0]
    || null
  const selectedCheckpoints = useMemo(
    () => checkpointsForVehicle(tracking.checkpoints, selectedLocation?.operationVehicleId),
    [selectedLocation?.operationVehicleId, tracking.checkpoints],
  )
  const connection = connectionMeta(tracking.connectionState)
  const operationStatus = selectedOperation?.status || tracking.operationStatus
  const tourEnded = isTrackingEndedStatus(operationStatus)
  const stats = {
    vehicles: tracking.locations.length,
    online: tracking.locations.filter((item) => normalizeFreshness(item.freshness, operationStatus) === 'LIVE').length,
    offline: tracking.locations.filter((item) => normalizeFreshness(item.freshness, operationStatus) === 'LOST').length,
    ended: tracking.locations.filter((item) => normalizeFreshness(item.freshness, operationStatus) === 'ENDED').length,
    alerts: tracking.activeAlerts.length,
  }
  const canAcknowledge = hasAnyPermission(user, [PERMISSIONS.TRACKING_ALERT_MANAGE])
  const canResolve = hasAnyPermission(user, [PERMISSIONS.OPERATIONPLAN_APPROVE, PERMISSIONS.TRACKING_POLICY_MANAGE])

  const handleAcknowledge = async (alert) => {
    setAlertBusy(true)
    try {
      await trackingApi.acknowledgeAlert(operationPlanId, alert.id)
      await tracking.refresh()
      toast.success('Đã xác nhận cảnh báo.')
    } catch (reason) {
      toast.error(reason?.message || 'Không thể xác nhận cảnh báo.')
    } finally {
      setAlertBusy(false)
    }
  }

  const handleClaimOperation = async () => {
    if (!operationPlanId || claimBusy) return
    setClaimBusy(true)
    try {
      await trackingApi.claimOperation(operationPlanId)
      setOperationPage((current) => ({
        ...current,
        content: (current.content ?? []).map((operation) => operation.operationPlanId === operationPlanId
          ? { ...operation, managerClaimable: false }
          : operation),
      }))
      toast.success('Đã nhận điều phối chuyến đi.')
      await loadOperations()
    } catch (reason) {
      toast.error(reason?.message || 'Không thể nhận điều phối chuyến đi.')
    } finally {
      setClaimBusy(false)
    }
  }

  const handleResolve = async () => {
    if (!resolveAlert || !resolutionNote.trim()) return
    setAlertBusy(true)
    try {
      await trackingApi.resolveAlert(operationPlanId, resolveAlert.id, resolutionNote.trim())
      setResolveAlert(null)
      setResolutionNote('')
      await tracking.refresh()
      toast.success('Đã giải quyết cảnh báo.')
    } catch (reason) {
      toast.error(reason?.message || 'Không thể giải quyết cảnh báo.')
    } finally {
      setAlertBusy(false)
    }
  }

  return (
    <Box sx={{
      display: 'flex',
      flexDirection: 'column',
      height: { xs: 'auto', lg: 'calc(100dvh - 120px)' },
      minHeight: { xs: 'calc(100vh - 112px)', lg: 0 },
      overflow: { lg: 'hidden' },
    }}>
      <AppPageHeader
        title="Theo dõi an toàn chuyến đi"
        description="Chấm trên bản đồ là điện thoại HDV đang cầm máy — không phải vị trí xe hay học sinh. Tín hiệu mất khi hết pin, mất mạng, hoặc HDV rời xe."
        sx={{ mb: 1.25, flex: '0 0 auto' }}
        action={operationPlanId && !requiresManagerClaim && (
          <Stack direction="row" spacing={1} sx={{ alignItems: 'center' }}>
            <Chip icon={connection.icon} label={connection.label} color={connection.color} variant="outlined" size="small" />
            <Tooltip title="Làm mới snapshot">
              <IconButton onClick={tracking.refresh} disabled={tracking.loading} aria-label="Làm mới snapshot">
                <RefreshOutlinedIcon />
              </IconButton>
            </Tooltip>
          </Stack>
        )}
      />

      <Paper variant="outlined" sx={{ p: 1.5, borderRadius: 2, mb: 1.5, bgcolor: 'background.paper', flex: '0 0 auto' }}>
        <Stack direction={{ xs: 'column', md: 'row' }} spacing={1.25} sx={{ alignItems: { md: 'center' } }}>
          <TextField
            size="small"
            value={operationSearch}
            onChange={(event) => setOperationSearch(event.target.value)}
            placeholder="Tìm kế hoạch vận hành"
            sx={{ width: { xs: '100%', md: 280 } }}
            InputProps={{ startAdornment: <InputAdornment position="start"><SearchOutlinedIcon fontSize="small" /></InputAdornment> }}
          />
          <FormControl size="small" fullWidth>
            <InputLabel id="tracking-operation-label">Kế hoạch vận hành của tôi</InputLabel>
            <Select
              labelId="tracking-operation-label"
              label="Kế hoạch vận hành của tôi"
              value={operationPlanId}
              onChange={(event) => selectOperation(event.target.value)}
              disabled={operationsLoading || !operationPage.content?.length}
            >
              {(operationPage.content ?? []).map((operation) => (
                <MenuItem key={operation.operationPlanId} value={operation.operationPlanId}>
                  {operationLabel(operation)}
                </MenuItem>
              ))}
            </Select>
          </FormControl>
          <Chip
            size="small"
            variant="outlined"
            color="primary"
            label={`${operationPage.content?.length || 0} kế hoạch phụ trách`}
            sx={{ whiteSpace: 'nowrap', alignSelf: { xs: 'flex-start', md: 'center' } }}
          />
          {operationsLoading && <CircularProgress size={22} />}
        </Stack>
      </Paper>

      {(operationsError || tracking.error) && <Alert severity="warning" sx={{ mb: 1.5 }}>{operationsError || tracking.error}</Alert>}

      {requiresManagerClaim ? (
        <Box sx={{ flex: 1, minHeight: 360, display: 'grid', placeItems: 'center', borderTop: '1px solid', borderColor: 'divider' }}>
          <Stack spacing={1.5} sx={{ alignItems: 'center', textAlign: 'center' }}>
            <AssignmentIndOutlinedIcon color="primary" sx={{ fontSize: 44 }} />
            <Typography sx={{ fontWeight: 750 }}>Chuyến đi chưa có quản lý tour phụ trách</Typography>
            <Button
              variant="contained"
              startIcon={<AssignmentIndOutlinedIcon />}
              onClick={handleClaimOperation}
              disabled={claimBusy}
            >
              Nhận điều phối
            </Button>
          </Stack>
        </Box>
      ) : !operationPlanId ? (
        <Box sx={{ flex: 1, minHeight: 360, display: 'grid', placeItems: 'center', borderTop: '1px solid', borderColor: 'divider' }}>
          <Stack spacing={1} sx={{ alignItems: 'center', textAlign: 'center' }}>
            <LocationOnOutlinedIcon color="disabled" sx={{ fontSize: 44 }} />
            <Typography sx={{ fontWeight: 750 }}>Bạn chưa nhận kế hoạch vận hành nào</Typography>
            <Typography variant="body2" color="text.secondary">Chỉ các kế hoạch do bạn phụ trách mới hiển thị tại đây.</Typography>
          </Stack>
        </Box>
      ) : (
        <Box sx={{ flex: 1, minHeight: 0, display: 'flex', flexDirection: 'column' }}>
          <Box sx={{ display: 'grid', gridTemplateColumns: { xs: 'repeat(2, 1fr)', lg: 'repeat(4, 1fr)' }, borderBlock: '1px solid', borderColor: 'divider', mb: 1.5, flex: '0 0 auto' }}>
            {[
              [<DirectionsBusOutlinedIcon />, 'Điện thoại HDV đang theo dõi', stats.vehicles, false],
              tourEnded
                ? [<GpsFixedOutlinedIcon />, 'Đã kết thúc theo dõi', stats.ended || stats.vehicles, false]
                : [<GpsFixedOutlinedIcon />, 'Có tín hiệu', stats.online, false],
              tourEnded
                ? [<SignalWifiOffOutlinedIcon />, 'Vị trí cuối (không realtime)', stats.vehicles, false]
                : [<SignalWifiOffOutlinedIcon />, 'Mất tín hiệu', stats.offline, true],
              [<WarningAmberOutlinedIcon />, 'Cảnh báo mở', stats.alerts, true],
            ].map(([icon, label, value, warn], index) => (
              <Stack key={label} direction="row" spacing={1.25} sx={{ alignItems: 'center', px: 2, py: 1.25, borderRight: { lg: index < 3 ? '1px solid' : 0 }, borderColor: 'divider' }}>
                <Box sx={{ color: warn && value ? 'warning.main' : 'primary.main', display: 'flex' }}>{icon}</Box>
                <Box><Typography variant="caption" color="text.secondary">{label}</Typography><Typography sx={{ fontWeight: 800 }}>{value}</Typography></Box>
              </Stack>
            ))}
          </Box>

          <Box sx={{ display: 'grid', gridTemplateColumns: { xs: '1fr', lg: '270px minmax(0, 1fr) 310px' }, gap: 1.5, flex: 1, minHeight: 0 }}>
            <Paper variant="outlined" sx={{ p: 1.25, borderRadius: 1, minHeight: 0, display: 'flex', flexDirection: 'column', overflow: 'hidden' }}>
              <TextField
                size="small"
                value={locationFilter}
                onChange={(event) => setLocationFilter(event.target.value)}
                placeholder="Lọc HDV hoặc xe"
                InputProps={{ startAdornment: <InputAdornment position="start"><SearchOutlinedIcon fontSize="small" /></InputAdornment> }}
              />
              <List disablePadding sx={{ mt: 1, flex: '1 1 42%', minHeight: 120, overflow: 'auto' }}>
                {filteredLocations.map((location) => {
                  const key = locationKey(location)
                  return (
                  <TrackerRow
                    key={key}
                    location={location}
                    selected={locationKey(selectedLocation) === key}
                    operationStatus={operationStatus}
                    onSelect={() => setSelectedLocationId(key)}
                  />
                  )
                })}
              </List>
              {!filteredLocations.length && !tracking.loading && <Typography variant="body2" color="text.secondary" sx={{ p: 2, textAlign: 'center' }}>Chưa có tín hiệu định vị nào cho chuyến đi này.</Typography>}
              {tracking.loading && <CircularProgress size={24} sx={{ alignSelf: 'center', my: 3 }} />}
              <Divider sx={{ my: 1 }} />
              <Typography variant="subtitle2" sx={{ fontWeight: 800, mb: 0.5 }}>Vị trí gần nhất</Typography>
              <Box sx={{ flex: '1 1 58%', minHeight: 0, overflow: 'auto' }}>
                <LocationDetails location={selectedLocation} operationStatus={operationStatus} />
              </Box>
            </Paper>

            <Paper variant="outlined" sx={{ borderRadius: 1, overflow: 'hidden', minHeight: { xs: 360, lg: 0 }, height: { lg: '100%' } }}>
              <Map4dMapPanel
                key={operationPlanId}
                locations={filteredLocations}
                checkpoints={selectedCheckpoints}
                trail={[...(selectedLocation?.recentPositions || [])].slice().reverse()}
                selectedId={locationKey(selectedLocation)}
                operationStatus={operationStatus}
                onSelectLocation={(location) => setSelectedLocationId(locationKey(location))}
                style={{ width: '100%', height: '100%', minHeight: 360 }}
              />
            </Paper>

            <Stack spacing={1.5} sx={{ minWidth: 0, minHeight: 0, overflow: { lg: 'hidden' } }}>
              <Paper variant="outlined" sx={{ p: 1.5, borderRadius: 1, flex: 1, minHeight: 0, display: 'flex', flexDirection: 'column', overflow: 'hidden' }}>
                <Typography variant="subtitle2" sx={{ fontWeight: 800 }}>Các điểm dừng</Typography>
                <Typography variant="caption" color="text.secondary">
                  {selectedLocation
                    ? `Tiến độ của ${selectedLocation.guideName || 'HDV'}${selectedLocation.vehicleLabel ? ` · ${selectedLocation.vehicleLabel}` : ''}`
                    : 'Chọn một HDV để xem hành trình từng xe.'}
                </Typography>
                <Divider sx={{ my: 1 }} />
                <Box sx={{ flex: 1, minHeight: 0, overflow: 'auto' }}>
                  <CheckpointList checkpoints={selectedCheckpoints} />
                </Box>
              </Paper>
              <Paper variant="outlined" sx={{ p: 1.5, borderRadius: 1, flex: '0 1 38%', minHeight: 0, display: 'flex', flexDirection: 'column', overflow: 'hidden' }}>
                <Stack direction="row" spacing={1} sx={{ alignItems: 'center', mb: 1, flex: '0 0 auto' }}>
                  <BatteryAlertOutlinedIcon color={tracking.activeAlerts.length ? 'warning' : 'disabled'} fontSize="small" />
                  <Typography variant="subtitle2" sx={{ fontWeight: 800 }}>Cảnh báo & sự kiện hành trình</Typography>
                </Stack>
                <Box sx={{ flex: 1, minHeight: 0, overflow: 'auto' }}>
                  <AlertList
                    alerts={tracking.activeAlerts}
                    canAcknowledge={canAcknowledge && !alertBusy}
                    canResolve={canResolve && !alertBusy}
                    onAcknowledge={handleAcknowledge}
                    onResolve={setResolveAlert}
                  />
                </Box>
              </Paper>
            </Stack>
          </Box>
        </Box>
      )}

      <Dialog open={Boolean(resolveAlert)} onClose={() => !alertBusy && setResolveAlert(null)} fullWidth maxWidth="sm">
        <DialogTitle>Giải quyết cảnh báo</DialogTitle>
        <DialogContent>
          <Typography variant="body2" color="text.secondary" sx={{ mb: 2 }}>{resolveAlert?.title}</Typography>
          <TextField autoFocus fullWidth multiline minRows={3} label="Ghi chú xử lý" value={resolutionNote} onChange={(event) => setResolutionNote(event.target.value)} />
        </DialogContent>
        <DialogActions>
          <Button onClick={() => setResolveAlert(null)} disabled={alertBusy}>Hủy</Button>
          <Button onClick={handleResolve} disabled={!resolutionNote.trim() || alertBusy} variant="contained" color="success">Xác nhận giải quyết</Button>
        </DialogActions>
      </Dialog>
    </Box>
  )
}
