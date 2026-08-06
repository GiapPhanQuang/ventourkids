import { Box, Button, Container, Link as MuiLink, Stack, Typography } from '@mui/material'
import ArrowBackIcon from '@mui/icons-material/ArrowBack'
import LoginOutlinedIcon from '@mui/icons-material/LoginOutlined'
import { Link as RouterLink } from 'react-router-dom'

import { useAuthStore } from '../../auth/store/authStore'
import LanguageSwitcher from '../../../shared/i18n/LanguageSwitcher'

function AiAssistantPublicHeader() {
  const isAuthenticated = useAuthStore((state) => state.isAuthenticated)
  const actionHref = isAuthenticated ? '/dashboard' : '/login'
  const actionLabel = isAuthenticated ? 'Vào dashboard' : 'Đăng nhập'
  const portalLabel = isAuthenticated ? 'Dashboard' : 'Cổng thông tin'

  return (
    <Box
      component="header"
      sx={{
        bgcolor: '#FFFFFF',
        borderBottom: '1px solid',
        borderColor: 'divider',
        position: 'sticky',
        top: 0,
        zIndex: 20,
      }}
    >
      <Container maxWidth="lg">
        <Stack direction="row" sx={{ alignItems: 'center', justifyContent: 'space-between', minHeight: 64 }}>
          <Stack direction="row" spacing={1.5} sx={{ alignItems: 'center' }}>
            <Button
              color="inherit"
              component={RouterLink}
              startIcon={<ArrowBackIcon />}
              to="/home"
            >
              Trang chủ
            </Button>
            <Typography color="#0D1B2A" variant="h6" sx={{ fontWeight: 800 }}>
              VentourKids
            </Typography>
          </Stack>
          <Stack direction="row" spacing={1} sx={{ alignItems: 'center' }}>
            <LanguageSwitcher />
            <MuiLink component={RouterLink} to={actionHref} underline="hover" variant="body2">{actionLabel}</MuiLink>
            <Button
              component={RouterLink}
              size="small"
              startIcon={<LoginOutlinedIcon />}
              to={actionHref}
              variant="outlined"
            >
              {portalLabel}
            </Button>
          </Stack>
        </Stack>
      </Container>
    </Box>
  )
}

export default AiAssistantPublicHeader
