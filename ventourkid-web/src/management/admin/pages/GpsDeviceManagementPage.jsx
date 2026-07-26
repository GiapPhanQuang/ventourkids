import { useCallback, useEffect, useMemo, useState } from 'react'
import {
  Alert,
  Box,
  Button,
  Card,
  CardContent,
  Chip,
  CircularProgress,
  Divider,
  FormControl,
  IconButton,
  InputAdornment,
  InputLabel,
  MenuItem,
  Paper,
  Select,
  Stack,
  Table,
  TableBody,
  TableCell,
  TableHead,
  TablePagination,
  TableRow,
  TextField,
  Tooltip,
  Typography,
} from '@mui/material'
import AddCircleOutlineIcon from '@mui/icons-material/AddCircleOutlineOutlined'
import ContentCopyOutlinedIcon from '@mui/icons-material/ContentCopyOutlined'
import DownloadOutlinedIcon from '@mui/icons-material/DownloadOutlined'
import GpsFixedOutlinedIcon from '@mui/icons-material/GpsFixedOutlined'
import KeyIcon from '@mui/icons-material/Key'
import LockOutlinedIcon from '@mui/icons-material/LockOutlined'
import QrCode2OutlinedIcon from '@mui/icons-material/QrCode2Outlined'
import RefreshOutlinedIcon from '@mui/icons-material/RefreshOutlined'
import SearchOutlinedIcon from '@mui/icons-material/SearchOutlined'
import { toast } from 'sonner'

import AppPageHeader from '../../../shared/components/AppPageHeader'
import {
  getGpsDevice,
  getGpsProvisioningBundle,
  listGpsDevices,
  registerGpsDevice,
  retryGpsBrokerSync,
  revokeGpsDevice,
  rotateGpsDeviceCredential,
} from '../api/gpsDeviceAdminApi'

const CREDENTIAL_STATUS_OPTIONS = ['', 'ACTIVE', 'ROTATED', 'REVOKED', 'EXPIRED']
const TRACKER_STATE_OPTIONS = ['', 'UNASSIGNED', 'ACTIVE', 'STALE', 'OFFLINE', 'LOW_BATTERY', 'REPLACED', 'LAST_KNOWN']

function statusColor(status) {
  if (['ACTIVE', 'READY'].includes(status)) return 'success'
  if (status === 'UNASSIGNED') return 'default'
  if (['REVOKED', 'EXPIRED', 'OFFLINE', 'BROKER_SYNC_FAILED'].includes(status)) return 'error'
  if (['ROTATED', 'STALE', 'LOW_BATTERY', 'PROVISIONING'].includes(status)) return 'warning'
  return 'default'
}

function formatTime(value) {
  if (!value) return '-'
  try {
    return new Intl.DateTimeFormat('vi-VN', {
      day: '2-digit',
      month: '2-digit',
      year: 'numeric',
      hour: '2-digit',
      minute: '2-digit',
    }).format(new Date(value))
  } catch {
    return value
  }
}

function normalizeDeviceCode(value) {
  return value.trim()
}

