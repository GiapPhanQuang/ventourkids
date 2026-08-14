import { useState } from 'react'
import {
  Alert,
  Box,
  Button,
  Card,
  CardContent,
  FormControlLabel,
  MenuItem,
  Stack,
  Switch,
  TextField,
  Typography,
} from '@mui/material'
import AssignmentOutlinedIcon from '@mui/icons-material/AssignmentOutlined'
import { toast } from 'sonner'

import AppPageHeader from '../../../shared/components/AppPageHeader'
import { assignGpsDevice } from '../api/gpsDeviceAdminApi'

const TARGET_TYPES = [
  { value: 'VEHICLE', label: 'Xe' },
  { value: 'SELECTED_STUDENT', label: 'Học sinh được chọn' },
]

function GpsDeviceAssignmentPage() {
  const [assignment, setAssignment] = useState(null)
  const [busy, setBusy] = useState(false)
  const [form, setForm] = useState({
    deviceCode: '',
    targetType: 'VEHICLE',
    targetId: '',
    operationPlanId: '',
    selectedTrackerReason: '',
    schoolConfirmedAuthorization: false,
  })

  const assignmentNeedsReason = form.targetType === 'SELECTED_STUDENT'

  const update = (field) => (event) => {
    setForm((current) => ({ ...current, [field]: event.target.value }))
  }

  const handleAssign = async (event) => {
    event.preventDefault()
    setBusy(true)
    try {
      const response = await assignGpsDevice({
        deviceCode: form.deviceCode.trim(),
        targetType: form.targetType,
        targetId: form.targetId.trim(),
        operationPlanId: form.operationPlanId.trim(),
        selectedTrackerReason: form.selectedTrackerReason.trim() || null,
        schoolConfirmedAuthorization: Boolean(form.schoolConfirmedAuthorization),
      })
      setAssignment(response)
      toast.success('Đã gán thiết bị GPS')
    } catch (error) {
      toast.error(error.message || 'Không thể gắn thiết bị GPS')
    } finally {
      setBusy(false)
    }
  }

  return (
    <Box>
      <AppPageHeader
        title="Gán thiết bị GPS"
        description="Tour operator gắn thiết bị GPS đã được admin provisioning vào xe hoặc đối tượng theo dõi trong kế hoạch vận hành."
      />

      <Card component="form" onSubmit={handleAssign} variant="outlined" sx={{ borderRadius: 2, maxWidth: 840 }}>
        <CardContent>
          <Stack direction="row" spacing={1} sx={{ alignItems: 'center', mb: 2 }}>
            <AssignmentOutlinedIcon color="primary" fontSize="small" />
            <Typography sx={{ fontWeight: 800 }}>Thông tin gán thiết bị</Typography>
          </Stack>
          <Box sx={{ display: 'grid', gap: 2, gridTemplateColumns: { xs: '1fr', md: '1fr 1fr' } }}>
            <TextField fullWidth label="Mã thiết bị" onChange={update('deviceCode')} required size="small" value={form.deviceCode} />
            <TextField fullWidth label="Loại đối tượng" onChange={update('targetType')} required select size="small" value={form.targetType}>
              {TARGET_TYPES.map((option) => (
                <MenuItem key={option.value} value={option.value}>{option.label}</MenuItem>
              ))}
            </TextField>
            <TextField fullWidth label="Mã đối tượng" onChange={update('targetId')} required size="small" value={form.targetId} />
            <TextField fullWidth label="Mã kế hoạch vận hành" onChange={update('operationPlanId')} required size="small" value={form.operationPlanId} />
            <TextField
              fullWidth
              label="Lý do theo dõi học sinh"
              onChange={update('selectedTrackerReason')}
              required={assignmentNeedsReason}
              size="small"
              sx={{ gridColumn: { xs: 'auto', md: '1 / span 2' } }}
              value={form.selectedTrackerReason}
            />
            <FormControlLabel
              control={(
                <Switch
                  checked={form.schoolConfirmedAuthorization}
                  onChange={(event) => setForm((current) => ({ ...current, schoolConfirmedAuthorization: event.target.checked }))}
                />
              )}
              label="Nhà trường đã xác nhận"
              sx={{ gridColumn: { xs: 'auto', md: '1 / span 2' } }}
            />
          </Box>
          <Stack direction="row" sx={{ justifyContent: 'flex-end', mt: 2 }}>
            <Button disabled={busy} type="submit" variant="contained">Gán thiết bị</Button>
          </Stack>
        </CardContent>
      </Card>

      {assignment && (
        <Alert severity="success" sx={{ mt: 2 }} variant="outlined">
          Assignment {assignment.id} đang active cho {assignment.targetType}.
        </Alert>
      )}
    </Box>
  )
}

export default GpsDeviceAssignmentPage
