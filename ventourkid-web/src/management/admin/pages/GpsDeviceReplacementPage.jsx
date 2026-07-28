import { useState } from 'react'
import {
  Alert,
  Box,
  Button,
  Card,
  CardContent,
  Stack,
  TextField,
  Typography,
} from '@mui/material'
import QrCode2OutlinedIcon from '@mui/icons-material/QrCode2Outlined'
import { toast } from 'sonner'

import AppPageHeader from '../../../shared/components/AppPageHeader'
import { replaceGpsDevice } from '../api/gpsDeviceAdminApi'

function GpsDeviceReplacementPage() {
  const [assignment, setAssignment] = useState(null)
  const [busy, setBusy] = useState(false)
  const [form, setForm] = useState({
    oldAssignmentId: '',
    newDeviceQrPayload: '',
    reason: '',
  })

  const update = (field) => (event) => {
    setForm((current) => ({ ...current, [field]: event.target.value }))
  }

  const handleReplace = async (event) => {
    event.preventDefault()
    setBusy(true)
    try {
      const response = await replaceGpsDevice(form.oldAssignmentId.trim(), {
        newDeviceQrPayload: form.newDeviceQrPayload.trim(),
        reason: form.reason.trim(),
      })
      setAssignment(response)
      setForm({ oldAssignmentId: '', newDeviceQrPayload: '', reason: '' })
      toast.success('Da thay thiet bi GPS')
    } catch (error) {
      toast.error(error.message || 'Khong the thay thiet bi GPS')
    } finally {
      setBusy(false)
    }
  }

  return (
    <Box>
      <AppPageHeader
        title="Thay thiet bi GPS"
        description="Tour guide quet QR thiet bi moi de thay cho assignment dang gap su co trong chuyen di."
      />

      <Card component="form" onSubmit={handleReplace} variant="outlined" sx={{ borderRadius: 2, maxWidth: 840 }}>
        <CardContent>
          <Stack direction="row" spacing={1} sx={{ alignItems: 'center', mb: 2 }}>
            <QrCode2OutlinedIcon color="primary" fontSize="small" />
            <Typography sx={{ fontWeight: 800 }}>Thong tin thay thiet bi</Typography>
          </Stack>
          <Box sx={{ display: 'grid', gap: 2, gridTemplateColumns: { xs: '1fr', md: '1fr 1fr' } }}>
            <TextField
              fullWidth
              label="Assignment ID cu"
              onChange={update('oldAssignmentId')}
              required
              size="small"
              value={form.oldAssignmentId}
            />
            <TextField
              autoFocus
              fullWidth
              label="QR payload hoac device code moi"
              onChange={update('newDeviceQrPayload')}
              placeholder="ventourkids:gps-device:v1:VTK-GPS-002"
              required
              size="small"
              value={form.newDeviceQrPayload}
            />
            <TextField
              fullWidth
              label="Ly do thay thiet bi"
              onChange={update('reason')}
              required
              size="small"
              sx={{ gridColumn: { xs: 'auto', md: '1 / span 2' } }}
              value={form.reason}
            />
          </Box>
          <Stack direction="row" sx={{ justifyContent: 'flex-end', mt: 2 }}>
            <Button disabled={busy} type="submit" variant="contained">Xac nhan thay thiet bi</Button>
          </Stack>
        </CardContent>
      </Card>

      {assignment && (
        <Alert severity="success" sx={{ mt: 2 }} variant="outlined">
          Assignment moi {assignment.id} dang active cho {assignment.targetType}.
        </Alert>
      )}
    </Box>
  )
}

export default GpsDeviceReplacementPage