function ProvisioningPanel({ provisioning }) {
  const copy = async (value, label) => {
    try {
      await navigator.clipboard.writeText(value)
      toast.success(`Da sao chep ${label}`)
    } catch {
      toast.error('Khong the sao chep')
    }
  }

  const downloadQr = () => {
    if (!provisioning?.qrCodeDataUri) return
    const link = document.createElement('a')
    link.href = provisioning.qrCodeDataUri
    link.download = `${provisioning.deviceCode || 'gps-device'}-qr.png`
    document.body.appendChild(link)
    link.click()
    document.body.removeChild(link)
  }

  if (!provisioning) {
    return (
      <Alert severity="info" variant="outlined">
        Bundle cấu hình chỉ hiển thị một lần sau khi thiết bị ở trạng thái READY.
      </Alert>
    )
  }

  const rows = [
    { label: 'Credential ref', value: provisioning.credentialRef },
    { label: 'HMAC secret', value: provisioning.secret },
    { label: 'MQTT broker', value: provisioning.mqttBrokerUrl },
    { label: 'MQTT client ID', value: provisioning.mqttClientId },
    { label: 'MQTT username', value: provisioning.mqttUsername },
    { label: 'MQTT password', value: provisioning.mqttPassword },
    { label: 'MQTT topic', value: provisioning.mqttTopic },
    { label: 'HTTPS endpoint', value: provisioning.httpsEndpoint },
    { label: 'QR payload', value: provisioning.qrPayload },
  ]

  return (
    <Card variant="outlined" sx={{ borderRadius: 2 }}>
      <CardContent>
        <Alert severity="warning" sx={{ mb: 1.5 }}>
          Secret không thể mở lại sau khi rời màn hình này. QR chỉ chứa mã thiết bị và chữ ký thay thế, không chứa secret.
        </Alert>
        <Stack direction="row" spacing={1} sx={{ alignItems: 'center', mb: 1.5 }}>
          <KeyIcon color="primary" fontSize="small" />
          <Typography sx={{ fontWeight: 800 }}>Provisioning credential</Typography>
        </Stack>

        <Box sx={{ display: 'grid', gap: 2, gridTemplateColumns: { xs: '1fr', md: '1fr 180px' }, alignItems: 'start' }}>
          <Stack divider={<Divider />} spacing={0}>
            {rows.map((row) => (
              <Box
                key={row.label}
                sx={{
                  display: 'grid',
                  gap: 1,
                  gridTemplateColumns: { xs: '1fr', md: '140px 1fr auto' },
                  py: 1.25,
                }}
              >
                <Typography color="text.secondary" variant="caption">{row.label}</Typography>
                <Typography sx={{ fontFamily: 'monospace', overflowWrap: 'anywhere' }} variant="body2">
                  {row.value || '-'}
                </Typography>
                <Tooltip title={`Sao chep ${row.label}`}>
                  <IconButton aria-label={`Sao chep ${row.label}`} disabled={!row.value} onClick={() => copy(row.value, row.label)} size="small">
                    <ContentCopyOutlinedIcon fontSize="small" />
                  </IconButton>
                </Tooltip>
              </Box>
            ))}
          </Stack>

          <Paper elevation={0} sx={{ border: '1px solid', borderColor: 'divider', borderRadius: 2, p: 1.5, textAlign: 'center' }}>
            <Stack direction="row" spacing={1} sx={{ alignItems: 'center', justifyContent: 'center', mb: 1 }}>
              <QrCode2OutlinedIcon color="primary" fontSize="small" />
              <Typography variant="subtitle2" sx={{ fontWeight: 800 }}>Device QR</Typography>
            </Stack>
            {provisioning.qrCodeDataUri ? (
              <Box
                alt="GPS device QR code"
                component="img"
                src={provisioning.qrCodeDataUri}
                sx={{ width: 148, height: 148, display: 'block', mx: 'auto', mb: 1 }}
              />
            ) : (
              <Alert severity="warning" sx={{ mb: 1 }}>QR chua san sang.</Alert>
            )}
            <Stack direction="row" spacing={1} sx={{ justifyContent: 'center' }}>
              <Tooltip title="Sao chep QR payload">
                <IconButton disabled={!provisioning.qrPayload} onClick={() => copy(provisioning.qrPayload, 'QR payload')} size="small">
                  <ContentCopyOutlinedIcon fontSize="small" />
                </IconButton>
              </Tooltip>
              <Tooltip title="Tai QR PNG">
                <IconButton disabled={!provisioning.qrCodeDataUri} onClick={downloadQr} size="small">
                  <DownloadOutlinedIcon fontSize="small" />
                </IconButton>
              </Tooltip>
            </Stack>
          </Paper>
        </Box>
      </CardContent>
    </Card>
  )
}

