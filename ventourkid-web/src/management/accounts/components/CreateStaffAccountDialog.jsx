import { useState } from 'react'
import {
  Alert,
  Box,
  Button,
  CircularProgress,
  Dialog,
  DialogActions,
  DialogContent,
  DialogTitle,
  Grid,
  MenuItem,
  TextField,
  Typography
} from '@mui/material'

const SPECIAL_CHARACTERS = '-!@#$%^&*()+?'

const passwordRules = [
  {
    id: 'length',
    label: 'Từ 8 đến 30 ký tự',
    test: (value) => value.length >= 8 && value.length <= 30
  },
  {
    id: 'case',
    label: 'Có cả chữ thường và chữ hoa',
    test: (value) => /[a-z]/.test(value) && /[A-Z]/.test(value)
  },
  {
    id: 'number',
    label: 'Có ít nhất 1 chữ số',
    test: (value) => /\d/.test(value)
  },
  {
    id: 'special',
    label: `Có ít nhất 1 ký tự đặc biệt ${SPECIAL_CHARACTERS}`,
    test: (value) => /[-!@#$%^&*()+?]/.test(value)
  }
]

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
  const evaluatedPasswordRules = passwordRules.map((rule) => ({
    ...rule,
    isMet: rule.test(form.password)
  }))
  const isPasswordValid = evaluatedPasswordRules.every((rule) => rule.isMet)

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
    if (!isPasswordValid) {
      setError('Mật khẩu tạm thời chưa đáp ứng đầy đủ điều kiện.')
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
          <Grid size={{ xs: 12 }}>
            <TextField
              fullWidth
              label="Họ và tên"
              value={form.fullName}
              onChange={updateField('fullName')}
              disabled={isSubmitting}
              autoFocus
            />
          </Grid>
          <Grid size={{ xs: 12, sm: 6 }}>
            <TextField
              fullWidth
              label="Email"
              type="email"
              value={form.email}
              onChange={updateField('email')}
              disabled={isSubmitting}
            />
          </Grid>
          <Grid size={{ xs: 12, sm: 6 }}>
            <TextField
              fullWidth
              label="Số điện thoại"
              value={form.phoneNumber}
              onChange={updateField('phoneNumber')}
              disabled={isSubmitting}
            />
          </Grid>
          <Grid size={{ xs: 12 }}>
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
          <Grid size={{ xs: 12, sm: 6 }}>
            <TextField
              fullWidth
              label="Mật khẩu tạm thời"
              type="password"
              value={form.password}
              onChange={updateField('password')}
              disabled={isSubmitting}
            />
            <Box component="ul" sx={{ mt: 1, mb: 0, pl: 0, listStyle: 'none' }}>
              {evaluatedPasswordRules.map((rule) => (
                <Box
                  component="li"
                  key={rule.id}
                  sx={{
                    alignItems: 'center',
                    color: rule.isMet ? 'success.main' : 'text.secondary',
                    display: 'flex',
                    fontSize: 12,
                    gap: 0.75,
                    lineHeight: 1.6
                  }}
                >
                  <Box component="span" aria-hidden sx={{ fontWeight: 700, width: 16 }}>
                    {rule.isMet ? '✓' : '○'}
                  </Box>
                  <Typography component="span" variant="caption">
                    {rule.label}
                  </Typography>
                </Box>
              ))}
            </Box>
          </Grid>
          <Grid size={{ xs: 12, sm: 6 }}>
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
