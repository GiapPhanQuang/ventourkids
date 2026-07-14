import { useState } from 'react'
import {
  Alert,
  Button,
  CircularProgress,
  Dialog,
  DialogActions,
  DialogContent,
  DialogTitle,
  Grid,
  MenuItem,
  TextField
} from '@mui/material'

const STAFF_ROLES = [
  { value: 'SALES_STAFF', label: 'Nhân viên kinh doanh' },
  { value: 'TOUR_MANAGER', label: 'Quản lý tour' },
  { value: 'TOUR_OPERATOR_STAFF', label: 'Điều hành tour' },
  { value: 'TOUR_GUIDE', label: 'Hướng dẫn viên' }
]

const emptyForm = {
  fullName: '',
  email: '',
  phoneNumber: '',
  role: 'TOUR_OPERATOR_STAFF',
  password: '',
  confirmPassword: ''
}

export default function CreateStaffAccountDialog({
  open,
  isSubmitting,
  onClose,
  onConfirm
}) {
  const [form, setForm] = useState(emptyForm)
  const [error, setError] = useState('')

  const updateField = (field) => (event) => {
    setForm((current) => ({ ...current, [field]: event.target.value }))
    setError('')
  }

  const handleSubmit = () => {
    const payload = {
      fullName: form.fullName.trim(),
      email: form.email.trim() || null,
      phoneNumber: form.phoneNumber.trim() || null,
      role: form.role,
      password: form.password
    }

    if (!payload.fullName) {
      setError('Vui lòng nhập họ và tên.')
      return
    }
    if (!payload.email && !payload.phoneNumber) {
      setError('Vui lòng nhập email hoặc số điện thoại.')
      return
    }
    if (!payload.password) {
      setError('Vui lòng nhập mật khẩu tạm thời.')
      return
    }
    if (payload.password !== form.confirmPassword) {
      setError('Mật khẩu xác nhận không khớp.')
      return
    }

    onConfirm(payload)
  }

  return (
    <Dialog open={open} onClose={isSubmitting ? null : onClose} maxWidth="sm" fullWidth>
      <DialogTitle>Tạo tài khoản nhân sự</DialogTitle>
      <DialogContent>
        {error && <Alert severity="error" sx={{ mb: 2 }}>{error}</Alert>}
        <Grid container spacing={2} sx={{ mt: 0.5 }}>
          <Grid item xs={12}>
            <TextField
              fullWidth
              label="Họ và tên"
              value={form.fullName}
              onChange={updateField('fullName')}
              disabled={isSubmitting}
              autoFocus
            />
          </Grid>
          <Grid item xs={12} sm={6}>
            <TextField
              fullWidth
              label="Email"
              type="email"
              value={form.email}
              onChange={updateField('email')}
              disabled={isSubmitting}
            />
          </Grid>
          <Grid item xs={12} sm={6}>
            <TextField
              fullWidth
              label="Số điện thoại"
              value={form.phoneNumber}
              onChange={updateField('phoneNumber')}
              disabled={isSubmitting}
            />
          </Grid>
          <Grid item xs={12}>
            <TextField
              select
              fullWidth
              label="Vai trò"
              value={form.role}
              onChange={updateField('role')}
              disabled={isSubmitting}
            >
              {STAFF_ROLES.map((role) => (
                <MenuItem key={role.value} value={role.value}>
                  {role.label}
                </MenuItem>
              ))}
            </TextField>
          </Grid>
          <Grid item xs={12} sm={6}>
            <TextField
              fullWidth
              label="Mật khẩu tạm thời"
              type="password"
              value={form.password}
              onChange={updateField('password')}
              disabled={isSubmitting}
            />
          </Grid>
          <Grid item xs={12} sm={6}>
            <TextField
              fullWidth
              label="Xác nhận mật khẩu"
              type="password"
              value={form.confirmPassword}
              onChange={updateField('confirmPassword')}
              disabled={isSubmitting}
            />
          </Grid>
        </Grid>
      </DialogContent>
      <DialogActions sx={{ px: 3, pb: 2 }}>
        <Button onClick={onClose} disabled={isSubmitting} color="inherit">
          Hủy
        </Button>
        <Button
          onClick={handleSubmit}
          variant="contained"
          disabled={isSubmitting}
          startIcon={isSubmitting ? <CircularProgress size={20} color="inherit" /> : null}
        >
          Tạo nhân sự
        </Button>
      </DialogActions>
    </Dialog>
  )
}
