import { Box, Button, Container, Link as MuiLink, Stack, Typography } from '@mui/material'
import ArrowBackIcon from '@mui/icons-material/ArrowBack'
import LoginOutlinedIcon from '@mui/icons-material/LoginOutlined'
import { Link as RouterLink } from 'react-router-dom'

import LanguageSwitcher from '../../../shared/i18n/LanguageSwitcher'

function AiAssistantPublicHeader() {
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
            <MuiLink component={RouterLink} to="/login" underline="hover" variant="body2">
              Đăng nhập
            </MuiLink>
            <Button
              component={RouterLink}
              size="small"
              startIcon={<LoginOutlinedIcon />}
              to="/login"
              variant="outlined"
            >
              Cổng thông tin
            </Button>
          </Stack>
        </Stack>
      </Container>
    </Box>
  )
}

export default AiAssistantPublicHeader
