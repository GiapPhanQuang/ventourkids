import { useMemo, useState } from 'react'
import {
  Alert,
  Box,
  Button,
  Card,
  CardContent,
  Chip,
  Divider,
  FormControlLabel,
  IconButton,
  InputAdornment,
  MenuItem,
  Paper,
  Stack,
  Switch,
  Table,
  TableBody,
  TableCell,
  TableHead,
  TableRow,
  TextField,
  Tooltip,
  Typography,
} from '@mui/material'
import AddCircleOutlineIcon from '@mui/icons-material/AddCircleOutlineOutlined'
import AssignmentOutlinedIcon from '@mui/icons-material/AssignmentOutlined'
import ContentCopyOutlinedIcon from '@mui/icons-material/ContentCopyOutlined'
import GpsFixedOutlinedIcon from '@mui/icons-material/GpsFixedOutlined'
import KeyIcon from '@mui/icons-material/Key'
import RefreshOutlinedIcon from '@mui/icons-material/RefreshOutlined'
import SearchOutlinedIcon from '@mui/icons-material/SearchOutlined'
import { toast } from 'sonner'

import AppPageHeader from '../../../shared/components/AppPageHeader'
import {
  assignGpsDevice,
  getGpsDevice,
  registerGpsDevice,
  rotateGpsDeviceCredential,
} from '../api/gpsDeviceAdminApi'

const TARGET_TYPES = [
  { value: 'VEHICLE', label: 'Xe' },
  { value: 'GROUP', label: 'Nhóm' },
  { value: 'SELECTED_STUDENT', label: 'Học sinh được chọn' },
]

