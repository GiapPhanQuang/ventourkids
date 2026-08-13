import { useState } from 'react'
import { Alert, Box, Button, Card, CardContent, Stack, TextField, Typography } from '@mui/material'
import Inventory2OutlinedIcon from '@mui/icons-material/Inventory2Outlined'
import { toast } from 'sonner'

import AppPageHeader from '../../../shared/components/AppPageHeader'
import { handOverBackupGpsDevices, listBackupGpsDevices } from '../api/gpsDeviceAdminApi'

function parseDeviceIds(value) {
  return value.split(/[\s,]+/).map((item) => item.trim()).filter(Boolean)
}

function GpsBackupCustodyPage() {
  const [form, setForm] = useState({ operationPlanId: '', tourGuideProfileId: '', deviceIds: '' })
  const [items, setItems] = useState([])
  const [busy, setBusy] = useState(false)
  const update = (field) => (event) => setForm((current) => ({ ...current, [field]: event.target.value }))

  const load = async () => {
    if (!form.operationPlanId.trim()) return
    setBusy(true)
    try {
      setItems(await listBackupGpsDevices(form.operationPlanId.trim()))
    } catch (error) {
      toast.error(error.message || 'Không thể tải GPS dự phòng')
    } finally { setBusy(false) }
  }

  const handover = async (event) => {
    event.preventDefault()
    setBusy(true)
    try {
      const created = await handOverBackupGpsDevices({
        operationPlanId: form.operationPlanId.trim(),
        tourGuideProfileId: form.tourGuideProfileId.trim(),
        deviceIds: parseDeviceIds(form.deviceIds),
      })
      setItems((current) => [...current, ...created])
      setForm((current) => ({ ...current, deviceIds: '' }))
      toast.success('Đã bàn giao GPS dự phòng cho HDV')
    } catch (error) {
      toast.error(error.message || 'Không thể bàn giao GPS dự phòng')
    } finally { setBusy(false) }
  }

  return <Box>
    <AppPageHeader title="Bàn giao GPS dự phòng" description="Điều phối bàn giao GPS dự phòng theo từng HDV và từng tour. Chỉ GPS đã bàn giao mới được HDV dùng để thay thiết bị." />
    <Card component="form" onSubmit={handover} variant="outlined" sx={{ borderRadius: 2, maxWidth: 840 }}>
      <CardContent>
        <Stack direction="row" spacing={1} sx={{ alignItems: 'center', mb: 2 }}>
          <Inventory2OutlinedIcon color="primary" fontSize="small" /><Typography sx={{ fontWeight: 800 }}>Thông tin bàn giao</Typography>
        </Stack>
        <Stack spacing={2}>
          <TextField label="Mã kế hoạch vận hành" required size="small" value={form.operationPlanId} onChange={update('operationPlanId')} />
          <TextField label="Mã hồ sơ HDV" required size="small" value={form.tourGuideProfileId} onChange={update('tourGuideProfileId')} />
          <TextField label="ID GPS dự phòng" helperText="Nhập một hoặc nhiều UUID, ngăn cách bằng dấu phẩy hoặc xuống dòng." required multiline minRows={2} size="small" value={form.deviceIds} onChange={update('deviceIds')} />
          <Stack direction="row" spacing={1} justifyContent="flex-end">
            <Button disabled={busy || !form.operationPlanId.trim()} onClick={load}>Xem đã bàn giao</Button>
            <Button disabled={busy || parseDeviceIds(form.deviceIds).length === 0} type="submit" variant="contained">Bàn giao</Button>
          </Stack>
        </Stack>
      </CardContent>
    </Card>
    {items.length > 0 && <Alert severity="info" sx={{ mt: 2 }} variant="outlined">
      {items.map((item) => <div key={item.assignmentId}>{item.deviceCode} — HDV {item.tourGuideProfileId} — đang giữ</div>)}
    </Alert>}
  </Box>
}

export default GpsBackupCustodyPage
