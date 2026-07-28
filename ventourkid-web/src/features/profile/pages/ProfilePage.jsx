import { useEffect, useState } from 'react'
import {
  Avatar,
  Box,
  Card,
  CardContent,
  Chip,
  CircularProgress,
  Divider,
  Grid,
  Paper,
  Stack,
  Typography,
} from '@mui/material'
import PersonOutlinedIcon from '@mui/icons-material/PersonOutlined'
import EmailOutlinedIcon from '@mui/icons-material/EmailOutlined'
import PhoneOutlinedIcon from '@mui/icons-material/PhoneOutlined'
import BadgeOutlinedIcon from '@mui/icons-material/BadgeOutlined'

import AppPageHeader from '../../../shared/components/AppPageHeader'
import { getOwnProfile } from '../../auth/api/authApi'
import { useAuthStore } from '../../auth/store/authStore'
import { ROLE_LABELS, USER_ROLES, getUserRole } from '../../auth/accessControl'
import ParentProfileView from '../components/parent/ParentProfileView'

function GeneralProfileView({ profile, user }) {
  const fullName = profile?.fullName || user?.name || 'VentourKid User'
  const email = profile?.email || user?.email || 'Chưa cập nhật email'
  const phoneNumber = profile?.phoneNumber || user?.phoneNumber || 'Chưa cập nhật SĐT'
  const roleCode = getUserRole(user)
  const roleLabel = ROLE_LABELS[roleCode] || roleCode || 'Người dùng'

  return (
    <Box sx={{ maxWidth: 1000, mx: 'auto', py: 2 }}>
      <Card elevation={0} sx={{ border: '1px solid', borderColor: 'divider', borderRadius: 4, mb: 3 }}>
        <CardContent sx={{ p: { xs: 3, md: 4 } }}>
          <Stack direction={{ xs: 'column', sm: 'row' }} spacing={3} sx={{ alignItems: 'center' }}>
            <Avatar
              sx={{
                width: 84,
                height: 84,
                bgcolor: 'primary.main',
                fontSize: '2rem',
                fontWeight: 800,
              }}
            >
              {fullName.charAt(0).toUpperCase()}
            </Avatar>

            <Box sx={{ flex: 1 }}>
              <Stack direction="row" spacing={1} sx={{ alignItems: 'center', mb: 0.75 }}>
                <Chip label={roleLabel} color="primary" size="small" sx={{ fontWeight: 700 }} />
                <Chip label="Đang hoạt động" color="success" size="small" variant="outlined" sx={{ fontWeight: 700 }} />
              </Stack>

              <Typography variant="h5" sx={{ fontWeight: 800, mb: 0.5 }}>
                {fullName}
              </Typography>
              <Typography variant="body2" color="text.secondary">
                Tài khoản nội bộ hệ thống điều hành VentourKids
              </Typography>
            </Box>
          </Stack>

          <Divider sx={{ my: 3 }} />

          <Grid container spacing={3}>
            <Grid item xs={12} sm={6}>
              <Paper elevation={0} sx={{ p: 2.5, borderRadius: 3, bgcolor: 'grey.50' }}>
                <Stack direction="row" spacing={1.5} sx={{ alignItems: 'center' }}>
                  <PhoneOutlinedIcon color="primary" />
                  <Box>
                    <Typography variant="caption" color="text.secondary" sx={{ fontWeight: 600 }}>
                      Số điện thoại
                    </Typography>
                    <Typography variant="subtitle2" sx={{ fontWeight: 800 }}>
                      {phoneNumber}
                    </Typography>
                  </Box>
                </Stack>
              </Paper>
            </Grid>

            <Grid item xs={12} sm={6}>
              <Paper elevation={0} sx={{ p: 2.5, borderRadius: 3, bgcolor: 'grey.50' }}>
                <Stack direction="row" spacing={1.5} sx={{ alignItems: 'center' }}>
                  <EmailOutlinedIcon color="primary" />
                  <Box>
                    <Typography variant="caption" color="text.secondary" sx={{ fontWeight: 600 }}>
                      Địa chỉ Email
                    </Typography>
                    <Typography variant="subtitle2" sx={{ fontWeight: 800 }}>
                      {email}
                    </Typography>
                  </Box>
                </Stack>
              </Paper>
            </Grid>

            <Grid item xs={12} sm={6}>
              <Paper elevation={0} sx={{ p: 2.5, borderRadius: 3, bgcolor: 'grey.50' }}>
                <Stack direction="row" spacing={1.5} sx={{ alignItems: 'center' }}>
                  <PersonOutlinedIcon color="primary" />
                  <Box>
                    <Typography variant="caption" color="text.secondary" sx={{ fontWeight: 600 }}>
                      Họ và tên
                    </Typography>
                    <Typography variant="subtitle2" sx={{ fontWeight: 800 }}>
                      {fullName}
                    </Typography>
                  </Box>
                </Stack>
              </Paper>
            </Grid>

            <Grid item xs={12} sm={6}>
              <Paper elevation={0} sx={{ p: 2.5, borderRadius: 3, bgcolor: 'grey.50' }}>
                <Stack direction="row" spacing={1.5} sx={{ alignItems: 'center' }}>
                  <BadgeOutlinedIcon color="primary" />
                  <Box>
                    <Typography variant="caption" color="text.secondary" sx={{ fontWeight: 600 }}>
                      ID Tài khoản
                    </Typography>
                    <Typography variant="subtitle2" sx={{ fontWeight: 800 }}>
                      {profile?.accountId || user?.id || 'Chưa rõ'}
                    </Typography>
                  </Box>
                </Stack>
              </Paper>
            </Grid>
          </Grid>
        </CardContent>
      </Card>
    </Box>
  )
}

function ProfilePage() {
  const user = useAuthStore((state) => state.user)
  const [profile, setProfile] = useState(null)
  const [loading, setLoading] = useState(true)

  const userRole = getUserRole(user)
  const isParent = userRole === USER_ROLES.PARENT

  useEffect(() => {
    let cancelled = false
    const timer = setTimeout(() => {
      if (!cancelled) setLoading(true)
    }, 0)

    getOwnProfile()
      .then((data) => {
        if (!cancelled) {
          setProfile(data)
        }
      })
      .catch(() => {
        if (!cancelled) {
          setProfile(null)
        }
      })
      .finally(() => {
        if (!cancelled) {
          setLoading(false)
        }
      })

    return () => {
      cancelled = true
      clearTimeout(timer)
    }
  }, [])

  if (loading && !profile && !user) {
    return (
      <Stack sx={{ alignItems: 'center', justifyContent: 'center', py: 8 }}>
        <CircularProgress size={36} />
      </Stack>
    )
  }

  return (
    <Box sx={{ p: { xs: 2, sm: 3, md: 4 } }}>
      {!isParent && (
        <AppPageHeader
          title="Thông tin Tài khoản"
          description="Quản lý hồ sơ định danh và phiên truy cập hệ thống VentourKids."
        />
      )}

      {isParent ? (
        <ParentProfileView
          profile={profile}
          user={user}
          onProfileUpdated={(updated) => setProfile(updated)}
        />
      ) : (
        <GeneralProfileView profile={profile} user={user} />
      )}
    </Box>
  )
}

export default ProfilePage
