import { Box, Button, Container, Link as MuiLink, Stack, Typography } from '@mui/material'
import ArrowBackIcon from '@mui/icons-material/ArrowBack'
import LoginOutlinedIcon from '@mui/icons-material/LoginOutlined'
import { Link as RouterLink } from 'react-router-dom'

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
        <Stack direction="row" alignItems="center" justifyContent="space-between" sx={{ minHeight: 64 }}>
          <Stack direction="row" spacing={1.5} alignItems="center">
            <Button
              color="inherit"
              component={RouterLink}
              startIcon={<ArrowBackIcon />}
              to="/home"
            >
              Trang chủ
            </Button>
            <Typography color="#0D1B2A" fontWeight={800} variant="h6">
              VentourKids
            </Typography>
          </Stack>
          <Stack direction="row" spacing={1}>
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
