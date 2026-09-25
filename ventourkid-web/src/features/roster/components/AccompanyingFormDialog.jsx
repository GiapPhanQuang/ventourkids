import { useEffect, useState } from 'react'
import {
  Button,
  Dialog,
  DialogActions,
  DialogContent,
  DialogTitle,
  FormControl,
  InputLabel,
  MenuItem,
  Select,
  Stack,
  TextField,
  Typography,
} from '@mui/material'
import { toast } from 'sonner'

import { rosterApi } from '../api/rosterApi'
import { displayPersonName } from '../constants'

const EMPTY_FORM = {
  participantRole: 'TEACHER',
  fullName: '',
  phone: '',
  email: '',
  assignedClassName: '',
  operationVehicleId: '',
}

const ROLE_OPTIONS = [
  { value: 'TEACHER', label: 'Giáo viên đi kèm' },
  { value: 'HOMEROOM_TEACHER', label: 'Giáo viên chủ nhiệm' },
  { value: 'ACCOMPANYING_PARENT', label: 'Phụ huynh đi kèm' },
]

export default function AccompanyingFormDialog({ open, bookingId, vehicles = [], adult, onClose, onSaved }) {
  const isEdit = Boolean(adult?.id)
  const [form, setForm] = useState(EMPTY_FORM)
  const [saving, setSaving] = useState(false)

  useEffect(() => {
    if (!open) return
    setForm(
      adult
        ? {
            participantRole: adult.participantRole || 'TEACHER',
            fullName: displayPersonName(adult.fullName, adult.fullNameMasked, ''),
            phone: adult.phone || '',
            email: adult.email || '',
            assignedClassName: adult.assignedClassName || '',
            operationVehicleId: adult.operationVehicleId || '',
          }
        : EMPTY_FORM,
    )
  }, [adult, open])

  const setField = (key, value) => setForm((current) => ({ ...current, [key]: value }))

  const handleSave = async () => {
    if (!bookingId || !form.fullName.trim()) {
      toast.error('Vui lòng nhập họ tên người đi kèm.')
      return
    }
    if (form.phone.trim() && !/^\+?[0-9]{9,15}$/.test(form.phone.trim())) {
      toast.error('Số điện thoại không hợp lệ.')
      return
    }
    if (form.email.trim() && !/^[^\s@]+@[^\s@]+\.[^\s@]+$/.test(form.email.trim())) {
      toast.error('Email liên hệ không hợp lệ.')
      return
    }

    setSaving(true)
    try {
      const payload = {
        participantRole: form.participantRole,
        fullName: form.fullName.trim(),
        phone: form.phone.trim() || null,
        email: form.email.trim() || null,
        assignedClassName: form.assignedClassName.trim() || null,
        operationVehicleId: form.operationVehicleId || null,
      }
      const saved = isEdit
        ? await rosterApi.updateAccompanying(bookingId, adult.id, payload)
        : await rosterApi.createAccompanying(bookingId, payload)
      toast.success(isEdit ? 'Đã cập nhật người đi kèm.' : 'Đã thêm người đi kèm.')
      await onSaved?.(saved)
      onClose?.()
    } catch (error) {
      toast.error(error?.message || 'Không lưu được người đi kèm.')
    } finally {
      setSaving(false)
    }
  }

  return (
    <Dialog open={open} onClose={saving ? undefined : onClose} fullWidth maxWidth="sm">
      <DialogTitle sx={{ fontWeight: 800 }}>
        {isEdit ? 'Sửa người đi kèm' : 'Thêm phụ huynh / giáo viên đi kèm'}
      </DialogTitle>
      <DialogContent dividers>
        <Stack spacing={2} sx={{ pt: 1 }}>
          <FormControl fullWidth size="small">
            <InputLabel id="accompanying-role-label">Vai trò *</InputLabel>
            <Select
              labelId="accompanying-role-label"
              label="Vai trò *"
              value={form.participantRole}
              onChange={(event) => setField('participantRole', event.target.value)}
              disabled={saving}
            >
              {ROLE_OPTIONS.map((option) => (
                <MenuItem key={option.value} value={option.value}>
                  {option.label}
                </MenuItem>
              ))}
            </Select>
          </FormControl>
          <TextField
            label="Họ tên *"
            value={form.fullName}
            onChange={(event) => setField('fullName', event.target.value)}
            fullWidth
            size="small"
            disabled={saving}
            autoFocus
          />
          <Stack direction={{ xs: 'column', sm: 'row' }} spacing={2}>
            <TextField
              label="Số điện thoại"
              value={form.phone}
              onChange={(event) => setField('phone', event.target.value)}
              fullWidth
              size="small"
              disabled={saving}
              inputMode="tel"
            />
            <TextField
              label="Email liên hệ"
              type="email"
              value={form.email}
              onChange={(event) => setField('email', event.target.value)}
              fullWidth
              size="small"
              disabled={saving}
              autoComplete="email"
            />
          </Stack>
          <TextField
            label="Lớp phụ trách"
            value={form.assignedClassName}
            onChange={(event) => setField('assignedClassName', event.target.value)}
            fullWidth
            size="small"
            disabled={saving}
            placeholder="Ví dụ: 5A1"
          />
          <FormControl fullWidth size="small">
            <InputLabel id="accompanying-vehicle-label">Xe đi cùng</InputLabel>
            <Select
              labelId="accompanying-vehicle-label"
              label="Xe đi cùng"
              value={form.operationVehicleId}
              onChange={(event) => setField('operationVehicleId', event.target.value)}
              disabled={saving}
            >
              <MenuItem value="">Chưa xếp xe</MenuItem>
              {vehicles.map((vehicle, index) => {
                const numberLabel = vehicle.externalLabel || `Xe số ${String(index + 1).padStart(2, '0')}`
                const typeLabel = vehicle.vehicleType ? ` · ${vehicle.vehicleType}` : ''
                const plateLabel = vehicle.plateNumber ? ` (${vehicle.plateNumber})` : ''
                return (
                  <MenuItem key={vehicle.id} value={vehicle.id}>
                    {numberLabel}{typeLabel}{plateLabel}
                  </MenuItem>
                )
              })}
            </Select>
          </FormControl>
          <Typography variant="caption" color="text.secondary">
            Có thể chọn xe ngay hoặc để “Chưa xếp xe”. Cần số điện thoại nếu muốn gửi lời mời cài ứng dụng.
          </Typography>
        </Stack>
      </DialogContent>
      <DialogActions sx={{ px: 3, py: 2 }}>
        <Button onClick={onClose} disabled={saving}>Huỷ</Button>
        <Button variant="contained" onClick={handleSave} disabled={saving}>
          {saving ? 'Đang lưu…' : 'Lưu'}
        </Button>
      </DialogActions>
    </Dialog>
  )
}
