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
import ChevronLeftOutlinedIcon from '@mui/icons-material/ChevronLeftOutlined'
import ChevronRightOutlinedIcon from '@mui/icons-material/ChevronRightOutlined'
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
import { getStateMeta } from '../utils/trackerState'

const OPERATION_PAGE_SIZE = 10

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
    ...(withDate ? { day: '2-digit', month: '2-digit' } : {}),
    hour: '2-digit',
    minute: '2-digit',
  }).format(new Date(value))
}

function operationLabel(operation) {
  const school = operation.schoolName || 'Chuyến đi'
  const claimState = operation.managerClaimable ? ' · Chưa có quản lý' : ''
  return `${school} · ${formatDate(operation.tourDate)} · ${operation.status || 'N/A'}${claimState}`
}

function connectionMeta(state) {
  if (state === 'LIVE') return { label: 'Realtime', color: 'success', icon: <SensorsOutlinedIcon /> }
  if (state === 'POLLING') return { label: 'Polling dự phòng', color: 'warning', icon: <SignalWifiOffOutlinedIcon /> }
  if (state === 'RECONNECTING') return { label: 'Đang kết nối lại', color: 'warning', icon: <SensorsOutlinedIcon /> }
  if (state === 'CONNECTING') return { label: 'Đang kết nối', color: 'info', icon: <SensorsOutlinedIcon /> }
  return { label: 'Chưa kết nối', color: 'default', icon: <SignalWifiOffOutlinedIcon /> }
}

function TrackerRow({ location, eta, selected, onSelect }) {
  const state = getStateMeta(location.signalStatus)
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
            {location.targetType === 'SELECTED_STUDENT' ? 'Thiết bị học sinh' : (location.vehicleLabel || 'Xe chưa có thông tin')}
          </Typography>
          <Typography variant="caption" sx={{ color: state.color, fontWeight: 700 }}>{state.label}</Typography>
        </Stack>
        <Typography variant="caption" color="text.secondary" noWrap sx={{ display: 'block' }}>
          {location.deviceCode || location.assignmentId?.slice(0, 8) || 'Chưa có mã'} · {location.latitude == null || location.longitude == null ? 'Chưa nhận vị trí' : formatTime(location.recordedAt)}
        </Typography>
        {location.targetType === 'VEHICLE' && (location.driverName || location.driverPhone) && <Typography variant="caption" color="text.secondary" noWrap sx={{ display: 'block' }}>{location.driverName || 'Chưa rõ tài xế'}{location.driverPhone ? ` · ${location.driverPhone}` : ''}</Typography>}
        {eta?.estimatedArrivalAt && (
          <Typography variant="caption" color={eta.delayed ? 'warning.main' : 'text.secondary'}>
            ETA {formatTime(eta.estimatedArrivalAt)}
          </Typography>
        )}
      </Box>
    </ListItemButton>
  )
}

function LocationDetails({ location }) {
  if (!location) {
    return <Typography variant="body2" color="text.secondary">Chọn một xe để xem dữ liệu gần nhất.</Typography>
  }
  const details = [
    ['Vị trí', location.latitude == null || location.longitude == null ? 'Chưa nhận telemetry' : `${Number(location.latitude).toFixed(6)}, ${Number(location.longitude).toFixed(6)}`],
    ['Ghi nhận', formatTime(location.recordedAt, true)],
    ['Độ trễ', location.lastSeenAgeSeconds == null ? '-' : `${location.lastSeenAgeSeconds} giây`],
    ['Độ chính xác', location.accuracyMeters == null ? '-' : `${Math.round(location.accuracyMeters)} m`],
    ['Pin', location.batteryLevel == null ? '-' : `${location.batteryLevel}%`],
    ['Chất lượng', location.qualityStatus || '-'],
  ]
  return (
    <Stack divider={<Divider flexItem />}>
      {details.map(([label, value]) => (
        <Stack key={label} direction="row" spacing={2} sx={{ justifyContent: 'space-between', py: 0.8 }}>
          <Typography variant="caption" color="text.secondary">{label}</Typography>
          <Typography variant="caption" sx={{ fontWeight: 700, textAlign: 'right' }}>{value}</Typography>
        </Stack>
      ))}
    </Stack>
  )
}

function checkpointStatusLabel(checkpoint) {
  const status = String(checkpoint.progressStatus || '').toUpperCase()
  if (status === 'COMPLETED') return { label: 'Đã hoàn thành', color: 'success' }
  if (status === 'ARRIVED') return { label: 'Xe đã đến', color: 'warning' }
  if (status === 'CURRENT') return { label: 'Đang hướng tới', color: 'info' }
  if (checkpoint.candidate) return { label: `Chờ xác nhận ${checkpoint.candidate}`, color: 'warning' }
  return null
}