function statusColor(status) {
  if (status === 'ACTIVE') return 'success'
  if (status === 'UNASSIGNED') return 'default'
  if (['REVOKED', 'EXPIRED', 'OFFLINE'].includes(status)) return 'error'
  if (['ROTATED', 'STALE', 'LOW_BATTERY'].includes(status)) return 'warning'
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
      toast.success(`Đã sao chép ${label}`)
    } catch {
      toast.error('Không thể sao chép')
    }
  }

  if (!provisioning) {
    return (
      <Alert severity="info" variant="outlined">
        Secret thiết bị sẽ xuất hiện sau khi tạo hoặc xoay credential.
      </Alert>
    )
  }

  const rows = [
    { label: 'Credential ref', value: provisioning.credentialRef },
    { label: 'Secret', value: provisioning.secret },
    { label: 'MQTT topic', value: provisioning.mqttTopic },
  ]

  return (
    <Card variant="outlined" sx={{ borderRadius: 2 }}>
      <CardContent>
        <Stack direction="row" spacing={1} alignItems="center" sx={{ mb: 1.5 }}>
          <KeyIcon color="primary" fontSize="small" />
          <Typography fontWeight={800}>Provisioning credential</Typography>
        </Stack>
        <Stack divider={<Divider />} spacing={0}>
          {rows.map((row) => (
            <Box key={row.label} sx={{ display: 'grid', gap: 1, gridTemplateColumns: { xs: '1fr', md: '140px 1fr auto' }, py: 1.25 }}>
              <Typography color="text.secondary" variant="caption">{row.label}</Typography>
              <Typography sx={{ fontFamily: 'monospace', overflowWrap: 'anywhere' }} variant="body2">{row.value}</Typography>
              <Tooltip title={`Sao chép ${row.label}`}>
                <IconButton aria-label={`Sao chép ${row.label}`} onClick={() => copy(row.value, row.label)} size="small">
                  <ContentCopyOutlinedIcon fontSize="small" />
                </IconButton>
              </Tooltip>
            </Box>
          ))}
        </Stack>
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
    <Paper elevation={0} sx={{ border: '1px solid', borderColor: 'divider', borderRadius: 2, overflow: 'hidden' }}>
      <Table size="small">
        <TableHead>
          <TableRow>
            <TableCell>Device code</TableCell>
            <TableCell>Credential</TableCell>
            <TableCell>Tracker state</TableCell>
            <TableCell>Credential state</TableCell>
            <TableCell>Last seen</TableCell>
            <TableCell>Last authenticated</TableCell>
          </TableRow>
        </TableHead>
        <TableBody>
          <TableRow>
            <TableCell>
              <Typography fontWeight={700}>{device.deviceCode}</Typography>
            </TableCell>
            <TableCell sx={{ fontFamily: 'monospace', maxWidth: 260, overflowWrap: 'anywhere' }}>{device.credentialRef}</TableCell>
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
  const [assignment, setAssignment] = useState(null)
  const [busyAction, setBusyAction] = useState(null)
  const [assignmentForm, setAssignmentForm] = useState({
    deviceCode: '',
    targetType: 'VEHICLE',
    targetId: '',
    operationPlanId: '',
    selectedTrackerReason: '',
    schoolConfirmedAuthorization: false,
  })

  const selectedDeviceCode = currentDevice?.deviceCode ?? ''
  const canRotate = Boolean(selectedDeviceCode)
  const assignmentNeedsReason = assignmentForm.targetType === 'SELECTED_STUDENT'

  const createDisabled = useMemo(() => !normalizeDeviceCode(createCode), [createCode])
  const lookupDisabled = useMemo(() => !normalizeDeviceCode(lookupCode), [lookupCode])

  const syncDevice = (device) => {
    setCurrentDevice(device)
    setLookupCode(device.deviceCode ?? '')
    setAssignmentForm((current) => ({ ...current, deviceCode: device.deviceCode ?? current.deviceCode }))
  }

  const handleRegister = async (event) => {
    event.preventDefault()
    const deviceCode = normalizeDeviceCode(createCode)
    if (!deviceCode) return
    setBusyAction('register')
    try {
      const response = await registerGpsDevice(deviceCode)
      syncDevice(response.device)
      setProvisioning(response.provisioning)
      setCreateCode('')
      toast.success('Đã tạo thiết bị GPS')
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
      toast.success('Đã tải thiết bị GPS')
    } catch (error) {
      toast.error(error.message || 'Không tìm thấy thiết bị GPS')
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
      setProvisioning(response.provisioning)
      toast.success('Đã xoay credential thiết bị')
    } catch (error) {
      toast.error(error.message || 'Không thể xoay credential')
    } finally {
      setBusyAction(null)
    }
  }

  const handleAssign = async (event) => {
    event.preventDefault()
    setBusyAction('assign')
    try {
      const payload = {
        deviceCode: normalizeDeviceCode(assignmentForm.deviceCode),
        targetType: assignmentForm.targetType,
        targetId: assignmentForm.targetId.trim(),
        operationPlanId: assignmentForm.operationPlanId.trim(),
        selectedTrackerReason: assignmentForm.selectedTrackerReason.trim() || null,
        schoolConfirmedAuthorization: Boolean(assignmentForm.schoolConfirmedAuthorization),
      }
      const response = await assignGpsDevice(payload)
      setAssignment(response)
      toast.success('Đã gán thiết bị GPS')
    } catch (error) {
      toast.error(error.message || 'Không thể gán thiết bị GPS')
    } finally {
      setBusyAction(null)
    }
  }

  return (
    <Box>
      <AppPageHeader
        title="Quản lý thiết bị GPS"
        description="Đăng ký, tra cứu, xoay credential và gán thiết bị GPS cho kế hoạch vận hành."
        action={
          <Button
            disabled={!canRotate || busyAction === 'rotate'}
            onClick={handleRotate}
            startIcon={<RefreshOutlinedIcon />}
            variant="outlined"
          >
            Xoay credential
          </Button>
        }
      />

      <Box sx={{ display: 'grid', gap: 2.5, gridTemplateColumns: { xs: '1fr', lg: 'minmax(360px, 440px) 1fr' } }}>
        <Stack spacing={2.5}>
          <Card component="form" onSubmit={handleRegister} variant="outlined" sx={{ borderRadius: 2 }}>
            <CardContent>
              <Stack direction="row" spacing={1} alignItems="center" sx={{ mb: 2 }}>
                <AddCircleOutlineIcon color="primary" fontSize="small" />
                <Typography fontWeight={800}>Tạo thiết bị</Typography>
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
                  Tạo và sinh secret
                </Button>
              </Stack>
            </CardContent>
          </Card>

          <Card component="form" onSubmit={handleLookup} variant="outlined" sx={{ borderRadius: 2 }}>
            <CardContent>
              <Stack direction="row" spacing={1} alignItems="center" sx={{ mb: 2 }}>
                <SearchOutlinedIcon color="primary" fontSize="small" />
                <Typography fontWeight={800}>Tra cứu thiết bị</Typography>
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
                  Tải thiết bị
                </Button>
              </Stack>
            </CardContent>
          </Card>

          <ProvisioningPanel provisioning={provisioning} />
        </Stack>

        <Stack spacing={2.5}>
          <DeviceSummary device={currentDevice} />

          <Card component="form" onSubmit={handleAssign} variant="outlined" sx={{ borderRadius: 2 }}>
            <CardContent>
              <Stack direction="row" spacing={1} alignItems="center" sx={{ mb: 2 }}>
                <AssignmentOutlinedIcon color="primary" fontSize="small" />
                <Typography fontWeight={800}>Gán thiết bị</Typography>
              </Stack>
              <Box sx={{ display: 'grid', gap: 2, gridTemplateColumns: { xs: '1fr', md: '1fr 1fr' } }}>
                <TextField
                  fullWidth
                  label="Device code"
                  onChange={(event) => setAssignmentForm((current) => ({ ...current, deviceCode: event.target.value }))}
                  required
                  size="small"
                  value={assignmentForm.deviceCode}
                />
                <TextField
                  fullWidth
                  label="Target type"
                  onChange={(event) => setAssignmentForm((current) => ({ ...current, targetType: event.target.value }))}
                  required
                  select
                  size="small"
                  value={assignmentForm.targetType}
                >
                  {TARGET_TYPES.map((option) => (
                    <MenuItem key={option.value} value={option.value}>{option.label}</MenuItem>
                  ))}
                </TextField>
                <TextField
                  fullWidth
                  label="Target ID"
                  onChange={(event) => setAssignmentForm((current) => ({ ...current, targetId: event.target.value }))}
                  required
                  size="small"
                  value={assignmentForm.targetId}
                />
                <TextField
                  fullWidth
                  label="Operation plan ID"
                  onChange={(event) => setAssignmentForm((current) => ({ ...current, operationPlanId: event.target.value }))}
                  required
                  size="small"
                  value={assignmentForm.operationPlanId}
                />
                <TextField
                  fullWidth
                  label="Lý do theo dõi học sinh"
                  onChange={(event) => setAssignmentForm((current) => ({ ...current, selectedTrackerReason: event.target.value }))}
                  required={assignmentNeedsReason}
                  size="small"
                  sx={{ gridColumn: { xs: 'auto', md: '1 / span 2' } }}
                  value={assignmentForm.selectedTrackerReason}
                />
                <FormControlLabel
                  control={
                    <Switch
                      checked={assignmentForm.schoolConfirmedAuthorization}
                      onChange={(event) => setAssignmentForm((current) => ({ ...current, schoolConfirmedAuthorization: event.target.checked }))}
                    />
                  }
                  label="Nhà trường đã xác nhận"
                  sx={{ gridColumn: { xs: 'auto', md: '1 / span 2' } }}
                />
              </Box>
              <Stack direction="row" justifyContent="flex-end" sx={{ mt: 2 }}>
                <Button disabled={busyAction === 'assign'} type="submit" variant="contained">
                  Gán thiết bị
                </Button>
              </Stack>
            </CardContent>
          </Card>

          {assignment && (
            <Alert severity="success" variant="outlined">
              Assignment {assignment.id} đang active cho {assignment.targetType}.
            </Alert>
          )}
        </Stack>
      </Box>
    </Box>
  )
}

export default GpsDeviceManagementPage
