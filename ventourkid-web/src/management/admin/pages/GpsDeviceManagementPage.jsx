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
  Dialog,
  DialogContent,
  DialogTitle,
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
const DEVICE_STATUS_OPTIONS = ['', 'AVAILABLE', 'IN_USE']

const STATUS_LABELS = {
  ACTIVE: 'Đang hiệu lực',
  ROTATED: 'Đã xoay',
  REVOKED: 'Đã thu hồi',
  EXPIRED: 'Hết hạn',
  READY: 'Sẵn sàng',
  PROVISIONING: 'Đang cấp phát',
  BROKER_SYNC_FAILED: 'Lỗi đồng bộ broker',
  AVAILABLE: 'Sẵn sàng gán',
  IN_USE: 'Đang dùng',
  UNASSIGNED: 'Chưa gán',
  STALE: 'Lỗi thời',
  OFFLINE: 'Ngoại tuyến',
  ONLINE: 'Trực tuyến',
  LOW_BATTERY: 'Pin yếu',
  REPLACED: 'Đã thay',
  LAST_KNOWN: 'Vị trí cuối',
  UNKNOWN: 'Chưa rõ',
}

function statusLabel(status) {
  if (!status) return '—'
  return STATUS_LABELS[status] || status
}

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
  return String(value ?? '').trim()
}

function normalizeDevicesPage(response, fallbackSize = 10) {
  const page = response?.page ?? {}
  return {
    content: Array.isArray(response?.content) ? response.content : [],
    number: response?.number ?? page.number ?? 0,
    size: response?.size ?? page.size ?? fallbackSize,
    totalElements: response?.totalElements ?? page.totalElements ?? 0,
    totalPages: response?.totalPages ?? page.totalPages ?? 0,
  }
}

function deviceTrackerStatus(device) {
  return device?.trackerState || device?.deviceStatus || device?.signalStatus || ''
}