function DeviceListPanel({
  devicesPage,
  filters,
  loading,
  onFilterChange,
  onFilterSubmit,
  onPageChange,
  onRowsPerPageChange,
  onResetFilters,
  onSelectDevice,
}) {
  const devices = devicesPage?.content ?? []
  const page = devicesPage?.number ?? 0
  const rowsPerPage = devicesPage?.size ?? 10
  const totalElements = devicesPage?.totalElements ?? 0

  return (
    <Card variant="outlined" sx={{ borderRadius: 2, mb: 2.5 }}>
      <CardContent>
        <Stack
          component="form"
          direction={{ xs: 'column', md: 'row' }}
          spacing={1.5}
          onSubmit={onFilterSubmit}
          sx={{ mb: 2 }}
        >
          <TextField
            fullWidth
            label="Tim theo device code / credential"
            onChange={(event) => onFilterChange('keyword', event.target.value)}
            size="small"
            value={filters.keyword}
            InputProps={{
              startAdornment: (
                <InputAdornment position="start">
                  <SearchOutlinedIcon fontSize="small" />
                </InputAdornment>
              ),
            }}
          />
          <FormControl fullWidth size="small" sx={{ minWidth: { md: 180 } }}>
            <InputLabel id="credential-status-filter-label">Credential</InputLabel>
            <Select
              label="Credential"
              labelId="credential-status-filter-label"
              onChange={(event) => onFilterChange('credentialStatus', event.target.value)}
              value={filters.credentialStatus}
            >
              {CREDENTIAL_STATUS_OPTIONS.map((status) => (
                <MenuItem key={status || 'all'} value={status}>{status || 'Tat ca credential'}</MenuItem>
              ))}
            </Select>
          </FormControl>
          <FormControl fullWidth size="small" sx={{ minWidth: { md: 180 } }}>
            <InputLabel id="tracker-state-filter-label">Tracker</InputLabel>
            <Select
              label="Tracker"
              labelId="tracker-state-filter-label"
              onChange={(event) => onFilterChange('trackerState', event.target.value)}
              value={filters.trackerState}
            >
              {TRACKER_STATE_OPTIONS.map((state) => (
                <MenuItem key={state || 'all'} value={state}>{state || 'Tat ca tracker'}</MenuItem>
              ))}
            </Select>
          </FormControl>
          <Stack direction="row" spacing={1} sx={{ justifyContent: { xs: 'stretch', md: 'flex-end' } }}>
            <Button disabled={loading} startIcon={<SearchOutlinedIcon />} type="submit" variant="contained">
              Loc
            </Button>
            <Button disabled={loading} onClick={onResetFilters} variant="outlined">
              Xoa
            </Button>
          </Stack>
        </Stack>

        <Paper elevation={0} sx={{ border: '1px solid', borderColor: 'divider', borderRadius: 2, overflow: 'hidden' }}>
          <Table size="small">
            <TableHead>
              <TableRow>
                <TableCell>Device code</TableCell>
                <TableCell>Credential ref</TableCell>
                <TableCell>Credential</TableCell>
                <TableCell>Provisioning</TableCell>
                <TableCell>Tracker</TableCell>
                <TableCell>Last seen</TableCell>
                <TableCell>Last authenticated</TableCell>
                <TableCell align="right">Thao tac</TableCell>
              </TableRow>
            </TableHead>
            <TableBody>
              {loading ? (
                <TableRow>
                  <TableCell colSpan={8} align="center" sx={{ py: 4 }}>
                    <CircularProgress size={24} />
                  </TableCell>
                </TableRow>
              ) : devices.length ? (
                devices.map((device) => (
                  <TableRow hover key={device.id || device.deviceCode}>
                    <TableCell>
                      <Typography sx={{ fontWeight: 700 }}>{device.deviceCode}</Typography>
                    </TableCell>
                    <TableCell sx={{ fontFamily: 'monospace', maxWidth: 260, overflowWrap: 'anywhere' }}>
                      {device.credentialRef}
                    </TableCell>
                    <TableCell>
                      <Chip color={statusColor(device.credentialStatus)} label={device.credentialStatus} size="small" />
                    </TableCell>
                    <TableCell>
                      <Tooltip title={device.brokerSyncError || ''}>
                        <Chip color={statusColor(device.provisioningStatus)} label={device.provisioningStatus || 'READY'} size="small" />
                      </Tooltip>
                    </TableCell>
                    <TableCell>
                      <Chip color={statusColor(device.trackerState)} label={device.trackerState} size="small" />
                    </TableCell>
                    <TableCell>{formatTime(device.lastSeenAt)}</TableCell>
                    <TableCell>{formatTime(device.lastAuthenticatedAt)}</TableCell>
                    <TableCell align="right">
                      <Button onClick={() => onSelectDevice(device)} size="small" variant="outlined">
                        Chon
                      </Button>
                    </TableCell>
                  </TableRow>
                ))
              ) : (
                <TableRow>
                  <TableCell colSpan={8} align="center" sx={{ py: 4 }}>
                    <Typography color="text.secondary">Chua co thiet bi GPS nao phu hop.</Typography>
                  </TableCell>
                </TableRow>
              )}
            </TableBody>
          </Table>
          <TablePagination
            component="div"
            count={totalElements}
            onPageChange={onPageChange}
            onRowsPerPageChange={onRowsPerPageChange}
            page={page}
            rowsPerPage={rowsPerPage}
            rowsPerPageOptions={[5, 10, 20, 50]}
          />
        </Paper>
      </CardContent>
    </Card>
  )
}

