import {
  Avatar,
  Box,
  Chip,
  Grid,
  Stack,
  Typography,
} from '@mui/material'
import VerifiedUserOutlinedIcon from '@mui/icons-material/VerifiedUserOutlined'
import PhoneOutlinedIcon from '@mui/icons-material/PhoneOutlined'
import EmailOutlinedIcon from '@mui/icons-material/EmailOutlined'
import ChildCareOutlinedIcon from '@mui/icons-material/ChildCareOutlined'
import BadgeOutlinedIcon from '@mui/icons-material/BadgeOutlined'

import { displayPersonName } from '../../../roster/constants'

function StatMiniCard({ icon: Icon, label, value, color }) {
  return (
    <Box
      sx={{
        px: 2.5,
        py: 1.5,
        borderRadius: 3,
        bgcolor: 'rgba(255, 255, 255, 0.14)',
        backdropFilter: 'blur(10px)',
        border: '1px solid rgba(255, 255, 255, 0.22)',
        display: 'flex',
        alignItems: 'center',
        gap: 1.5,
      }}
    >
      <Box
        sx={{
          width: 38,
          height: 38,
          borderRadius: 2,
          display: 'flex',
          alignItems: 'center',
          justifyContent: 'center',
          bgcolor: 'rgba(255, 255, 255, 0.22)',
          color: color || '#fff',
        }}
      >
        <Icon fontSize="small" />
      </Box>
      <Box>
        <Typography variant="caption" sx={{ color: 'rgba(255, 255, 255, 0.8)', display: 'block', fontWeight: 600 }}>
          {label}
        </Typography>
        <Typography variant="subtitle1" sx={{ color: '#fff', fontWeight: 800, lineHeight: 1.1 }}>
          {value}
        </Typography>
      </Box>
    </Box>
  )
}

function ParentProfileHeader({ profile, user, childrenCount = 0 }) {
  const fullName = displayPersonName(profile?.fullName, user?.name, 'Phụ huynh VentourKids')
  const phoneNumber = profile?.phoneNumber || user?.phoneNumber || 'Chưa cập nhật'
  const email = profile?.email || user?.email || 'Chưa cập nhật'
  const accountId = profile?.accountId || user?.id || ''

  return (
    <Box
      sx={{
        position: 'relative',
        overflow: 'hidden',
        borderRadius: 4,
        p: { xs: 3, md: 4 },
        mb: 4,
        background: 'linear-gradient(135deg, #0F172A 0%, #1E293B 55%, #1E3A8A 100%)',
        color: '#fff',
        boxShadow: '0 20px 40px -15px rgba(15, 23, 42, 0.35)',
        border: '1px solid rgba(255, 255, 255, 0.12)',
      }}
    >
      {/* Decorative gradient sphere */}
      <Box
        sx={{
          position: 'absolute',
          top: -100,
          right: -80,
          width: 340,
          height: 340,
          borderRadius: '50%',
          background: 'radial-gradient(circle, rgba(96, 165, 250, 0.3) 0%, rgba(96, 165, 250, 0) 70%)',
          pointerEvents: 'none',
        }}
      />

      <Stack
        direction={{ xs: 'column', md: 'row' }}
        spacing={3}
        sx={{ alignItems: { xs: 'flex-start', md: 'center' }, justifyContent: 'space-between', position: 'relative', zIndex: 1 }}
      >
        <Stack direction={{ xs: 'column', sm: 'row' }} spacing={2.5} sx={{ alignItems: { xs: 'flex-start', sm: 'center' } }}>
          <Avatar
            sx={{
              width: { xs: 72, md: 86 },
              height: { xs: 72, md: 86 },
              bgcolor: 'primary.main',
              color: '#fff',
              fontSize: '2rem',
              fontWeight: 900,
              border: '3px solid rgba(255, 255, 255, 0.25)',
              boxShadow: '0 8px 24px rgba(0,0,0,0.3)',
            }}
          >
            {fullName.charAt(0).toUpperCase()}
          </Avatar>

          <Box>
            <Stack direction="row" spacing={1} sx={{ alignItems: 'center', mb: 0.75, flexWrap: 'wrap', gap: 1 }}>
              <Chip
                label="Tài khoản Phụ huynh"
                size="small"
                sx={{
                  bgcolor: 'rgba(59, 130, 246, 0.25)',
                  color: '#93C5FD',
                  fontWeight: 700,
                  border: '1px solid rgba(59, 130, 246, 0.4)',
                }}
              />
              <Chip
                icon={<VerifiedUserOutlinedIcon sx={{ color: '#34D399 !important', fontSize: 14 }} />}
                label="Đã xác thực"
                size="small"
                sx={{
                  bgcolor: 'rgba(16, 185, 129, 0.18)',
                  color: '#6EE7B7',
                  fontWeight: 700,
                  border: '1px solid rgba(16, 185, 129, 0.35)',
                }}
              />
            </Stack>

            <Typography
              variant="h4"
              sx={{
                fontWeight: 900,
                fontSize: { xs: '1.6rem', sm: '2.1rem' },
                letterSpacing: '-0.02em',
                mb: 0.75,
              }}
            >
              {fullName}
            </Typography>

            <Stack direction={{ xs: 'column', sm: 'row' }} spacing={2} sx={{ color: 'rgba(255, 255, 255, 0.8)' }}>
              <Stack direction="row" spacing={0.75} sx={{ alignItems: 'center' }}>
                <PhoneOutlinedIcon sx={{ fontSize: 16, color: '#93C5FD' }} />
                <Typography variant="body2" sx={{ fontWeight: 600 }}>
                  {phoneNumber}
                </Typography>
              </Stack>
              {email !== 'Chưa cập nhật' && (
                <Stack direction="row" spacing={0.75} sx={{ alignItems: 'center' }}>
                  <EmailOutlinedIcon sx={{ fontSize: 16, color: '#93C5FD' }} />
                  <Typography variant="body2">{email}</Typography>
                </Stack>
              )}
            </Stack>
          </Box>
        </Stack>
      </Stack>

      <Grid container spacing={2} sx={{ mt: 3, position: 'relative', zIndex: 1 }}>
        <Grid item xs={12} sm={4}>
          <StatMiniCard
            icon={ChildCareOutlinedIcon}
            label="Học sinh liên kết"
            value={`${childrenCount} hồ sơ`}
            color="#60A5FA"
          />
        </Grid>
        <Grid item xs={12} sm={4}>
          <StatMiniCard
            icon={VerifiedUserOutlinedIcon}
            label="Trạng thái định danh"
            value="Hoạt động bảo mật"
            color="#34D399"
          />
        </Grid>
        <Grid item xs={12} sm={4}>
          <StatMiniCard
            icon={BadgeOutlinedIcon}
            label="Mã tài khoản (ID)"
            value={accountId ? `${accountId.slice(0, 8)}...` : 'Tài khoản chính'}
            color="#F472B6"
          />
        </Grid>
      </Grid>
    </Box>
  )
}

export default ParentProfileHeader