function ProvisioningPanel({ provisioning }) {
  const copy = async (value, label) => {
    try {
      await navigator.clipboard.writeText(value)
      toast.success(`Đã sao chép ${label}`)
    } catch {
      toast.error('Không thể sao chép')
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

  const downloadEmulatorQr = () => {
    if (!provisioning?.emulatorQrCodeDataUri) return
    const link = document.createElement('a')
    link.href = provisioning.emulatorQrCodeDataUri
    link.download = `${provisioning.deviceCode || 'gps-device'}-gpsemulator-config-qr.png`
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
    { label: 'Mã chứng thực', value: provisioning.credentialRef },
    { label: 'Mã bí mật HMAC', value: provisioning.secret },
    { label: 'Máy chủ MQTT', value: provisioning.mqttBrokerUrl },
    { label: 'Mã client MQTT', value: provisioning.mqttClientId },
    { label: 'Tên đăng nhập MQTT', value: provisioning.mqttUsername },
    { label: 'Mật khẩu MQTT', value: provisioning.mqttPassword },
    { label: 'Chủ đề MQTT', value: provisioning.mqttTopic },
    { label: 'Điểm HTTPS', value: provisioning.httpsEndpoint },
    { label: 'Nội dung QR', value: provisioning.qrPayload },
  ]

  return (
    <Card variant="outlined" sx={{ borderRadius: 2 }}>
      <CardContent>
        <Alert severity="warning" sx={{ mb: 1.5 }}>
          QR thiết bị chỉ dùng để nhận diện/thay thiết bị. QR “Nạp GPSEmulator” là QR riêng, chứa chứng thực để nạp nhanh — chỉ quét trên điện thoại được cấp quyền và không chia sẻ ảnh QR.
        </Alert>
        <Stack direction="row" spacing={1} sx={{ alignItems: 'center', mb: 1.5 }}>
          <KeyIcon color="primary" fontSize="small" />
          <Typography sx={{ fontWeight: 800 }}>Thông tin cấp phát</Typography>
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
                <Tooltip title={`Sao chép ${row.label}`}>
                  <IconButton aria-label={`Sao chép ${row.label}`} disabled={!row.value} onClick={() => copy(row.value, row.label)} size="small">
                    <ContentCopyOutlinedIcon fontSize="small" />
                  </IconButton>
                </Tooltip>
              </Box>
            ))}
          </Stack>

          <Stack spacing={2}>
            <Paper elevation={0} sx={{ border: '1px solid', borderColor: 'divider', borderRadius: 2, p: 1.5, textAlign: 'center' }}>
              <Stack direction="row" spacing={1} sx={{ alignItems: 'center', justifyContent: 'center', mb: 1 }}>
                <QrCode2OutlinedIcon color="primary" fontSize="small" />
                <Typography variant="subtitle2" sx={{ fontWeight: 800 }}>Mã QR thiết bị</Typography>
              </Stack>
              {provisioning.qrCodeDataUri ? (
                <Box alt="GPS device QR code" component="img" src={provisioning.qrCodeDataUri} sx={{ width: 148, height: 148, display: 'block', mx: 'auto', mb: 1 }} />
              ) : <Alert severity="warning" sx={{ mb: 1 }}>QR chưa sẵn sàng.</Alert>}
              <Stack direction="row" spacing={1} sx={{ justifyContent: 'center' }}>
                <Tooltip title="Sao chép nội dung QR"><IconButton disabled={!provisioning.qrPayload} onClick={() => copy(provisioning.qrPayload, 'nội dung QR')} size="small"><ContentCopyOutlinedIcon fontSize="small" /></IconButton></Tooltip>
                <Tooltip title="Tải QR PNG"><IconButton disabled={!provisioning.qrCodeDataUri} onClick={downloadQr} size="small"><DownloadOutlinedIcon fontSize="small" /></IconButton></Tooltip>
              </Stack>
            </Paper>
            <Paper elevation={0} sx={{ border: '1px solid', borderColor: 'warning.light', bgcolor: 'rgba(245, 158, 11, 0.08)', borderRadius: 2, p: 1.5, textAlign: 'center' }}>
              <Stack direction="row" spacing={1} sx={{ alignItems: 'center', justifyContent: 'center', mb: 1 }}>
                <QrCode2OutlinedIcon color="warning" fontSize="small" />
                <Typography variant="subtitle2" sx={{ fontWeight: 800 }}>Nạp GPSEmulator</Typography>
              </Stack>
              {provisioning.emulatorQrCodeDataUri ? (
                <Box alt="GPS emulator provisioning QR code" component="img" src={provisioning.emulatorQrCodeDataUri} sx={{ width: 148, height: 148, display: 'block', mx: 'auto', mb: 1 }} />
              ) : <Alert severity="warning" sx={{ mb: 1 }}>QR cấu hình chưa sẵn sàng.</Alert>}
              <Typography color="text.secondary" variant="caption" sx={{ display: 'block', mb: 1 }}>Quét trong GPSEmulator để tạo profile và chọn thiết bị tự động.</Typography>
              <Stack direction="row" spacing={1} sx={{ justifyContent: 'center' }}>
                <Tooltip title="Sao chép QR cấu hình"><IconButton disabled={!provisioning.emulatorQrPayload} onClick={() => copy(provisioning.emulatorQrPayload, 'QR cấu hình GPSEmulator')} size="small"><ContentCopyOutlinedIcon fontSize="small" /></IconButton></Tooltip>
                <Tooltip title="Tải QR cấu hình PNG"><IconButton disabled={!provisioning.emulatorQrCodeDataUri} onClick={downloadEmulatorQr} size="small"><DownloadOutlinedIcon fontSize="small" /></IconButton></Tooltip>
              </Stack>
            </Paper>
          </Stack>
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
  onReveal,
  onRetry,
  onRotate,
  onRevoke,
  busyAction,
  selectedDeviceCode,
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
            label="Tìm theo mã thiết bị / chứng thực"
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
            <InputLabel id="credential-status-filter-label">Chứng thực</InputLabel>
            <Select
              label="Chứng thực"
              labelId="credential-status-filter-label"
              onChange={(event) => onFilterChange('credentialStatus', event.target.value)}
              value={filters.credentialStatus}
            >
              {CREDENTIAL_STATUS_OPTIONS.map((status) => (
                <MenuItem key={status || 'all'} value={status}>{status ? statusLabel(status) : 'Tất cả chứng thực'}</MenuItem>
              ))}
            </Select>
          </FormControl>
          <FormControl fullWidth size="small" sx={{ minWidth: { md: 180 } }}>
            <InputLabel id="device-status-filter-label">Trạng thái TB</InputLabel>
            <Select
              label="Trạng thái TB"
              labelId="device-status-filter-label"
              onChange={(event) => onFilterChange('deviceStatus', event.target.value)}
              value={filters.deviceStatus}
            >
              {DEVICE_STATUS_OPTIONS.map((state) => (
                <MenuItem key={state || 'all'} value={state}>{state ? statusLabel(state) : 'Tất cả trạng thái'}</MenuItem>
              ))}
            </Select>
          </FormControl>
          <Stack direction="row" spacing={1} sx={{ justifyContent: { xs: 'stretch', md: 'flex-end' } }}>
            <Button disabled={loading} startIcon={<SearchOutlinedIcon />} type="submit" variant="contained">
              Lọc
            </Button>
            <Button disabled={loading} onClick={onResetFilters} variant="outlined">
              Xóa
            </Button>
          </Stack>
        </Stack>

        <Paper elevation={0} sx={{ border: '1px solid', borderColor: 'divider', borderRadius: 2, overflow: 'hidden' }}>
          <Table size="small">
            <TableHead>
              <TableRow>
                <TableCell>Mã thiết bị</TableCell>
                <TableCell>Mã chứng thực</TableCell>
                <TableCell>Chứng thực</TableCell>
                <TableCell>Cấp phát</TableCell>
                <TableCell>Trạng thái TB</TableCell>
                <TableCell>Lần thấy gần nhất</TableCell>
                <TableCell>Lần xác thực gần nhất</TableCell>
                <TableCell align="right">Thao tác</TableCell>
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
                  <TableRow
                    hover
                    key={String(device.deviceCode || device.id)}
                    selected={normalizeDeviceCode(device.deviceCode) === selectedDeviceCode}
                  >
                    <TableCell>
                      <Typography sx={{ fontWeight: 700 }}>{device.deviceCode}</Typography>
                    </TableCell>
                    <TableCell sx={{ fontFamily: 'monospace', maxWidth: 260, overflowWrap: 'anywhere' }}>
                      {device.credentialRef}
                    </TableCell>
                    <TableCell>
                      <Chip color={statusColor(device.credentialStatus)} label={statusLabel(device.credentialStatus)} size="small" />
                    </TableCell>
                    <TableCell>
                      <Tooltip title={device.brokerSyncError || ''}>
                        <Chip color={statusColor(device.provisioningStatus)} label={statusLabel(device.provisioningStatus || 'READY')} size="small" />
                      </Tooltip>
                    </TableCell>
                    <TableCell>
                      <Chip color={statusColor(deviceTrackerStatus(device))} label={statusLabel(deviceTrackerStatus(device))} size="small" />
                    </TableCell>
                    <TableCell>{formatTime(device.lastSeenAt)}</TableCell>
                    <TableCell>{formatTime(device.lastAuthenticatedAt)}</TableCell>
                    <TableCell align="right">
                      <Stack direction="row" spacing={0.25} sx={{ justifyContent: 'flex-end', whiteSpace: 'nowrap' }}>
                        <Tooltip title={device.provisioningStatus === 'READY' ? 'Lấy bundle và QR' : 'Bundle chỉ có khi thiết bị đã sẵn sàng'}>
                          <span><IconButton aria-label={`Lấy bundle cho ${device.deviceCode}`} color="primary" disabled={Boolean(busyAction) || device.provisioningStatus !== 'READY'} onClick={() => onReveal(device)} size="small"><KeyIcon fontSize="small" /></IconButton></span>
                        </Tooltip>
                        <Tooltip title={device.provisioningStatus === 'BROKER_SYNC_FAILED' || device.brokerSyncError ? 'Thử lại đồng bộ broker' : 'Broker không có lỗi cần thử lại'}>
                          <span><IconButton aria-label={`Thử lại broker cho ${device.deviceCode}`} color="warning" disabled={Boolean(busyAction) || !(device.provisioningStatus === 'BROKER_SYNC_FAILED' || device.brokerSyncError)} onClick={() => onRetry(device)} size="small"><RefreshOutlinedIcon fontSize="small" /></IconButton></span>
                        </Tooltip>
                        <Tooltip title="Xoay chứng thực">
                          <span><IconButton aria-label={`Xoay chứng thực cho ${device.deviceCode}`} disabled={Boolean(busyAction) || device.provisioningStatus === 'REVOKED'} onClick={() => onRotate(device)} size="small"><RefreshOutlinedIcon fontSize="small" /></IconButton></span>
                        </Tooltip>
                        <Tooltip title="Thu hồi thiết bị">
                          <span><IconButton aria-label={`Thu hồi ${device.deviceCode}`} color="error" disabled={Boolean(busyAction) || device.provisioningStatus === 'REVOKED'} onClick={() => onRevoke(device)} size="small"><LockOutlinedIcon fontSize="small" /></IconButton></span>
                        </Tooltip>
                      <Button onClick={() => onSelectDevice(device)} size="small" sx={{ display: 'none' }} variant="outlined">
                        Chọn
                      </Button>
                      </Stack>
                    </TableCell>
                  </TableRow>
                ))
              ) : (
                <TableRow>
                  <TableCell colSpan={8} align="center" sx={{ py: 4 }}>
                    <Typography color="text.secondary">Chưa có thiết bị GPS nào phù hợp.</Typography>
                  </TableCell>
                </TableRow>
              )}
            </TableBody>
          </Table>
          <TablePagination
            component="div"
            count={totalElements}
            labelDisplayedRows={({ from, to, count }) =>
              `${from}–${to} / ${count !== -1 ? count : `hơn ${to}`}`
            }
            labelRowsPerPage="Số dòng mỗi trang"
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
        <Typography color="text.secondary">Chưa chọn thiết bị GPS</Typography>
      </Paper>
    )
  }

  return (
    <Paper key={device.deviceCode || device.id} elevation={0} sx={{ border: '1px solid', borderColor: 'divider', borderRadius: 2, overflow: 'hidden' }}>
      <Table size="small">
        <TableHead>
          <TableRow>
            <TableCell>Mã thiết bị</TableCell>
            <TableCell>Mã chứng thực</TableCell>
            <TableCell>Cấp phát</TableCell>
            <TableCell>Trạng thái TB</TableCell>
            <TableCell>Chứng thực</TableCell>
            <TableCell>Lần thấy gần nhất</TableCell>
            <TableCell>Lần xác thực gần nhất</TableCell>
          </TableRow>
        </TableHead>
        <TableBody>
          <TableRow key={device.deviceCode || device.id}>
            <TableCell>
              <Typography sx={{ fontWeight: 700 }}>{device.deviceCode || '—'}</Typography>
            </TableCell>
            <TableCell sx={{ fontFamily: 'monospace', maxWidth: 260, overflowWrap: 'anywhere' }}>
              {device.credentialRef}
            </TableCell>
            <TableCell><Chip color={statusColor(device.provisioningStatus)} label={statusLabel(device.provisioningStatus || 'READY')} size="small" /></TableCell>
            <TableCell><Chip color={statusColor(deviceTrackerStatus(device))} label={statusLabel(deviceTrackerStatus(device))} size="small" /></TableCell>
            <TableCell><Chip color={statusColor(device.credentialStatus)} label={statusLabel(device.credentialStatus)} size="small" /></TableCell>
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
  const [isProvisioningDialogOpen, setProvisioningDialogOpen] = useState(false)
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
    deviceStatus: '',
  })
  const [appliedFilters, setAppliedFilters] = useState(filters)

  const selectedDeviceCode = normalizeDeviceCode(currentDevice?.deviceCode)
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
        deviceStatus: nextFilters.deviceStatus || undefined,
      })
      setDevicesPage(normalizeDevicesPage(response, size))
    } catch (error) {
      toast.error(error.message || 'Không thể tải danh sách thiết bị GPS')
    } finally {
      setLoadingDevices(false)
    }
  }, [appliedFilters, devicesPage.number, devicesPage.size])

  useEffect(() => {
    const timer = window.setTimeout(fetchDevices, 0)
    return () => window.clearTimeout(timer)
  }, [fetchDevices])

  const syncDevice = (device) => {
    const deviceCode = normalizeDeviceCode(device?.deviceCode)
    setCurrentDevice(device ? { ...device, deviceCode } : null)
    setLookupCode(deviceCode)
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
    const resetFilters = { keyword: '', credentialStatus: '', deviceStatus: '' }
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
      setProvisioningDialogOpen(Boolean(response.provisioning))
      setCreateCode('')
      await fetchDevices()
      toast.success(response.provisioning ? 'Đã tạo thiết bị và cấp bundle.' : 'Đã tạo thiết bị, đang đồng bộ broker.')
    } catch (error) {
      toast.error(error.message || 'Không thể tạo thiết bị GPS')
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
      toast.success('Đã tải thiết bị GPS')
    } catch (error) {
      toast.error(error.message || 'Không tìm thấy thiết bị GPS')
    } finally {
      setBusyAction(null)
    }
  }

  const handleRotate = async (device = currentDevice) => {
    const deviceCode = normalizeDeviceCode(device?.deviceCode)
    if (!deviceCode || !window.confirm(`Xoay chứng thực của ${deviceCode}? Cấu hình cũ sẽ không còn dùng được.`)) return
    syncDevice(device)
    setBusyAction('rotate')
    try {
      const response = await rotateGpsDeviceCredential(deviceCode)
      syncDevice(response.device)
      setProvisioning(response.provisioning
        ? { ...response.provisioning, deviceCode: response.device?.deviceCode }
        : null)
      setProvisioningDialogOpen(Boolean(response.provisioning))
      await fetchDevices()
      toast.success(response.provisioning ? 'Đã xoay chứng thực.' : 'Chứng thực mới đang đồng bộ broker.')
    } catch (error) {
      toast.error(error.message || 'Không thể xoay chứng thực')
    } finally {
      setBusyAction(null)
    }
  }

  const handleReveal = async (device = currentDevice) => {
    const deviceCode = normalizeDeviceCode(device?.deviceCode)
    if (!deviceCode) return
    syncDevice(device)
    setBusyAction('reveal')
    try {
      const response = await getGpsProvisioningBundle(deviceCode)
      syncDevice(response.device)
      setProvisioning({ ...response.provisioning, deviceCode: response.device?.deviceCode })
      setProvisioningDialogOpen(true)
      toast.success('Bundle đã được mở. Hãy lưu cấu hình thiết bị ngay.')
    } catch (error) {
      toast.error(error.message || 'Không thể mở bundle cấu hình')
    } finally {
      setBusyAction(null)
    }
  }

  const handleRetry = async (device = currentDevice) => {
    const deviceCode = normalizeDeviceCode(device?.deviceCode)
    if (!deviceCode) return
    syncDevice(device)
    setBusyAction('retry')
    try {
      const updatedDevice = await retryGpsBrokerSync(deviceCode)
      syncDevice(updatedDevice)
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

  const handleRevokeDevice = async (device) => {
    const deviceCode = normalizeDeviceCode(device?.deviceCode)
    if (!deviceCode || !window.confirm(`Thu hồi thiết bị ${deviceCode}? Thiết bị sẽ không thể gửi telemetry.`)) return
    syncDevice(device)
    setBusyAction('revoke')
    try {
      const updatedDevice = await revokeGpsDevice(deviceCode)
      syncDevice(updatedDevice)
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
        title="Quản lý thiết bị GPS"
        description="Đăng ký thiết bị vào hệ thống và lấy chứng thực/QR để cấu hình thiết bị vật lý."
        action={(
          <Stack direction="row" spacing={1} useFlexGap sx={{ display: 'none' }}>
            <Button disabled={!canReveal || Boolean(busyAction)} onClick={handleReveal} startIcon={<KeyIcon />} variant="contained">
              Lấy bundle một lần
            </Button>
            <Button disabled={!canRetry || Boolean(busyAction)} onClick={handleRetry} startIcon={<RefreshOutlinedIcon />} variant="outlined" color="warning">
              Thử lại broker
            </Button>
            <Button disabled={!canRotate || Boolean(busyAction)} onClick={handleRotate} startIcon={<RefreshOutlinedIcon />} variant="outlined">
              Xoay chứng thực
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
        onReveal={handleReveal}
        onRetry={handleRetry}
        onRotate={handleRotate}
        onRevoke={handleRevokeDevice}
        busyAction={busyAction}
        selectedDeviceCode={selectedDeviceCode}
      />

      <Dialog
        fullWidth
        maxWidth="md"
        onClose={() => setProvisioningDialogOpen(false)}
        open={isProvisioningDialogOpen}
      >
        <DialogTitle sx={{ fontWeight: 800 }}>
          Bundle cấp phát {provisioning?.deviceCode ? `– ${provisioning.deviceCode}` : ''}
        </DialogTitle>
        <DialogContent dividers>
          <ProvisioningPanel provisioning={provisioning} />
        </DialogContent>
      </Dialog>

      <Box sx={{ display: 'grid', gap: 2.5, gridTemplateColumns: { xs: '1fr', lg: 'minmax(360px, 440px) 1fr' } }}>
        <Stack spacing={2.5}>
          <Card component="form" onSubmit={handleRegister} variant="outlined" sx={{ borderRadius: 2 }}>
            <CardContent>
              <Stack direction="row" spacing={1} sx={{ alignItems: 'center', mb: 2 }}>
                <AddCircleOutlineIcon color="primary" fontSize="small" />
                <Typography sx={{ fontWeight: 800 }}>Tạo thiết bị</Typography>
              </Stack>
              <Stack spacing={2}>
                <TextField
                  autoComplete="off"
                  fullWidth
                  label="Mã thiết bị"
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
                <Typography sx={{ fontWeight: 800 }}>Tra cứu thiết bị</Typography>
              </Stack>
              <Stack spacing={2}>
                <TextField
                  autoComplete="off"
                  fullWidth
                  label="Mã thiết bị"
                  onChange={(event) => setLookupCode(event.target.value)}
                  placeholder="VTK-GPS-001"
                  size="small"
                  value={lookupCode}
                />
                <Button disabled={lookupDisabled || busyAction === 'lookup'} type="submit" variant="outlined">
                  Tải thiết bị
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
