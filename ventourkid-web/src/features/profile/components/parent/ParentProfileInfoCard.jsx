import { useState } from 'react'
import {
  Alert,
  Box,
  Button,
  Card,
  CardContent,
  CircularProgress,
  Divider,
  Grid,
  Stack,
  TextField,
  Typography,
} from '@mui/material'
import PersonOutlinedIcon from '@mui/icons-material/PersonOutlined'
import SaveOutlinedIcon from '@mui/icons-material/SaveOutlined'
import LockOutlinedIcon from '@mui/icons-material/LockOutlined'

import { updateOwnProfile } from '../../../auth/api/authApi'
import { useAuthStore } from '../../../auth/store/authStore'
import { displayPersonName } from '../../../roster/constants'

function ParentProfileInfoCard({ profile, user, onProfileUpdated }) {
  const [fullName, setFullName] = useState(displayPersonName(profile?.fullName, user?.name, ''))
  const [email, setEmail] = useState(profile?.email || user?.email || '')
  const [phoneNumber, setPhoneNumber] = useState(profile?.phoneNumber || user?.phoneNumber || '')
  const [saving, setSaving] = useState(false)
  const [successMsg, setSuccessMsg] = useState('')
  const [errorMsg, setErrorMsg] = useState('')
  const setUser = useAuthStore((state) => state.setUser)

  const handleSave = async (event) => {
    event.preventDefault()
    if (!fullName.trim()) {
      setErrorMsg('Vui lòng nhập họ và tên phụ huynh.')
      return
    }

    setSaving(true)
    setErrorMsg('')
    setSuccessMsg('')
    try {
      const updated = await updateOwnProfile({
        fullName: fullName.trim(),
        email: email.trim() || null,
        phoneNumber: phoneNumber.trim() || null,
      })

      setSuccessMsg('Đã cập nhật hồ sơ cá nhân thành công.')
      if (updated) {
        setUser({
          ...user,
          id: updated.accountId || user?.id,
          name: displayPersonName(updated.fullName || fullName.trim(), null, fullName.trim()),
          email: updated.email || null,
          phoneNumber: updated.phoneNumber || null,
          role: user?.role,
          roles: user?.roles,
          permissions: user?.permissions || [],
        })
      }
      onProfileUpdated?.(updated)
    } catch (err) {
      setErrorMsg(err.message || 'Không thể cập nhật hồ sơ cá nhân. Vui lòng thử lại.')
    } finally {
      setSaving(false)
    }
  }

  return (
    <Card elevation={0} sx={{ border: '1px solid', borderColor: 'divider', borderRadius: 4 }}>
      <CardContent sx={{ p: { xs: 3, md: 4 } }}>
        <Stack direction="row" spacing={1.5} sx={{ alignItems: 'center', mb: 3 }}>
          <Box
            sx={{
              width: 44,
              height: 44,
              borderRadius: 2.5,
              bgcolor: 'rgba(59, 130, 246, 0.1)',
              color: 'primary.main',
              display: 'flex',
              alignItems: 'center',
              justifyContent: 'center',
            }}
          >
            <PersonOutlinedIcon />
          </Box>
          <Box>
            <Typography variant="h6" sx={{ fontWeight: 800 }}>
              Thông tin cá nhân & tài khoản
            </Typography>
            <Typography variant="body2" color="text.secondary">
              Cập nhật thông tin liên hệ để hệ thống đối chiếu với danh sách học sinh.
            </Typography>
          </Box>
        </Stack>

        <Divider sx={{ mb: 3 }} />

        {successMsg && (
          <Alert severity="success" sx={{ mb: 3, borderRadius: 2.5, fontWeight: 600 }}>
            {successMsg}
          </Alert>
        )}

        {errorMsg && (
          <Alert severity="error" sx={{ mb: 3, borderRadius: 2.5 }}>
            {errorMsg}
          </Alert>
        )}

        <Box component="form" onSubmit={handleSave}>
          <Grid container spacing={3}>
            <Grid item xs={12} sm={6}>
              <TextField
                fullWidth
                label="Họ và tên phụ huynh"
                placeholder="Nhập họ và tên..."
                value={fullName}
                onChange={(event) => setFullName(event.target.value)}
                required
                InputProps={{
                  sx: { borderRadius: 3, fontWeight: 600 },
                }}
              />
            </Grid>

            <Grid item xs={12} sm={6}>
              <TextField
                fullWidth
                label="Địa chỉ email"
                placeholder="parent@example.com"
                type="email"
                value={email}
                onChange={(event) => setEmail(event.target.value)}
                InputProps={{
                  sx: { borderRadius: 3 },
                }}
              />
            </Grid>

            <Grid item xs={12} sm={6}>
              <TextField
                fullWidth
                label="Số điện thoại phụ huynh"
                value={phoneNumber}
                onChange={(event) => setPhoneNumber(event.target.value)}
                helperText="Dùng số điện thoại đã đăng ký trong danh sách học sinh. Ví dụ: 0912345678 hoặc +84912345678."
                InputProps={{
                  sx: { borderRadius: 3 },
                }}
              />
            </Grid>

            <Grid item xs={12} sm={6}>
              <TextField
                fullWidth
                label="Vai trò hệ thống"
                value="Phụ huynh học sinh (Parent)"
                disabled
                InputProps={{
                  sx: { borderRadius: 3, bgcolor: 'grey.50' },
                  startAdornment: <LockOutlinedIcon sx={{ fontSize: 18, mr: 1, color: 'text.disabled' }} />,
                }}
              />
            </Grid>

            <Grid item xs={12}>
              <Stack direction="row" sx={{ justifyContent: 'flex-end', mt: 1 }}>
                <Button
                  type="submit"
                  variant="contained"
                  disabled={saving}
                  startIcon={
                    saving ? (
                      <CircularProgress size={18} color="inherit" />
                    ) : (
                      <SaveOutlinedIcon />
                    )
                  }
                  sx={{
                    px: 4,
                    py: 1.25,
                    borderRadius: 3,
                    fontWeight: 800,
                    boxShadow: '0 8px 20px -6px rgba(59, 130, 246, 0.4)',
                  }}
                >
                  {saving ? 'Đang lưu...' : 'Lưu thay đổi'}
                </Button>
              </Stack>
            </Grid>
          </Grid>
        </Box>
      </CardContent>
    </Card>
  )
}

export default ParentProfileInfoCard
