import { useState } from 'react'
import { zodResolver } from '@hookform/resolvers/zod'
import {
  Alert,
  Box,
  Button,
  Checkbox,
  CircularProgress,
  FormControlLabel,
  IconButton,
  InputAdornment,
  Link as MuiLink,
  Paper,
  Stack,
  TextField,
  Typography,
} from '@mui/material'
import ArrowForwardIcon from '@mui/icons-material/ArrowForward'
import DataUsageOutlinedIcon from '@mui/icons-material/DataUsageOutlined'
import LockOutlinedIcon from '@mui/icons-material/LockOutlined'
import PersonOutlineIcon from '@mui/icons-material/PersonOutlineOutlined'
import RouteOutlinedIcon from '@mui/icons-material/RouteOutlined'
import SecurityOutlinedIcon from '@mui/icons-material/SecurityOutlined'
import ShieldOutlinedIcon from '@mui/icons-material/ShieldOutlined'
import SmartphoneOutlinedIcon from '@mui/icons-material/SmartphoneOutlined'
import VerifiedUserOutlinedIcon from '@mui/icons-material/VerifiedUserOutlined'
import VisibilityIcon from '@mui/icons-material/Visibility'
import VisibilityOffIcon from '@mui/icons-material/VisibilityOff'
import { useForm } from 'react-hook-form'
import { Link as RouterLink, useLocation, useNavigate } from 'react-router-dom'
import { toast } from 'sonner'
import { z } from 'zod'

import { login, googleLogin, logout as revokeSession } from '../api/authApi'
import { useGoogleLogin } from '@react-oauth/google'
import { ROLE_LABELS, WEB_PORTAL_ROLES } from '../accessControl'
import { useAuthStore } from '../store/authStore'

const loginSchema = z.object({
  identifier: z.string().trim().min(1, 'Vui lòng nhập email hoặc số điện thoại.').superRefine((value, context) => {
    const validEmail = /^[^\s@]+@[^\s@]+\.[^\s@]+$/.test(value)
    const validPhone = /^\+[1-9]\d{7,14}$/.test(value)
    if (!validEmail && !validPhone) {
      context.addIssue({ code: 'custom', message: 'Nhập email hợp lệ hoặc số điện thoại theo định dạng +84…' })
    }
  }),
  password: z.string().min(1, 'Vui lòng nhập mật khẩu.'),
  rememberMe: z.boolean(),
})

const capabilities = [
  { icon: RouteOutlinedIcon, title: 'Điều phối tour', description: 'Quản lý lộ trình, phương tiện và nhân sự hiệu quả.' },
  { icon: SecurityOutlinedIcon, title: 'Theo dõi an toàn', description: 'Giám sát vị trí và điểm danh theo thời gian thực.' },
  { icon: DataUsageOutlinedIcon, title: 'Dữ liệu được bảo vệ', description: 'Kiểm soát truy cập theo vai trò và ghi nhận hoạt động.' },
]

function BrandPanel() {
  return (
    <Box
      component="aside"
      sx={{
        bgcolor: '#0D1B2A', color: '#FFFFFF', display: { xs: 'none', lg: 'flex' },
        flexDirection: 'column', justifyContent: 'space-between', overflow: 'hidden',
        p: { lg: 6, xl: 8 }, position: 'relative', width: '55%',
        '&::before': {
          backgroundImage: 'radial-gradient(rgba(255,255,255,.12) 1px, transparent 1px)',
          backgroundSize: '24px 24px', content: '""', inset: 0, opacity: 0.35, position: 'absolute',
        },
      }}
    >
      <Box sx={{ position: 'relative', zIndex: 1 }}>
        <Stack direction="row" spacing={1.25} alignItems="center">
          <ShieldOutlinedIcon sx={{ color: '#D3E4FF', fontSize: 34 }} />
          <Typography fontWeight={800} variant="h4">VentourKids</Typography>
        </Stack>
        <Typography sx={{ maxWidth: 600, mt: 5 }} variant="h3">
          Hệ thống quản lý chuyến tham quan học đường an toàn
        </Typography>
      </Box>

      <Paper sx={{ bgcolor: 'rgba(255,255,255,.06)', border: '1px solid rgba(255,255,255,.12)', color: '#FFFFFF', maxWidth: 480, p: 3, position: 'relative', zIndex: 1 }}>
        <Stack spacing={2.5}>
          {capabilities.map((item) => {
            const Icon = item.icon
            return (
              <Stack direction="row" spacing={2} key={item.title}>
                <Box sx={{ bgcolor: 'rgba(255,255,255,.1)', borderRadius: '50%', display: 'grid', flex: '0 0 auto', height: 48, placeItems: 'center', width: 48 }}>
                  <Icon sx={{ color: '#D3E4FF' }} />
                </Box>
                <Box>
                  <Typography fontWeight={700} variant="h6">{item.title}</Typography>
                  <Typography sx={{ color: '#BAC8DC', mt: 0.25 }} variant="body2">{item.description}</Typography>
                </Box>
              </Stack>
            )
          })}
        </Stack>
      </Paper>
    </Box>
  )
}

