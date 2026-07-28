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
  { value: 'SELECTED_STUDENT', label: 'Hoc sinh duoc chon' },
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
      toast.success('Da gan thiet bi GPS')
    } catch (error) {
      toast.error(error.message || 'Khong the gan thiet bi GPS')
    } finally {
      setBusy(false)
    }
  }

  return (
    <Box>
      <AppPageHeader
        title="Gan thiet bi GPS"
        description="Tour operator gan thiet bi GPS da duoc admin provisioning vao xe hoac doi tuong theo doi trong ke hoach van hanh."
      />

      <Card component="form" onSubmit={handleAssign} variant="outlined" sx={{ borderRadius: 2, maxWidth: 840 }}>
        <CardContent>
          <Stack direction="row" spacing={1} sx={{ alignItems: 'center', mb: 2 }}>
            <AssignmentOutlinedIcon color="primary" fontSize="small" />
            <Typography sx={{ fontWeight: 800 }}>Thong tin gan thiet bi</Typography>
          </Stack>
          <Box sx={{ display: 'grid', gap: 2, gridTemplateColumns: { xs: '1fr', md: '1fr 1fr' } }}>
            <TextField fullWidth label="Device code" onChange={update('deviceCode')} required size="small" value={form.deviceCode} />
            <TextField fullWidth label="Target type" onChange={update('targetType')} required select size="small" value={form.targetType}>
              {TARGET_TYPES.map((option) => (
                <MenuItem key={option.value} value={option.value}>{option.label}</MenuItem>
              ))}
            </TextField>
            <TextField fullWidth label="Target ID" onChange={update('targetId')} required size="small" value={form.targetId} />
            <TextField fullWidth label="Operation plan ID" onChange={update('operationPlanId')} required size="small" value={form.operationPlanId} />
            <TextField
              fullWidth
              label="Ly do theo doi hoc sinh"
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
              label="Nha truong da xac nhan"
              sx={{ gridColumn: { xs: 'auto', md: '1 / span 2' } }}
            />
          </Box>
          <Stack direction="row" sx={{ justifyContent: 'flex-end', mt: 2 }}>
            <Button disabled={busy} type="submit" variant="contained">Gan thiet bi</Button>
          </Stack>
        </CardContent>
      </Card>

      {assignment && (
        <Alert severity="success" sx={{ mt: 2 }} variant="outlined">
          Assignment {assignment.id} dang active cho {assignment.targetType}.
        </Alert>
      )}
    </Box>
  )
}

export default GpsDeviceAssignmentPage