function DeviceSummary({ device }) {
  if (!device) {
    return (
      <Paper elevation={0} sx={{ border: '1px dashed', borderColor: 'divider', borderRadius: 2, p: 3, textAlign: 'center' }}>
        <GpsFixedOutlinedIcon color="disabled" sx={{ fontSize: 40, mb: 1 }} />
        <Typography color="text.secondary">Chua chon thiet bi GPS</Typography>
      </Paper>
    )
  }

  return (
    <Paper elevation={0} sx={{ border: '1px solid', borderColor: 'divider', borderRadius: 2, overflow: 'hidden' }}>
      <Table size="small">
        <TableHead>
          <TableRow>
            <TableCell>Device code</TableCell>
            <TableCell>Credential</TableCell>
            <TableCell>Provisioning</TableCell>
            <TableCell>Tracker state</TableCell>
            <TableCell>Credential state</TableCell>
            <TableCell>Last seen</TableCell>
            <TableCell>Last authenticated</TableCell>
          </TableRow>
        </TableHead>
        <TableBody>
          <TableRow>
            <TableCell>
              <Typography sx={{ fontWeight: 700 }}>{device.deviceCode}</Typography>
            </TableCell>
            <TableCell sx={{ fontFamily: 'monospace', maxWidth: 260, overflowWrap: 'anywhere' }}>
              {device.credentialRef}
            </TableCell>
            <TableCell><Chip color={statusColor(device.provisioningStatus)} label={device.provisioningStatus || 'READY'} size="small" /></TableCell>
            <TableCell><Chip color={statusColor(device.trackerState)} label={device.trackerState} size="small" /></TableCell>
            <TableCell><Chip color={statusColor(device.credentialStatus)} label={device.credentialStatus} size="small" /></TableCell>
            <TableCell>{formatTime(device.lastSeenAt)}</TableCell>
            <TableCell>{formatTime(device.lastAuthenticatedAt)}</TableCell>
          </TableRow>
        </TableBody>
      </Table>
    </Paper>
  )
}