function LoginPage() {
  const [showPassword, setShowPassword] = useState(false)
  const [serverError, setServerError] = useState('')
  const navigate = useNavigate()
  const location = useLocation()
  const setSession = useAuthStore((state) => state.setSession)
  const {
    register,
    handleSubmit,
    formState: { errors, isSubmitting },
  } = useForm({
    resolver: zodResolver(loginSchema),
    defaultValues: { identifier: '', password: '', rememberMe: false },
  })

  const googleAuth = useGoogleLogin({
    onSuccess: async (tokenResponse) => {
      setServerError('')
      try {
        const session = await googleLogin({ googleToken: tokenResponse.access_token })
        if (!WEB_PORTAL_ROLES.includes(session.user.role)) {
          try {
            await revokeSession()
          } catch {}
          setServerError(`Tài khoản ${ROLE_LABELS[session.user.role] || ''} sử dụng ứng dụng VentourKids trên thiết bị di động.`)
          return
        }

        setSession({ ...session, rememberMe: true })
        toast.success('Đăng nhập thành công.')
        navigate(location.state?.from?.pathname || '/dashboard', { replace: true })
      } catch (error) {
        setServerError(error?.message || 'Đăng nhập Google thất bại.')
      }
    },
    onError: () => {
      setServerError('Không thể kết nối đến Google.')
    }
  })

  const onSubmit = async (values) => {
    setServerError('')
    try {
      const session = await login(values)
      if (!WEB_PORTAL_ROLES.includes(session.user.role)) {
        try {
          await revokeSession()
        } catch {
          // The local session is never accepted for roles outside the web portal.
        }
        setServerError(`Tài khoản ${ROLE_LABELS[session.user.role] || ''} sử dụng ứng dụng VentourKids trên thiết bị di động.`)
        return
      }

      setSession({ ...session, rememberMe: values.rememberMe })
      toast.success('Đăng nhập thành công.')
      navigate(location.state?.from?.pathname || '/dashboard', { replace: true })
    } catch (error) {
      const code = error?.details?.code
      const fallback = code === 'AUTH_ACCOUNT_INACTIVE'
        ? 'Tài khoản không hoạt động. Vui lòng liên hệ quản trị viên.'
        : code === 'AUTH_RATE_LIMITED'
          ? 'Có quá nhiều lần đăng nhập. Vui lòng thử lại sau.'
          : 'Email/số điện thoại hoặc mật khẩu không đúng.'
      setServerError(error?.message || fallback)
    }
  }

  return (
    <Box sx={{ bgcolor: '#F7FAFC', display: 'flex', minHeight: '100vh' }}>
      <BrandPanel />
      <Box
        component="main"
        sx={{
          alignItems: 'center', display: 'flex', flex: 1, flexDirection: 'column',
          justifyContent: 'center', minWidth: 0, p: { xs: 2, sm: 4, lg: 6 },
        }}
      >
        <Stack direction="row" spacing={1} alignItems="center" sx={{ color: '#0D1B2A', display: { lg: 'none' }, mb: 3 }}>
          <ShieldOutlinedIcon color="primary" sx={{ fontSize: 32 }} />
          <Typography fontWeight={800} variant="h4">VentourKids</Typography>
        </Stack>

        <Paper elevation={0} sx={{ border: '1px solid', borderColor: 'divider', boxShadow: '0 12px 32px rgba(13,27,42,.10)', maxWidth: 440, p: { xs: 3, sm: 4 }, width: '100%' }}>
          <Box sx={{ mb: 3, textAlign: 'center' }}>
            <Typography variant="h5">Đăng nhập cổng quản lý</Typography>
            <Typography color="text.secondary" sx={{ mt: 1 }}>
              Truy cập không gian làm việc theo vai trò và quyền được cấp.
            </Typography>
          </Box>

          <Stack component="form" noValidate onSubmit={handleSubmit(onSubmit)} spacing={2.25}>
            {serverError ? <Alert severity="error">{serverError}</Alert> : null}
            <TextField
              autoComplete="username"
              autoFocus
              error={Boolean(errors.identifier)}
              fullWidth
              helperText={errors.identifier?.message}
              label="Email hoặc số điện thoại"
              placeholder="name@school.edu.vn hoặc +849…"
              {...register('identifier')}
              InputProps={{
                startAdornment: <InputAdornment position="start"><PersonOutlineIcon /></InputAdornment>,
              }}
            />
            <TextField
              autoComplete="current-password"
              error={Boolean(errors.password)}
              fullWidth
              helperText={errors.password?.message}
              label="Mật khẩu"
              type={showPassword ? 'text' : 'password'}
              {...register('password')}
              InputProps={{
                startAdornment: <InputAdornment position="start"><LockOutlinedIcon /></InputAdornment>,
                endAdornment: (
                  <InputAdornment position="end">
                    <IconButton
                      aria-label={showPassword ? 'Ẩn mật khẩu' : 'Hiện mật khẩu'}
                      edge="end"
                      onClick={() => setShowPassword((value) => !value)}
                    >
                      {showPassword ? <VisibilityOffIcon /> : <VisibilityIcon />}
                    </IconButton>
                  </InputAdornment>
                ),
              }}
            />

            <Stack direction="row" alignItems="center" justifyContent="space-between" spacing={1}>
              <FormControlLabel
                control={<Checkbox size="small" {...register('rememberMe')} />}
                label={<Typography color="text.secondary" variant="body2">Ghi nhớ đăng nhập</Typography>}
                sx={{ mr: 0 }}
              />
              <MuiLink
                component="button"
                type="button"
                onClick={() => toast.info('Vui lòng liên hệ quản trị viên để đặt lại mật khẩu.')}
                underline="hover"
                variant="body2"
              >
                Quên mật khẩu?
              </MuiLink>
            </Stack>

            <Button
              disabled={isSubmitting}
              endIcon={isSubmitting ? null : <ArrowForwardIcon />}
              fullWidth
              size="large"
              type="submit"
              variant="contained"
              sx={{ minHeight: 48 }}
            >
              {isSubmitting ? <CircularProgress color="inherit" size={24} /> : 'Đăng nhập'}
            </Button>

            <Box sx={{ position: 'relative', my: 2 }}>
              <Box sx={{ borderBottom: '1px solid', borderColor: 'divider', position: 'absolute', top: '50%', width: '100%', zIndex: 0 }} />
              <Typography variant="body2" sx={{ bgcolor: 'background.paper', color: 'text.secondary', display: 'inline-block', px: 1, position: 'relative', zIndex: 1, textAlign: 'center', width: '100%' }}>
                <Box component="span" sx={{ bgcolor: 'background.paper', px: 1 }}>HOẶC</Box>
              </Typography>
            </Box>

            <Button
              fullWidth
              size="large"
              variant="outlined"
              onClick={() => googleAuth()}
              sx={{ color: 'text.primary', borderColor: 'divider', minHeight: 48, '&:hover': { borderColor: 'primary.main', bgcolor: 'transparent' } }}
              startIcon={
                <Box
                  component="img"
                  src="https://www.gstatic.com/firebasejs/ui/2.0.0/images/auth/google.svg"
                  alt="Google"
                  sx={{ width: 20, height: 20 }}
                />
              }
            >
              Tiếp tục với Google
            </Button>
          </Stack>

          <Stack alignItems="center" spacing={0.5} sx={{ borderTop: '1px solid', borderColor: 'divider', mt: 3, pt: 2, textAlign: 'center' }}>
            <VerifiedUserOutlinedIcon color="success" fontSize="small" />
            <Typography color="text.secondary" variant="caption">
              Phiên đăng nhập được bảo vệ và ghi nhận theo chính sách bảo mật.
            </Typography>
          </Stack>
        </Paper>

        <Stack alignItems="center" spacing={1.25} sx={{ maxWidth: 440, mt: 3, textAlign: 'center', width: '100%' }}>
          <Typography color="text.secondary" variant="body2">
            Chưa có tài khoản? <MuiLink component={RouterLink} to="/register">Đăng ký</MuiLink>
          </Typography>
          <Stack direction="row" spacing={1.5} alignItems="center">
            <MuiLink component={RouterLink} to="/privacy-policy" underline="hover" variant="caption">Chính sách bảo mật</MuiLink>
            <Typography color="text.disabled">•</Typography>
            <MuiLink component={RouterLink} to="/terms-of-service" underline="hover" variant="caption">Điều khoản sử dụng</MuiLink>
          </Stack>
          <Stack direction="row" spacing={1} alignItems="center" sx={{ bgcolor: '#EAE7E9', borderRadius: 1, px: 1.5, py: 1 }}>
            <SmartphoneOutlinedIcon color="action" fontSize="small" />
            <Typography color="text.secondary" variant="caption">Phụ huynh và Hướng dẫn viên sử dụng ứng dụng di động.</Typography>
          </Stack>
        </Stack>
      </Box>
    </Box>
  )
}

export default LoginPage
