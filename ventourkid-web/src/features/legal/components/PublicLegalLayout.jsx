import {
  Box,
  Button,
  Container,
  Divider,
  GlobalStyles,
  Link as MuiLink,
  MenuItem,
  Paper,
  Stack,
  TextField,
  Typography,
} from '@mui/material'
import ArrowBackIcon from '@mui/icons-material/ArrowBack'
import ArrowUpwardIcon from '@mui/icons-material/ArrowUpward'
import LightbulbOutlinedIcon from '@mui/icons-material/LightbulbOutlined'
import { Link as RouterLink, useLocation } from 'react-router-dom'

import { useAuthStore } from '../../auth/store/authStore'
import LanguageSwitcher from '../../../shared/i18n/LanguageSwitcher'

function PublicLegalLayout({ title, summary, icon, noticeTitle, noticeItems, toc, children }) {
  const location = useLocation()
  const isPrivacy = location.pathname === '/privacy-policy'
  const isAuthenticated = useAuthStore((state) => state.isAuthenticated)
  const actionHref = isAuthenticated ? '/dashboard' : '/login'
  const actionDesktopLabel = isAuthenticated ? 'Vào dashboard' : 'Quay lại đăng nhập'
  const actionMobileLabel = isAuthenticated ? 'Dashboard' : 'Đăng nhập'

  const jumpTo = (event) => {
    const id = event.target.value
    document.getElementById(id)?.scrollIntoView({ behavior: 'smooth', block: 'start' })
  }

  return (
    <Box sx={{ bgcolor: '#F7FAFC', color: 'text.primary', minHeight: '100vh' }}>
      <GlobalStyles styles={{
        'html': { scrollBehavior: 'smooth' },
        '.legal-section': { scrollMarginTop: '96px' },
        '@media print': {
          '.legal-no-print': { display: 'none !important' },
          '.legal-content': { border: '0 !important', boxShadow: 'none !important', maxWidth: '100% !important' },
        },
      }} />

      <Box
        className="legal-no-print"
        component="header"
        sx={{ bgcolor: '#FFFFFF', borderBottom: '1px solid', borderColor: 'divider', position: 'sticky', top: 0, zIndex: 20 }}
      >
        <Container maxWidth="lg">
          <Stack direction="row" sx={{ alignItems: 'center', justifyContent: 'space-between', minHeight: 64 }}>
            <Typography color="#0D1B2A" variant="h6" sx={{ fontWeight: 800 }}>VentourKids</Typography>
            <Stack direction="row" spacing={{ xs: 0.5, md: 2 }} sx={{ alignItems: 'center' }}>
              <LanguageSwitcher />
              <Stack direction="row" spacing={2} sx={{ display: { xs: 'none', md: 'flex' } }}>
                <MuiLink
                  component={RouterLink}
                  color={isPrivacy ? 'primary' : 'text.secondary'}
                  fontWeight={isPrivacy ? 700 : 500}
                  to="/privacy-policy"
                  underline="hover"
                >
                  Chính sách bảo mật
                </MuiLink>
                <MuiLink
                  component={RouterLink}
                  color={!isPrivacy ? 'primary' : 'text.secondary'}
                  fontWeight={!isPrivacy ? 700 : 500}
                  to="/terms-of-service"
                  underline="hover"
                >
                  Điều khoản sử dụng
                </MuiLink>
              </Stack>
              <Button component={RouterLink} startIcon={<ArrowBackIcon />} to={actionHref} variant="outlined">
                <Box component="span" sx={{ display: { xs: 'none', sm: 'inline' } }}>{actionDesktopLabel}</Box>
                <Box component="span" sx={{ display: { xs: 'inline', sm: 'none' } }}>{actionMobileLabel}</Box>
              </Button>
            </Stack>
          </Stack>
        </Container>
      </Box>

      <Box component="section" sx={{ bgcolor: '#0F1C2C', color: '#FFFFFF', py: { xs: 5, md: 7 } }}>
        <Container maxWidth="md">
          <Stack spacing={1.5} sx={{ alignItems: 'center', textAlign: 'center' }}>
            <Box sx={{ color: '#D3E4FF', display: 'grid', placeItems: 'center' }}>{icon}</Box>
            <Typography variant="h3">{title}</Typography>
            <Stack direction="row" spacing={1.5} sx={{ color: '#BAC8DC' }}>
              <Typography variant="caption">Ngày hiệu lực: 20/06/2026</Typography>
              <Typography variant="caption">•</Typography>
              <Typography variant="caption">Phiên bản 1.0</Typography>
            </Stack>
            <Typography sx={{ color: '#D6E4F9', lineHeight: 1.7, maxWidth: 760 }}>{summary}</Typography>
          </Stack>
        </Container>
      </Box>

      <Container maxWidth="lg" sx={{ py: { xs: 3, md: 5 } }}>
        <TextField
          className="legal-no-print"
          fullWidth
          label="Mục lục"
          onChange={jumpTo}
          select
          defaultValue={toc[0].id}
          sx={{ display: { md: 'none' }, mb: 2 }}
        >
          {toc.map((item) => <MenuItem key={item.id} value={item.id}>{item.label}</MenuItem>)}
        </TextField>

        <Stack direction="row" spacing={4} sx={{ alignItems: 'flex-start' }}>
          <Paper
            className="legal-no-print"
            component="aside"
            elevation={0}
            sx={{ border: '1px solid', borderColor: 'divider', display: { xs: 'none', md: 'block' }, p: 2, position: 'sticky', top: 88, width: 260 }}
          >
            <Typography sx={{ fontWeight: 700 }}>Mục lục</Typography>
            <Typography color="text.secondary" variant="caption">Tài liệu pháp lý</Typography>
            <Divider sx={{ my: 1.5 }} />
            <Stack component="nav" spacing={0.5}>
              {toc.map((item) => (
                <MuiLink
                  href={`#${item.id}`}
                  key={item.id}
                  sx={{ borderLeft: '3px solid transparent', borderRadius: 1, color: 'text.secondary', px: 1.5, py: 1, '&:hover': { bgcolor: '#EBF8FF', borderLeftColor: 'primary.main', color: 'primary.main' } }}
                  underline="none"
                  variant="body2"
                >
                  {item.label}
                </MuiLink>
              ))}
            </Stack>
          </Paper>

          <Paper
            className="legal-content"
            component="main"
            elevation={0}
            sx={{ border: '1px solid', borderColor: 'divider', flex: 1, maxWidth: 840, minWidth: 0, p: { xs: 2.5, sm: 4 }, boxShadow: '0 2px 10px rgba(13,27,42,.06)' }}
          >
            <Box sx={{ bgcolor: '#EBF8FF', border: '1px solid #BEE3F8', borderRadius: 1.5, mb: 4, p: 2.5 }}>
              <Stack direction="row" spacing={1.5} sx={{ alignItems: 'flex-start' }}>
                <LightbulbOutlinedIcon color="primary" />
                <Box>
                  <Typography color="#0D1B2A" variant="h6" sx={{ fontWeight: 700 }}>{noticeTitle}</Typography>
                  <Box component="ul" sx={{ color: 'text.secondary', lineHeight: 1.7, mb: 0, mt: 1, pl: 2.5 }}>
                    {noticeItems.map((item) => <li key={item}>{item}</li>)}
                  </Box>
                </Box>
              </Stack>
            </Box>
            <Box sx={{ '& .legal-section': { mb: 4 }, '& .legal-section:last-of-type': { mb: 0 }, '& p': { color: 'text.secondary', lineHeight: 1.75 }, '& li': { color: 'text.secondary', lineHeight: 1.75 } }}>
              {children}
            </Box>
          </Paper>
        </Stack>
      </Container>
      <Box className="legal-no-print" component="footer" sx={{ bgcolor: '#0F1C2C', color: '#BAC8DC', mt: 2, py: 3 }}>
        <Container maxWidth="lg">
          <Stack direction={{ xs: 'column', md: 'row' }} spacing={2} sx={{ alignItems: 'center', justifyContent: 'space-between' }}>
            <Stack direction="row" spacing={1.5} sx={{ alignItems: 'center' }}>
              <Typography color="#FFFFFF" sx={{ fontWeight: 800 }}>VentourKids</Typography>
              <Typography variant="caption">© 2026 VentourKids. All rights reserved.</Typography>
            </Stack>
            <Stack direction="row" spacing={2} useFlexGap sx={{ alignItems: 'center', flexWrap: 'wrap', justifyContent: 'center' }}>
              <MuiLink component={RouterLink} color="inherit" to="/privacy-policy" underline="hover" variant="caption">Chính sách bảo mật</MuiLink>
              <MuiLink component={RouterLink} color="inherit" to="/terms-of-service" underline="hover" variant="caption">Điều khoản sử dụng</MuiLink>
              <MuiLink color="inherit" href="mailto:privacy@ventourkids.vn" underline="hover" variant="caption">privacy@ventourkids.vn</MuiLink>
              <Button
                color="inherit"
                onClick={() => window.scrollTo({ top: 0, behavior: 'smooth' })}
                startIcon={<ArrowUpwardIcon />}
                size="small"
              >
                Lên đầu trang
              </Button>
            </Stack>
          </Stack>
        </Container>
      </Box>
    </Box>
  )
}

export default PublicLegalLayout