function GpsDeviceManagementPage() {
  const [createCode, setCreateCode] = useState('')
  const [lookupCode, setLookupCode] = useState('')
  const [currentDevice, setCurrentDevice] = useState(null)
  const [provisioning, setProvisioning] = useState(null)
  const [busyAction, setBusyAction] = useState(null)
  const [loadingDevices, setLoadingDevices] = useState(false)
  const [devicesPage, setDevicesPage] = useState({
    content: [],
    number: 0,
    size: 10,
    totalElements: 0,
    totalPages: 0,
  })
  const [filters, setFilters] = useState({
    keyword: '',
    credentialStatus: '',
    trackerState: '',
  })
  const [appliedFilters, setAppliedFilters] = useState(filters)

  const selectedDeviceCode = currentDevice?.deviceCode ?? ''
  const canRotate = Boolean(selectedDeviceCode) && currentDevice?.provisioningStatus !== 'REVOKED'
  const canReveal = Boolean(selectedDeviceCode) && currentDevice?.provisioningStatus === 'READY' && !provisioning
  const canRetry = Boolean(selectedDeviceCode)
    && (currentDevice?.provisioningStatus === 'BROKER_SYNC_FAILED' || Boolean(currentDevice?.brokerSyncError))
  const canRevoke = Boolean(selectedDeviceCode) && currentDevice?.provisioningStatus !== 'REVOKED'
  const createDisabled = useMemo(() => !normalizeDeviceCode(createCode), [createCode])
  const lookupDisabled = useMemo(() => !normalizeDeviceCode(lookupCode), [lookupCode])

  const fetchDevices = useCallback(async (page = devicesPage.number, size = devicesPage.size, nextFilters = appliedFilters) => {
    setLoadingDevices(true)
    try {
      const response = await listGpsDevices({
        page,
        size,
        sort: 'createdAt,desc',
        keyword: normalizeDeviceCode(nextFilters.keyword) || undefined,
        credentialStatus: nextFilters.credentialStatus || undefined,
        trackerState: nextFilters.trackerState || undefined,
      })
      setDevicesPage(response)
    } catch (error) {
      toast.error(error.message || 'Khong the tai danh sach thiet bi GPS')
    } finally {
      setLoadingDevices(false)
    }
  }, [appliedFilters, devicesPage.number, devicesPage.size])

  useEffect(() => {
    const timer = window.setTimeout(fetchDevices, 0)
    return () => window.clearTimeout(timer)
  }, [fetchDevices])

  const syncDevice = (device) => {
    setCurrentDevice(device)
    setLookupCode(device.deviceCode ?? '')
  }

  const handleFilterChange = (field, value) => {
    setFilters((current) => ({ ...current, [field]: value }))
  }

  const handleFilterSubmit = (event) => {
    event.preventDefault()
    setAppliedFilters(filters)
    setDevicesPage((current) => ({ ...current, number: 0 }))
  }

  const handleResetFilters = () => {
    const resetFilters = { keyword: '', credentialStatus: '', trackerState: '' }
    setFilters(resetFilters)
    setAppliedFilters(resetFilters)
    setDevicesPage((current) => ({ ...current, number: 0 }))
  }

  const handlePageChange = (event, page) => {
    setDevicesPage((current) => ({ ...current, number: page }))
  }

  const handleRowsPerPageChange = (event) => {
    setDevicesPage((current) => ({
      ...current,
      number: 0,
      size: Number.parseInt(event.target.value, 10),
    }))
  }

  const handleSelectDevice = (device) => {
    syncDevice(device)
    setProvisioning(null)
  }

  const handleRegister = async (event) => {
    event.preventDefault()
    const deviceCode = normalizeDeviceCode(createCode)
    if (!deviceCode) return
    setBusyAction('register')
    try {
      const response = await registerGpsDevice(deviceCode)
      syncDevice(response.device)
      setProvisioning(response.provisioning
        ? { ...response.provisioning, deviceCode: response.device?.deviceCode }
        : null)
      setCreateCode('')
      await fetchDevices()
      toast.success(response.provisioning ? 'Đã tạo thiết bị và cấp bundle.' : 'Đã tạo thiết bị, đang đồng bộ broker.')
    } catch (error) {
      toast.error(error.message || 'Khong the tao thiet bi GPS')
    } finally {
      setBusyAction(null)
    }
  }

  const handleLookup = async (event) => {
    event.preventDefault()
    const deviceCode = normalizeDeviceCode(lookupCode)
    if (!deviceCode) return
    setBusyAction('lookup')
    try {
      const device = await getGpsDevice(deviceCode)
      syncDevice(device)
      setProvisioning(null)
      await fetchDevices()
      toast.success('Da tai thiet bi GPS')
    } catch (error) {
      toast.error(error.message || 'Khong tim thay thiet bi GPS')
    } finally {
      setBusyAction(null)
    }
  }

  const handleRotate = async () => {
    if (!selectedDeviceCode) return
    setBusyAction('rotate')
    try {
      const response = await rotateGpsDeviceCredential(selectedDeviceCode)
      syncDevice(response.device)
      setProvisioning(response.provisioning
        ? { ...response.provisioning, deviceCode: response.device?.deviceCode }
        : null)
      await fetchDevices()
      toast.success(response.provisioning ? 'Đã xoay credential.' : 'Credential mới đang đồng bộ broker.')
    } catch (error) {
      toast.error(error.message || 'Khong the xoay credential')
    } finally {
      setBusyAction(null)
    }
  }

  const handleReveal = async () => {
    if (!selectedDeviceCode) return
    setBusyAction('reveal')
    try {
      const response = await getGpsProvisioningBundle(selectedDeviceCode)
      syncDevice(response.device)
      setProvisioning({ ...response.provisioning, deviceCode: response.device?.deviceCode })
      toast.success('Bundle đã được mở. Hãy lưu cấu hình thiết bị ngay.')
    } catch (error) {
      toast.error(error.message || 'Không thể mở provisioning bundle')
    } finally {
      setBusyAction(null)
    }
  }

  const handleRetry = async () => {
    if (!selectedDeviceCode) return
    setBusyAction('retry')
    try {
      const device = await retryGpsBrokerSync(selectedDeviceCode)
      syncDevice(device)
      setProvisioning(null)
      await fetchDevices()
      toast.success('Đã đưa yêu cầu đồng bộ broker vào hàng đợi.')
    } catch (error) {
      toast.error(error.message || 'Không thể thử lại đồng bộ broker')
    } finally {
      setBusyAction(null)
    }
  }

  const handleRevoke = async () => {
    if (!selectedDeviceCode || !window.confirm(`Thu hồi thiết bị ${selectedDeviceCode}? Thiết bị sẽ không thể gửi telemetry.`)) return
    setBusyAction('revoke')
    try {
      const device = await revokeGpsDevice(selectedDeviceCode)
      syncDevice(device)
      setProvisioning(null)
      await fetchDevices()
      toast.success('Đã thu hồi thiết bị và khóa broker client.')
    } catch (error) {
      toast.error(error.message || 'Không thể thu hồi thiết bị')
    } finally {
      setBusyAction(null)
    }
  }

  return (
    <Box>
      <AppPageHeader
        title="Quan ly thiet bi GPS"
        description="Admin dang ky thiet bi vao database va lay credential/QR de cau hinh thiet bi vat ly."
        action={(
          <Stack direction="row" spacing={1} useFlexGap sx={{ flexWrap: 'wrap' }}>
            <Button disabled={!canReveal || Boolean(busyAction)} onClick={handleReveal} startIcon={<KeyIcon />} variant="contained">
              Lấy bundle một lần
            </Button>
            <Button disabled={!canRetry || Boolean(busyAction)} onClick={handleRetry} startIcon={<RefreshOutlinedIcon />} variant="outlined" color="warning">
              Thử lại broker
            </Button>
            <Button disabled={!canRotate || Boolean(busyAction)} onClick={handleRotate} startIcon={<RefreshOutlinedIcon />} variant="outlined">
              Xoay credential
            </Button>
            <Button disabled={!canRevoke || Boolean(busyAction)} onClick={handleRevoke} startIcon={<LockOutlinedIcon />} color="error">
              Thu hồi
            </Button>
          </Stack>
        )}
      />

      <DeviceListPanel
        devicesPage={devicesPage}
        filters={filters}
        loading={loadingDevices}
        onFilterChange={handleFilterChange}
        onFilterSubmit={handleFilterSubmit}
        onPageChange={handlePageChange}
        onResetFilters={handleResetFilters}
        onRowsPerPageChange={handleRowsPerPageChange}
        onSelectDevice={handleSelectDevice}
      />

      <Box sx={{ display: 'grid', gap: 2.5, gridTemplateColumns: { xs: '1fr', lg: 'minmax(360px, 440px) 1fr' } }}>
        <Stack spacing={2.5}>
          <Card component="form" onSubmit={handleRegister} variant="outlined" sx={{ borderRadius: 2 }}>
            <CardContent>
              <Stack direction="row" spacing={1} sx={{ alignItems: 'center', mb: 2 }}>
                <AddCircleOutlineIcon color="primary" fontSize="small" />
                <Typography sx={{ fontWeight: 800 }}>Tao thiet bi</Typography>
              </Stack>
              <Stack spacing={2}>
                <TextField
                  autoComplete="off"
                  fullWidth
                  label="Device code"
                  onChange={(event) => setCreateCode(event.target.value)}
                  placeholder="VTK-GPS-001"
                  size="small"
                  value={createCode}
                  InputProps={{
                    startAdornment: (
                      <InputAdornment position="start">
                        <GpsFixedOutlinedIcon fontSize="small" />
                      </InputAdornment>
                    ),
                  }}
                />
                <Button disabled={createDisabled || busyAction === 'register'} type="submit" variant="contained">
                  Tạo thiết bị
                </Button>
              </Stack>
            </CardContent>
          </Card>

          <Card component="form" onSubmit={handleLookup} variant="outlined" sx={{ borderRadius: 2 }}>
            <CardContent>
              <Stack direction="row" spacing={1} sx={{ alignItems: 'center', mb: 2 }}>
                <SearchOutlinedIcon color="primary" fontSize="small" />
                <Typography sx={{ fontWeight: 800 }}>Tra cuu thiet bi</Typography>
              </Stack>
              <Stack spacing={2}>
                <TextField
                  autoComplete="off"
                  fullWidth
                  label="Device code"
                  onChange={(event) => setLookupCode(event.target.value)}
                  placeholder="VTK-GPS-001"
                  size="small"
                  value={lookupCode}
                />
                <Button disabled={lookupDisabled || busyAction === 'lookup'} type="submit" variant="outlined">
                  Tai thiet bi
                </Button>
              </Stack>
            </CardContent>
          </Card>
        </Stack>

        <Stack spacing={2.5}>
          <DeviceSummary device={currentDevice} />
          <ProvisioningPanel provisioning={provisioning} />
        </Stack>
      </Box>
    </Box>
  )
}

export default GpsDeviceManagementPage