function CheckpointList({ checkpoints }) {
  if (!checkpoints.length) return <Typography variant="body2" color="text.secondary">Chưa có checkpoint.</Typography>
  return (
    <Stack spacing={0} divider={<Divider flexItem />}>
      {checkpoints.map((checkpoint, index) => {
        const status = checkpointStatusLabel(checkpoint)
        const vehicleArrivals = Array.isArray(checkpoint.vehicleArrivals)
          ? checkpoint.vehicleArrivals
          : []
        return (
        <Stack key={checkpoint.id} direction="row" spacing={1.25} sx={{ py: 1 }}>
          <Box sx={{ width: 24, height: 24, borderRadius: '50%', bgcolor: checkpoint.progressStatus === 'COMPLETED' ? 'success.main' : checkpoint.progressStatus === 'ARRIVED' ? 'warning.main' : index === 0 ? 'success.main' : 'grey.200', color: (checkpoint.progressStatus === 'COMPLETED' || checkpoint.progressStatus === 'ARRIVED' || index === 0) ? 'common.white' : 'text.primary', display: 'grid', placeItems: 'center', fontSize: 12, fontWeight: 800, flex: '0 0 auto' }}>
            {index + 1}
          </Box>
          <Box sx={{ minWidth: 0 }}>
            <Typography variant="body2" sx={{ fontWeight: 700 }}>{checkpoint.name}</Typography>
            <Typography variant="caption" color="text.secondary" sx={{ display: 'block' }}>
              {index === 0 || checkpoint.checkpointType === 'SCHOOL' ? 'Điểm xuất phát từ trường' : checkpoint.address || checkpoint.checkpointType}
            </Typography>
            {status && (
              <Chip label={status.label} color={status.color} size="small" sx={{ mt: 0.5 }} />
            )}
            {checkpoint.arrivedAt && (
              <Typography variant="caption" color="text.secondary" sx={{ display: 'block', mt: 0.25 }}>
                GPS đến: {new Date(checkpoint.arrivedAt).toLocaleString('vi-VN')}
              </Typography>
            )}
            {vehicleArrivals.length > 0 && (
              <Box sx={{ mt: 0.75 }}>
                <Typography variant="caption" sx={{ display: 'block', fontWeight: 700, color: 'success.dark' }}>
                  Xe đã đến ({vehicleArrivals.length})
                </Typography>
                <Stack spacing={0.5} alignItems="flex-start" sx={{ mt: 0.5, minWidth: 0 }}>
                  {vehicleArrivals.map((arrival) => (
                    <Chip
                      key={`${arrival.operationVehicleId}-${arrival.arrivedAt}`}
                      size="small"
                      color="success"
                      variant="outlined"
                      sx={{ maxWidth: '100%' }}
                      label={`${arrival.vehicleLabel || 'Xe'} · ${formatTime(arrival.arrivedAt)}`}
                    />
                  ))}
                </Stack>
              </Box>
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
  const [operationPage, setOperationPage] = useState({ content: [], number: 0, totalPages: 0 })
  const [operationPageNumber, setOperationPageNumber] = useState(0)
  const [operationSearch, setOperationSearch] = useState('')
  const [operationKeyword, setOperationKeyword] = useState('')
  const [operationsLoading, setOperationsLoading] = useState(false)
  const [operationsError, setOperationsError] = useState('')
  const [operationPlanId, setOperationPlanId] = useState(initialPlanId)
  const operationPlanIdRef = useRef(initialPlanId)
  const [selectedAssignmentId, setSelectedAssignmentId] = useState('')
  const [deviceFilter, setDeviceFilter] = useState('')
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
      setOperationPageNumber(0)
      setOperationKeyword(operationSearch.trim())
    }, 350)
    return () => window.clearTimeout(timer)
  }, [operationSearch])

  const loadOperations = useCallback(async () => {
    setOperationsLoading(true)
    try {
      const page = unwrap(await trackingApi.getOperations({
        page: operationPageNumber,
        size: OPERATION_PAGE_SIZE,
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
        setSelectedAssignmentId('')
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
  }, [operationKeyword, operationPageNumber])

  useEffect(() => {
    const timer = window.setTimeout(loadOperations, 0)
    return () => window.clearTimeout(timer)
  }, [loadOperations])

  const selectOperation = (nextOperationPlanId) => {
    operationPlanIdRef.current = nextOperationPlanId
    setOperationPlanId(nextOperationPlanId)
    setSelectedAssignmentId('')
  }

  const filteredLocations = useMemo(() => {
    const query = deviceFilter.trim().toLowerCase()
    if (!query) return tracking.locations
    return tracking.locations.filter((item) => [item.assignmentId, item.deviceCode, item.targetType, item.signalStatus]
      .some((value) => value?.toLowerCase().includes(query)))
  }, [deviceFilter, tracking.locations])

  const selectedLocation = tracking.locations.find((item) => item.assignmentId === selectedAssignmentId)
    || filteredLocations[0]
    || null
  const etaByAssignment = useMemo(
    () => new Map(tracking.etas.map((eta) => [eta.assignmentId, eta])),
    [tracking.etas],
  )
  const connection = connectionMeta(tracking.connectionState)
  const stats = {
    vehicles: tracking.locations.filter((item) => item.targetType === 'VEHICLE').length,
    online: tracking.locations.filter((item) => item.signalStatus === 'ONLINE').length,
    offline: tracking.locations.filter((item) => ['STALE', 'OFFLINE'].includes(item.signalStatus)).length,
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
    <Box sx={{ display: 'flex', flexDirection: 'column', minHeight: 'calc(100vh - 112px)' }}>
      <AppPageHeader
        title="Theo dõi an toàn chuyến đi"
        description="Vị trí xe, ETA, checkpoint và cảnh báo theo phạm vi được phân công."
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

      <Paper variant="outlined" sx={{ p: 1.5, borderRadius: 1, mb: 1.5 }}>
        <Stack direction={{ xs: 'column', md: 'row' }} spacing={1.25} sx={{ alignItems: { md: 'center' } }}>
          <TextField
            size="small"
            value={operationSearch}
            onChange={(event) => setOperationSearch(event.target.value)}
            placeholder="Tìm theo trường hoặc chuyến đi"
            sx={{ width: { xs: '100%', md: 280 } }}
            InputProps={{ startAdornment: <InputAdornment position="start"><SearchOutlinedIcon fontSize="small" /></InputAdornment> }}
          />
          <FormControl size="small" fullWidth>
            <InputLabel id="tracking-operation-label">Chuyến đi được phép xem</InputLabel>
            <Select
              labelId="tracking-operation-label"
              label="Chuyến đi được phép xem"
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
          {operationsLoading && <CircularProgress size={22} />}
          <Stack direction="row" spacing={0.5} sx={{ justifyContent: 'flex-end' }}>
            <Tooltip title="Trang trước">
              <span><IconButton disabled={operationPageNumber === 0 || operationsLoading} onClick={() => setOperationPageNumber((value) => value - 1)}><ChevronLeftOutlinedIcon /></IconButton></span>
            </Tooltip>
            <Typography variant="caption" sx={{ minWidth: 58, textAlign: 'center', alignSelf: 'center' }}>
              {operationPage.totalPages ? `${operationPageNumber + 1}/${operationPage.totalPages}` : '0/0'}
            </Typography>
            <Tooltip title="Trang sau">
              <span><IconButton disabled={operationPageNumber + 1 >= (operationPage.totalPages || 0) || operationsLoading} onClick={() => setOperationPageNumber((value) => value + 1)}><ChevronRightOutlinedIcon /></IconButton></span>
            </Tooltip>
          </Stack>
        </Stack>
      </Paper>

      {(operationsError || tracking.error) && <Alert severity="warning" sx={{ mb: 1.5 }}>{operationsError || tracking.error}</Alert>}

      {requiresManagerClaim ? (
        <Box sx={{ flex: 1, minHeight: 360, display: 'grid', placeItems: 'center', borderTop: '1px solid', borderColor: 'divider' }}>
          <Stack spacing={1.5} sx={{ alignItems: 'center', textAlign: 'center' }}>
            <AssignmentIndOutlinedIcon color="primary" sx={{ fontSize: 44 }} />
            <Typography sx={{ fontWeight: 750 }}>Chuyến đi chưa có tour manager phụ trách</Typography>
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
            <Typography sx={{ fontWeight: 750 }}>Không có chuyến đi trong phạm vi của bạn</Typography>
            <Typography variant="body2" color="text.secondary">Danh sách được xác định từ booking, liên kết phụ huynh và phân công nhân sự.</Typography>
          </Stack>
        </Box>
      ) : (
        <>
          <Box sx={{ display: 'grid', gridTemplateColumns: { xs: 'repeat(2, 1fr)', lg: 'repeat(4, 1fr)' }, borderBlock: '1px solid', borderColor: 'divider', mb: 1.5 }}>
            {[
              [<DirectionsBusOutlinedIcon />, 'Xe đang theo dõi', stats.vehicles],
              [<GpsFixedOutlinedIcon />, 'Thiết bị online', stats.online],
              [<SignalWifiOffOutlinedIcon />, 'Mất tín hiệu', stats.offline],
              [<WarningAmberOutlinedIcon />, 'Cảnh báo mở', stats.alerts],
            ].map(([icon, label, value], index) => (
              <Stack key={label} direction="row" spacing={1.25} sx={{ alignItems: 'center', px: 2, py: 1.25, borderRight: { lg: index < 3 ? '1px solid' : 0 }, borderColor: 'divider' }}>
                <Box sx={{ color: index > 1 && value ? 'warning.main' : 'primary.main', display: 'flex' }}>{icon}</Box>
                <Box><Typography variant="caption" color="text.secondary">{label}</Typography><Typography sx={{ fontWeight: 800 }}>{value}</Typography></Box>
              </Stack>
            ))}
          </Box>

          <Box sx={{ display: 'grid', gridTemplateColumns: { xs: '1fr', lg: '270px minmax(0, 1fr) 310px' }, gap: 1.5, flex: 1, minHeight: 0 }}>
            <Paper variant="outlined" sx={{ p: 1.25, borderRadius: 1, minHeight: 0, display: 'flex', flexDirection: 'column' }}>
              <TextField
                size="small"
                value={deviceFilter}
                onChange={(event) => setDeviceFilter(event.target.value)}
                placeholder="Lọc xe hoặc trạng thái"
                InputProps={{ startAdornment: <InputAdornment position="start"><SearchOutlinedIcon fontSize="small" /></InputAdornment> }}
              />
              <List disablePadding sx={{ mt: 1, maxHeight: 360, overflow: 'auto' }}>
                {filteredLocations.map((location) => (
                  <TrackerRow
                    key={location.assignmentId}
                    location={location}
                    eta={etaByAssignment.get(location.assignmentId)}
                    selected={selectedLocation?.assignmentId === location.assignmentId}
                    onSelect={() => setSelectedAssignmentId(location.assignmentId)}
                  />
                ))}
              </List>
              {!filteredLocations.length && !tracking.loading && <Typography variant="body2" color="text.secondary" sx={{ p: 2, textAlign: 'center' }}>Chưa có thiết bị GPS đang hoạt động cho chuyến đi này.</Typography>}
              {tracking.loading && <CircularProgress size={24} sx={{ alignSelf: 'center', my: 3 }} />}
              <Divider sx={{ my: 1 }} />
              <Typography variant="subtitle2" sx={{ fontWeight: 800, mb: 0.5 }}>Vị trí gần nhất</Typography>
              <LocationDetails location={selectedLocation} />
            </Paper>

            <Paper variant="outlined" sx={{ borderRadius: 1, overflow: 'hidden', minHeight: { xs: 420, lg: 620 } }}>
              <Map4dMapPanel
                key={operationPlanId}
                locations={filteredLocations}
                checkpoints={tracking.checkpoints}
                selectedId={selectedLocation?.assignmentId}
                onSelectLocation={(location) => setSelectedAssignmentId(location.assignmentId)}
                style={{ width: '100%', height: '100%', minHeight: 420 }}
              />
            </Paper>

            <Stack spacing={1.5} sx={{ minWidth: 0 }}>
              <Paper variant="outlined" sx={{ p: 1.5, borderRadius: 1 }}>
                <Typography variant="subtitle2" sx={{ fontWeight: 800 }}>Checkpoint</Typography>
                <Typography variant="caption" color="text.secondary">Điểm đầu tiên luôn là trường xuất phát.</Typography>
                <Divider sx={{ my: 1 }} />
                <CheckpointList checkpoints={tracking.checkpoints} />
              </Paper>
              <Paper variant="outlined" sx={{ p: 1.5, borderRadius: 1, flex: 1 }}>
                <Stack direction="row" spacing={1} sx={{ alignItems: 'center', mb: 1 }}>
                  <BatteryAlertOutlinedIcon color={tracking.activeAlerts.length ? 'warning' : 'disabled'} fontSize="small" />
                  <Typography variant="subtitle2" sx={{ fontWeight: 800 }}>Cảnh báo & sự kiện hành trình</Typography>
                </Stack>
                <AlertList
                  alerts={tracking.activeAlerts}
                  canAcknowledge={canAcknowledge && !alertBusy}
                  canResolve={canResolve && !alertBusy}
                  onAcknowledge={handleAcknowledge}
                  onResolve={setResolveAlert}
                />
              </Paper>
            </Stack>
          </Box>
        </>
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
