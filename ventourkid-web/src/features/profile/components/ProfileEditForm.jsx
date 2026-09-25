import { useMemo, useState } from 'react'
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
import SchoolOutlinedIcon from '@mui/icons-material/SchoolOutlined'

import { updateOwnProfile } from '../../auth/api/authApi'
import { displayPersonName } from '../../roster/constants'
import { useAuthStore } from '../../auth/store/authStore'
import { ROLE_LABELS, getUserRole } from '../../auth/accessControl'
import { getProfileFieldConfig } from '../utils/profileFieldConfig'

function ProfileEditForm({ profile, user, onProfileUpdated }) {
  const role = getUserRole(user)
  const fieldConfig = useMemo(() => getProfileFieldConfig(role), [role])

  const [fullName, setFullName] = useState(displayPersonName(profile?.fullName, user?.name, ''))
  const [email, setEmail] = useState(profile?.email || user?.email || '')
  const [phoneNumber, setPhoneNumber] = useState(profile?.phoneNumber || user?.phoneNumber || '')
  const [saving, setSaving] = useState(false)
  const [successMsg, setSuccessMsg] = useState('')
  const [errorMsg, setErrorMsg] = useState('')
  const setUser = useAuthStore((state) => state.setUser)

  const roleLabel = ROLE_LABELS[role] || role || 'Người dùng'
  const accountStatus = profile?.status || 'ACTIVE'

  const handleSave = async (event) => {
    event.preventDefault()
    if (fieldConfig.fullName.required && !fullName.trim()) {
      setErrorMsg('Vui lòng nhập họ và tên.')
      return
    }

    setSaving(true)
    setErrorMsg('')
    setSuccessMsg('')

    const payload = {
      fullName: fullName.trim(),
    }

    if (fieldConfig.email.editable) {
      payload.email = email.trim() || null
    }

    if (fieldConfig.includePhoneInPayload && fieldConfig.phoneNumber.editable) {
      payload.phoneNumber = phoneNumber.trim() || null
    }

    try {
      const updated = await updateOwnProfile(payload)

      setSuccessMsg('Đã cập nhật hồ sơ cá nhân thành công.')
      if (updated) {
        setUser({
          ...user,
          id: updated.accountId || user?.id,
          name: displayPersonName(updated.fullName || fullName.trim(), null, fullName.trim()),
          email: updated.email ?? user?.email ?? null,
          phoneNumber: updated.phoneNumber ?? user?.phoneNumber ?? null,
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
    <Box sx={{ maxWidth: 1000, mx: 'auto', py: 2 }}>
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
                {fieldConfig.formSubtitle}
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
                  label={fieldConfig.fullName.label}
                  value={fullName}
                  onChange={(event) => setFullName(event.target.value)}
                  required={fieldConfig.fullName.required}
                  disabled={!fieldConfig.fullName.editable}
                  InputProps={{ sx: { borderRadius: 3, fontWeight: 600 } }}
                />
              </Grid>

              <Grid item xs={12} sm={6}>
                <TextField
                  fullWidth
                  label={fieldConfig.email.label}
                  type="email"
                  value={email}
                  onChange={(event) => setEmail(event.target.value)}
                  disabled={!fieldConfig.email.editable}
                  InputProps={{
                    sx: { borderRadius: 3, bgcolor: fieldConfig.email.editable ? undefined : 'grey.50' },
                    startAdornment: !fieldConfig.email.editable ? (
                      <LockOutlinedIcon sx={{ fontSize: 18, mr: 1, color: 'text.disabled' }} />
                    ) : undefined,
                  }}
                />
              </Grid>

              <Grid item xs={12} sm={6}>
                <TextField
                  fullWidth
                  label={fieldConfig.phoneNumber.label}
                  value={phoneNumber}
                  onChange={(event) => setPhoneNumber(event.target.value)}
                  disabled={!fieldConfig.phoneNumber.editable}
                  helperText={fieldConfig.phoneNumber.helperText}
                  InputProps={{
                    sx: { borderRadius: 3, bgcolor: fieldConfig.phoneNumber.editable ? undefined : 'grey.50' },
                    startAdornment: !fieldConfig.phoneNumber.editable ? (
                      <LockOutlinedIcon sx={{ fontSize: 18, mr: 1, color: 'text.disabled' }} />
                    ) : undefined,
                  }}
                />
              </Grid>

              <Grid item xs={12} sm={6}>
                <TextField
                  fullWidth
                  label="Vai trò hệ thống"
                  value={roleLabel}
                  disabled
                  InputProps={{
                    sx: { borderRadius: 3, bgcolor: 'grey.50' },
                    startAdornment: <LockOutlinedIcon sx={{ fontSize: 18, mr: 1, color: 'text.disabled' }} />,
                  }}
                />
              </Grid>

              <Grid item xs={12} sm={6}>
                <TextField
                  fullWidth
                  label="ID Tài khoản"
                  value={profile?.accountId || user?.id || ''}
                  disabled
                  InputProps={{
                    sx: { borderRadius: 3, bgcolor: 'grey.50' },
                    startAdornment: <LockOutlinedIcon sx={{ fontSize: 18, mr: 1, color: 'text.disabled' }} />,
                  }}
                />
              </Grid>

              <Grid item xs={12} sm={6}>
                <TextField
                  fullWidth
                  label="Trạng thái tài khoản"
                  value={accountStatus === 'ACTIVE' ? 'Đang hoạt động' : accountStatus}
                  disabled
                  InputProps={{
                    sx: { borderRadius: 3, bgcolor: 'grey.50' },
                    startAdornment: <LockOutlinedIcon sx={{ fontSize: 18, mr: 1, color: 'text.disabled' }} />,
                  }}
                />
              </Grid>

              {fieldConfig.showSchoolInfo && (
                <>
                  <Grid item xs={12}>
                    <Divider sx={{ my: 1 }} />
                    <Stack direction="row" spacing={1.5} sx={{ alignItems: 'center', mt: 1, mb: 1 }}>
                      <SchoolOutlinedIcon color="primary" />
                      <Typography variant="subtitle1" sx={{ fontWeight: 800 }}>
                        Thông tin nhà trường (chỉ xem)
                      </Typography>
                    </Stack>
                  </Grid>
                  <Grid item xs={12} sm={6}>
                    <TextField
                      fullWidth
                      label="Trường"
                      value={user?.schoolName || 'Chưa có thông tin trường trên phiên đăng nhập'}
                      disabled
                      InputProps={{ sx: { borderRadius: 3, bgcolor: 'grey.50' } }}
                    />
                  </Grid>
                  <Grid item xs={12} sm={6}>
                    <TextField
                      fullWidth
                      label="Chức vụ"
                      value={user?.positionTitle || 'Chưa có thông tin chức vụ trên phiên đăng nhập'}
                      disabled
                      InputProps={{ sx: { borderRadius: 3, bgcolor: 'grey.50' } }}
                    />
                  </Grid>
                </>
              )}

              <Grid item xs={12}>
                <Stack direction="row" sx={{ justifyContent: 'flex-end', mt: 1 }}>
                  <Button
                    type="submit"
                    variant="contained"
                    disabled={saving}
                    startIcon={
                      saving ? <CircularProgress size={18} color="inherit" /> : <SaveOutlinedIcon />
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
    </Box>
  )
}

export default ProfileEditForm
